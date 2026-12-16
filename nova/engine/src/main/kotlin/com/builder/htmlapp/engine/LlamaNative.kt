package com.builder.htmlapp.engine

/**
 * The JNI entry points of libnova_llama.so, and nothing else.
 *
 * The package and the object name are a binding requirement, not a design choice. The symbols in
 * the prebuilt library are named after this exact fully-qualified class
 * (Java_com_builder_htmlapp_engine_LlamaNative_nativeInit and friends, from
 * app/src/main/cpp-llama/llama_jni.c). Rename the package or the object and every symbol fails to
 * resolve at load time, which shows up as UnsatisfiedLinkError on the first load and nowhere
 * earlier. Do not "tidy" this file.
 *
 * The library is MIT (llama.cpp); third_party/llama.cpp/LICENSE covers it. Nothing above this file
 * ever sees this package: com.nova.engine.LlamaCppEngine is the only caller.
 */
internal object LlamaNative {

    external fun nativeInit(modelPath: String, nCtx: Int, threads: Int): Long

    external fun nativeFree(ptr: Long)

    /** The model's own tokenizer, so the prompt budget is measured in tokens and not in characters. */
    external fun nativeCountTokens(ptr: Long, text: String): Int

    external fun nativeGenerate(
        ptr: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        repeatLastN: Int,
        seed: Int,
        stop: Array<String>
    ): ByteArray?

    external fun nativeStats(ptr: Long): IntArray?
}
