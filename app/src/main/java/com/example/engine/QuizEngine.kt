package com.example.engine

import com.example.data.curriculum.CurriculumRepository
import com.example.data.curriculum.Lesson
import com.example.data.curriculum.QuestionType
import com.example.data.curriculum.QuizQuestion
import com.example.data.curriculum.StudyItem
import com.example.data.db.SrsItemEntity
import kotlin.math.roundToLong
import kotlin.random.Random

/**
 * Generates two-tier quizzes (Micro-Quiz per lesson + Sector Exam across the whole sector)
 * and schedules Spaced Repetition (SRS) intervals for weak-spot reviews.
 */
object QuizEngine {

    /** 3–5 mixed questions right after a lesson. */
    fun generateMicroQuiz(lesson: Lesson, seed: Long = System.currentTimeMillis()): List<QuizQuestion> {
        val rng = Random(seed)
        val pool = lesson.items.shuffled(rng)
        val questions = mutableListOf<QuizQuestion>()
        val targetCount = pool.size.coerceIn(3, 5)
        val distractorPool = (lesson.items + CurriculumRepository.allLessons().flatMap { it.items })
            .distinctBy { it.id }

        pool.take(targetCount).forEachIndexed { idx, item ->
            val type = when (idx % 4) {
                0 -> QuestionType.MEANING_MCQ
                1 -> QuestionType.LISTENING_MCQ
                2 -> if (item.korean.length <= 3 && !item.korean.contains(" ")) QuestionType.JAMO_ASSEMBLY else QuestionType.SENTENCE_ORDER
                else -> if (item.isHandwritingCandidate && item.korean.length == 1) QuestionType.HANDWRITING else QuestionType.MEANING_MCQ
            }
            questions.add(buildQuestion(item, type, distractorPool, rng, "micro_${lesson.id}_$idx"))
        }
        return questions
    }

    /** 10–12 mixed questions (reading, listening, handwriting, sentence ordering, Jamo assembly). */
    fun generateSectorExam(sectorId: Int, seed: Long = System.currentTimeMillis()): List<QuizQuestion> {
        val sector = CurriculumRepository.findSector(sectorId) ?: return emptyList()
        val rng = Random(seed)
        val sectorItems = sector.lessons.flatMap { it.items }.shuffled(rng)
        val allItems = CurriculumRepository.allLessons().flatMap { it.items }.distinctBy { it.id }
        val count = sectorItems.size.coerceIn(10, 12)
        val questions = mutableListOf<QuizQuestion>()

        sectorItems.take(count).forEachIndexed { idx, item ->
            val type = when {
                item.korean.contains(" ") && idx % 3 == 0 -> QuestionType.SENTENCE_ORDER
                idx % 5 == 1 -> QuestionType.LISTENING_MCQ
                idx % 5 == 2 && item.isHandwritingCandidate && item.korean.length <= 2 -> QuestionType.HANDWRITING
                idx % 5 == 3 && item.korean.length <= 3 && !item.korean.contains(" ") -> QuestionType.JAMO_ASSEMBLY
                else -> QuestionType.MEANING_MCQ
            }
            questions.add(buildQuestion(item, type, allItems, rng, "exam_s${sectorId}_$idx"))
        }
        return questions
    }

    private fun buildQuestion(
        item: StudyItem,
        type: QuestionType,
        distractorPool: List<StudyItem>,
        rng: Random,
        id: String
    ): QuizQuestion {
        val distractors = distractorPool
            .filter { it.id != item.id && it.english != item.english }
            .shuffled(rng)
            .take(3)

        return when (type) {
            QuestionType.MEANING_MCQ -> {
                val options = (distractors.map { it.english } + item.english).shuffled(rng)
                QuizQuestion(
                    id = id,
                    type = QuestionType.MEANING_MCQ,
                    prompt = "What does this Korean mean?",
                    targetKorean = item.korean,
                    targetRomanization = item.romanization,
                    correctAnswer = item.english,
                    meaningEnglish = item.english,
                    options = options,
                    hint = item.breakdown,
                    explanation = item.soundNote.ifBlank { item.breakdown }
                )
            }
            QuestionType.LISTENING_MCQ -> {
                val options = (distractors.map { it.korean } + item.korean).shuffled(rng)
                QuizQuestion(
                    id = id,
                    type = QuestionType.LISTENING_MCQ,
                    prompt = "Listen carefully and pick what you hear.",
                    targetKorean = item.korean,
                    targetRomanization = item.romanization,
                    correctAnswer = item.korean,
                    meaningEnglish = item.english,
                    options = options,
                    hint = "Tap the speaker button for 0.7x slow playback.",
                    explanation = "${item.korean} = ${item.english}"
                )
            }
            QuestionType.JAMO_ASSEMBLY -> {
                val jamoHint = HangulComposer.decomposeToJamo(item.korean).joinToString(" + ")
                QuizQuestion(
                    id = id,
                    type = QuestionType.JAMO_ASSEMBLY,
                    prompt = "Type \"${item.english}\" using the Hangul keyboard.",
                    targetKorean = item.korean,
                    targetRomanization = item.romanization,
                    correctAnswer = item.korean,
                    meaningEnglish = item.english,
                    hint = "Syllable clue: $jamoHint",
                    explanation = "${item.korean} (${item.romanization}) — ${item.breakdown}"
                )
            }
            QuestionType.SENTENCE_ORDER -> {
                val words = item.korean.split(" ").filter { it.isNotBlank() }
                val scrambled = if (words.size > 1) words.shuffled(rng) else words
                QuizQuestion(
                    id = id,
                    type = QuestionType.SENTENCE_ORDER,
                    prompt = "Arrange in natural Korean order (S-O-V): \"${item.english}\"",
                    targetKorean = item.korean,
                    targetRomanization = item.romanization,
                    correctAnswer = item.korean,
                    meaningEnglish = item.english,
                    tokens = scrambled,
                    hint = "Remember: the verb always lands at the end!",
                    explanation = item.soundNote.ifBlank { item.breakdown }
                )
            }
            QuestionType.HANDWRITING -> {
                QuizQuestion(
                    id = id,
                    type = QuestionType.HANDWRITING,
                    prompt = "Draw the character for \"${item.english}\"",
                    targetKorean = item.korean,
                    targetRomanization = item.romanization,
                    correctAnswer = item.korean,
                    meaningEnglish = item.english,
                    hint = item.strokeHint.ifBlank { "Use top-to-bottom, left-to-right strokes." },
                    explanation = "${item.korean} (${item.romanization})"
                )
            }
        }
    }

    /** Creates or resets an SRS item when a user misses something. */
    fun createOrResetMissedItem(
        existing: SrsItemEntity?,
        itemId: String,
        prompt: String,
        targetKorean: String,
        meaningEnglish: String,
        category: String,
        hint: String,
        nowMs: Long = System.currentTimeMillis()
    ): SrsItemEntity {
        val tenMinMs = 10 * 60_000L
        return if (existing == null) {
            SrsItemEntity(
                itemId = itemId,
                prompt = prompt,
                targetKorean = targetKorean,
                meaningEnglish = meaningEnglish,
                category = category,
                hint = hint,
                repetition = 0,
                intervalMinutes = 10L,
                easeFactor = 2.5,
                nextDueMs = nowMs + tenMinMs,
                lapses = 1,
                lastReviewedMs = nowMs
            )
        } else {
            existing.copy(
                repetition = 0,
                intervalMinutes = 10L,
                easeFactor = (existing.easeFactor - 0.2).coerceAtLeast(1.3),
                nextDueMs = nowMs + tenMinMs,
                lapses = existing.lapses + 1,
                lastReviewedMs = nowMs
            )
        }
    }

    /** Advances or resets an SRS item after a review attempt. */
    fun scheduleReview(
        item: SrsItemEntity,
        passed: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): SrsItemEntity {
        if (!passed) {
            return createOrResetMissedItem(
                existing = item,
                itemId = item.itemId,
                prompt = item.prompt,
                targetKorean = item.targetKorean,
                meaningEnglish = item.meaningEnglish,
                category = item.category,
                hint = item.hint,
                nowMs = nowMs
            )
        }
        val nextRep = item.repetition + 1
        val nextMinutes = when (nextRep) {
            1 -> 24 * 60L // 1 day
            2 -> 3 * 24 * 60L // 3 days
            else -> (item.intervalMinutes * item.easeFactor).roundToLong().coerceAtMost(60L * 24 * 60)
        }
        return item.copy(
            repetition = nextRep,
            intervalMinutes = nextMinutes,
            easeFactor = (item.easeFactor + 0.1).coerceAtMost(3.0),
            nextDueMs = nowMs + nextMinutes * 60_000L,
            lastReviewedMs = nowMs
        )
    }
}
