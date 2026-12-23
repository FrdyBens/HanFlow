package com.example

import com.example.engine.StoryEngine
import com.example.engine.StoryQuizCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class StoryEngineTest {

    @Test
    fun buildsExactlyOneHundredDistinctBalancedQuestions() {
        val story = StoryEngine.buildOfflineTwistStory(
            topic = "Mystery Cafe",
            difficulty = "Beginner",
            storyId = "story_test_100"
        )
        val bank = StoryEngine.buildHundredQuestionBank(
            story = story,
            aiQuestions = emptyList(),
            random = Random(42)
        )

        assertEquals(100, bank.size)

        val uniquePrompts = bank.map { it.prompt.trim().lowercase() }.toSet()
        assertEquals("All 100 prompts must be distinct", 100, uniquePrompts.size)

        StoryQuizCategory.entries.forEach { category ->
            val count = bank.count { it.category == category.dbKey }
            assertEquals("Expected 20 questions for ${category.dbKey}", 20, count)
        }

        bank.forEach { q ->
            val options = StoryEngine.decodeOptions(q.optionsJson)
            assertTrue("Question must have >= 2 options: ${q.prompt}", options.size >= 2)
            assertTrue(
                "Invalid correctOptionIndex=${q.correctOptionIndex} for ${options.size} options",
                q.correctOptionIndex in options.indices
            )
        }
    }
}
