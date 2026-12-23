package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.core.CoverageStats
import com.example.data.core.FailureTag
import com.example.data.db.CoreWordEntity
import com.example.data.db.DramaClipEntity
import com.example.engine.core.LocalLiveDirector

/**
 * Phase B hub uniting:
 * 1) Visual Object Deck (Coil + local WebP, audio-first with NO English default)
 * 2) Audio-First Randomized Drama Puzzle + SAF `OpenDocumentTree` `manifest.json` importer
 * 3) Cross-Scene Word Concordance + Action (TPR) mode filtered by `learning` words
 * 4) Tone / Emotion Quiz wired into AI #3's dynamic section director
 */
@Composable
fun CoreGroundingLabScreen(
    coreWords: List<CoreWordEntity>,
    coverageStats: CoverageStats,
    dramaClips: List<DramaClipEntity>,
    directorSnapshot: LocalLiveDirector.DirectorSnapshot,
    audioOnlyMode: Boolean,
    importStatusMessage: String?,
    speechSpeed: Float,
    onBack: () -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onMarkCoreWordSeen: (String) -> Unit,
    onImportEpisodeFolder: (Uri) -> Unit,
    onToggleAudioOnlyMode: (Boolean) -> Unit,
    onDeleteEpisode: (String) -> Unit,
    onRecordPuzzleOutcome: (wordId: String, sessionId: String, isCorrect: Boolean, moves: Int, responseMs: Long) -> Unit,
    onRecordCoreAttempt: (wordId: String, mode: String, isCorrect: Boolean, tags: List<FailureTag>) -> Unit
) {
    val tabs = listOf("Object Deck", "Drama Puzzle", "Concordance & TPR", "Tone Quiz")
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedConcordanceWordId by remember { mutableStateOf<String?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onImportEpisodeFolder(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("core_grounding_lab_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "PHASE B • LOCAL IMMERSION",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text("Core Grounding Lab", style = MaterialTheme.typography.titleLarge)
            }
        }

        // Live Coverage Tracker + AI #3 Dynamic Section Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CoverageMiniPill(
                label = "Intro",
                value = "${coverageStats.introducedCount}/${coverageStats.totalWords}",
                modifier = Modifier.weight(1f)
            )
            CoverageMiniPill(
                label = "Drama",
                value = "${coverageStats.heardInDramaCount}/${coverageStats.totalWords}",
                modifier = Modifier.weight(1f)
            )
            CoverageMiniPill(
                label = "Mastered",
                value = "${coverageStats.masteredCount}/${coverageStats.totalWords}",
                modifier = Modifier.weight(1f)
            )
            CoverageMiniPill(
                label = "Section",
                value = "${directorSnapshot.completedInSection}/${directorSnapshot.sectionTargetLength}",
                modifier = Modifier.weight(1f)
            )
        }

        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 16.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label) }
                )
            }
        }

        when (selectedTab) {
            0 -> ObjectDeckTab(
                coreWords = coreWords,
                speechSpeed = speechSpeed,
                onSpeakKorean = onSpeakKorean,
                onMarkSeen = onMarkCoreWordSeen,
                onOpenConcordanceForWord = { word ->
                    selectedConcordanceWordId = word.id
                    selectedTab = 2
                }
            )
            1 -> AudioFirstPuzzleTab(
                dramaClips = dramaClips,
                audioOnlyMode = audioOnlyMode,
                importStatusMessage = importStatusMessage,
                onToggleAudioOnlyMode = onToggleAudioOnlyMode,
                onLaunchFolderImport = { folderPicker.launch(null) },
                onDeleteEpisode = onDeleteEpisode,
                onSpeakKorean = onSpeakKorean,
                speechSpeed = speechSpeed,
                onPuzzleEvent = onRecordPuzzleOutcome
            )
            2 -> ConcordanceAndTprTab(
                coreWords = coreWords,
                dramaClips = dramaClips,
                selectedWordId = selectedConcordanceWordId,
                audioOnlyMode = audioOnlyMode,
                speechSpeed = speechSpeed,
                onSelectWordId = { selectedConcordanceWordId = it },
                onSpeakKorean = onSpeakKorean,
                onRecordTprOutcome = { wordId, isCorrect, tags ->
                    onRecordCoreAttempt(wordId, "action_tpr", isCorrect, tags)
                }
            )
            else -> ToneEmotionQuizTab(
                dramaClips = dramaClips,
                audioOnlyMode = audioOnlyMode,
                speechSpeed = speechSpeed,
                directorReason = "${directorSnapshot.rollingAccuracyPercent}% rolling accuracy • ${directorSnapshot.lastActionReason}",
                onSpeakKorean = onSpeakKorean,
                onAnswerRecorded = { wordId, isCorrect, tags ->
                    onRecordCoreAttempt(wordId, "tone_quiz", isCorrect, tags)
                }
            )
        }
    }
}

@Composable
private fun CoverageMiniPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
