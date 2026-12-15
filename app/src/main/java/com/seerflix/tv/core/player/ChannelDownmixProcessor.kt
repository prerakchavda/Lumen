package com.seerflix.tv.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

private const val PCM_FULL_SCALE = 32768f
private const val PCM_PEAK = PCM_FULL_SCALE - 1f
private const val STEREO = 2
private const val THREE_FRONT = 3
private const val QUAD = 4
private const val SURROUND_50 = 5
private const val SURROUND_51 = 6
private const val SURROUND_61 = 7
private const val SURROUND_71 = 8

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
    private const val CENTER = 2
    private const val LFE = 3
    private const val BACK_LEFT = 4
    private const val BACK_RIGHT = 5
    private const val BACK_CENTER_61 = 4
    private const val SIDE_LEFT_61 = 5
    private const val SIDE_RIGHT_61 = 6
    private const val SIDE_LEFT_71 = 6
    private const val SIDE_RIGHT_71 = 7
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
        val clampedMax = maxOutputChannels.coerceAtLeast(STEREO)
        return when {
            inputChannels <= clampedMax -> inputChannels
            clampedMax >= SURROUND_51 && inputChannels in SURROUND_61..SURROUND_71 -> SURROUND_51
            // Unknown layouts use the generic stereo mixer. Never advertise unwritten channels.
            else -> STEREO
        }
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
        if (outputChannels == SURROUND_51 && inputChannels in SURROUND_61..SURROUND_71) {
            mixSurround(input, output, frames, inputChannels)
        } else {
            mixStereo(input, output, frames, inputChannels)
        }
    }

    private fun mixSurround(input: FloatArray, output: FloatArray, frames: Int, channels: Int) {
        for (frame in 0 until frames) {
            val i = frame * channels
            val o = frame * SURROUND_51
            // Front channels and LFE have the same positions in all three layouts.
            for (channel in 0..LFE) output[o + channel] = clamp(input[i + channel])
            if (channels == SURROUND_71) {
                output[o + BACK_LEFT] = clamp((input[i + BACK_LEFT] + input[i + SIDE_LEFT_71]) * SURROUND_COEF)
                output[o + BACK_RIGHT] = clamp((input[i + BACK_RIGHT] + input[i + SIDE_RIGHT_71]) * SURROUND_COEF)
            } else {
                val back = input[i + BACK_CENTER_61] * CENTER_COEF
                output[o + BACK_LEFT] = clamp((input[i + SIDE_LEFT_61] + back) * SURROUND_COEF)
                output[o + BACK_RIGHT] = clamp((input[i + SIDE_RIGHT_61] + back) * SURROUND_COEF)
            }
        }
    }

    private fun mixStereo(input: FloatArray, output: FloatArray, frames: Int, inputChannels: Int) {
        // Stereo (2.0) downmix for any 3+ channel layout (ITU-R BS.775 / ATSC).
        for (f in 0 until frames) {
            val i = f * inputChannels
            val o = f * STEREO
            val l: Float
            val r: Float
            when (inputChannels) {
                THREE_FRONT -> {
                    val c = input[i + CENTER] * CENTER_COEF
                    l = (input[i] + c) * NORM_3_TO_2
                    r = (input[i + 1] + c) * NORM_3_TO_2
                }
                QUAD -> {
                    l = (input[i] + input[i + STEREO] * SURROUND_COEF) * NORM_4_TO_2
                    r = (input[i + 1] + input[i + QUAD - 1] * SURROUND_COEF) * NORM_4_TO_2
                }
                SURROUND_50, SURROUND_51 -> {
                    // Both layouts end in the rear pair. Omit the optional LFE channel.
                    val rear = i + inputChannels - STEREO
                    val c = input[i + CENTER] * CENTER_COEF
                    l = (input[i] + c + input[rear] * SURROUND_COEF) * NORM_6_TO_2
                    r = (input[i + 1] + c + input[rear + 1] * SURROUND_COEF) * NORM_6_TO_2
                }
                SURROUND_61 -> {
                    // 6.1: FL, FR, FC, LFE, BC, SL, SR
                    val c = input[i + CENTER] * CENTER_COEF
                    val bc = input[i + BACK_CENTER_61] * REAR_71_COEF
                    l = (input[i] + c + bc + input[i + SIDE_LEFT_61] * REAR_71_COEF) * NORM_7_TO_2
                    r = (input[i + 1] + c + bc + input[i + SIDE_RIGHT_61] * REAR_71_COEF) * NORM_7_TO_2
                }
                SURROUND_71 -> {
                    // 7.1: FL, FR, FC, LFE, BL, BR, SL, SR
                    val c = input[i + CENTER] * CENTER_COEF
                    val left = input[i] + c + input[i + BACK_LEFT] * REAR_71_COEF
                    val right = input[i + 1] + c + input[i + BACK_RIGHT] * REAR_71_COEF
                    l = (left + input[i + SIDE_LEFT_71] * REAR_71_COEF) * NORM_8_TO_2
                    r = (right + input[i + SIDE_RIGHT_71] * REAR_71_COEF) * NORM_8_TO_2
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
class ChannelDownmixProcessor(initialMaxOutputChannels: Int = SURROUND_71) : BaseAudioProcessor() {
    private val maxOutputChannels = AtomicInteger(initialMaxOutputChannels.coerceAtLeast(STEREO))
    private var inScratch = FloatArray(0)
    private var outScratch = FloatArray(0)

    fun setMaxOutputChannels(channels: Int) {
        maxOutputChannels.set(channels.coerceAtLeast(STEREO))
    }

    fun getMaxOutputChannels(): Int = maxOutputChannels.get()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val encoding = inputAudioFormat.encoding
        val supported = encoding == C.ENCODING_PCM_16BIT || encoding == C.ENCODING_PCM_FLOAT
        val channels = inputAudioFormat.channelCount
        val target = ChannelDownmixer.targetOutputChannels(channels, maxOutputChannels.get())
        return if (supported && target < channels) {
            AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, target, encoding)
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val inCh = inputAudioFormat.channelCount
        val outCh = outputAudioFormat.channelCount
        val in16 = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        val bytesPerSample = if (in16) Short.SIZE_BYTES else Float.SIZE_BYTES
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
            for (i in 0 until inSamples) inScratch[i] = src.getShort().toFloat() / PCM_FULL_SCALE
        } else {
            for (i in 0 until inSamples) inScratch[i] = src.getFloat()
        }
        // Advance past any unexpected trailing partial frame bytes so ExoPlayer never stalls.
        if (src.hasRemaining()) src.position(src.limit())

        ChannelDownmixer.downmix(inScratch, outScratch, frames, inCh, outCh)

        val out = replaceOutputBuffer(outSamples * bytesPerSample).order(ByteOrder.nativeOrder())
        if (in16) {
            for (i in 0 until outSamples) {
                out.putShort((outScratch[i] * PCM_PEAK).coerceIn(-PCM_FULL_SCALE, PCM_PEAK).toInt().toShort())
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
