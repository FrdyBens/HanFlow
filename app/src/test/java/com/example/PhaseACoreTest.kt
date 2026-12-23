package com.example

import com.example.data.core.CoreWordSeed
import com.example.data.core.FailureTag
import com.example.engine.core.CombinatorialEngine
import com.example.engine.core.LocalLiveDirector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseACoreTest {

    @Test
    fun coreWordSeed_hasExactly150UniqueWords_90Objects_60Actions() {
        val words = CoreWordSeed.words
        assertEquals(150, words.size)
        assertEquals(150, words.map { it.id }.distinct().size)
        assertEquals(90, words.count { it.wordType == CoreWordSeed.TYPE_OBJECT })
        assertEquals(60, words.count { it.wordType == CoreWordSeed.TYPE_ACTION })
        assertTrue(words.all { it.lemmaKo.isNotBlank() && it.glossEn.isNotBlank() })
        assertTrue(words.all { it.syntheticNeeded })
    }

    @Test
    fun combinatorialEngine_appliesBatchimParticlesAcrossTiers() {
        val book = CoreWordSeed.words.first { it.id == "obj_book" }   // 책 -> batchim -> 을
        val chair = CoreWordSeed.words.first { it.id == "obj_chair" } // 의자 -> no batchim -> 를
        val read = CoreWordSeed.words.first { it.id == "verb_read" }
        val put = CoreWordSeed.words.first { it.id == "verb_put" }
        val table = CoreWordSeed.words.first { it.id == "obj_table" }

        val t2Book = CombinatorialEngine.compose(book, read, tier = CombinatorialEngine.DrillTier.TIER_2_OBJECT_VERB)
        assertEquals("책을 읽어요", t2Book.koreanTarget)

        val t2Chair = CombinatorialEngine.compose(chair, put, tier = CombinatorialEngine.DrillTier.TIER_2_OBJECT_VERB)
        assertEquals("의자를 놓아요", t2Chair.koreanTarget)

        val t3 = CombinatorialEngine.compose(
            targetObject = book,
            actionVerb = put,
            surfaceOverride = table,
            tier = CombinatorialEngine.DrillTier.TIER_3_OBJECT_LOCATION_VERB
        )
        assertEquals("책상 위에 책을 놓아요", t3.koreanTarget)

        val t4 = CombinatorialEngine.compose(
            targetObject = book,
            actionVerb = put,
            surfaceOverride = table,
            tier = CombinatorialEngine.DrillTier.TIER_4_CHAINED_COMMAND
        )
        assertTrue(t4.koreanTarget.contains("책을 꺼내고"))
        assertTrue(t4.koreanTarget.contains("책상 위에"))
    }

    @Test
    fun combinatorialEngine_diagnosesWrongParticle_wordOrder_hesitation_and_backspaceSpike() {
        val book = CoreWordSeed.words.first { it.id == "obj_book" }
        val put = CoreWordSeed.words.first { it.id == "verb_put" }
        val table = CoreWordSeed.words.first { it.id == "obj_table" }

        val t3 = CombinatorialEngine.compose(
            targetObject = book,
            actionVerb = put,
            surfaceOverride = table,
            tier = CombinatorialEngine.DrillTier.TIER_3_OBJECT_LOCATION_VERB
        )

        val exact = CombinatorialEngine.diagnoseAttempt(t3, "책상 위에 책을 놓아요", "책")
        assertTrue(exact.isCorrect)
        assertEquals(100, exact.scorePercent)

        val wrongParticle = CombinatorialEngine.diagnoseAttempt(
            prompt = t3,
            rawUserInput = "책상 위에 책를 놓아요",
            targetNounLemma = "책",
            responseMs = 7200L,
            backspaceCount = 5
        )
        assertFalse(wrongParticle.isCorrect)
        assertTrue(FailureTag.WRONG_PARTICLE in wrongParticle.failureTags)
        assertTrue(FailureTag.HESITATION in wrongParticle.failureTags)
        assertTrue(FailureTag.BACKSPACE_SPIKE in wrongParticle.failureTags)

        val swappedOrder = CombinatorialEngine.diagnoseAttempt(
            prompt = t3,
            rawUserInput = "놓아요 책을 책상 위에",
            targetNounLemma = "책"
        )
        assertTrue(FailureTag.WORD_ORDER in swappedOrder.failureTags)
    }

    @Test
    fun localLiveDirector_triggersPreTest_repairSpike_and_resizesSectionDynamically() {
        val director = LocalLiveDirector(minSectionLen = 3, maxSectionLen = 12, baseSectionLen = 6)
        val unseen = CoreWordSeed.words.take(4)

        val first = director.decideNext(unseen)
        assertTrue(first is LocalLiveDirector.NextDrillAction.PreTest)

        // Two wrong_particle errors trigger an instant repair drill AND expand section length
        val beforeLen = director.snapshot().sectionTargetLength
        director.recordOutcome(false, listOf(FailureTag.WRONG_PARTICLE))
        director.recordOutcome(false, listOf(FailureTag.WRONG_PARTICLE))
        director.recordOutcome(false, listOf(FailureTag.WRONG_PARTICLE))
        val afterFailLen = director.snapshot().sectionTargetLength
        assertTrue("Expected section to expand after low accuracy", afterFailLen > beforeLen)

        val repair = director.decideNext(unseen)
        assertTrue(repair is LocalLiveDirector.NextDrillAction.RepairDrill)
        assertEquals(FailureTag.WRONG_PARTICLE, (repair as LocalLiveDirector.NextDrillAction.RepairDrill).tag)

        // High accuracy shrinks section length toward minSectionLen
        val freshDirector = LocalLiveDirector(minSectionLen = 3, maxSectionLen = 12, baseSectionLen = 6)
        repeat(4) { freshDirector.recordOutcome(true, emptyList()) }
        assertTrue(freshDirector.snapshot().sectionTargetLength < 6)
    }
}
