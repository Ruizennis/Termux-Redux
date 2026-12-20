#define _POSIX_C_SOURCE 200809L
#include <errno.h>
#include <fcntl.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>
#include <zlib.h>

static const char OLD_PKG[] = "/data/data/com.termux";
static const char NEW_PKG[] = "/data/data/com.reduxD";
static const size_t PKG_LEN = sizeof(OLD_PKG) - 1;
static const char AR_MAGIC[8] = "!<arch>\n";

static int read_all(int fd, void *buf, size_t n) {
    unsigned char *p = (unsigned char *)buf;
    size_t off = 0;
    while (off < n) {
        ssize_t r = read(fd, p + off, n - off);
        if (r <= 0) {
            if (r < 0 && errno == EINTR) continue;
            return (int)off;
        }
        off += (size_t)r;
    }
    return (int)off;
}

static int write_all(int fd, const void *buf, size_t n) {
    const unsigned char *p = (const unsigned char *)buf;
    size_t off = 0;
    while (off < n) {
        ssize_t w = write(fd, p + off, n - off);
        if (w <= 0) {
            if (w < 0 && errno == EINTR) continue;
            return -1;
        }
        off += (size_t)w;
    }
    return 0;
}

static size_t replace_span(unsigned char *buf, size_t len) {
    if (len < PKG_LEN) return 0;
    size_t hits = 0, i = 0, limit = len - PKG_LEN;
    while (i <= limit) {
        if (buf[i] == '/' && memcmp(buf + i, OLD_PKG, PKG_LEN) == 0) {
            memcpy(buf + i, NEW_PKG, PKG_LEN);
            hits++;
            i += PKG_LEN;
        } else {
            i++;
        }
    }
    return hits;
}

static size_t parse_octal(const unsigned char *p, size_t n) {
    size_t val = 0;
    for (size_t i = 0; i < n; i++) {
        if (p[i] == ' ' || p[i] == '\0') {
            if (val != 0) break;
            continue;
        }
        if (p[i] < '0' || p[i] > '7') break;
        val = (val << 3) | (size_t)(p[i] - '0');
    }
    return val;
}

static size_t replace_in_place(unsigned char *buf, size_t len) {
    size_t total = 0, pos = 0;
    while (pos + 512 <= len) {
        unsigned char *hdr = buf + pos;
        int all_zero = 1;
        for (int k = 0; k < 512; k++) { if (hdr[k] != 0) { all_zero = 0; break; } }
        if (all_zero) break;
        size_t fsz = parse_octal(hdr + 124, 12);
        unsigned char type = hdr[156];
        size_t hdr_hits = replace_span(hdr, 148) + replace_span(hdr + 156, 512 - 156);
        if (hdr_hits > 0) {
            memset(hdr + 148, ' ', 8);
            unsigned int sum = 0;
            for (int k = 0; k < 512; k++) sum += hdr[k];
            char csum[8];
            snprintf(csum, sizeof(csum), "%06o", sum);
            memcpy(hdr + 148, csum, 6);
            hdr[154] = '\0';
            hdr[155] = ' ';
            total += hdr_hits;
        }
        pos += 512;
        size_t data_blocks = (fsz + 511) & ~(size_t)511;
        if (pos + data_blocks > len) break;
        if (type == '0' || type == '\0' || type == 'L' || type == 'K') {
            total += replace_span(buf + pos, fsz);
        }
        pos += data_blocks;
    }
    return total;
}

static unsigned char *read_fd_grow(int fd, size_t *out_len) {
    size_t cap = 65536, len = 0;
    unsigned char *buf = (unsigned char *)malloc(cap);
    if (!buf) return NULL;
    for (;;) {
        if (len + 32768 > cap) {
            cap *= 2;
            unsigned char *nb = (unsigned char *)realloc(buf, cap);
            if (!nb) { free(buf); return NULL; }
            buf = nb;
        }
        ssize_t r = read(fd, buf + len, cap - len);
        if (r < 0) { if (errno == EINTR) continue; free(buf); return NULL; }
        if (r == 0) break;
        len += (size_t)r;
    }
    *out_len = len;
    return buf;
}

static unsigned char *run_filter(const char *tool, const char *arg1, const char *arg2,
                                 const unsigned char *in, size_t in_len, size_t *out_len) {
    char tmpl[] = "/data/data/com.reduxD/files/usr/tmp/.rdxhkXXXXXX";
    int tfd = mkstemp(tmpl);
    if (tfd < 0) return NULL;
    if (write_all(tfd, in, in_len) != 0) { close(tfd); unlink(tmpl); return NULL; }
    (void)lseek(tfd, 0, SEEK_SET);

    int pfd[2];
    if (pipe(pfd) != 0) { close(tfd); unlink(tmpl); return NULL; }
    pid_t pid = fork();
    if (pid < 0) { close(pfd[0]); close(pfd[1]); close(tfd); unlink(tmpl); return NULL; }
    if (pid == 0) {
        (void)dup2(tfd, STDIN_FILENO);
        (void)dup2(pfd[1], STDOUT_FILENO);
        close(tfd); close(pfd[0]); close(pfd[1]);
        int devnull = open("/dev/null", O_WRONLY);
        if (devnull >= 0) { (void)dup2(devnull, STDERR_FILENO); close(devnull); }
        execl(tool, tool, arg1, arg2, (char *)NULL);
        _exit(127);
    }
    close(tfd);
    close(pfd[1]);
    unsigned char *out = read_fd_grow(pfd[0], out_len);
    close(pfd[0]);
    int status = 0;
    (void)waitpid(pid, &status, 0);
    unlink(tmpl);
    if (!out || !WIFEXITED(status) || WEXITSTATUS(status) != 0) {
        free(out);
        return NULL;
    }
    return out;
}

static unsigned char *gzip_decompress(const unsigned char *in, size_t in_len, size_t *out_len) {
    z_stream zs;
    memset(&zs, 0, sizeof(zs));
    if (inflateInit2(&zs, 16 + MAX_WBITS) != Z_OK) return NULL;
    size_t cap = in_len * 4 + 4096;
    unsigned char *out = (unsigned char *)malloc(cap);
    if (!out) { inflateEnd(&zs); return NULL; }
    zs.next_in = (Bytef *)in;
    zs.avail_in = (uInt)in_len;
    for (;;) {
        if (zs.total_out >= cap) {
            cap *= 2;
            unsigned char *nb = (unsigned char *)realloc(out, cap);
            if (!nb) { free(out); inflateEnd(&zs); return NULL; }
            out = nb;
        }
        zs.next_out = out + zs.total_out;
        zs.avail_out = (uInt)(cap - zs.total_out);
        int rc = inflate(&zs, Z_NO_FLUSH);
        if (rc == Z_STREAM_END) break;
        if (rc != Z_OK) { free(out); inflateEnd(&zs); return NULL; }
    }
    *out_len = (size_t)zs.total_out;
    inflateEnd(&zs);
    return out;
}

static unsigned char *gzip_compress(const unsigned char *in, size_t in_len, size_t *out_len) {
    z_stream zs;
    memset(&zs, 0, sizeof(zs));
    if (deflateInit2(&zs, 1, Z_DEFLATED, 16 + MAX_WBITS, 8, Z_DEFAULT_STRATEGY) != Z_OK) return NULL;
    size_t cap = deflateBound(&zs, (uLong)in_len) + 64;
    unsigned char *out = (unsigned char *)malloc(cap);
    if (!out) { deflateEnd(&zs); return NULL; }
    zs.next_in = (Bytef *)in;
    zs.avail_in = (uInt)in_len;
    zs.next_out = out;
    zs.avail_out = (uInt)cap;
    int rc = deflate(&zs, Z_FINISH);
    *out_len = (size_t)zs.total_out;
    deflateEnd(&zs);
    if (rc != Z_STREAM_END) { free(out); return NULL; }
    return out;
}

static int ends_with(const char *s, const char *suf) {
    size_t ls = strlen(s), lf = strlen(suf);
    return ls >= lf && strcmp(s + ls - lf, suf) == 0;
}

static int patch_member(const char *name, const unsigned char *in, size_t in_len,
                        unsigned char **out_buf, size_t *out_len) {
    unsigned char *raw = NULL;
    size_t raw_len = 0;
    int kind = 0; /* 0=tar, 1=gz, 2=xz, 3=zst */
    if (ends_with(name, ".gz")) {
        kind = 1; raw = gzip_decompress(in, in_len, &raw_len);
    } else if (ends_with(name, ".xz")) {
        kind = 2; raw = run_filter("/data/data/com.reduxD/files/usr/bin/xz", "-dc", NULL, in, in_len, &raw_len);
    } else if (ends_with(name, ".zst")) {
        kind = 3; raw = run_filter("/data/data/com.reduxD/files/usr/bin/zstd", "-dcq", NULL, in, in_len, &raw_len);
    } else if (ends_with(name, ".tar")) {
        kind = 0;
        raw = (unsigned char *)malloc(in_len);
        if (!raw) return 0;
        memcpy(raw, in, in_len);
        raw_len = in_len;
    } else {
        return 0;
    }
    if (!raw) return -1;
    size_t hits = replace_in_place(raw, raw_len);
    if (hits == 0) { free(raw); return 0; }
    unsigned char *enc = NULL;
    size_t enc_len = 0;
    if (kind == 0) { enc = raw; enc_len = raw_len; raw = NULL; }
    else if (kind == 1) enc = gzip_compress(raw, raw_len, &enc_len);
    else if (kind == 2) enc = run_filter("/data/data/com.reduxD/files/usr/bin/xz", "-0T0", "-c", raw, raw_len, &enc_len);
    else if (kind == 3) enc = run_filter("/data/data/com.reduxD/files/usr/bin/zstd", "-1T0", "-cq", raw, raw_len, &enc_len);
    free(raw);
    if (!enc) return -1;
    *out_buf = enc;
    *out_len = enc_len;
    return (int)hits;
}

static int patch_deb(const char *path) {
    int ifd = open(path, O_RDONLY);
    if (ifd < 0) return -1;
    char magic[8];
    if (read_all(ifd, magic, 8) != 8 || memcmp(magic, AR_MAGIC, 8) != 0) {
        close(ifd); return -1;
    }
    char tmp_path[1024];
    int n = snprintf(tmp_path, sizeof(tmp_path), "%s.rdxtmp", path);
    if (n <= 0 || (size_t)n >= sizeof(tmp_path)) { close(ifd); return -1; }
    int ofd = open(tmp_path, O_WRONLY | O_CREAT | O_TRUNC, 0644);
    if (ofd < 0) { close(ifd); return -1; }
    if (write_all(ofd, AR_MAGIC, 8) != 0) { close(ifd); close(ofd); unlink(tmp_path); return -1; }

    int total_hits = 0;
    char hdr[60];
    while (read_all(ifd, hdr, 60) == 60) {
        char name[17];
        memcpy(name, hdr, 16);
        name[16] = '\0';
        for (int i = 15; i >= 0 && (name[i] == ' ' || name[i] == '/'); i--) name[i] = '\0';
        char szs[11];
        memcpy(szs, hdr + 48, 10);
        szs[10] = '\0';
        size_t sz = (size_t)strtoull(szs, NULL, 10);
        unsigned char *payload = sz > 0 ? (unsigned char *)malloc(sz) : NULL;
        if (sz > 0 && (!payload || read_all(ifd, payload, sz) != (int)sz)) {
            free(payload); close(ifd); close(ofd); unlink(tmp_path); return -1;
        }
        if (sz % 2 == 1) { char pad; (void)read(ifd, &pad, 1); }

        unsigned char *out = payload;
        size_t out_len = sz;
        int owned_new = 0;
        if (strncmp(name, "control.tar", 11) == 0 || strncmp(name, "data.tar", 8) == 0) {
            unsigned char *patched = NULL;
            size_t patched_len = 0;
            int hits = patch_member(name, payload, sz, &patched, &patched_len);
            if (hits > 0 && patched) {
                out = patched; out_len = patched_len; owned_new = 1; total_hits += hits;
            }
        }
        char nhdr[60];
        memcpy(nhdr, hdr, 60);
        char nsz[16];
        snprintf(nsz, sizeof(nsz), "%-10zu", out_len);
        memcpy(nhdr + 48, nsz, 10);
        if (write_all(ofd, nhdr, 60) != 0 || (out_len > 0 && write_all(ofd, out, out_len) != 0) ||
            (out_len % 2 == 1 && write_all(ofd, "\n", 1) != 0)) {
            if (owned_new) free(out);
            free(payload); close(ifd); close(ofd); unlink(tmp_path); return -1;
        }
        if (owned_new) free(out);
        free(payload);
    }
    close(ifd);
    close(ofd);
    if (total_hits > 0) {
        (void)rename(tmp_path, path);
    } else {
        unlink(tmp_path);
    }
    return total_hits;
}

int main(int argc, char **argv) {
    if (argc > 1) {
        for (int i = 1; i < argc; i++) (void)patch_deb(argv[i]);
        return 0;
    }
    char *line = NULL;
    size_t cap = 0;
    while (getline(&line, &cap, stdin) > 0) {
        size_t l = strlen(line);
        while (l > 0 && (line[l - 1] == '\n' || line[l - 1] == '\r')) line[--l] = '\0';
        if (l > 0 && access(line, R_OK | W_OK) == 0) (void)patch_deb(line);
    }
    free(line);
    return 0;
}
