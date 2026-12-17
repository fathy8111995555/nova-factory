package com.nova.agent.asr

/** What the on-device recogniser is, from the caller side. */
interface AsrRecognizer {
    fun isReady(): Boolean
    fun modelId(): String
    fun transcribe(samples: ShortArray, sampleRate: Int): Transcript?
}
