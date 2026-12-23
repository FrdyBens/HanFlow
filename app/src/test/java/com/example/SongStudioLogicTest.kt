package com.example

import com.example.data.SongLibraryCap
import com.example.engine.AbLoopController
import com.example.engine.AbLoopState
import com.example.engine.KoreanGrammarEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongStudioLogicTest {

    @Test
    fun abLoopStateSetsValidWindowAndLoopsBack() {
        var state = AbLoopState()
        assertFalse(state.isActive)
        assertNull(AbLoopController.nextLoopSeekTarget(state, 10_000L))

        state = AbLoopController.setPointA(state, 10_000L, 60_000L)
        assertEquals(10_000L, state.startMs)
        assertNull(state.endMs)
        assertFalse(state.isActive)

        // Too-close B ignored
        state = AbLoopController.setPointB(state, 10_200L, 60_000L)
        assertNull(state.endMs)

        state = AbLoopController.setPointB(state, 18_000L, 60_000L)
        assertTrue(state.isActive)
        assertNull(AbLoopController.nextLoopSeekTarget(state, 17_999L))
        assertEquals(10_000L, AbLoopController.nextLoopSeekTarget(state, 18_000L))
        assertEquals(10_000L, AbLoopController.nextLoopSeekTarget(state, 20_500L))

        // Setting B before A swaps cleanly
        val swapped = AbLoopController.setPointB(AbLoopState(startMs = 20_000L), 12_000L, 60_000L)
        assertEquals(12_000L, swapped.startMs)
        assertEquals(20_000L, swapped.endMs)
        assertTrue(swapped.isActive)

        // Setting new A beyond existing B resets B
        val resetB = AbLoopController.setPointA(swapped, 25_000L, 60_000L)
        assertEquals(25_000L, resetB.startMs)
        assertNull(resetB.endMs)

        val cleared = AbLoopController.clearLoop()
        assertFalse(cleared.isActive)
    }

    @Test
    fun songLibraryAllowsUnlimitedTracks() {
        assertTrue(SongLibraryCap.IS_UNLIMITED)
        assertTrue(SongLibraryCap.canImportMore(0))
        assertTrue(SongLibraryCap.canImportMore(20))
        assertTrue(SongLibraryCap.canImportMore(500))
        assertEquals("0 tracks", SongLibraryCap.badgeLabel(0))
        assertEquals("1 track", SongLibraryCap.badgeLabel(1))
        assertEquals("25 tracks", SongLibraryCap.badgeLabel(25))
        assertTrue(SongLibraryCap.statusGuidance(25).contains("unlimited", ignoreCase = true))
    }

    @Test
    fun detectSpeechLevelIdentifiesBanmalPoliteAndFormal() {
        assertEquals(
            KoreanGrammarEngine.SpeechLevelTag.BANMAL,
            KoreanGrammarEngine.detectSpeechLevel("지금 어디 가니?")
        )
        assertEquals(
            KoreanGrammarEngine.SpeechLevelTag.BANMAL,
            KoreanGrammarEngine.detectSpeechLevel("잠깐만 기다려")
        )
        assertEquals(
            KoreanGrammarEngine.SpeechLevelTag.POLITE,
            KoreanGrammarEngine.detectSpeechLevel("지금 가고 있어요.")
        )
        assertEquals(
            KoreanGrammarEngine.SpeechLevelTag.FORMAL,
            KoreanGrammarEngine.detectSpeechLevel("정말 감사합니다!")
        )
        assertEquals(
            KoreanGrammarEngine.SpeechLevelTag.PLAIN,
            KoreanGrammarEngine.detectSpeechLevel("오늘도 걷다")
        )
    }

    @Test
    fun convertEndingToPoliteOfflineConvertsCommonLyricForms() {
        val (polite1, _) = KoreanGrammarEngine.convertEndingToPoliteOffline("너를 사랑한다")
        assertTrue(polite1.contains("사랑해요") || polite1.contains("요"))

        val (polite2, _) = KoreanGrammarEngine.convertEndingToPoliteOffline("여기 있어")
        assertEquals("여기 있어요", polite2)

        val (polite3, _) = KoreanGrammarEngine.convertEndingToPoliteOffline("정말 고맙습니다")
        assertTrue(polite3.endsWith("요"))
    }
}
