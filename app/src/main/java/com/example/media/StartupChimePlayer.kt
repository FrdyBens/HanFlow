package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Synthesizes HanFlow's signature warm pentatonic chime chord (~1.15s stereo PCM)
 * offline via Android [AudioTrack]. Zero bundled binary audio blobs, respects
 * ringer mode & the user's "Startup Sound" toggle in Tools & Settings.
 */
object StartupChimePlayer {
    const val SAMPLE_RATE_HZ = 44100
    const val DURATION_MS = 1150

    /** Pure-Kotlin stereo interleaved 16-bit PCM synthesizer (safe for JVM unit tests). */
    fun synthesizeStereoPcm(
        sampleRateHz: Int = SAMPLE_RATE_HZ,
        durationMs: Int = DURATION_MS
    ): ShortArray {
        val totalFrames = (sampleRateHz * durationMs) / 1000
        val out = ShortArray(totalFrames * 2)

        // Warm Korean-inspired pentatonic plucked chord (C5, G5, A5, D6, E6)
        data class Tone(val freqHz: Double, val startSec: Double, val amp: Double, val decay: Double, val pan: Double)
        val tones = listOf(
            Tone(523.25, 0.00, 0.24, 3.1, -0.35), // C5
            Tone(783.99, 0.09, 0.19, 3.4,  0.10), // G5
            Tone(880.00, 0.18, 0.18, 3.7,  0.38), // A5
            Tone(1174.66, 0.27, 0.14, 4.0, -0.18), // D6
            Tone(1318.51, 0.36, 0.11, 4.4,  0.22)  // E6
        )

        for (i in 0 until totalFrames) {
            val t = i.toDouble() / sampleRateHz
            var left = 0.0
            var right = 0.0
            for (tone in tones) {
                val dt = t - tone.startSec
                if (dt < 0.0) continue
                // Soft plucked attack (14 ms ramp) + warm exponential decay + gentle 2nd harmonic
                val attack = (dt / 0.014).coerceIn(0.0, 1.0)
                val env = attack * exp(-tone.decay * dt)
                val wave = sin(2.0 * PI * tone.freqHz * dt) +
                    0.18 * sin(4.0 * PI * tone.freqHz * dt) * exp(-2.5 * dt)
                val s = wave * env * tone.amp
                val lGain = ((1.0 - tone.pan) * 0.5).coerceIn(0.0, 1.0)
                val rGain = ((1.0 + tone.pan) * 0.5).coerceIn(0.0, 1.0)
                left += s * lGain
                right += s * rGain
            }
            // Gentle master fade-out on final 120 ms to prevent clicks
            val remainingSec = (totalFrames - i).toDouble() / sampleRateHz
            val tailFade = (remainingSec / 0.12).coerceIn(0.0, 1.0)
            out[i * 2] = ((left * tailFade).coerceIn(-0.92, 0.92) * Short.MAX_VALUE).toInt().toShort()
            out[i * 2 + 1] = ((right * tailFade).coerceIn(-0.92, 0.92) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    suspend fun playIfAllowed(context: Context, enabled: Boolean) = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return@withContext

        var track: AudioTrack? = null
        try {
            val pcm = synthesizeStereoPcm()
            val bytesSize = pcm.size * 2
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE_HZ)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()

            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bytesSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) return@withContext
            track.write(pcm, 0, pcm.size)
            track.play()
            kotlinx.coroutines.delay(DURATION_MS.toLong() + 80L)
        } catch (_: Throwable) {
            // Silently ignore audio hardware quirks on startup so launch is never blocked
        } finally {
            runCatching {
                track?.stop()
                track?.release()
            }
        }
    }
}
