package com.example

import com.example.engine.AutoReplayController
import com.example.engine.AutoReplayState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplayControllerTest {

    @Test
    fun formatsBadgeAndProgressForFiniteAndInfiniteModes() {
        val finite = AutoReplayState(activeKey = "btn_1", currentRep = 2, totalReps = 5, isActive = true)
        assertEquals("2/5", finite.badgeText)
        assertEquals(0.4f, finite.progressFraction, 0.001f)
        assertFalse(finite.isInfinite)

        val infinite = AutoReplayState(activeKey = "btn_1", currentRep = 4, totalReps = 0, isActive = true)
        assertEquals("4/∞", infinite.badgeText)
        assertEquals(1.0f, infinite.progressFraction, 0.001f)
        assertTrue(infinite.isInfinite)
    }

    @Test
    fun onItemAdvancedHonorsStopOnNextSetting() {
        var stopOnNext = false
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = AutoReplayController(
                scope = scope,
                configProvider = {
                    AutoReplayController.Config(repeatCount = 5, pauseDelayMs = 2_000L, stopOnNext = stopOnNext)
                },
                playDelayEstimateMs = { 5_000L }
            )
            controller.start(key = "word_ga", playOnce = {})
            assertTrue(controller.isLooping("word_ga"))

            // With stopOnNext = false, advancing should keep loop alive
            controller.onItemAdvanced()
            assertTrue(controller.isLooping("word_ga"))

            // With stopOnNext = true, advancing should immediately stop
            stopOnNext = true
            controller.onItemAdvanced()
            assertFalse(controller.isLooping("word_ga"))
        } finally {
            scope.cancel()
        }
    }
}
