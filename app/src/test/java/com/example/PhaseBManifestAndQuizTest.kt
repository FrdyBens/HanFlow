package com.example

import com.example.data.core.DramaManifestParser
import com.example.data.db.DramaClipEntity
import com.example.engine.core.ToneEmotionQuizEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseBManifestAndQuizTest {

    @Test
    fun dramaManifestParser_parsesValidManifestAndNormalizesPaths() {
        val json = """
            {
              "schema_version": 1,
              "episode_id": "ep01",
              "clips": [
                {
                  "clip_id": "ep01_002",
                  "order_index": 2,
                  "audio_rel_path": "./audio/ep01_002.m4a",
                  "video_rel_path": "/video/ep01_002.mp4",
                  "transcript_ko": "책을 책상 위에 놓아요",
                  "word_ids": ["obj_book", "obj_table", "verb_put", "obj_book"],
                  "emotion_label": "Calm"
                },
                {
                  "clip_id": "ep01_001",
                  "order_index": 1,
                  "audio_rel_path": "audio/ep01_001.m4a",
                  "video_rel_path": "",
                  "transcript_ko": "빨리 와요!",
                  "word_ids": ["verb_come"],
                  "emotion_label": "urgent"
                }
              ]
            }
        """.trimIndent()

        val parsed = DramaManifestParser.parse(json).getOrThrow()
        assertEquals("ep01", parsed.episodeId)
        assertEquals(2, parsed.clips.size)
        // Sorted by order_index
        assertEquals("ep01_001", parsed.clips[0].clipId)
        assertEquals("ep01_002", parsed.clips[1].clipId)
        assertEquals("audio/ep01_002.m4a", parsed.clips[1].audioRelPath)
        assertEquals("video/ep01_002.mp4", parsed.clips[1].videoRelPath)
        assertEquals(listOf("obj_book", "obj_table", "verb_put"), parsed.clips[1].wordIds)
        assertEquals("calm", parsed.clips[1].emotionLabel)
    }

    @Test
    fun dramaManifestParser_blocksPathTraversalAndBadSchema() {
        assertNull(DramaManifestParser.normalizeSafeRelPath("../secret/audio.mp3"))

        val traversalJson = """
            {"schema_version":1,"episode_id":"epX","clips":[{"clip_id":"c1","order_index":0,"audio_rel_path":"../escape.m4a","transcript_ko":"안녕","word_ids":[]}]}
        """.trimIndent()
        assertTrue(DramaManifestParser.parse(traversalJson).isFailure)

        val badVersion = """
            {"schema_version":99,"episode_id":"epX","clips":[{"clip_id":"c1","order_index":0,"audio_rel_path":"a.m4a","transcript_ko":"안녕","word_ids":[]}]}
        """.trimIndent()
        assertTrue(DramaManifestParser.parse(badVersion).isFailure)
    }

    @Test
    fun stringListHelpers_roundTripCleanly() {
        val original = listOf("obj_book", "obj_table", "clip_01")
        val encoded = DramaManifestParser.encodeStringList(original)
        assertEquals("[\"obj_book\",\"obj_table\",\"clip_01\"]", encoded)
        assertEquals(original, DramaManifestParser.decodeStringList(encoded))
    }

    @Test
    fun toneEmotionQuizEngine_buildsQuestionsAndTokenScrambles() {
        val clips = listOf(
            DramaClipEntity(
                clipId = "c1",
                episodeId = "ep01",
                orderIndex = 0,
                audioUri = "content://a/1",
                videoUri = "content://v/1",
                transcriptKo = "책을 책상 위에 놓아요",
                wordIdsJson = "[\"obj_book\",\"obj_table\"]",
                emotionLabel = "calm",
                audioOnly = false
            ),
            DramaClipEntity(
                clipId = "c2",
                episodeId = "ep01",
                orderIndex = 1,
                audioUri = "content://a/2",
                videoUri = "",
                transcriptKo = "빨리 문 열어요",
                wordIdsJson = "[\"obj_door\"]",
                emotionLabel = "urgent",
                audioOnly = true
            )
        )

        val questions = ToneEmotionQuizEngine.buildEmotionQuestions(clips, seed = 42L)
        assertEquals(2, questions.size)
        assertTrue(questions.all { it.isFromDramaClip })
        assertTrue(questions.all { it.correctEmotion in it.options })
        assertTrue(questions.all { it.options.size == 4 })
        assertFalse(questions.first { it.clipId == "c2" }.videoUri.isNotBlank())

        val scramble = ToneEmotionQuizEngine.buildTokenScrable("책을 책상 위에 놓아요", seed = 7L)
        assertEquals(4, scramble.size)
        assertEquals(setOf("책을", "책상", "위에", "놓아요"), scramble.toSet())

        // Starter fallback works cleanly when zero drama clips are imported
        val starter = ToneEmotionQuizEngine.buildEmotionQuestions(emptyList(), seed = 1L)
        assertTrue(starter.isNotEmpty())
        assertTrue(starter.none { it.isFromDramaClip })
    }
}
