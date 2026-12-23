package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.core.CoreWordSeed
import com.example.data.core.DramaManifestParser
import com.example.data.core.FailureTag
import com.example.data.db.CoreWordEntity
import com.example.data.db.DramaClipEntity
import com.example.engine.core.CombinatorialEngine
import com.example.engine.core.ToneEmotionQuizEngine
import com.example.ui.components.AudioFirstDramaPlayer
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.HanjiCard
import java.io.File

/**
 * Tab 1: Visual Object Deck (Coil + local WebP images, audio-first with NO English text by default).
 */
@Composable
internal fun ObjectDeckTab(
    coreWords: List<CoreWordEntity>,
    speechSpeed: Float,
    onSpeakKorean: (String, Float) -> Unit,
    onMarkSeen: (String) -> Unit,
    onOpenConcordanceForWord: (CoreWordEntity) -> Unit
) {
    val context = LocalContext.current
    var showEnglishDefaultOff by remember { mutableStateOf(false) }
    var filterType by remember { mutableStateOf("all") }

    val filtered = remember(coreWords, filterType) {
        when (filterType) {
            CoreWordSeed.TYPE_OBJECT -> coreWords.filter { it.wordType == CoreWordSeed.TYPE_OBJECT }
            CoreWordSeed.TYPE_ACTION -> coreWords.filter { it.wordType == CoreWordSeed.TYPE_ACTION }
            "synthetic" -> coreWords.filter { it.syntheticNeeded }
            else -> coreWords
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Audio-first deck • tap card to hear",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AssistChip(
                    onClick = { showEnglishDefaultOff = !showEnglishDefaultOff },
                    leadingIcon = {
                        Icon(
                            imageVector = if (showEnglishDefaultOff) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = "Toggle English hints",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text(if (showEnglishDefaultOff) "EN On" else "EN Hidden") },
                    modifier = Modifier.testTag("deck_toggle_english")
                )
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val filters = listOf(
                    "all" to "All (${coreWords.size})",
                    CoreWordSeed.TYPE_OBJECT to "Objects",
                    CoreWordSeed.TYPE_ACTION to "Actions",
                    "synthetic" to "Synthetic Needed"
                )
                items(filters) { (key, label) ->
                    FilterChip(
                        selected = filterType == key,
                        onClick = { filterType = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { word ->
            val localWebp = remember(word.id) {
                File(context.filesDir, "object_images/${word.id}.webp").takeIf { it.exists() && it.length() > 0L }
            }
            var revealThisEnglish by remember(word.id) { mutableStateOf(false) }

            HanjiCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("core_word_card_${word.id}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Local WebP via Coil (zero broad perms), clean stylized badge when no WebP present
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (localWebp != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(localWebp)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = word.lemmaKo,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = word.lemmaKo.take(2),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${word.category.uppercase()} • ${word.masteryState.uppercase()}" +
                                if (word.syntheticNeeded) " • SYNTHETIC" else " • ${word.dramaClipsHeard} CLIPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = word.lemmaKo,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (showEnglishDefaultOff || revealThisEnglish) {
                            Text(
                                text = word.glossEn,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Tap 'Hint' for English",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            )
                        }
                    }

                    AudioPlayButton(
                        onClick = {
                            onMarkSeen(word.id)
                            onSpeakKorean(word.lemmaKo, speechSpeed)
                        }
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { revealThisEnglish = !revealThisEnglish },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (revealThisEnglish || showEnglishDefaultOff) "Hide EN" else "Hint")
                    }
                    OutlinedButton(
                        onClick = { onOpenConcordanceForWord(word) },
                        modifier = Modifier.weight(1.2f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Scenes (${word.dramaClipsHeard})")
                    }
                }
            }
        }
    }
}

/**
 * Tab 2: SAF `OpenDocumentTree` Episode Importer + Audio-First Randomized Drama Puzzle.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioFirstPuzzleTab(
    dramaClips: List<DramaClipEntity>,
    audioOnlyMode: Boolean,
    importStatusMessage: String?,
    onToggleAudioOnlyMode: (Boolean) -> Unit,
    onLaunchFolderImport: () -> Unit,
    onDeleteEpisode: (String) -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    speechSpeed: Float,
    onPuzzleEvent: (wordId: String, sessionId: String, isCorrect: Boolean, moves: Int, responseMs: Long) -> Unit
) {
    val puzzleOrder = remember(dramaClips) {
        ToneEmotionQuizEngine.randomizePuzzleClips(dramaClips)
    }
    var clipIndex by remember(puzzleOrder.size) { mutableIntStateOf(0) }
    val activeClip = puzzleOrder.getOrNull(clipIndex)

    val scramble = remember(activeClip?.clipId) {
        if (activeClip != null) ToneEmotionQuizEngine.buildTokenScrable(activeClip.transcriptKo) else emptyList()
    }
    val chosenTokens = remember(activeClip?.clipId) { mutableStateListOf<String>() }
    var isRevealed by remember(activeClip?.clipId) { mutableStateOf(false) }
    var movesCount by remember(activeClip?.clipId) { mutableIntStateOf(0) }
    var startedAtMs by remember(activeClip?.clipId) { mutableStateOf(System.currentTimeMillis()) }
    var lastScoreMsg by remember(activeClip?.clipId) { mutableStateOf<String?>(null) }

    val episodes = remember(dramaClips) { dramaClips.groupBy { it.episodeId } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("EPISODE MANIFEST IMPORTER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text("${dramaClips.size} clips • ${episodes.size} episodes", style = MaterialTheme.typography.titleMedium)
                    }
                    Button(
                        onClick = onLaunchFolderImport,
                        modifier = Modifier.height(48.dp).testTag("import_drama_folder_button")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Audio-Only Mode", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Skip video URIs to keep device storage lean.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = audioOnlyMode,
                        onCheckedChange = onToggleAudioOnlyMode,
                        modifier = Modifier.testTag("drama_audio_only_switch")
                    )
                }
                if (!importStatusMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = importStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (activeClip == null) {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("No Drama Clips Imported Yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Pick an episode folder containing manifest.json (audio/, optional video/) to launch randomized Audio-First puzzles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "PUZZLE ${clipIndex + 1} / ${puzzleOrder.size} • ${activeClip.episodeId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            "Moves: $movesCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))

                    AudioFirstDramaPlayer(
                        audioUri = activeClip.audioUri,
                        videoUri = activeClip.videoUri,
                        videoRevealed = isRevealed,
                        audioOnlyMode = audioOnlyMode || activeClip.audioOnly,
                        onFallbackTtsPlay = { onSpeakKorean(activeClip.transcriptKo, speechSpeed) }
                    )

                    Spacer(Modifier.height(12.dp))
                    Text("Rebuild what you heard:", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (chosenTokens.isEmpty()) "Tap Korean word chips below…" else chosenTokens.joinToString(" "),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        scramble.forEachIndexed { idx, token ->
                            val usedCount = chosenTokens.count { it == token }
                            val totalCount = scramble.count { it == token }
                            val disabled = usedCount >= totalCount
                            FilterChip(
                                selected = false,
                                enabled = !isRevealed && !disabled,
                                onClick = {
                                    chosenTokens.add(token)
                                    movesCount++
                                },
                                label = { Text(token) },
                                modifier = Modifier.testTag("puzzle_chip_$idx")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                chosenTokens.clear()
                                movesCount++
                            },
                            enabled = !isRevealed && chosenTokens.isNotEmpty(),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Clear") }

                        Button(
                            onClick = {
                                val expected = activeClip.transcriptKo.trim().replace(Regex("\\s+"), " ")
                                val actual = chosenTokens.joinToString(" ").trim()
                                val correct = actual == expected || actual.replace(" ", "") == expected.replace(" ", "")
                                val elapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
                                isRevealed = true
                                lastScoreMsg = if (correct) {
                                    "Spot on! Video & transcript unlocked."
                                } else {
                                    "Attempt logged — video & transcript unlocked so you can compare."
                                }
                                val primaryWordId = DramaManifestParser.decodeStringList(activeClip.wordIdsJson).firstOrNull().orEmpty()
                                onPuzzleEvent(primaryWordId, "puzzle_${activeClip.episodeId}", correct, movesCount, elapsed)
                            },
                            enabled = !isRevealed,
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("puzzle_submit_reveal_button")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Submit & Reveal")
                        }
                    }

                    if (isRevealed) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().testTag("drama_revealed_transcript")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    lastScoreMsg.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    activeClip.transcriptKo,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Tone: ${ToneEmotionQuizEngine.emotionDisplayLabel(activeClip.emotionLabel)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                clipIndex = (clipIndex + 1) % puzzleOrder.size
                                startedAtMs = System.currentTimeMillis()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Next Random Clip") }
                    }
                }
            }
        }

        if (episodes.isNotEmpty()) {
            item {
                Text("IMPORTED EPISODES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
            items(episodes.entries.toList(), key = { it.key }) { (epId, list) ->
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(epId, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${list.size} clips • ${if (list.all { it.audioOnly }) "Audio-only" else "Audio + Video"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteEpisode(epId) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete episode $epId")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tab 3: Cross-Scene Word Concordance + Action (TPR) mode filtered by `learning` words.
 */
@Composable
internal fun ConcordanceAndTprTab(
    coreWords: List<CoreWordEntity>,
    dramaClips: List<DramaClipEntity>,
    selectedWordId: String?,
    audioOnlyMode: Boolean,
    speechSpeed: Float,
    onSelectWordId: (String) -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onRecordTprOutcome: (wordId: String, isCorrect: Boolean, tags: List<FailureTag>) -> Unit
) {
    val activeWord = coreWords.firstOrNull { it.id == selectedWordId } ?: coreWords.firstOrNull()
    val matchingClips = remember(activeWord?.id, dramaClips) {
        if (activeWord == null) emptyList()
        else dramaClips.filter { clip ->
            val wids = DramaManifestParser.decodeStringList(clip.wordIdsJson)
            activeWord.id in wids || (activeWord.lemmaKo.isNotBlank() && clip.transcriptKo.contains(activeWord.lemmaKo))
        }
    }

    val learningWords = remember(coreWords) {
        coreWords.filter { it.masteryState == CoreWordSeed.STATE_LEARNING }
    }
    val tprPool = remember(learningWords, coreWords) {
        if (learningWords.isNotEmpty()) learningWords else coreWords.take(8)
    }
    var tprIdx by remember(tprPool.size) { mutableIntStateOf(0) }
    val tprWord = tprPool.getOrNull(tprIdx)
    val tprPrompt = remember(tprWord?.id, coreWords.size) {
        if (tprWord != null) CombinatorialEngine.generateSyntheticFallback(tprWord, coreWords) else null
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (learningWords.isNotEmpty()) "ACTION (TPR) • LEARNING WORDS (${learningWords.size})"
                    else "ACTION (TPR) • STARTER PREVIEW",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.height(6.dp))
                if (tprPrompt != null && tprWord != null) {
                    Text(
                        text = tprPrompt.koreanTarget,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = tprPrompt.englishPrompt,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tprPrompt.particleHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioPlayButton(
                            onClick = { onSpeakKorean(tprPrompt.koreanTarget, speechSpeed) },
                            label = "Hear"
                        )
                        Button(
                            onClick = {
                                onRecordTprOutcome(tprWord.id, true, emptyList())
                                tprIdx = (tprIdx + 1) % tprPool.size
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Did It") }
                        OutlinedButton(
                            onClick = {
                                onRecordTprOutcome(tprWord.id, false, listOf(FailureTag.WRONG_NOUN))
                                tprIdx = (tprIdx + 1) % tprPool.size
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Repeat") }
                    }
                }
            }
        }

        item {
            Text("CROSS-SCENE CONCORDANCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(coreWords.take(40), key = { it.id }) { word ->
                    FilterChip(
                        selected = activeWord?.id == word.id,
                        onClick = { onSelectWordId(word.id) },
                        label = { Text("${word.lemmaKo} (${word.dramaClipsHeard})") }
                    )
                }
            }
        }

        if (matchingClips.isEmpty()) {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No drama scenes linked to '${activeWord?.lemmaKo.orEmpty()}' yet.",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Import an episode folder with matching word_ids[] in manifest.json — until then, synthetic fallback drills cover this word.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(matchingClips, key = { it.clipId }) { clip ->
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${clip.episodeId} • ${ToneEmotionQuizEngine.emotionDisplayLabel(clip.emotionLabel)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(clip.transcriptKo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    AudioFirstDramaPlayer(
                        audioUri = clip.audioUri,
                        videoUri = clip.videoUri,
                        videoRevealed = true,
                        audioOnlyMode = audioOnlyMode || clip.audioOnly,
                        onFallbackTtsPlay = { onSpeakKorean(clip.transcriptKo, speechSpeed) }
                    )
                }
            }
        }
    }
}

/**
 * Tab 4: Tone / Emotion Quiz wired directly into AI #3 (`LocalLiveDirector`).
 */
@Composable
internal fun ToneEmotionQuizTab(
    dramaClips: List<DramaClipEntity>,
    audioOnlyMode: Boolean,
    speechSpeed: Float,
    directorReason: String,
    onSpeakKorean: (String, Float) -> Unit,
    onAnswerRecorded: (wordId: String, isCorrect: Boolean, tags: List<FailureTag>) -> Unit
) {
    val questions = remember(dramaClips) { ToneEmotionQuizEngine.buildEmotionQuestions(dramaClips) }
    var qIndex by remember(questions.size) { mutableIntStateOf(0) }
    val q = questions.getOrNull(qIndex)
    var picked by remember(q?.id) { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(directorReason, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (q != null) {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (q.isFromDramaClip) "DRAMA TONE QUIZ ${qIndex + 1}/${questions.size}"
                        else "STARTER TONE QUIZ ${qIndex + 1}/${questions.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.height(8.dp))

                    if (q.isFromDramaClip) {
                        AudioFirstDramaPlayer(
                            audioUri = q.audioUri,
                            videoUri = q.videoUri,
                            videoRevealed = picked != null,
                            audioOnlyMode = audioOnlyMode,
                            onFallbackTtsPlay = { onSpeakKorean(q.koreanLine, speechSpeed) }
                        )
                    } else {
                        AudioPlayButton(
                            onClick = { onSpeakKorean(q.koreanLine, speechSpeed) },
                            label = "Listen to Line"
                        )
                    }

                    if (picked != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            q.koreanLine,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("What tone/emotion fits best?", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))

                    q.options.forEach { option ->
                        val isCorrect = option == q.correctEmotion
                        val isSelected = picked == option
                        Surface(
                            onClick = {
                                if (picked == null) {
                                    picked = option
                                    val targetWid = q.wordIds.firstOrNull() ?: "verb_speak"
                                    val tags = if (isCorrect) emptyList() else listOf(FailureTag.VOWEL_MISHEARD)
                                    onAnswerRecorded(targetWid, isCorrect, tags)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                picked != null && isCorrect -> MaterialTheme.colorScheme.tertiaryContainer
                                isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("tone_option_$option")
                        ) {
                            Text(
                                text = ToneEmotionQuizEngine.emotionDisplayLabel(option),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    if (picked != null) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                picked = null
                                qIndex = (qIndex + 1) % questions.size
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Next Line") }
                    }
                }
            }
        }
    }
}
