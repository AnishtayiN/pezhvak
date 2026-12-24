package ava.music.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp

/**
 * Real-time vocal removal ("حذف صدای خواننده") — classic center-channel cut:
 * vocals sit in the middle of the stereo image, so we subtract the mid
 * signal (L+R)/2 from both channels. A one-pole low-pass keeps bass and
 * kick intact (only the mid above ~180 Hz is cut). No ML, fully offline,
 * negligible CPU. Mono files pass through untouched (nothing to cut).
 */
@UnstableApi
class VocalCutProcessor : BaseAudioProcessor() {

    @Volatile var enabled: Boolean = false
    @Volatile var strength: Float = 0.85f

    private var sampleRate = 44100
    private var lp = 0f
    private var bypass = true
    private var shortBuf = ShortArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        sampleRate = inputAudioFormat.sampleRate
        lp = 0f
        bypass = inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2
        return inputAudioFormat
    }

    // The processor stays configured (active) for every format so the toggle
    // works instantly mid-track; bypass/disabled paths are cheap passthroughs.

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        if (bypass || !enabled || strength <= 0.01f) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }
        val frames = remaining / 4
        if (shortBuf.size < frames * 2) shortBuf = ShortArray(frames * 2)
        val ordered = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames * 2) shortBuf[i] = ordered.short
        inputBuffer.position(inputBuffer.limit())
        val a = exp(-2.0 * Math.PI * 180.0 / sampleRate).toFloat()
        val g = strength.coerceIn(0f, 1f)
        for (i in 0 until frames) {
            val l = shortBuf[i * 2].toFloat()
            val r = shortBuf[i * 2 + 1].toFloat()
            val mid = (l + r) * 0.5f
            lp = a * lp + (1f - a) * mid
            val cut = g * (mid - lp)
            shortBuf[i * 2] = (l - cut).coerceIn(-32768f, 32767f).toInt().toShort()
            shortBuf[i * 2 + 1] = (r - cut).coerceIn(-32768f, 32767f).toInt().toShort()
        }
        val out = replaceOutputBuffer(remaining)
        out.order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames * 2) out.putShort(shortBuf[i])
        out.flip()
    }

    override fun onFlush() { lp = 0f }
    override fun onReset() { lp = 0f; bypass = true }
}
