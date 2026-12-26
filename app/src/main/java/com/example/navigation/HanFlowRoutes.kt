package com.example.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

object HanFlowRoutes {
    // 4 flat top-level tabs (HanFlow 2.0 — 5-clicks-max architecture)
    const val LIBRARY = "library"
    const val LYRICS_LAB = "lyrics_lab"
    const val LEARN_HUB = "learn_hub"
    const val TOOLS_SETTINGS = "tools_settings"

    // Secondary routes (all reachable in 1–2 taps from top-level tabs)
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
    const val LAN_NODE = "lan_node"
    const val CORE_GROUNDING_LAB = "core_grounding_lab"

    fun lesson(lessonId: String) = "lesson/$lessonId"
    fun microQuiz(lessonId: String) = "quiz/micro/$lessonId"
    fun sectorExam(sectorId: Int) = "quiz/exam/$sectorId"
    fun immersionHub(tabIndex: Int = 0) = "immersion_hub/$tabIndex"
}

data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val contentDescription: String,
    val testTag: String
)

val topLevelDestinations = listOf(
    TopLevelDestination(
        route = HanFlowRoutes.LIBRARY,
        label = "Library",
        icon = Icons.Rounded.LibraryMusic,
        contentDescription = "Open media library",
        testTag = "nav_library"
    ),
    TopLevelDestination(
        route = HanFlowRoutes.LYRICS_LAB,
        label = "Lyrics",
        icon = Icons.Rounded.Lyrics,
        contentDescription = "Open synced lyrics and study lab",
        testTag = "nav_lyrics"
    ),
    TopLevelDestination(
        route = HanFlowRoutes.LEARN_HUB,
        label = "Learn",
        icon = Icons.Rounded.AutoStories,
        contentDescription = "Open visual and Korean learning hub",
        testTag = "nav_learn"
    ),
    TopLevelDestination(
        route = HanFlowRoutes.TOOLS_SETTINGS,
        label = "Tools",
        icon = Icons.Rounded.Tune,
        contentDescription = "Open tools, duplicate scanner, models and settings",
        testTag = "nav_tools"
    )
)
