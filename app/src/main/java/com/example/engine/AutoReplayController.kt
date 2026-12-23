package com.example.engine

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AutoReplayState(
    val activeKey: String? = null,
    val currentRep: Int = 0,
    val totalReps: Int = 3, // 0 = Infinite
    val isActive: Boolean = false
) {
    val isInfinite: Boolean get() = totalReps <= 0
    val badgeText: String
        get() = if (isInfinite) "$currentRep/∞" else "$currentRep/$totalReps"
    val progressFraction: Float
        get() = when {
            !isActive -> 0f
            isInfinite -> 1f
            totalReps <= 0 -> 0f
            else -> (currentRep.toFloat() / totalReps.toFloat()).coerceIn(0f, 1f)
        }
}

/**
 * Coroutine-driven hold-to-auto-replay controller shared across all [com.example.ui.components.AudioPlayButton] instances.
 * - Single tap plays once (or stops active auto-replay on that button).
 * - Long press starts Auto-Replay Loop until [totalReps] is reached (0 = Infinite), tapped again, or [onItemAdvanced] fires.
 */
class AutoReplayController(
    private val scope: CoroutineScope,
    private val configProvider: () -> Config = { Config() },
    private val playDelayEstimateMs: (Float) -> Long = { speed -> if (speed < 0.9f) 1_100L else 850L }
) {
    data class Config(
        val repeatCount: Int = 3,      // 0 = Infinite
        val pauseDelayMs: Long = 1000L,
        val stopOnNext: Boolean = true
    )

    private val _state = MutableStateFlow(AutoReplayState())
    val state: StateFlow<AutoReplayState> = _state.asStateFlow()

    private var loopJob: Job? = null

    fun start(
        key: String,
        speed: Float = 1.0f,
        overrideConfig: Config? = null,
        playOnce: () -> Unit
    ) {
        stop()
        val cfg = overrideConfig ?: configProvider()
        val total = cfg.repeatCount.coerceAtLeast(0)
        val delayMs = cfg.pauseDelayMs.coerceIn(300L, 2_000L)
        loopJob = scope.launch {
            var rep = 0
            while (total == 0 || rep < total) {
                rep += 1
                _state.value = AutoReplayState(
                    activeKey = key,
                    currentRep = rep,
                    totalReps = total,
                    isActive = true
                )
                playOnce()
                if (total != 0 && rep >= total) {
                    delay(playDelayEstimateMs(speed))
                    break
                }
                delay(playDelayEstimateMs(speed) + delayMs)
            }
            _state.value = AutoReplayState()
            loopJob = null
        }
    }

    fun stop() {
        loopJob?.cancel()
        loopJob = null
        if (_state.value.isActive) {
            _state.value = AutoReplayState()
        }
    }

    fun onItemAdvanced() {
        if (configProvider().stopOnNext) {
            stop()
        }
    }

    fun isLooping(key: String): Boolean =
        _state.value.isActive && _state.value.activeKey == key
}

val LocalAutoReplayController = staticCompositionLocalOf<AutoReplayController?> { null }
