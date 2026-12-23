package com.example.data.curriculum

data class StudyItem(
    val id: String,
    val korean: String,
    val romanization: String,
    val english: String,
    val soundNote: String = "",
    val breakdown: String = "",
    val strokeHint: String = "",
    val isHandwritingCandidate: Boolean = true
)

data class Lesson(
    val id: String,
    val sectorId: Int,
    val order: Int,
    val title: String,
    val subtitle: String,
    val durationMin: Int,
    val introNote: String,
    val liaisonNote: String? = null,
    val items: List<StudyItem>
)

data class Sector(
    val id: Int,
    val title: String,
    val koreanTitle: String,
    val description: String,
    val examPassPercent: Int = 70,
    val lessons: List<Lesson>
)

data class GlossWord(
    val korean: String,
    val romanization: String,
    val english: String,
    val grammarNote: String = ""
)

data class StoryQuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class ReadingPassage(
    val id: String,
    val title: String,
    val koreanTitle: String,
    val levelTag: String,
    val imageResName: String,
    val sentences: List<String>,
    val glossWords: List<GlossWord>,
    val modelTranslation: String,
    val keyConcepts: List<String>,
    val quiz: List<StoryQuizQuestion> = emptyList()
)

data class DictionaryEntry(
    val korean: String,
    val casual: String,
    val polite: String,
    val formal: String,
    val english: String,
    val romanization: String,
    val breakdown: String,
    val keywords: List<String>
)

enum class QuestionType {
    MEANING_MCQ,
    LISTENING_MCQ,
    JAMO_ASSEMBLY,
    SENTENCE_ORDER,
    HANDWRITING
}

data class QuizQuestion(
    val id: String,
    val type: QuestionType,
    val prompt: String,
    val targetKorean: String,
    val targetRomanization: String,
    val correctAnswer: String,
    val meaningEnglish: String,
    val options: List<String> = emptyList(),
    val tokens: List<String> = emptyList(),
    val hint: String = "",
    val explanation: String = ""
)
