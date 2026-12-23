package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.DramaSnippetEntity
import com.example.engine.DramaNuanceResult
import com.example.engine.KoreanGrammarEngine
import com.example.engine.SrtParser
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.DictionaryGlossSheet
import com.example.ui.components.GradingSourceBadge
import com.example.ui.components.HanjiCard

/**
 * Lightweight Drama Snippet & .srt Lab — designed for quick study without heavy video storage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DramaSnippetScreen(
    snippets: List<DramaSnippetEntity>,
    showRomanization: Boolean,
    speechSpeed: Float,
    nuanceResult: DramaNuanceResult?,
    isAiLoading: Boolean,
    hasApiKey: Boolean,
    onBack: () -> Unit,
    onSaveSnippet: (title: String, sourceType: String, rawContent: String, cueCount: Int) -> Unit,
    onSetArchived: (id: String, archived: Boolean) -> Unit,
    onDeleteSnippet: (id: String) -> Unit,
    onClearArchived: () -> Unit,
    onCheckNuance: (line: String, contextLines: String) -> Unit,
    onClearNuance: () -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onBookmarkToSrs: (itemId: String, korean: String, english: String, category: String, hint: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedSnippetId by remember { mutableStateOf<String?>(null) }
    val selectedSnippet = remember(snippets, selectedSnippetId) { snippets.firstOrNull { it.id == selectedSnippetId } }
    var showArchived by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteTitle by remember { mutableStateOf("") }
    var pasteBody by remember { mutableStateOf("") }
    var glossWord by remember { mutableStateOf<String?>(null) }

    val srtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                val parsed = SrtParser.parseSrt(content)
                if (parsed.cues.isNotEmpty()) {
                    val fileName = resolveSubtitleName(context, uri).substringBeforeLast('.').ifBlank { "Drama .srt" }
                    onSaveSnippet(fileName, "srt", content, parsed.cues.size)
                    Toast.makeText(
                        context,
                        "Imported ${parsed.cues.size} cues" + if (parsed.malformedBlocksSkipped > 0) " (${parsed.malformedBlocksSkipped} skipped)" else "",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(context, "No valid .srt subtitle cues found.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (selectedSnippet == null) {
        val visible = remember(snippets, showArchived) {
            if (showArchived) snippets else snippets.filterNot { it.archived }
        }
        val archivedCount = remember(snippets) { snippets.count { it.archived } }

        Column(
            modifier = modifier
                .fillMaxSize()
                .testTag("drama_snippet_screen")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("ZERO VIDEO STORAGE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Text("Drama Snippet Lab", style = MaterialTheme.typography.titleLarge)
                }
                if (archivedCount > 0) {
                    IconButton(
                        onClick = onClearArchived,
                        modifier = Modifier.testTag("clear_archived_snippets_button")
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = "Clear archived snippets")
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Capture memorable 2–10 line K-drama moments or import an .srt file, bookmark only the best 1–2 phrases to SRS, then archive the rest.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { srtPicker.launch(arrayOf("*/*")) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("import_srt_button")
                            ) {
                                Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import .srt")
                            }
                            OutlinedButton(
                                onClick = {
                                    pasteTitle = ""
                                    pasteBody = ""
                                    showPasteDialog = true
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("paste_drama_snippet_button")
                            ) {
                                Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Paste Lines")
                            }
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showArchived,
                            onClick = { showArchived = false },
                            label = { Text("Active (${snippets.count { !it.archived }})") }
                        )
                        FilterChip(
                            selected = showArchived,
                            onClick = { showArchived = true },
                            label = { Text("All incl. Archived ($archivedCount)") }
                        )
                    }
                }

                if (visible.isEmpty()) {
                    item {
                        HanjiCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Movie,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text("No active snippets", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Import an .srt file or paste a short 2–10 line Korean dialogue to inspect politeness tags and bookmark key phrases.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(visible, key = { it.id }) { snippet ->
                        HanjiCard(
                            modifier = Modifier.fillMaxWidth().testTag("drama_snippet_${snippet.id}"),
                            onClick = {
                                onClearNuance()
                                selectedSnippetId = snippet.id
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (snippet.sourceType == "srt") ".SRT SUBTITLES" else "PASTED DIALOGUE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(snippet.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${snippet.cueCount} lines" + if (snippet.archived) " • Archived" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onSetArchived(snippet.id, !snippet.archived) }) {
                                    Icon(
                                        if (snippet.archived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                        contentDescription = if (snippet.archived) "Restore snippet" else "Archive snippet"
                                    )
                                }
                                IconButton(onClick = { onDeleteSnippet(snippet.id) }) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete snippet",
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Detail Triage View for a single snippet
        val cues = remember(selectedSnippet.id, selectedSnippet.rawContent) {
            if (selectedSnippet.sourceType == "srt") SrtParser.parseSrt(selectedSnippet.rawContent).cues
            else SrtParser.parseDialogueSnippet(selectedSnippet.rawContent, maxLines = 10)
        }
        val contextJoined = remember(cues) { cues.take(8).joinToString(" / ") { it.text } }

        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    onClearNuance()
                    selectedSnippetId = null
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to snippets")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(selectedSnippet.sourceType.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Text(selectedSnippet.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
                IconButton(onClick = {
                    onSetArchived(selectedSnippet.id, true)
                    onClearNuance()
                    selectedSnippetId = null
                    Toast.makeText(context, "Archived snippet", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Filled.Archive, contentDescription = "Archive snippet")
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isAiLoading) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Analyzing drama nuance...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (nuanceResult != null) {
                    item {
                        HanjiCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("NUANCE & SUBTEXT CHECK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                GradingSourceBadge(source = nuanceResult.source)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("\"${nuanceResult.line}\"", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text("Tone: ${nuanceResult.speechLevel}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("Implied Emotion: ${nuanceResult.impliedEmotion}", style = MaterialTheme.typography.bodySmall)
                            Text("Meaning: ${nuanceResult.literalGloss}", style = MaterialTheme.typography.bodySmall)
                            Text("Notes: ${nuanceResult.grammarAndSlangNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                items(cues, key = { "${it.index}_${it.text.hashCode()}" }) { cue ->
                    val speechTag = remember(cue.text) { KoreanGrammarEngine.detectSpeechLevel(cue.text) }
                    val tokens = remember(cue.text) { KoreanGrammarEngine.tokenizeKoreanWords(cue.text) }

                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!cue.speaker.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            cue.speaker,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (cue.timestampLabel.isNotBlank()) {
                                    Text(cue.timestampLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = when (speechTag) {
                                        KoreanGrammarEngine.SpeechLevelTag.BANMAL -> MaterialTheme.colorScheme.secondaryContainer
                                        KoreanGrammarEngine.SpeechLevelTag.POLITE -> MaterialTheme.colorScheme.tertiaryContainer
                                        KoreanGrammarEngine.SpeechLevelTag.FORMAL -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Text(
                                        speechTag.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            AudioPlayButton(
                                onClick = { onSpeakKorean(cue.text, speechSpeed) },
                                speed = speechSpeed
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            tokens.forEach { token ->
                                Surface(
                                    onClick = { glossWord = token },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        token,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onBookmarkToSrs(
                                        "drama_${cue.text.hashCode()}",
                                        cue.text,
                                        "Bookmarked from ${selectedSnippet.title}",
                                        "drama",
                                        "${speechTag.label} (${speechTag.endingHint})"
                                    )
                                    Toast.makeText(context, "Bookmarked to SRS Queue!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Bookmark Line")
                            }
                            OutlinedButton(
                                onClick = { onCheckNuance(cue.text, contextJoined) },
                                enabled = !isAiLoading,
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (hasApiKey) "Nuance Check" else "Tone & Gloss")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste Korean Drama Snippet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pasteTitle,
                        onValueChange = { pasteTitle = it },
                        label = { Text("Snippet title (e.g., Ep 3 Cafe Scene)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pasteBody,
                        onValueChange = { pasteBody = it },
                        placeholder = { Text("Paste 2–10 Korean lines (optional speaker prefix like 민수:)...") },
                        minLines = 4,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = SrtParser.parseDialogueSnippet(pasteBody, maxLines = 10)
                    if (parsed.isNotEmpty()) {
                        onSaveSnippet(
                            pasteTitle.ifBlank { "Drama Snippet" },
                            "paste",
                            pasteBody,
                            parsed.size
                        )
                        showPasteDialog = false
                    } else {
                        Toast.makeText(context, "Paste at least 1 Korean dialogue line.", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Save Snippet") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") }
            }
        )
    }

    glossWord?.let { word ->
        DictionaryGlossSheet(
            rawWord = word,
            showRomanization = showRomanization,
            onDismiss = { glossWord = null },
            onSpeak = onSpeakKorean,
            onBookmarkToSrs = { ko, en ->
                onBookmarkToSrs("dict_${ko.hashCode()}", ko, en, "drama", "Saved from Drama Snippet Lab")
                Toast.makeText(context, "Saved \"$ko\" to SRS Queue!", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

private fun resolveSubtitleName(context: android.content.Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull().orEmpty()
}
