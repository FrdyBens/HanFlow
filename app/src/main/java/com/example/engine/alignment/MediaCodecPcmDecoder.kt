package com.example.engine.alignment

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.ensureActive
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.min

/**
 * Low-RAM per-line window audio decoder backed by Android [MediaExtractor] + [MediaCodec].
 * Decodes only `[startMs, endMs]` into 16 kHz mono 16-bit PCM ([ShortArray]).
 * Strictly capped to [MAX_WINDOW_MS] per decode call so peak buffer stays < 2 MB even on 4 GB phones.
 */
class MediaCodecPcmDecoder(private val context: Context) {

    data class PcmChunk(
        val samples: ShortArray,
        val sampleRate: Int = TARGET_SAMPLE_RATE
    )

    suspend fun decodeWindowMono16k(
        audioUriString: String,
        startMs: Long,
        endMs: Long,
        maxWindowMs: Long = MAX_WINDOW_MS
    ): PcmChunk? {
        if (audioUriString.isBlank()) return null
        val safeStartMs = startMs.coerceAtLeast(0L)
        val safeEndMs = min(endMs.coerceAtLeast(safeStartMs + 100L), safeStartMs + maxWindowMs)
        val startUs = safeStartMs * 1_000L
        val endUs = safeEndMs * 1_000L

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            val uri = Uri.parse(audioUriString)
            if (uri.scheme == "content" || uri.scheme == "file") {
                extractor.setDataSource(context, uri, null)
            } else {
                extractor.setDataSource(audioUriString)
            }

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) return null

            val mime = inputFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            var srcSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            var srcChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            extractor.selectTrack(audioTrackIndex)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val maxOutSamples = ((safeEndMs - safeStartMs) * TARGET_SAMPLE_RATE / 1000L).toInt().coerceIn(1_600, MAX_OUT_SAMPLES)
            val monoAccumulator = ShortArray(maxOutSamples + TARGET_SAMPLE_RATE)
            var outCount = 0

            // Linear fractional resampler accumulator across decoded frames
            var resampleCursor = 0.0
            var inputEos = false
            var outputEos = false

            while (!outputEos && outCount < maxOutSamples) {
                coroutineContext.ensureActive()

                if (!inputEos) {
                    val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputEos = true
                            } else {
                                val ptsUs = extractor.sampleTime
                                codec.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                                extractor.advance()
                                if (ptsUs > endUs + 500_000L) {
                                    // Stop feeding well past window end
                                    inputEos = true
                                }
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0 && bufferInfo.presentationTimeUs + 80_000L >= startUs) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)

                            val step = srcSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
                            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val floatBuf = outBuf.asFloatBuffer()
                                val totalFloats = floatBuf.remaining()
                                val frames = totalFloats / srcChannels
                                val skipFrames = if (bufferInfo.presentationTimeUs < startUs) {
                                    (((startUs - bufferInfo.presentationTimeUs) * srcSampleRate) / 1_000_000L)
                                        .toInt().coerceIn(0, frames)
                                } else 0
                                var pos = skipFrames.toDouble() + resampleCursor
                                while (pos.toInt() < frames && outCount < maxOutSamples) {
                                    val fIdx = pos.toInt()
                                    var sum = 0f
                                    for (c in 0 until srcChannels) {
                                        sum += floatBuf.get(fIdx * srcChannels + c)
                                    }
                                    val avg = (sum / srcChannels).coerceIn(-1f, 1f)
                                    monoAccumulator[outCount++] = (avg * 32767f).toInt().toShort()
                                    pos += step
                                }
                                resampleCursor = (pos - frames).coerceAtLeast(0.0)
                            } else {
                                val shortBuf = outBuf.asShortBuffer()
                                val totalShorts = shortBuf.remaining()
                                val frames = totalShorts / srcChannels
                                val skipFrames = if (bufferInfo.presentationTimeUs < startUs) {
                                    (((startUs - bufferInfo.presentationTimeUs) * srcSampleRate) / 1_000_000L)
                                        .toInt().coerceIn(0, frames)
                                } else 0
                                var pos = skipFrames.toDouble() + resampleCursor
                                while (pos.toInt() < frames && outCount < maxOutSamples) {
                                    val fIdx = pos.toInt()
                                    var sum = 0
                                    for (c in 0 until srcChannels) {
                                        sum += shortBuf.get(fIdx * srcChannels + c).toInt()
                                    }
                                    monoAccumulator[outCount++] = (sum / srcChannels).coerceIn(-32768, 32767).toShort()
                                    pos += step
                                }
                                resampleCursor = (pos - frames).coerceAtLeast(0.0)
                            }
                        }

                        val ended = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                            bufferInfo.presentationTimeUs > endUs
                        codec.releaseOutputBuffer(outIdx, false)
                        if (ended) outputEos = true
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (inputEos) break
                    }
                }
            }

            if (outCount == 0) return null
            return PcmChunk(samples = monoAccumulator.copyOf(outCount), sampleRate = TARGET_SAMPLE_RATE)
        } catch (_: SecurityException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    companion object {
        const val TARGET_SAMPLE_RATE = 16_000
        const val MAX_WINDOW_MS = 30_000L
        private const val MAX_OUT_SAMPLES = 30 * TARGET_SAMPLE_RATE
        private const val TIMEOUT_US = 10_000L
    }
}
