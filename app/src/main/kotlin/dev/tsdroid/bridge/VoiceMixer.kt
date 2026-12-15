package dev.tsdroid.bridge

/** Accumulate without saturating individual speakers. Limit once after master gain. */
internal class VoiceMixer(samples: Int) {
    private val sum = FloatArray(samples)
    private val output = ShortArray(samples)
    fun add(pcm: ShortArray, gain: Float) {
        for (i in sum.indices) sum[i] += pcm[i] * gain
    }

    fun finish(gain: Float): ShortArray {
        for (i in sum.indices) {
            output[i] = AudioBridge.softClip(sum[i] * gain)
            sum[i] = 0f
        }
        return output
    }

    companion object {
        fun fadeOut(previous: ShortArray) {
            for (i in previous.indices) {
                previous[i] = (previous[i].toInt() * (previous.lastIndex - i) / previous.size).toShort()
            }
        }
    }
}
