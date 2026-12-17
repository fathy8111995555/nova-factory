/* bionic compatibility shim.
 *
 * libnova_llama.so is built by the NDK for arm64-v8a Android: it links against
 * bionic (libc/libm/libdl), liblog and libandroid. To dlopen it inside a
 * musl/arm64 process under qemu-user this object supplies the few symbols musl
 * does not have: bionic stdio internals (__sF, __errno), the liblog entry
 * points, android_set_abort_message, __system_property_get, the fortify
 * __*_chk wrappers, and syslog.
 *
 * Built twice, once with SONAME liblog.so and once with SONAME libandroid.so,
 * because those are the two DT_NEEDED names the library asks for.
 */
#define _GNU_SOURCE
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <errno.h>
#include <unistd.h>
#include <stdint.h>
#include <sys/types.h>
#include <sys/stat.h>
#include <fcntl.h>
#include <pthread.h>
#include <dlfcn.h>
#include <time.h>
#include <wctype.h>
#include <locale.h>

/* bionic's FILE __sF[3]; headers that predate the extern stdout/stderr take
   &__sF[1] and &__sF[2]. Storage only: nothing here is a real FILE. */
char __sF[3 * 512] __attribute__((aligned(16)));

int *__errno(void) { return __errno_location(); }

/* ---- liblog ---- */
static int shim_log(int prio, const char *tag, const char *fmt, va_list ap) {
    char buf[2048];
    int n = vsnprintf(buf, sizeof buf, fmt, ap);
    (void)prio;
    if (n < 0) return n;
    if ((size_t)n >= sizeof buf) n = (int)sizeof buf - 1;
    dprintf(2, "[%s] %s\n", tag ? tag : "", buf);
    return n;
}

int __android_log_print(int prio, const char *tag, const char *fmt, ...) {
    va_list ap; va_start(ap, fmt);
    int n = shim_log(prio, tag, fmt, ap);
    va_end(ap);
    return n;
}

int __android_log_vprint(int prio, const char *tag, const char *fmt, va_list ap) {
    return shim_log(prio, tag, fmt, ap);
}

int __android_log_write(int prio, const char *tag, const char *text) {
    (void)prio;
    dprintf(2, "[%s] %s\n", tag ? tag : "", text ? text : "");
    return (int)(text ? strlen(text) : 0);
}

void __android_log_assert(const char *cond, const char *tag, const char *fmt, ...) {
    va_list ap; va_start(ap, fmt);
    shim_log(0, tag, fmt, ap);
    va_end(ap);
    dprintf(2, "[%s] assert(%s) failed\n", tag ? tag : "", cond ? cond : "");
    abort();
}

/* ---- libc bits musl does not export ---- */
void android_set_abort_message(const char *msg) {
    if (msg) dprintf(2, "abort message: %s\n", msg);
}

int __system_property_get(const char *name, char *value) {
    (void)name;
    if (value) value[0] = '\0';
    return 0;
}

void __assert2(const char *file, int line, const char *func, const char *expr) {
    dprintf(2, "%s:%d: %s: assertion \"%s\" failed\n",
            file ? file : "?", line, func ? func : "?", expr ? expr : "?");
    abort();
}

size_t __ctype_get_mb_cur_max(void) { return MB_CUR_MAX; }

/* bionic numbers its sysconf() names differently from musl: _SC_PAGESIZE is 39
   there and 30 here, so an Android .so asking for the page size gets whatever
   musl calls 39 (1000 here), which is not a power of two and breaks every
   page-masking computation in llama.cpp. Translate the bionic names. */
long sysconf(int name) {
    static long (*real_sysconf)(int);
    if (!real_sysconf) real_sysconf = (long (*)(int))dlsym(RTLD_NEXT, "sysconf");
    switch (name) {
        case 0x0000: name = 0; break;   /* _SC_ARG_MAX */
        case 0x0001: name = 1; break;   /* _SC_CHILD_MAX */
        case 0x0002: name = 2; break;   /* _SC_CLK_TCK */
        case 0x0003: name = 3; break;   /* _SC_NGROUPS_MAX */
        case 0x0004: name = 4; break;   /* _SC_OPEN_MAX */
        case 0x0027: return 4096;       /* _SC_PAGESIZE */
        case 0x0028: name = 83; break;  /* _SC_NPROCESSORS_CONF */
        case 0x0029: name = 84; break;  /* _SC_NPROCESSORS_ONLN */
        case 0x002a: name = 85; break;  /* _SC_PHYS_PAGES */
        case 0x002b: name = 86; break;  /* _SC_AVPHYS_PAGES */
        default:
            dprintf(2, "shim: unmapped bionic sysconf(%d) forwarded as-is\n", name);
            break;
    }
    return real_sysconf ? real_sysconf(name) : -1;
}


/* musl keeps __register_atfork static; bionic exports it. */
int __register_atfork(void (*prepare)(void), void (*parent)(void), void (*child)(void), void *dso) {
    (void)dso;
    return pthread_atfork(prepare, parent, child);
}


void openlog(const char *ident, int option, int facility) { (void)ident; (void)option; (void)facility; }
void closelog(void) { }
void syslog(int prio, const char *fmt, ...) {
    va_list ap; va_start(ap, fmt);
    shim_log(prio, "syslog", fmt, ap);
    va_end(ap);
}

/* ---- fortify (bionic builds with _FORTIFY_SOURCE) ---- */
void *__memcpy_chk(void *dst, const void *src, size_t len, size_t dstlen) {
    if (len > dstlen) abort();
    return memcpy(dst, src, len);
}
void *__memmove_chk(void *dst, const void *src, size_t len, size_t dstlen) {
    if (len > dstlen) abort();
    return memmove(dst, src, len);
}
void *__memset_chk(void *dst, int c, size_t len, size_t dstlen) {
    if (len > dstlen) abort();
    return memset(dst, c, len);
}
char *__strcpy_chk(char *dst, const char *src, size_t dstlen) {
    if (strlen(src) + 1 > dstlen) abort();
    return strcpy(dst, src);
}
char *__strcat_chk(char *dst, const char *src, size_t dstlen) {
    if (strlen(dst) + strlen(src) + 1 > dstlen) abort();
    return strcat(dst, src);
}
size_t __strlen_chk(const char *s, size_t slen) {
    size_t n = strlen(s);
    if (n >= slen) abort();
    return n;
}
char *__strchr_chk(const char *s, int c, size_t slen) {
    const char *p = memchr(s, c, slen);
    return (char *)p;
}
char *__strrchr_chk(const char *s, int c, size_t slen) {
    const char *p = s + slen - 1;
    while (p >= s) { if (*p == (char)c) return (char *)p; p--; }
    return (char *)memchr(s, c, slen);
}
ssize_t __read_chk(int fd, void *buf, size_t count, size_t buflen) {
    if (count > buflen) abort();
    return read(fd, buf, count);
}
ssize_t __readlink_chk(const char *path, char *buf, size_t len, size_t buflen) {
    if (len > buflen) abort();
    return readlink(path, buf, len);
}
int __open_2(const char *path, int flags) {
    return open(path, flags);
}
int __openat_2(int dirfd, const char *path, int flags) {
    return openat(dirfd, path, flags);
}
int __vsnprintf_chk(char *dst, size_t len, int flag, size_t dstlen, const char *fmt, va_list ap) {
    (void)flag;
    if (len > dstlen) abort();
    return vsnprintf(dst, len, fmt, ap);
}
int __snprintf_chk(char *dst, size_t len, int flag, size_t dstlen, const char *fmt, ...) {
    va_list ap; va_start(ap, fmt);
    int n = __vsnprintf_chk(dst, len, flag, dstlen, fmt, ap);
    va_end(ap);
    return n;
}
int __vsprintf_chk(char *dst, int flag, size_t dstlen, const char *fmt, va_list ap) {
    (void)flag;
    int n = vsnprintf(dst, dstlen, fmt, ap);
    if (n >= 0 && (size_t)n >= dstlen) abort();
    return n;
}
int __sprintf_chk(char *dst, int flag, size_t dstlen, const char *fmt, ...) {
    va_list ap; va_start(ap, fmt);
    int n = __vsprintf_chk(dst, flag, dstlen, fmt, ap);
    va_end(ap);
    return n;
}
int __printf_chk(int flag, const char *fmt, ...) {
    va_list ap; va_start(ap, fmt);
    int n = vdprintf(1, fmt, ap);
    va_end(ap);
    (void)flag;
    return n;
}
int __fprintf_chk(FILE *f, int flag, const char *fmt, ...) {
    va_list ap; va_start(ap, fmt);
    int n = vfprintf(f, fmt, ap);
    va_end(ap);
    (void)flag;
    return n;
}
int __vfprintf_chk(FILE *f, int flag, const char *fmt, va_list ap) {
    (void)flag;
    return vfprintf(f, fmt, ap);
}

/* ---- locale-suffixed helpers bionic exports and musl does not ---- */
long long strtoll_l(const char *s, char **end, int base, locale_t loc) { (void)loc; return strtoll(s, end, base); }
unsigned long long strtoull_l(const char *s, char **end, int base, locale_t loc) { (void)loc; return strtoull(s, end, base); }
long double strtold_l(const char *s, char **end, locale_t loc) { (void)loc; return strtold(s, end); }
size_t strftime_l(char *dst, size_t n, const char *fmt, const struct tm *tm, locale_t loc) {
    (void)loc;
    return strftime(dst, n, fmt, tm);
}
int iswlower_l(wint_t wc, locale_t loc) { (void)loc; return iswlower(wc); }
