package com.example.engine.core

import com.example.data.core.DramaManifestParser
import com.example.data.db.DramaClipEntity
import kotlin.random.Random

/**
 * Pure-Kotlin quiz builder for:
 * 1) Audio-First Randomized Drama Puzzles (video & transcript locked until attempt submit)
 * 2) Cross-Scene Tone / Emotion quizzes wired into AI #3 (`LocalLiveDirector`)
 */
object ToneEmotionQuizEngine {

    data class EmotionQuestion(
        val id: String,
        val clipId: String?,
        val audioUri: String,
        val videoUri: String,
        val koreanLine: String,
        val correctEmotion: String,
        val options: List<String>,
        val wordIds: List<String>,
        val isFromDramaClip: Boolean
    )

    val standardEmotions: List<String> = listOf(
        "calm",
        "happy",
        "urgent",
        "angry",
        "sad",
        "surprised"
    )

    private val fallbackEmotionLines: List<Triple<String, String, List<String>>> = listOf(
        Triple("빨리 와요! 지금 늦었어요!", "urgent", listOf("verb_come")),
        Triple("와, 진짜 고마워요! 너무 좋아요!", "happy", listOf("verb_give")),
        Triple("잠깐만요, 진정하세요. 괜찮아요.", "calm", listOf("verb_wait")),
        Triple("왜 나한테 말 안 했어?", "angry", listOf("verb_speak")),
        Triple("어… 정말 가버린 거예요?", "sad", listOf("verb_go")),
        Triple("진짜요? 여기 있었어요?", "surprised", listOf("verb_find"))
    )

    fun emotionDisplayLabel(raw: String): String = when (raw.trim().lowercase()) {
        "calm" -> "Calm / Neutral"
        "happy", "joy", "cheerful" -> "Happy / Warm"
        "urgent", "hurry", "anxious" -> "Urgent / Rushed"
        "angry", "upset", "frustrated" -> "Angry / Tense"
        "sad", "sorry", "disappointed" -> "Sad / Somber"
        "surprised", "shocked" -> "Surprised"
        "neutral" -> "Calm / Neutral"
        else -> raw.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    /** Returns a randomized list of clips for Audio-First Puzzle playback. */
    fun randomizePuzzleClips(
        clips: List<DramaClipEntity>,
        seed: Long? = null
    ): List<DramaClipEntity> {
        if (clips.size <= 1) return clips
        val rng = if (seed != null) Random(seed) else Random.Default
        return clips.shuffled(rng)
    }

    /** Builds Tone/Emotion quiz rounds from imported clips (or offline starter lines when empty). */
    fun buildEmotionQuestions(
        clips: List<DramaClipEntity>,
        seed: Long? = null
    ): List<EmotionQuestion> {
        val rng = if (seed != null) Random(seed) else Random.Default
        if (clips.isNotEmpty()) {
            val poolEmotions = (clips.map { normalizeEmotion(it.emotionLabel) } + standardEmotions)
                .distinct()
            return clips.shuffled(rng).map { clip ->
                val answer = normalizeEmotion(clip.emotionLabel)
                val distractors = poolEmotions.filter { it != answer }.shuffled(rng).take(3)
                val opts = (distractors + answer).shuffled(rng)
                EmotionQuestion(
                    id = "emo_${clip.clipId}",
                    clipId = clip.clipId,
                    audioUri = clip.audioUri,
                    videoUri = if (clip.audioOnly) "" else clip.videoUri,
                    koreanLine = clip.transcriptKo,
                    correctEmotion = answer,
                    options = opts,
                    wordIds = DramaManifestParser.decodeStringList(clip.wordIdsJson),
                    isFromDramaClip = true
                )
            }
        }

        return fallbackEmotionLines.shuffled(rng).mapIndexed { idx, (line, emotion, wids) ->
            val distractors = standardEmotions.filter { it != emotion }.shuffled(rng).take(3)
            EmotionQuestion(
                id = "emo_starter_$idx",
                clipId = null,
                audioUri = "",
                videoUri = "",
                koreanLine = line,
                correctEmotion = emotion,
                options = (distractors + emotion).shuffled(rng),
                wordIds = wids,
                isFromDramaClip = false
            )
        }
    }

    /**
     * Builds a word-bank scramble from a Korean transcript so puzzle attempts stay fast and tactile.
     */
    fun buildTokenScrable(transcriptKo: String, seed: Long? = null): List<String> {
        val tokens = transcriptKo.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size <= 1) return tokens
        val rng = if (seed != null) Random(seed) else Random.Default
        val shuffled = tokens.shuffled(rng)
        return if (shuffled == tokens) tokens.reversed() else shuffled
    }

    fun normalizeEmotion(raw: String): String = when (raw.trim().lowercase()) {
        "neutral", "" -> "calm"
        "joy", "cheerful", "excited" -> "happy"
        "hurry", "anxious", "panic" -> "urgent"
        "upset", "frustrated", "mad" -> "angry"
        "sorry", "disappointed", "lonely" -> "sad"
        "shocked", "amazed" -> "surprised"
        else -> raw.trim().lowercase()
    }
}
