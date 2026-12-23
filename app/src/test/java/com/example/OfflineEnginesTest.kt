package com.example

import com.example.data.curriculum.CurriculumRepository
import com.example.data.curriculum.OfflineDictionary
import com.example.engine.CommandChallengeEngine
import com.example.engine.KoreanGrammarEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineEnginesTest {

    @Test
    fun batchimParticleSelectionIsAccurate() {
        assertEquals("책은", KoreanGrammarEngine.attachTopic("책"))
        assertEquals("저는", KoreanGrammarEngine.attachTopic("저"))
        assertEquals("물이", KoreanGrammarEngine.attachSubject("물"))
        assertEquals("비가", KoreanGrammarEngine.attachSubject("비"))
        assertEquals("밥을", KoreanGrammarEngine.attachObject("밥"))
        assertEquals("커피를", KoreanGrammarEngine.attachObject("커피"))
        assertEquals("서울로", KoreanGrammarEngine.attachDirection("서울")) // ㄹ Batchim takes 로!
        assertEquals("집으로", KoreanGrammarEngine.attachDirection("집"))
    }

    @Test
    fun verbConjugationCoversPoliteFormalPastAndImperative() {
        val eat = KoreanGrammarEngine.conjugate("먹다")
        assertEquals("먹어요", eat.polite)
        assertEquals("먹습니다", eat.formal)
        assertEquals("먹었어요", eat.pastPolite)
        assertEquals("드세요", eat.imperativePolite)

        val study = KoreanGrammarEngine.conjugate("공부하다")
        assertEquals("공부해요", study.polite)
        assertEquals("공부합니다", study.formal)
        assertEquals("공부했어요", study.pastPolite)
        assertEquals("공부하세요", study.imperativePolite)

        val open = KoreanGrammarEngine.conjugate("열다")
        assertEquals("열어요", open.polite)
        assertEquals("엽니다", open.formal)
        assertEquals("여세요", open.imperativePolite)
    }

    @Test
    fun commandChallengeEvaluatorCatchesParticleAndRegisterErrors() {
        val closeDoor = CommandChallengeEngine.challenges.first { it.id == "cmd_door_polite" }

        val perfect = CommandChallengeEngine.evaluate(closeDoor, "문을 닫아 주세요")
        assertTrue(perfect.passed)
        assertEquals(100, perfect.scorePercent)
        assertTrue(perfect.particleOk)
        assertTrue(perfect.registerMatched)

        val wrongParticle = CommandChallengeEngine.evaluate(closeDoor, "문를 닫아 주세요")
        assertFalse(wrongParticle.particleOk)
        assertTrue(wrongParticle.feedbackLines.any { it.contains("문을") })

        val wrongRegister = CommandChallengeEngine.evaluate(closeDoor, "문 닫아")
        assertFalse(wrongRegister.registerMatched)
    }

    @Test
    fun offlineDictionarySearchAndStemLookupWork() {
        assertTrue(OfflineDictionary.entries.size >= 150)
        assertTrue(OfflineDictionary.search("coffee").any { it.korean == "커피" })
        assertNotNull(OfflineDictionary.lookupByKorean("문을"))
        assertEquals("문", OfflineDictionary.lookupByKorean("문을")?.korean)
    }

    @Test
    fun curriculumHasFourSectorsAndEightShortStoriesWithQuizzes() {
        assertEquals(4, CurriculumRepository.sectors.size)
        assertEquals(8, CurriculumRepository.readingPassages.size)
        assertTrue(CurriculumRepository.readingPassages.all { it.quiz.isNotEmpty() })
    }
}
