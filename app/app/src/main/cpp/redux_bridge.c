#define _POSIX_C_SOURCE 200809L
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>

#ifndef REDUX_PKG_DEFAULT
#define REDUX_PKG_DEFAULT "com.reduxD"
#endif

static const char *base_name(const char *p) {
    const char *s = strrchr(p, '/');
    return s ? s + 1 : p;
}

static char *write_stdin_tmp(const char *pkg) {
    static char path[256];
    snprintf(path, sizeof(path), "/data/data/%s/cache/redux_bridge_%ld.tmp", pkg, (long)getpid());
    int fd = open(path, O_WRONLY | O_CREAT | O_TRUNC, 0600);
    if (fd < 0) return NULL;
    char buf[8192];
    ssize_t n;
    size_t total = 0;
    const size_t max_bytes = 2 * 1024 * 1024;
    while ((n = read(STDIN_FILENO, buf, sizeof(buf))) > 0) {
        if (total + (size_t)n > max_bytes) break;
        ssize_t off = 0;
        while (off < n) {
            ssize_t w = write(fd, buf + off, (size_t)(n - off));
            if (w <= 0) { close(fd); unlink(path); return NULL; }
            off += w;
        }
        total += (size_t)n;
    }
    close(fd);
    return path;
}

static char *extract_field(const char *buf, const char *key) {
    size_t klen = strlen(key);
    const char *p = buf;
    while ((p = strstr(p, key)) != NULL) {
        if (p == buf || p[-1] == ' ' || p[-1] == ',' || p[-1] == '{') {
            p += klen;
            const char *end = strstr(p, ", ");
            const char *br = strrchr(p, '}');
            if (!end || (br && br < end)) end = br ? br : (p + strlen(p));
            size_t len = (size_t)(end - p);
            char *out = malloc(len + 1);
            if (!out) return NULL;
            memcpy(out, p, len);
            out[len] = '\0';
            return out;
        }
        p += klen;
    }
    return NULL;
}

static int call_provider(const char *pkg, const char *method, char **extras, int nextras, const char *tmp_file) {
    char uri[160];
    snprintf(uri, sizeof(uri), "content://%s.bridge", pkg);

    char *argv[32];
    int ac = 0;
    argv[ac++] = "/system/bin/content";
    argv[ac++] = "call";
    argv[ac++] = "--uri";
    argv[ac++] = uri;
    argv[ac++] = "--method";
    argv[ac++] = (char *)method;
    for (int i = 0; i < nextras && ac < 30; i++) {
        argv[ac++] = "--extra";
        argv[ac++] = extras[i];
    }
    argv[ac] = NULL;

    int fds[2];
    if (pipe(fds) != 0) return 1;
    pid_t pid = fork();
    if (pid < 0) { close(fds[0]); close(fds[1]); return 1; }
    if (pid == 0) {
        close(fds[0]);
        dup2(fds[1], STDOUT_FILENO);
        dup2(fds[1], STDERR_FILENO);
        close(fds[1]);
        setenv("PATH", "/system/bin:/system/xbin", 1);
        execv("/system/bin/content", argv);
        _exit(127);
    }
    close(fds[1]);

    size_t cap = 4096, len = 0;
    char *out = malloc(cap);
    if (!out) { close(fds[0]); waitpid(pid, NULL, 0); return 1; }
    ssize_t n;
    while ((n = read(fds[0], out + len, cap - len - 1)) > 0) {
        len += (size_t)n;
        if (cap - len < 1024) {
            cap *= 2;
            char *tmp = realloc(out, cap);
            if (!tmp) break;
            out = tmp;
        }
    }
    out[len] = '\0';
    close(fds[0]);

    int status = 0;
    waitpid(pid, &status, 0);
    if (tmp_file) unlink(tmp_file);

    char *ok = extract_field(out, "ok=");
    char *val = extract_field(out, "out=");
    char *err = extract_field(out, "err=");

    if (ok && strcmp(ok, "false") == 0) {
        fprintf(stderr, "%s\n", (err && err[0]) ? err : "redux-bridge: action failed");
        free(ok); free(val); free(err); free(out);
        return 1;
    }
    if (val && val[0]) fputs(val, stdout);
    if (!ok && (!WIFEXITED(status) || WEXITSTATUS(status) != 0)) {
        fputs(out, stderr);
        free(ok); free(val); free(err); free(out);
        return 1;
    }
    free(ok); free(val); free(err); free(out);
    return 0;
}

int main(int argc, char **argv) {
    const char *pkg = getenv("REDUX_PKG");
    if (!pkg || !pkg[0]) pkg = REDUX_PKG_DEFAULT;
    const char *cmd = base_name(argv[0]);
    char cwd[1024];
    if (!getcwd(cwd, sizeof(cwd))) strcpy(cwd, "/");

    char e1[1280], e2[1280], e3[1280];
    char *extras[6];
    int ne = 0;

    if (!strcmp(cmd, "redux-open") || !strcmp(cmd, "termux-open")) {
        const char *target = NULL, *mime = "";
        for (int i = 1; i < argc; i++) {
            if (!strcmp(argv[i], "--content-type") && i + 1 < argc) mime = argv[++i];
            else if (!strcmp(argv[i], "--chooser") || !strcmp(argv[i], "--view") || !strcmp(argv[i], "--send")) continue;
            else if (argv[i][0] != '-' && !target) target = argv[i];
        }
        if (!target) { fprintf(stderr, "Usage: %s [--content-type MIME] <file|url>\n", cmd); return 2; }
        snprintf(e1, sizeof(e1), "target:s:%s", target);
        snprintf(e2, sizeof(e2), "cwd:s:%s", cwd);
        snprintf(e3, sizeof(e3), "mime:s:%s", mime);
        extras[ne++] = e1; extras[ne++] = e2; extras[ne++] = e3;
        return call_provider(pkg, "open", extras, ne, NULL);
    }

    if (!strcmp(cmd, "redux-share") || !strcmp(cmd, "termux-share")) {
        const char *target = NULL, *mime = "";
        for (int i = 1; i < argc; i++) {
            if (!strcmp(argv[i], "-c") && i + 1 < argc) mime = argv[++i];
            else if (argv[i][0] != '-' && !target) target = argv[i];
        }
        if (target) {
            snprintf(e1, sizeof(e1), "target:s:%s", target);
            snprintf(e2, sizeof(e2), "cwd:s:%s", cwd);
            snprintf(e3, sizeof(e3), "mime:s:%s", mime);
            extras[ne++] = e1; extras[ne++] = e2; extras[ne++] = e3;
            return call_provider(pkg, "share", extras, ne, NULL);
        }
        char *tmp = write_stdin_tmp(pkg);
        if (!tmp) { fprintf(stderr, "%s: failed reading stdin\n", cmd); return 1; }
        snprintf(e1, sizeof(e1), "file:s:%s", tmp);
        extras[ne++] = e1;
        return call_provider(pkg, "share", extras, ne, tmp);
    }

    if (!strcmp(cmd, "termux-clipboard-get")) {
        return call_provider(pkg, "clip_get", extras, 0, NULL);
    }

    if (!strcmp(cmd, "termux-clipboard-set") || !strcmp(cmd, "redux-clip")) {
        int is_get = (!strcmp(cmd, "redux-clip") && argc > 1 && (!strcmp(argv[1], "-g") || !strcmp(argv[1], "get")));
        if (is_get) return call_provider(pkg, "clip_get", extras, 0, NULL);
        const char *inline_txt = NULL;
        if (!strcmp(cmd, "redux-clip") && argc > 1 && (!strcmp(argv[1], "-s") || !strcmp(argv[1], "set"))) {
            if (argc > 2) inline_txt = argv[2];
        } else if (argc > 1 && argv[1][0] != '-') {
            inline_txt = argv[1];
        }
        if (inline_txt) {
            snprintf(e1, sizeof(e1), "text:s:%s", inline_txt);
            extras[ne++] = e1;
            return call_provider(pkg, "clip_set", extras, ne, NULL);
        }
        char *tmp = write_stdin_tmp(pkg);
        if (!tmp) return 1;
        snprintf(e1, sizeof(e1), "file:s:%s", tmp);
        extras[ne++] = e1;
        return call_provider(pkg, "clip_set", extras, ne, tmp);
    }

    if (!strcmp(cmd, "redux-toast") || !strcmp(cmd, "termux-toast")) {
        int is_short = 0;
        const char *msg = NULL;
        for (int i = 1; i < argc; i++) {
            if (!strcmp(argv[i], "-s")) is_short = 1;
            else if (argv[i][0] != '-' && !msg) msg = argv[i];
        }
        if (!msg) {
            char *tmp = write_stdin_tmp(pkg);
            if (!tmp) return 1;
            snprintf(e1, sizeof(e1), "file:s:%s", tmp);
            snprintf(e2, sizeof(e2), "short:b:%s", is_short ? "true" : "false");
            extras[ne++] = e1; extras[ne++] = e2;
            return call_provider(pkg, "toast", extras, ne, tmp);
        }
        snprintf(e1, sizeof(e1), "text:s:%s", msg);
        snprintf(e2, sizeof(e2), "short:b:%s", is_short ? "true" : "false");
        extras[ne++] = e1; extras[ne++] = e2;
        return call_provider(pkg, "toast", extras, ne, NULL);
    }

    if (!strcmp(cmd, "redux-vibrate") || !strcmp(cmd, "termux-vibrate")) {
        const char *ms = "200";
        for (int i = 1; i < argc; i++) {
            if (!strcmp(argv[i], "-d") && i + 1 < argc) ms = argv[++i];
        }
        snprintf(e1, sizeof(e1), "ms:s:%s", ms);
        extras[ne++] = e1;
        return call_provider(pkg, "vibrate", extras, ne, NULL);
    }

    if (!strcmp(cmd, "redux-dialog") || !strcmp(cmd, "termux-dialog")) {
        const char *mode = "text", *title = "Redux", *hint = "";
        for (int i = 1; i < argc; i++) {
            if (!strcmp(argv[i], "confirm") || !strcmp(argv[i], "text")) mode = argv[i];
            else if (!strcmp(argv[i], "-t") && i + 1 < argc) title = argv[++i];
            else if (!strcmp(argv[i], "-i") && i + 1 < argc) hint = argv[++i];
        }
        snprintf(e1, sizeof(e1), "mode:s:%s", mode);
        snprintf(e2, sizeof(e2), "title:s:%s", title);
        snprintf(e3, sizeof(e3), "hint:s:%s", hint);
        extras[ne++] = e1; extras[ne++] = e2; extras[ne++] = e3;
        return call_provider(pkg, "dialog", extras, ne, NULL);
    }

    fprintf(stderr, "redux-bridge: unknown command '%s'\n", cmd);
    return 127;
}
