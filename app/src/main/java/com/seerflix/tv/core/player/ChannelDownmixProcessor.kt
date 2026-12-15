package com.seerflix.tv.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

/**
 * Downmixes multi-channel PCM (e.g. 7.1 / 5.1 decoded locally by FFmpeg from DTS-HD MA or TrueHD)
 * down to what the connected TV / HDMI sink can actually play (typically 2.0 stereo on TV speakers
 * or HDMI ARC, or 5.1 on a 5.1 receiver).
 *
 * Pure Kotlin with no Android dependencies so every channel layout is unit-tested directly.
 * Uses Android / Media3 PCM channel order:
 * - 3ch: FL, FR, FC
 * - 4ch: FL, FR, BL, BR
 * - 5ch: FL, FR, FC, BL, BR
 * - 6ch (5.1): FL, FR, FC, LFE, BL, BR
 * - 7ch (6.1): FL, FR, FC, LFE, BC, SL, SR
 * - 8ch (7.1): FL, FR, FC, LFE, BL, BR, SL, SR
 */
object ChannelDownmixer {
    private const val CENTER_COEF = 0.70710677f // -3 dB (1 / sqrt(2))
    private const val SURROUND_COEF = 0.70710677f
    private const val REAR_71_COEF = 0.5f

    // Normalization factors prevent harsh clipping on loud multi-channel peaks while keeping
    // dialogue (FC) clear and balanced relative to stereo sources.
    private const val NORM_3_TO_2 = 0.58578646f // 1 / (1 + 0.7071)
    private const val NORM_4_TO_2 = 0.58578646f // 1 / (1 + 0.7071)
    private const val NORM_6_TO_2 = 0.41421357f // 1 / (1 + 0.7071 + 0.7071) for FL + FC + BL
    private const val NORM_7_TO_2 = 0.36939806f // 1 / (1 + 0.7071 + 0.5 + 0.5)
    private const val NORM_8_TO_2 = 0.36939806f // 1 / (1 + 0.7071 + 0.5 + 0.5)

    /**
     * Resolves the output channel count for [inputChannels] given [maxOutputChannels].
     * Returns [inputChannels] unchanged when no downmix is needed.
     */
    fun targetOutputChannels(inputChannels: Int, maxOutputChannels: Int): Int {
        val clampedMax = maxOutputChannels.coerceAtLeast(2)
        if (inputChannels <= clampedMax) return inputChannels
        return if (clampedMax >= 6 && inputChannels > 6) 6 else 2
    }

    /**
     * Downmixes [frames] interleaved float frames from [inputChannels] into [outputChannels]
     * (`output.size >= frames * outputChannels`).
     */
    fun downmix(
        input: FloatArray,
        output: FloatArray,
        frames: Int,
        inputChannels: Int,
        outputChannels: Int
    ) {
        if (outputChannels == 6 && inputChannels == 8) {
            // 7.1 -> 5.1: preserve FL, FR, FC, LFE; fold back + side surrounds into BL/BR.
            for (f in 0 until frames) {
                val i = f * 8
                val o = f * 6
                output[o] = clamp(input[i])
                output[o + 1] = clamp(input[i + 1])
                output[o + 2] = clamp(input[i + 2])
                output[o + 3] = clamp(input[i + 3])
                output[o + 4] = clamp((input[i + 4] + input[i + 6]) * SURROUND_COEF)
                output[o + 5] = clamp((input[i + 5] + input[i + 7]) * SURROUND_COEF)
            }
            return
        }
        if (outputChannels == 6 && inputChannels == 7) {
            // 6.1 (FL, FR, FC, LFE, BC, SL, SR) -> 5.1
            for (f in 0 until frames) {
                val i = f * 7
                val o = f * 6
                val bc = input[i + 4] * CENTER_COEF
                output[o] = clamp(input[i])
                output[o + 1] = clamp(input[i + 1])
                output[o + 2] = clamp(input[i + 2])
                output[o + 3] = clamp(input[i + 3])
                output[o + 4] = clamp((input[i + 5] + bc) * SURROUND_COEF)
                output[o + 5] = clamp((input[i + 6] + bc) * SURROUND_COEF)
            }
            return
        }
        // Stereo (2.0) downmix for any 3+ channel layout (ITU-R BS.775 / ATSC).
        for (f in 0 until frames) {
            val i = f * inputChannels
            val o = f * 2
            var l: Float
            var r: Float
            when (inputChannels) {
                3 -> {
                    val c = input[i + 2] * CENTER_COEF
                    l = (input[i] + c) * NORM_3_TO_2
                    r = (input[i + 1] + c) * NORM_3_TO_2
                }
                4 -> {
                    l = (input[i] + input[i + 2] * SURROUND_COEF) * NORM_4_TO_2
                    r = (input[i + 1] + input[i + 3] * SURROUND_COEF) * NORM_4_TO_2
                }
                5 -> {
                    val c = input[i + 2] * CENTER_COEF
                    l = (input[i] + c + input[i + 3] * SURROUND_COEF) * NORM_6_TO_2
                    r = (input[i + 1] + c + input[i + 4] * SURROUND_COEF) * NORM_6_TO_2
                }
                6 -> {
                    // 5.1: FL, FR, FC, LFE (omitted per ITU-R BS.775), BL, BR
                    val c = input[i + 2] * CENTER_COEF
                    l = (input[i] + c + input[i + 4] * SURROUND_COEF) * NORM_6_TO_2
                    r = (input[i + 1] + c + input[i + 5] * SURROUND_COEF) * NORM_6_TO_2
                }
                7 -> {
                    // 6.1: FL, FR, FC, LFE, BC, SL, SR
                    val c = input[i + 2] * CENTER_COEF
                    val bc = input[i + 4] * REAR_71_COEF
                    l = (input[i] + c + bc + input[i + 5] * REAR_71_COEF) * NORM_7_TO_2
                    r = (input[i + 1] + c + bc + input[i + 6] * REAR_71_COEF) * NORM_7_TO_2
                }
                8 -> {
                    // 7.1: FL, FR, FC, LFE, BL, BR, SL, SR
                    val c = input[i + 2] * CENTER_COEF
                    l = (input[i] + c + input[i + 4] * REAR_71_COEF + input[i + 6] * REAR_71_COEF) * NORM_8_TO_2
                    r = (input[i + 1] + c + input[i + 5] * REAR_71_COEF + input[i + 7] * REAR_71_COEF) * NORM_8_TO_2
                }
                else -> {
                    // Fallback for unusual >8ch layouts: fold odd/even extras cleanly into L/R.
                    var sumL = input[i]
                    var sumR = input[i + 1]
                    for (ch in 2 until inputChannels) {
                        if (ch % 2 == 0) {
                            sumL += input[i + ch] * REAR_71_COEF
                        } else {
                            sumR += input[i + ch] * REAR_71_COEF
                        }
                    }
                    l = sumL * NORM_8_TO_2
                    r = sumR * NORM_8_TO_2
                }
            }
            output[o] = clamp(l)
            output[o + 1] = clamp(r)
        }
    }

    private fun clamp(v: Float): Float = v.coerceIn(-1f, 1f)
}

/**
 * Media3 [BaseAudioProcessor] wrapping [ChannelDownmixer].
 *
 * Placed after [NightModeProcessor] in the PCM audio pipeline so night mode can still boost the
 * center dialogue channel before downmixing to the TV / HDMI sink's PCM channel limit (e.g. 2ch
 * for TV speakers or HDMI ARC, 6ch for 5.1 PCM sinks). Transparently bypasses (zero-copy) whenever
 * the decoded stream already fits within [maxOutputChannels].
 */
@OptIn(UnstableApi::class)
class ChannelDownmixProcessor(initialMaxOutputChannels: Int = 8) : BaseAudioProcessor() {
    private val maxOutputChannels = AtomicInteger(initialMaxOutputChannels.coerceAtLeast(2))
    private var inScratch = FloatArray(0)
    private var outScratch = FloatArray(0)

    fun setMaxOutputChannels(channels: Int) {
        maxOutputChannels.set(channels.coerceAtLeast(2))
    }

    fun getMaxOutputChannels(): Int = maxOutputChannels.get()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val inCh = inputAudioFormat.channelCount
        if (inCh <= 2) return AudioProcessor.AudioFormat.NOT_SET
        val outCh = ChannelDownmixer.targetOutputChannels(inCh, maxOutputChannels.get())
        if (outCh >= inCh) return AudioProcessor.AudioFormat.NOT_SET
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, outCh, inputAudioFormat.encoding)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val inCh = inputAudioFormat.channelCount
        val outCh = outputAudioFormat.channelCount
        val in16 = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        val bytesPerSample = if (in16) 2 else 4
        val inBytesPerFrame = inCh * bytesPerSample
        val frames = remaining / inBytesPerFrame
        if (frames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val inSamples = frames * inCh
        val outSamples = frames * outCh
        if (inScratch.size < inSamples) inScratch = FloatArray(inSamples)
        if (outScratch.size < outSamples) outScratch = FloatArray(outSamples)

        val src = inputBuffer.order(ByteOrder.nativeOrder())
        if (in16) {
            for (i in 0 until inSamples) inScratch[i] = src.getShort().toFloat() / 32768f
        } else {
            for (i in 0 until inSamples) inScratch[i] = src.getFloat()
        }
        // Advance past any unexpected trailing partial frame bytes so ExoPlayer never stalls.
        if (src.hasRemaining()) src.position(src.limit())

        ChannelDownmixer.downmix(inScratch, outScratch, frames, inCh, outCh)

        val out = replaceOutputBuffer(outSamples * bytesPerSample).order(ByteOrder.nativeOrder())
        if (in16) {
            for (i in 0 until outSamples) {
                out.putShort((outScratch[i] * 32767f).coerceIn(-32768f, 32767f).toInt().toShort())
            }
        } else {
            for (i in 0 until outSamples) out.putFloat(outScratch[i])
        }
        out.flip()
    }

    override fun onReset() {
        inScratch = FloatArray(0)
        outScratch = FloatArray(0)
    }
}
