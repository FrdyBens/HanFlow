package com.example.engine.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Lightweight 16 kHz mono 16-bit PCM microphone recorder feeding bundled `sherpa-onnx`
 * offline recognition without ever touching cloud STT services.
 */
class OfflineMicCapture(
    private val sampleRateHz: Int = 16_000,
    private val maxDurationSec: Int = 15
) {
    @Volatile
    private var recording: Boolean = false

    fun stop() {
        recording = false
    }

    @SuppressLint("MissingPermission")
    suspend fun recordUntilStopped(): Result<ShortArray> = withContext(Dispatchers.IO) {
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            return@withContext Result.failure(IllegalStateException("Microphone does not support 16 kHz PCM capture."))
        }
        val maxSamples = sampleRateHz * maxDurationSec
        val out = ShortArray(maxSamples)
        var written = 0
        var recorder: AudioRecord? = null

        return@withContext try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, 4096)
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                return@withContext Result.failure(IllegalStateException("Could not initialize microphone recorder."))
            }
            val chunk = ShortArray(1024)
            recording = true
            recorder.startRecording()
            while (recording && currentCoroutineContext().isActive && written < maxSamples) {
                val read = recorder.read(chunk, 0, minOf(chunk.size, maxSamples - written))
                if (read > 0) {
                    System.arraycopy(chunk, 0, out, written, read)
                    written += read
                } else if (read < 0) {
                    break
                }
            }
            Result.success(if (written == out.size) out else out.copyOf(written))
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            recording = false
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    companion object {
        /** Wraps mono 16-bit PCM samples into a standard RIFF WAV byte array for `/v1/transcribe`. */
        fun encodePcm16ToWav(samples: ShortArray, sampleRateHz: Int = 16_000): ByteArray {
            val dataLen = samples.size * 2
            val totalLen = 44 + dataLen
            val out = ByteArray(totalLen)
            fun writeAscii(offset: Int, text: String) {
                text.forEachIndexed { idx, ch -> out[offset + idx] = ch.code.toByte() }
            }
            fun writeIntLE(offset: Int, value: Int) {
                out[offset] = (value and 0xFF).toByte()
                out[offset + 1] = ((value shr 8) and 0xFF).toByte()
                out[offset + 2] = ((value shr 16) and 0xFF).toByte()
                out[offset + 3] = ((value shr 24) and 0xFF).toByte()
            }
            fun writeShortLE(offset: Int, value: Int) {
                out[offset] = (value and 0xFF).toByte()
                out[offset + 1] = ((value shr 8) and 0xFF).toByte()
            }
            writeAscii(0, "RIFF")
            writeIntLE(4, 36 + dataLen)
            writeAscii(8, "WAVE")
            writeAscii(12, "fmt ")
            writeIntLE(16, 16) // PCM chunk size
            writeShortLE(20, 1) // PCM format
            writeShortLE(22, 1) // mono
            writeIntLE(24, sampleRateHz)
            writeIntLE(28, sampleRateHz * 2) // byte rate
            writeShortLE(32, 2) // block align
            writeShortLE(34, 16) // bits per sample
            writeAscii(36, "data")
            writeIntLE(40, dataLen)
            var idx = 44
            for (s in samples) {
                val v = s.toInt()
                out[idx++] = (v and 0xFF).toByte()
                out[idx++] = ((v shr 8) and 0xFF).toByte()
            }
            return out
        }
    }
}
