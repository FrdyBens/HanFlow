package com.example.engine.speech

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Pluggable on-device AI #1 speech recognition contract (kept deliberately separate from
 * `WordAligner`, while sharing the same single-model RAM lock via [LocalModelRamGate]).
 *
 * Native AAR / JNI implementations are scoped strictly to Phase C.
 */
interface SpeechEngine {
    val id: String
    val engineFamily: String
    val isReady: Boolean

    suspend fun load(modelDir: File): Result<Unit>

    /**
     * Transcribes 16 kHz mono 16-bit PCM samples.
     * [language] defaults to `"ko"` and is intentionally parameterized (never hardcoded globally)
     * so mixed Korean/English lines and future modes work cleanly.
     */
    suspend fun transcribe(pcm16kHz: ShortArray, language: String = "ko"): Result<String>

    fun release()
}

data class ActiveLoadedModel(
    val engineId: String,
    val role: String, // "speech_asr" | "word_align" | "vad"
    val loadedAtMs: Long
)

/**
 * Single-model RAM gate shared across BOTH [SpeechEngine] and `WordAligner`.
 * Guarantees at most one heavy native model resides in RAM at a time by invoking
 * `release()` on the previously active engine before activating a new one.
 */
class LocalModelRamGate {
    private val mutex = Mutex()
    private var active: ActiveLoadedModel? = null
    private var activeReleaseCallback: (() -> Unit)? = null

    suspend fun currentActive(): ActiveLoadedModel? = mutex.withLock { active }

    suspend fun acquire(
        engineId: String,
        role: String,
        releaseCallback: () -> Unit
    ) = mutex.withLock {
        val current = active
        if (current != null && current.engineId != engineId) {
            runCatching { activeReleaseCallback?.invoke() }
        }
        active = ActiveLoadedModel(
            engineId = engineId,
            role = role,
            loadedAtMs = System.currentTimeMillis()
        )
        activeReleaseCallback = releaseCallback
    }

    suspend fun releaseIfActive(engineId: String) = mutex.withLock {
        if (active?.engineId == engineId) {
            runCatching { activeReleaseCallback?.invoke() }
            active = null
            activeReleaseCallback = null
        }
    }

    suspend fun releaseAll() = mutex.withLock {
        runCatching { activeReleaseCallback?.invoke() }
        active = null
        activeReleaseCallback = null
    }
}
