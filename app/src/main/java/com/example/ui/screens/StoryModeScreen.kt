package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.StoryEntity
import com.example.data.db.StoryQuizQuestionEntity
import com.example.engine.StoryEngine
import com.example.engine.StoryQuizCategory
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.DictionaryGlossSheet
import com.example.ui.components.HanjiCard

private enum class StorySubView { LIBRARY, READER, QUIZ }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryModeScreen(
    stories: List<StoryEntity>,
    activeQuestions: List<StoryQuizQuestionEntity>,
    isGenerating: Boolean,
    statusMessage: String?,
    hasApiKey: Boolean,
    showRomanization: Boolean,
    speechSpeed: Float,
    onBack: () -> Unit,
    onSelectStory: (String) -> Unit,
    onGenerateStory: (topic: String, difficulty: String) -> Unit,
    onRecordAnswer: (questionId: String, correct: Boolean) -> Unit,
    onResetStoryQuiz: (storyId: String) -> Unit,
    onDeleteStory: (storyId: String) -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onBookmarkToSrs: (String, String, String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var subView by remember { mutableStateOf(StorySubView.LIBRARY) }
    var selectedStoryId by remember { mutableStateOf<String?>(null) }
    val selectedStory = remember(stories, selectedStoryId) { stories.firstOrNull { it.id == selectedStoryId } }
    var glossWord by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedStoryId) {
        selectedStoryId?.let(onSelectStory)
    }

    when (subView) {
        StorySubView.LIBRARY -> StoryLibraryView(
            stories = stories,
            isGenerating = isGenerating,
            statusMessage = statusMessage,
            hasApiKey = hasApiKey,
            onBack = onBack,
            onGenerateStory = onGenerateStory,
            onOpenStory = { story ->
                selectedStoryId = story.id
                onSelectStory(story.id)
                subView = StorySubView.READER
            },
            onStartQuiz = { story ->
                selectedStoryId = story.id
                onSelectStory(story.id)
                subView = StorySubView.QUIZ
            },
            onDeleteStory = { id ->
                onDeleteStory(id)
                if (selectedStoryId == id) selectedStoryId = null
            },
            modifier = modifier
        )
        StorySubView.READER -> {
            val story = selectedStory
            if (story == null) {
                subView = StorySubView.LIBRARY
            } else {
                StoryReaderView(
                    story = story,
                    questionCount = activeQuestions.count { it.storyId == story.id },
                    speechSpeed = speechSpeed,
                    onBack = { subView = StorySubView.LIBRARY },
                    onStartQuiz = { subView = StorySubView.QUIZ },
                    onSpeakKorean = onSpeakKorean,
                    onTapVocab = { word -> glossWord = word },
                    modifier = modifier
                )
            }
        }
        StorySubView.QUIZ -> {
            val story = selectedStory
            if (story == null) {
                subView = StorySubView.LIBRARY
            } else {
                val storyQuestions = remember(activeQuestions, story.id) {
                    activeQuestions.filter { it.storyId == story.id }
                }
                StoryQuizRunnerView(
                    story = story,
                    allQuestions = storyQuestions,
                    onBack = { subView = StorySubView.READER },
                    onRecordAnswer = onRecordAnswer,
                    onResetProgress = { onResetStoryQuiz(story.id) },
                    modifier = modifier
                )
            }
        }
    }

    glossWord?.let { word ->
        DictionaryGlossSheet(
            rawWord = word,
            showRomanization = showRomanization,
            onDismiss = { glossWord = null },
            onSpeak = onSpeakKorean,
            onBookmarkToSrs = { ko, en ->
                onBookmarkToSrs("story_dict_${ko.hashCode()}", ko, en, "story", "Saved from Story Mode")
                Toast.makeText(context, "Saved \"$ko\" to SRS Queue!", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoryLibraryView(
    stories: List<StoryEntity>,
    isGenerating: Boolean,
    statusMessage: String?,
    hasApiKey: Boolean,
    onBack: () -> Unit,
    onGenerateStory: (topic: String, difficulty: String) -> Unit,
    onOpenStory: (StoryEntity) -> Unit,
    onStartQuiz: (StoryEntity) -> Unit,
    onDeleteStory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var topicDraft by remember { mutableStateOf(StoryEngine.TOPICS.first()) }
    var selectedDiff by remember { mutableStateOf(StoryEngine.DIFFICULTIES.first()) }

    Column(modifier = modifier.fillMaxSize().testTag("story_mode_screen")) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("AI TWIST STORIES • 100-Q BANK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Text("Story Mode", style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Generate a Korean Twist Story", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (hasApiKey) "Uses your configured Gemini model + offline fallback to guarantee 100 quiz questions."
                                else "Works 100% offline! Add a Gemini key in Settings for unlimited custom AI plots.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = topicDraft,
                        onValueChange = { topicDraft = it },
                        label = { Text("Story Topic (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("story_topic_input")
                    )

                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StoryEngine.TOPICS.forEach { t ->
                            FilterChip(
                                selected = topicDraft == t,
                                onClick = { topicDraft = t },
                                label = { Text(t) }
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text("Difficulty", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StoryEngine.DIFFICULTIES.forEach { diff ->
                            FilterChip(
                                selected = selectedDiff == diff,
                                onClick = { selectedDiff = diff },
                                label = { Text(diff) }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onGenerateStory(topicDraft, selectedDiff) },
                        enabled = !isGenerating,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("generate_story_button")
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Creating story & 100 questions...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generate Story + 100-Q Quiz")
                        }
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                            Text(statusMessage, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            }

            item {
                Text("SAVED STORIES (${stories.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }

            if (stories.isEmpty()) {
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No saved stories yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tap \"Generate Story + 100-Q Quiz\" above to create your first Korean plot-twist story — saved offline automatically!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(stories, key = { it.id }) { story ->
                    HanjiCard(
                        onClick = { onOpenStory(story) },
                        modifier = Modifier.fillMaxWidth().testTag("story_card_${story.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${story.difficulty.uppercase()} • ${story.topic} • ${if (story.source == "gemini") "AI" else "Offline"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                                Text(story.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (story.koreanTitle.isNotBlank()) {
                                    Text(story.koreanTitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(story.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDeleteStory(story.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete story", tint = MaterialTheme.colorScheme.secondary)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onOpenStory(story) }, modifier = Modifier.weight(1f).height(48.dp)) {
                                Text("Read Story")
                            }
                            Button(onClick = { onStartQuiz(story) }, modifier = Modifier.weight(1f).height(48.dp)) {
                                Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("100-Q Quiz")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoryReaderView(
    story: StoryEntity,
    questionCount: Int,
    speechSpeed: Float,
    onBack: () -> Unit,
    onStartQuiz: () -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onTapVocab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val characters = remember(story.charactersJson) { StoryEngine.decodeCharacters(story.charactersJson) }
    val scenes = remember(story.scenesJson) { StoryEngine.decodeScenes(story.scenesJson) }
    val vocab = remember(story.vocabJson) { StoryEngine.decodeVocab(story.vocabJson) }
    var showEnglish by remember(story.id) { mutableStateOf(false) }
    var revealTwistDetails by remember(story.id) { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().testTag("story_reader_view")) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to story shelf")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(story.koreanTitle.ifBlank { story.topic }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Text(story.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = { showEnglish = !showEnglish }, modifier = Modifier.height(48.dp)) {
                Icon(if (showEnglish) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showEnglish) "Hide EN" else "Show EN")
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Characters
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Text("CHARACTERS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        characters.forEach { c ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(c.displayName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                Text("• ${c.role}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Scenes
            items(scenes, key = { it.index }) { scene ->
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "SCENE ${scene.index}: ${scene.heading.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        AudioPlayButton(
                            onClick = { onSpeakKorean(scene.koreanText, speechSpeed) },
                            speed = speechSpeed,
                            replayKey = "story_${story.id}_scene_${scene.index}"
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(scene.koreanText, style = MaterialTheme.typography.bodyLarge)
                    if (showEnglish && scene.englishText.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(scene.englishText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (scene.isTwistScene && revealTwistDetails) {
                        Spacer(Modifier.height(8.dp))
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Text("TWIST SCENE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }

            // Spoiler-safe Twist Analysis Reveal
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TWIST SPOILER CHECK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        TextButton(onClick = { revealTwistDetails = !revealTwistDetails }, modifier = Modifier.height(48.dp)) {
                            Text(if (revealTwistDetails) "Hide" else "Reveal Twist")
                        }
                    }
                    if (revealTwistDetails) {
                        Text("Scene ${story.twistSceneIndex}: ${story.twistMoment}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("Culprit: ${story.twistCulprit}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text("Motive: ${story.twistMotive}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("Finish reading before peeking — or jump straight into the quiz!", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Vocab & Grammar Notes
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Text("KOREAN VOCAB & GRAMMAR NOTES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        vocab.forEach { v ->
                            Surface(
                                onClick = { onTapVocab(v.korean) },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    "${v.korean} • ${v.english}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
            Button(
                onClick = onStartQuiz,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .height(50.dp)
                    .testTag("story_start_quiz_button")
            ) {
                Icon(Icons.Filled.Quiz, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Start Quiz (${questionCount.coerceAtLeast(100)} Questions)")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoryQuizRunnerView(
    story: StoryEntity,
    allQuestions: List<StoryQuizQuestionEntity>,
    onBack: () -> Unit,
    onRecordAnswer: (questionId: String, correct: Boolean) -> Unit,
    onResetProgress: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<StoryQuizCategory?>(null) } // null = All 100
    var batchSize by remember { mutableIntStateOf(25) }
    var shuffleEnabled by remember { mutableStateOf(true) }
    var activeSession by remember { mutableStateOf<List<StoryQuizQuestionEntity>?>(null) }
    var sessionIndex by remember { mutableIntStateOf(0) }
    var selectedOption by remember { mutableStateOf<Int?>(null) }
    var answered by remember { mutableStateOf(false) }
    var sessionCorrect by remember { mutableIntStateOf(0) }
    val missedList = remember { mutableStateListOf<Pair<StoryQuizQuestionEntity, String>>() }
    var sessionFinished by remember { mutableStateOf(false) }

    fun launchQuizSession() {
        val pool = allQuestions.filter { selectedCategory == null || it.category == selectedCategory?.dbKey }
        // No-repeat tracking: prefer least-asked / unanswered questions first
        val prioritized = pool.sortedBy { it.timesAsked }
        val chosen = prioritized.take(batchSize.coerceAtMost(pool.size))
        activeSession = if (shuffleEnabled) chosen.shuffled() else chosen
        sessionIndex = 0
        selectedOption = null
        answered = false
        sessionCorrect = 0
        missedList.clear()
        sessionFinished = false
    }

    val totalAnsweredCount = allQuestions.count { it.timesAsked > 0 }
    val totalCorrectCount = allQuestions.count { it.timesCorrect > 0 }

    Column(modifier = modifier.fillMaxSize().testTag("story_quiz_runner")) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (activeSession != null) activeSession = null else onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("STORY QUIZ BANK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Text(story.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (activeSession == null) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Text("BANK PROGRESS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "$totalAnsweredCount / ${allQuestions.size} questions attempted • $totalCorrectCount answered right",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { if (allQuestions.isEmpty()) 0f else totalAnsweredCount.toFloat() / allQuestions.size.toFloat() },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp))
                        )
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = onResetProgress, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Repeat Tracker")
                        }
                    }
                }
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Text("FILTER CATEGORY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("All ${allQuestions.size}") }
                            )
                            StoryQuizCategory.entries.forEach { cat ->
                                val countInCat = allQuestions.count { it.category == cat.dbKey }
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text("${cat.label} ($countInCat)") }
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("BATCH SIZE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10, 25, 100).forEach { sz ->
                                FilterChip(
                                    selected = batchSize == sz,
                                    onClick = { batchSize = sz },
                                    label = { Text("$sz Qs") }
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Shuffle Questions", style = MaterialTheme.typography.titleSmall)
                            }
                            Switch(checked = shuffleEnabled, onCheckedChange = { shuffleEnabled = it })
                        }

                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { launchQuizSession() },
                            enabled = allQuestions.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("story_launch_quiz_button")
                        ) {
                            Text("Start Quiz Batch")
                        }
                    }
                }
            }
        } else if (sessionFinished) {
            val total = activeSession!!.size
            val pct = if (total == 0) 0 else (sessionCorrect * 100) / total
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Text("QUIZ SUMMARY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        Text("$pct% ($sessionCorrect / $total)", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            if (missedList.isEmpty()) "Flawless batch! Every answer was correct."
                            else "Review the ${missedList.size} missed question(s) below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { launchQuizSession() }, modifier = Modifier.weight(1f).height(48.dp)) {
                                Text("Next Batch")
                            }
                            OutlinedButton(onClick = { activeSession = null }, modifier = Modifier.weight(1f).height(48.dp)) {
                                Text("Filters")
                            }
                        }
                    }
                }
                if (missedList.isNotEmpty()) {
                    item {
                        Text("MISSED QUESTIONS (${missedList.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    items(missedList) { (q, pickedText) ->
                        val opts = remember(q.optionsJson) { StoryEngine.decodeOptions(q.optionsJson) }
                        val rightText = opts.getOrElse(q.correctOptionIndex) { "" }
                        HanjiCard(modifier = Modifier.fillMaxWidth()) {
                            Text(q.prompt, style = MaterialTheme.typography.titleSmall)
                            Text("Your answer: $pickedText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            Text("Correct: $rightText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                            Text(q.explanation, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            val session = activeSession!!
            val q = session[sessionIndex]
            val opts = remember(q.id, q.optionsJson) { StoryEngine.decodeOptions(q.optionsJson) }
            val catLabel = StoryQuizCategory.fromKey(q.category).label

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${catLabel.uppercase()} • Q ${sessionIndex + 1} / ${session.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text("Score: $sessionCorrect", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (sessionIndex + 1).toFloat() / session.size.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                    )
                }
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Text(q.prompt, style = MaterialTheme.typography.titleMedium)
                        if (q.koreanFocus.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)) {
                                Text(q.koreanFocus, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        opts.forEachIndexed { oIdx, optText ->
                            val isCorrect = oIdx == q.correctOptionIndex
                            val isPicked = selectedOption == oIdx
                            Surface(
                                onClick = {
                                    if (!answered) {
                                        selectedOption = oIdx
                                        answered = true
                                        onRecordAnswer(q.id, isCorrect)
                                        if (isCorrect) sessionCorrect++
                                        else missedList.add(q to optText)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = when {
                                    answered && isCorrect -> MaterialTheme.colorScheme.tertiaryContainer
                                    answered && isPicked && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth().testTag("story_quiz_opt_$oIdx")
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(optText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    if (answered && isCorrect) Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                    else if (answered && isPicked && !isCorrect) Icon(Icons.Filled.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                if (answered) {
                    item {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Text(q.explanation, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (sessionIndex < session.lastIndex) {
                                    sessionIndex++
                                    selectedOption = null
                                    answered = false
                                } else {
                                    sessionFinished = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("story_quiz_next_button")
                        ) {
                            Text(if (sessionIndex < session.lastIndex) "Next Question" else "See Score Summary")
                        }
                    }
                }
            }
        }
    }
}
