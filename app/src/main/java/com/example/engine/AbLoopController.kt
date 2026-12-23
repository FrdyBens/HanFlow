package com.example.engine

/**
 * Pure-Kotlin state logic for A-B Loop playback repetition inside the Song Lyric Studio.
 */
data class AbLoopState(
    val startMs: Long? = null,
    val endMs: Long? = null
) {
    val isActive: Boolean
        get() = startMs != null && endMs != null && endMs > startMs

    fun shouldLoopBack(currentPositionMs: Long): Boolean =
        isActive && currentPositionMs >= (endMs ?: Long.MAX_VALUE)

    fun summaryLabel(): String = when {
        startMs == null && endMs == null -> "A-B Off"
        startMs != null && endMs == null -> "A: ${LrcParser.formatTimestamp(startMs)} → ?"
        startMs == null && endMs != null -> "? → B: ${LrcParser.formatTimestamp(endMs)}"
        isActive -> "Loop ${LrcParser.formatTimestamp(startMs!!)}–${LrcParser.formatTimestamp(endMs!!)}"
        else -> "A-B Off"
    }
}

object AbLoopController {
    const val MIN_LOOP_WINDOW_MS = 500L

    fun setPointA(state: AbLoopState, positionMs: Long, durationMs: Long = Long.MAX_VALUE): AbLoopState {
        val clampedA = positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        // If an existing B is now before or too close to A, reset B so the user can set a new end point.
        val validB = state.endMs?.takeIf { it - clampedA >= MIN_LOOP_WINDOW_MS }
        return AbLoopState(startMs = clampedA, endMs = validB)
    }

    fun setPointB(state: AbLoopState, positionMs: Long, durationMs: Long = Long.MAX_VALUE): AbLoopState {
        val clampedB = positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        val currentA = state.startMs
        if (currentA == null) {
            return AbLoopState(startMs = 0L, endMs = clampedB.takeIf { it >= MIN_LOOP_WINDOW_MS })
        }
        // If user sets B before A, swap cleanly into a valid loop window if wide enough.
        if (clampedB < currentA) {
            return if (currentA - clampedB >= MIN_LOOP_WINDOW_MS) {
                AbLoopState(startMs = clampedB, endMs = currentA)
            } else {
                state
            }
        }
        return if (clampedB - currentA >= MIN_LOOP_WINDOW_MS) {
            state.copy(endMs = clampedB)
        } else {
            state
        }
    }

    fun clearLoop(): AbLoopState = AbLoopState()

    /**
     * Returns the target seek position in ms if playback should wrap back to A, or null otherwise.
     */
    fun nextLoopSeekTarget(state: AbLoopState, currentPositionMs: Long): Long? {
        return if (state.shouldLoopBack(currentPositionMs)) state.startMs else null
    }
}
