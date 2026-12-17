package com.nova.agent

/**
 * The microphone's shape, fixed once so that one frame means the same thing everywhere.
 *
 * 16 kHz mono 16-bit is what every on-device recognizer here expects, and 20 ms is the frame the
 * turn rule was written and tested against. A frame of another length would make the silence and the
 * cap mean a different number of milliseconds than the tests assert.
 */
object MicFormat {
    const val SAMPLE_RATE = 16_000
    const val FRAME_MS = 20
    const val FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000
}

/**
 * Where frames come from.
 *
 * The phone's microphone in the app, a script in a test. Nothing above this line knows which, so the
 * turn rule can be tested without a device and the device can be checked without a second copy of
 * the rule.
 */
interface FrameSource {
    /** Start delivering frames on the source's own thread. [onError] is in Arabic, for the person. */
    fun start(onFrame: (ShortArray) -> Unit, onError: (String) -> Unit)

    /** Stop delivering. Safe to call twice, and safe to call from inside [start]. */
    fun stop()
}

/**
 * One listening turn on the real microphone.
 *
 * The frames go straight into [ListenTurn], so the end of a turn is decided by the same code the
 * tests drive, never by a second copy of the rule next to the microphone. What was heard is kept, up
 * to the cap, because the recognizer needs the samples and a microphone left open is a microphone
 * that records the room.
 */
class ListenSession(
    private val source: FrameSource,
    private val turn: ListenTurn = ListenTurn(),
    private val maxSamples: Int = MicFormat.SAMPLE_RATE * 30,
) {
    private val buffer = ShortArray(maxSamples)
    private var size = 0
    private var frameCount = 0

    /** Why listening stopped, or null while it is still listening. */
    var stop: ListenStop? = null
        private set

    /** Why the microphone could not be used, in Arabic, or null. */
    var failure: String? = null
        private set

    val frames: Int get() = synchronized(this) { frameCount }

    /** Everything heard so far, in order. */
    fun captured(): ShortArray = synchronized(this) { buffer.copyOf(size) }

    fun start() {
        synchronized(this) {
            size = 0
            frameCount = 0
            stop = null
            failure = null
            turn.reset()
        }
        source.start(
            onFrame = { frame -> accept(frame) },
            onError = { reason ->
                synchronized(this) { failure = reason }
                source.stop()
            },
        )
    }

    fun stop() {
        source.stop()
    }

    private fun accept(frame: ShortArray) {
        synchronized(this) {
            if (stop != null || failure != null) return
            val room = buffer.size - size
            if (room > 0) {
                val n = minOf(room, frame.size)
                frame.copyInto(buffer, size, 0, n)
                size += n
            }
            frameCount++
            val why = turn.onFrame(frame)
            if (why != null) {
                stop = why
                source.stop()
            }
        }
    }
}
