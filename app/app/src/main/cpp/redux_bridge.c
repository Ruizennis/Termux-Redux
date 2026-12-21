#include <sys/un.h>
#include <sys/socket.h>
#include <stddef.h>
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
#ifndef REDUX_PKG
#define REDUX_PKG "com.reduxD"
#endif
#define REDUX_PKG_DEFAULT REDUX_PKG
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

static int call_provider(const char *pkg, const char *method, char **extras, int nextras, const char *tmp_file) {
    char sname[108];
    int slen = snprintf(sname, sizeof(sname), "%s.bridge", pkg);
    if (slen <= 0 || (size_t)slen >= sizeof(sname)) { if (tmp_file) unlink(tmp_file); return 1; }

    int fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) { if (tmp_file) unlink(tmp_file); fprintf(stderr, "redux-bridge: socket failed\n"); return 1; }

    struct sockaddr_un addr;
    memset(&addr, 0, sizeof(addr));
    addr.sun_family = AF_UNIX;
    addr.sun_path[0] = '\0';
    memcpy(addr.sun_path + 1, sname, (size_t)slen);
    socklen_t addrlen = (socklen_t)(offsetof(struct sockaddr_un, sun_path) + 1 + (size_t)slen);

    if (connect(fd, (struct sockaddr *)&addr, addrlen) != 0) {
        close(fd);
        if (tmp_file) unlink(tmp_file);
        fprintf(stderr, "redux-bridge: Redux app is not running\n");
        return 1;
    }

    char line[2048];
    int n = snprintf(line, sizeof(line), "method=%s\n", method);
    if (n > 0) (void)write(fd, line, (size_t)n);
    for (int i = 0; i < nextras; i++) {
        char *e = strdup(extras[i]);
        char *c1 = e ? strchr(e, ':') : NULL;
        char *c2 = c1 ? strchr(c1 + 1, ':') : NULL;
        if (c1 && c2) {
            *c1 = '\0'; *c2 = '\0';
            n = snprintf(line, sizeof(line), "%s=%s\n", e, c2 + 1);
            if (n > 0) (void)write(fd, line, (size_t)n);
        }
        free(e);
    }
    (void)write(fd, "\n", 1);
    shutdown(fd, SHUT_WR);

    size_t cap = 4096, len = 0;
    char *buf = malloc(cap);
    if (!buf) { close(fd); if (tmp_file) unlink(tmp_file); return 1; }
    ssize_t r;
    while ((r = read(fd, buf + len, cap - len - 1)) > 0) {
        len += (size_t)r;
        if (cap - len < 1024) {
            cap *= 2;
            char *tmp = realloc(buf, cap);
            if (!tmp) break;
            buf = tmp;
        }
    }
    buf[len] = '\0';
    close(fd);
    if (tmp_file) unlink(tmp_file);

    int ok = (len > 0 && buf[0] == '1');
    const char *body = (len >= 2 && buf[1] == '\n') ? buf + 2 : "";
    if (!ok) {
        fprintf(stderr, "%s\n", body[0] ? body : "redux-bridge: action failed");
        free(buf);
        return 1;
    }
    if (body[0]) fputs(body, stdout);
    free(buf);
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
        if (argc > 1 && (!strcmp(argv[1], "-h") || !strcmp(argv[1], "--help"))) { puts("Usage: redux-open [--content-type MIME] file|url"); return 0; }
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
        if (argc > 1 && (!strcmp(argv[1], "-h") || !strcmp(argv[1], "--help"))) { puts("Usage: redux-share [-c MIME] [file]  (or pipe stdin)"); return 0; }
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
        if (argc > 1 && (!strcmp(argv[1], "-h") || !strcmp(argv[1], "--help"))) { puts("Usage: redux-clip [-g|get | -s|set text]  (or pipe stdin)"); return 0; }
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
        if (argc > 1 && (!strcmp(argv[1], "-h") || !strcmp(argv[1], "--help"))) { puts("Usage: redux-toast [-s] [message]  (or pipe stdin)"); return 0; }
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
            if (!strcmp(argv[i], "-h") || !strcmp(argv[i], "--help")) { printf("Usage: %s [-d ms]\n", cmd); return 0; }
            if (!strcmp(argv[i], "-d") && i + 1 < argc) ms = argv[++i];
        }
        snprintf(e1, sizeof(e1), "ms:s:%s", ms);
        extras[ne++] = e1;
        return call_provider(pkg, "vibrate", extras, ne, NULL);
    }

    if (!strcmp(cmd, "redux-dialog") || !strcmp(cmd, "termux-dialog")) {
        if (argc > 1 && (!strcmp(argv[1], "-h") || !strcmp(argv[1], "--help"))) { puts("Usage: redux-dialog [text|confirm] [-t title] [-i hint]"); return 0; }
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
