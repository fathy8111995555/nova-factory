/* arm64 gate driver.
 *
 * Loads libnova_llama.so (the NDK/arm64 build of the Nova JNI shim + llama.cpp)
 * with dlopen and calls the real JNI entry points the app calls:
 *   nativeInit(path, n_ctx, threads)
 *   nativeGenerate(handle, prompt, max_tokens, temp, top_p, top_k,
 *                  repeat_penalty, repeat_last_n, seed, stop[])
 *   nativeStats(handle)
 *   nativeFree(handle)
 *
 * There is no JVM here, so the JNIEnv is a hand-built function table: the same
 * JNINativeInterface layout jni.h declares, with only the calls this shim makes
 * actually implemented. jstrings and arrays are local structs.
 */
#define _GNU_SOURCE
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <dlfcn.h>
#include <time.h>
#include <errno.h>
#include <unistd.h>

typedef struct { const char *utf; } FStr;
typedef struct { jsize len; FStr **items; } FStrArr;
typedef struct { jsize len; unsigned char *data; } FBytes;
typedef struct { jsize len; jint *data; } FInts;

static jstring mkstr(const char *s) {
    FStr *o = (FStr *)calloc(1, sizeof *o);
    o->utf = s;
    return (jstring)(void *)o;
}

static jstring *mkstrarr(int n, const char **items) {
    FStrArr *a = (FStrArr *)calloc(1, sizeof *a);
    a->len = n;
    a->items = (FStr **)calloc((size_t)(n > 0 ? n : 1), sizeof(FStr *));
    for (int i = 0; i < n; i++) a->items[i] = (FStr *)mkstr(items[i]);
    return (jstring *)(void *)a;
}

static const char *JNICALL env_GetStringUTFChars(JNIEnv *env, jstring s, jboolean *isCopy) {
    (void)env;
    if (isCopy) *isCopy = JNI_FALSE;
    return s ? ((FStr *)(void *)s)->utf : NULL;
}
static void JNICALL env_ReleaseStringUTFChars(JNIEnv *env, jstring s, const char *utf) {
    (void)env; (void)s; (void)utf;
}
static jsize JNICALL env_GetArrayLength(JNIEnv *env, jarray a) {
    (void)env;
    return a ? ((FStrArr *)(void *)a)->len : 0;
}
static jobject JNICALL env_GetObjectArrayElement(JNIEnv *env, jobjectArray a, jsize i) {
    (void)env;
    FStrArr *arr = (FStrArr *)(void *)a;
    if (!arr || i < 0 || i >= arr->len) return NULL;
    return (jobject)(void *)arr->items[i];
}
static void JNICALL env_DeleteLocalRef(JNIEnv *env, jobject o) { (void)env; (void)o; }
static jbyteArray JNICALL env_NewByteArray(JNIEnv *env, jsize len) {
    (void)env;
    FBytes *a = (FBytes *)calloc(1, sizeof *a);
    a->len = len;
    a->data = (unsigned char *)calloc((size_t)(len > 0 ? len : 1), 1);
    return (jbyteArray)(void *)a;
}
static void JNICALL env_SetByteArrayRegion(JNIEnv *env, jbyteArray a, jsize start, jsize len, const jbyte *buf) {
    (void)env;
    FBytes *arr = (FBytes *)(void *)a;
    if (!arr || !buf || start < 0 || len < 0 || start + len > arr->len) return;
    memcpy(arr->data + start, buf, (size_t)len);
}
static jintArray JNICALL env_NewIntArray(JNIEnv *env, jsize len) {
    (void)env;
    FInts *a = (FInts *)calloc(1, sizeof *a);
    a->len = len;
    a->data = (jint *)calloc((size_t)(len > 0 ? len : 1), sizeof(jint));
    return (jintArray)(void *)a;
}
static void JNICALL env_SetIntArrayRegion(JNIEnv *env, jintArray a, jsize start, jsize len, const jint *buf) {
    (void)env;
    FInts *arr = (FInts *)(void *)a;
    if (!arr || !buf || start < 0 || len < 0 || start + len > arr->len) return;
    memcpy(arr->data + start, buf, (size_t)len * sizeof(jint));
}

static struct JNINativeInterface_ g_env;
static JNIEnv g_envp = &g_env;

typedef jlong (*fn_init)(JNIEnv *, jclass, jstring, jint, jint);
typedef void (*fn_free)(JNIEnv *, jclass, jlong);
typedef jbyteArray (*fn_generate)(JNIEnv *, jclass, jlong, jstring, jint, jfloat, jfloat,
                                  jint, jfloat, jint, jint, jobjectArray);
typedef jintArray (*fn_stats)(JNIEnv *, jclass, jlong);
typedef jint (*fn_count)(JNIEnv *, jclass, jlong, jstring);

static double now_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (double)ts.tv_sec * 1000.0 + (double)ts.tv_nsec / 1e6;
}

static const char *sym(void *h, const char *name) {
    dlerror();
    void *p = dlsym(h, name);
    if (!p) {
        fprintf(stderr, "MISSING_SYMBOL %s: %s\n", name, dlerror());
        exit(3);
    }
    return (const char *)p;
}

int main(int argc, char **argv) {
    if (argc < 3) {
        fprintf(stderr, "usage: %s <libnova_llama.so> <model.gguf> [max_tokens] [n_ctx] [threads]\n", argv[0]);
        return 1;
    }
    const char *so_path = argv[1];
    const char *model_path = argv[2];
    int max_tokens = argc > 3 ? atoi(argv[3]) : 32;
    int n_ctx = argc > 4 ? atoi(argv[4]) : 512;
    int threads = argc > 5 ? atoi(argv[5]) : 2;

    memset(&g_env, 0, sizeof g_env);
    g_env.GetStringUTFChars = env_GetStringUTFChars;
    g_env.ReleaseStringUTFChars = env_ReleaseStringUTFChars;
    g_env.GetArrayLength = env_GetArrayLength;
    g_env.GetObjectArrayElement = env_GetObjectArrayElement;
    g_env.DeleteLocalRef = env_DeleteLocalRef;
    g_env.NewByteArray = env_NewByteArray;
    g_env.SetByteArrayRegion = env_SetByteArrayRegion;
    g_env.NewIntArray = env_NewIntArray;
    g_env.SetIntArrayRegion = env_SetIntArrayRegion;

    printf("driver: aarch64, dlopen(%s)\n", so_path);
    fflush(stdout);
    double t_dl = now_ms();
    void *h = dlopen(so_path, RTLD_NOW | RTLD_LOCAL);
    if (!h) {
        fprintf(stderr, "DLOPEN_FAILED: %s\n", dlerror());
        return 2;
    }
    printf("DLOPEN_OK in %.1f ms\n", now_ms() - t_dl);
    fflush(stdout);

    fn_init p_init = (fn_init)(void *)sym(h, "Java_com_builder_htmlapp_engine_LlamaNative_nativeInit");
    fn_free p_free = (fn_free)(void *)sym(h, "Java_com_builder_htmlapp_engine_LlamaNative_nativeFree");
    fn_generate p_gen = (fn_generate)(void *)sym(h, "Java_com_builder_htmlapp_engine_LlamaNative_nativeGenerate");
    fn_stats p_stats = (fn_stats)(void *)sym(h, "Java_com_builder_htmlapp_engine_LlamaNative_nativeStats");
    /* The shipped .so exports four entry points; nativeCountTokens is newer than this build. */
    fn_count p_count = (fn_count)dlsym(h, "Java_com_builder_htmlapp_engine_LlamaNative_nativeCountTokens");
    printf("SYMBOLS_OK nativeInit/nativeFree/nativeGenerate/nativeStats countTokens=%s\n",
           p_count ? "exported" : "not in this build");
    fflush(stdout);

    /* Exactly the prompt the app builds for the debug harness:
       LocalLlamaClient.chatMl("You are a calculator. Reply with the number only.", "What is 2+2?") */
    const char *prompt =
        "<|im_start|>system\nYou are a calculator. Reply with the number only.<|im_end|>\n"
        "<|im_start|>user\nWhat is 2+2?<|im_end|>\n"
        "<|im_start|>assistant\n";

    double t0 = now_ms();
    jlong handle = p_init(&g_envp, NULL, mkstr(model_path), (jint)n_ctx, (jint)threads);
    double load_ms = now_ms() - t0;
    printf("NATIVE_INIT handle=%lld load_ms=%.0f\n", (long long)handle, load_ms);
    fflush(stdout);
    if (handle == 0) {
        printf("GATE_FAIL nativeInit returned 0 (model load or context init failed)\n");
        return 4;
    }

    if (p_count) {
        jint n_prompt = p_count(&g_envp, NULL, handle, mkstr(prompt));
        printf("PROMPT_TOKENS=%d\n", (int)n_prompt);
    }

    const char *stops[1] = { "<|im_end|>" };
    jstring *stop_arr = mkstrarr(0, stops); /* SamplingParams.GREEDY carries no stop strings */

    double t1 = now_ms();
    jbyteArray out = p_gen(&g_envp, NULL, handle, mkstr(prompt), (jint)max_tokens,
                           0.0f, 1.0f, 0, 1.0f, 0, 42, (jobjectArray)(void *)stop_arr);
    double gen_ms = now_ms() - t1;
    FBytes *ob = (FBytes *)(void *)out;
    printf("NATIVE_GENERATE bytes=%d gen_ms=%.0f\n", ob ? (int)ob->len : -1, gen_ms);
    if (!ob) {
        printf("GATE_FAIL nativeGenerate returned null\n");
        return 5;
    }
    printf("OUT_BEGIN\n");
    fwrite(ob->data, 1, (size_t)ob->len, stdout);
    printf("\nOUT_END\n");

    jintArray st = p_stats(&g_envp, NULL, handle);
    if (st) {
        FInts *s = (FInts *)(void *)st;
        printf("NATIVE_STATS eval=%d keep=%d trim=%d n_past=%d n_ctx=%d\n",
               s->data[0], s->data[1], s->data[2], s->data[3], s->data[4]);
    }

    int tokens = 0;
    for (int i = 0; i < ob->len; i++) if ((ob->data[i] & 0xC0) != 0x80) tokens++;
    double secs = gen_ms / 1000.0;
    printf("RESULT tokens_est=%d tokens_per_sec=%.3f\n", tokens, secs > 0 ? tokens / secs : 0.0);
    printf("GATE_PASS nativeInit+nativeGenerate ran on arm64 under qemu\n");
    fflush(stdout);

    p_free(&g_envp, NULL, handle);
    return 0;
}
