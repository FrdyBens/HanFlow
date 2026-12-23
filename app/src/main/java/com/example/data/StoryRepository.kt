package com.example.data

import com.example.data.db.StoryDao
import com.example.data.db.StoryEntity
import com.example.data.db.StoryQuizDao
import com.example.data.db.StoryQuizQuestionEntity
import kotlinx.coroutines.flow.Flow

class StoryRepository(
    private val storyDao: StoryDao,
    private val storyQuizDao: StoryQuizDao
) {
    fun observeStories(): Flow<List<StoryEntity>> = storyDao.observeAll()
    suspend fun getAllStories(): List<StoryEntity> = storyDao.getAll()
    suspend fun getStoryById(id: String): StoryEntity? = storyDao.getById(id)

    suspend fun saveStoryWithQuestions(
        story: StoryEntity,
        questions: List<StoryQuizQuestionEntity>
    ) {
        storyDao.upsert(story)
        if (questions.isNotEmpty()) {
            storyQuizDao.upsertAll(questions)
        }
    }

    fun observeQuestionsForStory(storyId: String): Flow<List<StoryQuizQuestionEntity>> =
        storyQuizDao.observeByStory(storyId)

    suspend fun getQuestionsForStory(storyId: String): List<StoryQuizQuestionEntity> =
        storyQuizDao.getByStory(storyId)

    suspend fun recordQuestionAnswer(questionId: String, correct: Boolean) {
        storyQuizDao.recordAnswer(
            questionId = questionId,
            correctIncrement = if (correct) 1 else 0,
            nowMs = System.currentTimeMillis()
        )
    }

    suspend fun resetQuizProgress(storyId: String) {
        storyQuizDao.resetProgressForStory(storyId)
    }

    suspend fun deleteStory(storyId: String) {
        storyQuizDao.deleteByStory(storyId)
        storyDao.deleteById(storyId)
    }
}
