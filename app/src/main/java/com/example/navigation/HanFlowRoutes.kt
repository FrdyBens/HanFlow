package com.example.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.ui.graphics.vector.ImageVector

object HanFlowRoutes {
    const val HOME = "home"
    const val SPEAK = "speak"
    const val TRANSLATE = "translate"
    const val READ = "read"
    const val SETTINGS = "settings"

    const val LESSON = "lesson/{lessonId}"
    const val MICRO_QUIZ = "quiz/micro/{lessonId}"
    const val SECTOR_EXAM = "quiz/exam/{sectorId}"
    const val REVIEW_QUEUE = "review_queue"
    const val KEYBOARD_LAB = "keyboard_lab"
    const val HANDWRITING_LAB = "handwriting_lab"
    const val COMMAND_CHALLENGES = "command_challenges"
    const val IMMERSION_HUB = "immersion_hub/{tabIndex}"
    const val SONG_STUDIO = "song_studio"
    const val DRAMA_SNIPPETS = "drama_snippets"
    const val STORY_MODE = "story_mode"
    const val LOCAL_MODELS_MANAGER = "local_models_manager"
    const val CORE_GROUNDING_LAB = "core_grounding_lab"

    fun lesson(lessonId: String) = "lesson/$lessonId"
    fun microQuiz(lessonId: String) = "quiz/micro/$lessonId"
    fun sectorExam(sectorId: Int) = "quiz/exam/$sectorId"
    fun immersionHub(tabIndex: Int = 0) = "immersion_hub/$tabIndex"
}

data class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

val topLevelDestinations = listOf(
    TopLevelDestination(
        route = HanFlowRoutes.HOME,
        label = "Learn",
        selectedIcon = Icons.Filled.School,
        unselectedIcon = Icons.Outlined.School,
        testTag = "nav_home"
    ),
    TopLevelDestination(
        route = HanFlowRoutes.SPEAK,
        label = "Speak",
        selectedIcon = Icons.Filled.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq,
        testTag = "nav_speak"
    ),
    TopLevelDestination(
        route = HanFlowRoutes.TRANSLATE,
        label = "Translate",
        selectedIcon = Icons.Filled.Translate,
        unselectedIcon = Icons.Outlined.Translate,
        testTag = "nav_translate"
    ),
    TopLevelDestination(
        route = HanFlowRoutes.READ,
        label = "Read",
        selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
        unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook,
        testTag = "nav_read"
    ),
    TopLevelDestination(
        route = HanFlowRoutes.SETTINGS,
        label = "Settings",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
)
