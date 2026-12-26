package com.example.engine.alignment

import android.os.Debug
import kotlinx.coroutines.CancellationException

/**
 * Engine provenance tags persisted in Room (`lyric_word_timings.sourceEngine`)
 * and shown as compact badges next to aligned lyric lines so users can compare engines.
 */
enum class WordSyncEngine(
    val dbTag: String,
    val tierLabel: String,
    val shortBadge: String,
    val modelSummary: String,
    val requiresDownload: Boolean
) {
    YAML_EXACT(
        dbTag = "YAML_EXACT",
        tierLabel = "Embedded YAML Exact",
        shortBadge = "YAML_EXACT",
        modelSummary = "Exact word timings from imported Lyricsfile YAML",
        requiresDownload = false
    ),
    ENERGY_LOCAL(
        dbTag = "ENERGY_LOCAL",
        tierLabel = "Tier 1 — Fast (Energy + Syllables)",
        shortBadge = "ENERGY_LOCAL",
        modelSummary = "Built-in, 0 MB download • < 30 MB peak RAM",
        requiresDownload = false
    ),
    SHERPA_ONNX(
        dbTag = "SHERPA_ONNX",
        tierLabel = "Tier 2 — Precise (sherpa-onnx Forced Alignment)",
        shortBadge = "SHERPA_ONNX",
        modelSummary = "On-demand int8 model • 16 KB page-aligned v1.12.10+",
        requiresDownload = true
    ),
    WHISPER_CPP(
        dbTag = "WHISPER_CPP",
        tierLabel = "Tier 3 — Multilingual AI (whisper.cpp tiny)",
        shortBadge = "WHISPER_CPP",
        modelSummary = "On-demand ggml-tiny • ARM CPU (-nfa, flash attn OFF)",
        requiresDownload = true
    );

    companion object {
        val selectableEngines: List<WordSyncEngine> = listOf(ENERGY_LOCAL, SHERPA_ONNX, WHISPER_CPP)

        /**
         * Engines actually selectable in alignment pickers for the current build.
         * Excludes [WHISPER_CPP] until `libwhisper-jni.so` is bundled and loadable in this APK.
         */
        fun availableSelectableEngines(
            whisperNativeLoaded: Boolean = com.example.engine.speech.NativeRuntimeAvailability.isWhisperCppAvailable()
        ): List<WordSyncEngine> = if (whisperNativeLoaded) {
            selectableEngines
        } else {
            listOf(ENERGY_LOCAL, SHERPA_ONNX)
        }

        fun fromTag(tag: String?): WordSyncEngine =
            entries.firstOrNull { it.dbTag.equals(tag?.trim(), ignoreCase = true) } ?: ENERGY_LOCAL
    }
}

data class AlignedWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val isHangul: Boolean,
    val confidence: Float,
    val sourceEngine: WordSyncEngine
)

data class AlignmentLineRequest(
    val audioUri: String,
    val lineIndex: Int,
    val lineText: String,
    val lineStartMs: Long,
    val lineEndMs: Long
)

data class AlignmentMetrics(
    val elapsedMs: Long,
    val peakMemMb: Float,
    val engine: WordSyncEngine,
    val note: String? = null
)

data class AlignmentResult(
    val words: List<AlignedWord>,
    val metrics: AlignmentMetrics
)

data class AlignmentProgress(
    val currentLine: Int,
    val totalLines: Int,
    val engine: WordSyncEngine,
    val lineText: String,
    val elapsedMs: Long,
    val currentRamMb: Float
)

data class TranscribedLineDraft(
    val index: Int,
    val text: String,
    val startMs: Long,
    val endMs: Long
)

/**
 * Unified 100% offline word alignment contract across all 3 local tiers.
 * Implementations MUST process short per-line windows to remain safe on < 8 GB RAM phones,
 * honor coroutine cancellation, and release native sessions in [releaseResources].
 */
interface WordAligner {
    val engine: WordSyncEngine

    @Throws(CancellationException::class)
    suspend fun alignLine(
        request: AlignmentLineRequest,
        onProgress: (Float) -> Unit = {}
    ): AlignmentResult

    /** Frees any cached native runtime context / buffers immediately. */
    fun releaseResources()
}

/**
 * Safe cross-environment RAM sampler (native heap + JVM allocated heap).
 * Falls back cleanly to JVM heap only during plain JVM unit tests.
 */
object MemoryMonitor {
    fun currentAppRamMb(): Float {
        val nativeBytes = runCatching { Debug.getNativeHeapAllocatedSize() }.getOrDefault(0L).coerceAtLeast(0L)
        val rt = Runtime.getRuntime()
        val jvmBytes = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        return (nativeBytes + jvmBytes) / (1024f * 1024f)
    }

    fun formatMb(mb: Float): String = "%.1f MB".format(mb.coerceAtLeast(0f))
}
