package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.curriculum.ImmersionRepository
import com.example.data.curriculum.OfflineDictionary
import com.example.engine.KoreanGrammarEngine
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.HanjiCard
import kotlin.random.Random

/**
 * Offline-first Immersion & Practice Hub combining:
 * 1) Korean YouTube Search Phrases (copy, listen, launch YouTube search intent)
 * 2) Minimal Pairs & Liaison Ear Trainer
 * 3) Number & Time Practice Lab (Native vs Sino Korean)
 * 4) Searchable Bundled Offline Korean Dictionary + Live Conjugator
 */
@Composable
fun ImmersionHubScreen(
    initialTab: Int = 0,
    showRomanization: Boolean,
    speechSpeed: Float,
    onBack: () -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onOpenSongStudio: () -> Unit = {},
    onOpenDramaSnippets: () -> Unit = {},
    onOpenCoreGroundingLab: () -> Unit = {}
) {
    val tabs = listOf("YouTube", "Ear Drills", "Numbers", "Dictionary")
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("immersion_hub_screen")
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
            Column {
                Text("OFFLINE IMMERSION LAB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Text("Break-Time Korean Tools", style = MaterialTheme.typography.titleLarge)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenSongStudio,
                modifier = Modifier.weight(1f).height(48.dp).testTag("hub_open_song_studio")
            ) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Song Studio")
            }
            OutlinedButton(
                onClick = onOpenDramaSnippets,
                modifier = Modifier.weight(1f).height(48.dp).testTag("hub_open_drama_lab")
            ) {
                Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Drama .srt Lab")
            }
        }
        OutlinedButton(
            onClick = onOpenCoreGroundingLab,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .height(48.dp)
                .testTag("hub_open_core_grounding_lab")
        ) {
            Text("Core Grounding Lab (150 Words • Audio-First Puzzle)")
        }

        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 16.dp) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title) }
                )
            }
        }

        when (selectedTab) {
            0 -> YouTubePhrasesTab(showRomanization, speechSpeed, onSpeakKorean)
            1 -> MinimalPairsTab(speechSpeed, onSpeakKorean)
            2 -> NumbersTimeLabTab(speechSpeed, onSpeakKorean)
            else -> OfflineDictionaryTab(showRomanization, speechSpeed, onSpeakKorean)
        }
    }
}

@Composable
private fun YouTubePhrasesTab(
    showRomanization: Boolean,
    speechSpeed: Float,
    onSpeakKorean: (String, Float) -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf("All") }
    val filtered = remember(selectedCategory) {
        if (selectedCategory == "All") ImmersionRepository.youtubePhrases
        else ImmersionRepository.youtubePhrases.filter { it.category == selectedCategory }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "Paste or launch these Korean search phrases on YouTube during breaks to immerse your ear in natural Korean!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ImmersionRepository.youtubeCategories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
        }
        items(filtered, key = { it.id }) { phrase ->
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${phrase.category} • ${phrase.level}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    AudioPlayButton(onClick = { onSpeakKorean(phrase.koreanQuery, speechSpeed) })
                }
                Text(
                    phrase.koreanQuery,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                if (showRomanization) {
                    Text(phrase.romanization, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
                Text(phrase.englishMeaning, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(phrase.tip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Korean YouTube query", phrase.koreanQuery))
                            Toast.makeText(context, "Copied: ${phrase.koreanQuery}", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = {
                            val uri = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(phrase.koreanQuery)}")
                            val intent = Intent(Intent.ACTION_VIEW, uri)
                            runCatching { context.startActivity(intent) }.onFailure {
                                Toast.makeText(context, "No browser/YouTube app available.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1.3f).height(46.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Search YouTube")
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalPairsTab(
    speechSpeed: Float,
    onSpeakKorean: (String, Float) -> Unit
) {
    var activeDrillIdx by remember { mutableIntStateOf(0) }
    val drill = ImmersionRepository.minimalPairs[activeDrillIdx]
    val options = remember(drill.id) {
        buildList {
            add(drill.optionA to drill.meaningA)
            add(drill.optionB to drill.meaningB)
            if (drill.optionC != null && drill.meaningC != null) add(drill.optionC to drill.meaningC)
        }
    }
    var targetPair by remember(drill.id) { mutableStateOf(options.random()) }
    var picked by remember(drill.id) { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ImmersionRepository.minimalPairs.indices.toList()) { i ->
                    val item = ImmersionRepository.minimalPairs[i]
                    FilterChip(
                        selected = activeDrillIdx == i,
                        onClick = { activeDrillIdx = i },
                        label = { Text(item.contrastTag) }
                    )
                }
            }
        }
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text(drill.title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(drill.tip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioPlayButton(
                        onClick = { onSpeakKorean(targetPair.first, speechSpeed) },
                        label = "Play Mystery Word"
                    )
                    AudioPlayButton(
                        onClick = { onSpeakKorean(targetPair.first, 0.7f) },
                        speed = 0.7f,
                        label = "0.7x",
                        isSecondary = true
                    )
                }
                Spacer(Modifier.height(12.dp))
                options.forEach { (ko, en) ->
                    val selected = picked == ko
                    val isRight = ko == targetPair.first
                    Surface(
                        onClick = { picked = ko; onSpeakKorean(ko, speechSpeed) },
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            picked != null && isRight -> MaterialTheme.colorScheme.tertiaryContainer
                            selected && !isRight -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(ko, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text(en, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (picked != null) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            targetPair = options.random()
                            picked = null
                            onSpeakKorean(targetPair.first, speechSpeed)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("Replay New Mystery Word") }
                }
            }
        }
    }
}

@Composable
private fun NumbersTimeLabTab(
    speechSpeed: Float,
    onSpeakKorean: (String, Float) -> Unit
) {
    val nativeNums = listOf("", "한", "두", "세", "네", "다섯", "여섯", "일곱", "여덟", "아홉", "열", "열한", "열두")
    val sinoNums = listOf("", "일", "이", "삼", "사", "오", "육", "칠", "팔", "구", "십")
    fun sinoToKo(n: Int): String {
        if (n == 0) return "영"
        if (n <= 10) return sinoNums[n]
        val tens = n / 10
        val ones = n % 10
        val tStr = if (tens == 1) "십" else "${sinoNums[tens]}십"
        return tStr + sinoNums[ones]
    }

    var hour by remember { mutableIntStateOf(Random.nextInt(1, 13)) }
    var minute by remember { mutableIntStateOf(listOf(0, 5, 10, 15, 20, 30, 45).random()) }
    var wonPrice by remember { mutableIntStateOf(listOf(1500, 3500, 4500, 6000, 8500, 12000).random()) }

    val timeKo = "${nativeNums[hour]} 시" + if (minute > 0) " ${sinoToKo(minute)} 분" else ""
    val priceKo = when (wonPrice) {
        1500 -> "천오백 원"
        3500 -> "삼천오백 원"
        4500 -> "사천오백 원"
        6000 -> "육천 원"
        8500 -> "팔천오백 원"
        else -> "만 이천 원"
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text("CLOCK DRILL • NATIVE HOUR + SINO MINUTE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "%d:%02d".format(hour, minute),
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(timeKo, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioPlayButton(onClick = { onSpeakKorean(timeKo, speechSpeed) }, label = "Hear Time")
                    OutlinedButton(onClick = {
                        hour = Random.nextInt(1, 13)
                        minute = listOf(0, 5, 10, 15, 20, 30, 45, 50).random()
                    }) { Text("New Time") }
                }
            }
        }
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text("PRICE DRILL • SINO-KOREAN WON (₩)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(6.dp))
                Text("₩%,d".format(wonPrice), fontSize = 38.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                Text(priceKo, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioPlayButton(onClick = { onSpeakKorean(priceKo, speechSpeed) }, label = "Hear Price")
                    OutlinedButton(onClick = {
                        wonPrice = listOf(1500, 3500, 4500, 6000, 8500, 12000).random()
                    }) { Text("New Price") }
                }
            }
        }
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text("NATIVE COUNTERS CHEATSHEET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(6.dp))
                Text("• 한 잔 = 1 cup   • 두 개 = 2 items   • 세 명 = 3 people\n• 네 병 = 4 bottles   • 다섯 시 = 5 o'clock", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun OfflineDictionaryTab(
    showRomanization: Boolean,
    speechSpeed: Float,
    onSpeakKorean: (String, Float) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    val results = remember(query, category) { OfflineDictionary.search(query, category) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search ${OfflineDictionary.entries.size} offline words (EN or KO)...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(OfflineDictionary.categories) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) }
                    )
                }
            }
        }
        items(results, key = { it.korean + it.english }) { word ->
            val conj = remember(word.korean) {
                if (word.isVerb) KoreanGrammarEngine.conjugate(word.korean) else null
            }
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(word.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text(word.korean, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                        if (showRomanization) {
                            Text(word.romanization, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        Text(word.english, style = MaterialTheme.typography.bodyMedium)
                    }
                    AudioPlayButton(onClick = { onSpeakKorean(word.korean, speechSpeed) })
                }
                if (conj != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Polite: ${conj.polite}  •  Formal: ${conj.formal}  •  Request: ${conj.imperativePolite}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (word.exampleKo.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Ex: ${word.exampleKo} (${word.exampleEn})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
