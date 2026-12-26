package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.core.CoverageStats
import com.example.data.db.FailureProfileEntity
import com.example.engine.CoachInsightResult

private data class ImageLearnCardData(
    val id: String,
    val drawableRes: Int,
    val altDescription: String,
    val hangul: String,
    val romanization: String,
    val meaning: String,
    val categoryLabel: String
)

private val bundledImageCards = listOf(
    ImageLearnCardData(
        id = "img_cafe",
        drawableRes = R.drawable.img_learn_cafe_objects_1798223101284,
        altDescription = "Minimalist desk with open notebook, fountain pen, coffee cup, and book",
        hangul = "책과 커피",
        romanization = "chaek-gwa keo-pi",
        meaning = "Book & coffee • Desk study essentials",
        categoryLabel = "DESK & CAFE"
    ),
    ImageLearnCardData(
        id = "img_kitchen",
        drawableRes = R.drawable.img_learn_kitchen_home_1798223101273,
        altDescription = "Minimalist table with ceramic rice bowl, chopsticks, chair, and glowing teal lamp",
        hangul = "밥과 의자",
        romanization = "bap-gwa ui-ja",
        meaning = "Rice & chair • Home & kitchen",
        categoryLabel = "HOME & KITCHEN"
    ),
    ImageLearnCardData(
        id = "img_transit",
        drawableRes = R.drawable.img_learn_city_transit_1798223101767,
        altDescription = "Seoul evening subway silhouette with umbrella, headphones, and map phone",
        hangul = "지하철과 우산",
        romanization = "ji-ha-cheol-gwa u-san",
        meaning = "Subway & umbrella • City transit",
        categoryLabel = "TRANSIT"
    ),
    ImageLearnCardData(
        id = "img_hangul",
        drawableRes = R.drawable.img_learn_hangul_strokes_1798223103349,
        altDescription = "Minimalist glowing geometric Hangul-inspired calligraphy strokes on dark slate",
        hangul = "한글 소리",
        romanization = "han-geul so-ri",
        meaning = "Hangul sounds • Stroke association",
        categoryLabel = "HANGUL VISUALS"
    )
)

/**
 * Tab 3 — Visual & Image Learning Hub (minimalist dark-first).
 * Hosts crisp bundled visual flashcards (every card has alt text, Hangul, romanization,
 * English meaning, and tap-to-pronounce TTS), live animated mastery ring, the newly wired
 * Coach & Weak Spots card (exposing FailureProfiles + PrivacyGate AI Coach), and a clean
 * 2-column grid of all Korean practice labs (≤ 2 taps to everything).
 */
@Composable
fun LearnHubScreen(
    coverageStats: CoverageStats,
    dueSrsCount: Int,
    streakDays: Int,
    failureProfiles: List<FailureProfileEntity>,
    coachInsight: CoachInsightResult?,
    onSpeakKorean: (String) -> Unit,
    onRequestCoachInsight: () -> Unit,
    onOpenCoreGroundingLab: () -> Unit,
    onOpenCurriculum: () -> Unit,
    onOpenStoryMode: () -> Unit,
    onOpenDramaSnippets: () -> Unit,
    onOpenSpeak: () -> Unit,
    onOpenTranslator: () -> Unit,
    onOpenRead: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onOpenHandwriting: () -> Unit,
    onOpenCommandChallenges: () -> Unit,
    onOpenReviewQueue: () -> Unit,
    onOpenImmersionHub: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val masteryFraction = if (coverageStats.totalWords > 0) {
        coverageStats.masteredCount.toFloat() / coverageStats.totalWords.toFloat()
    } else 0f
    val animMastery by animateFloatAsState(
        targetValue = masteryFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 480),
        label = "mastery_ring"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("learn_hub_screen"),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimal header
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("VISUAL & PRACTICE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text("Learn", style = MaterialTheme.typography.displayMedium)
            }
        }

        // Animated Mastery Ring Summary Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clickable(onClick = onOpenCoreGroundingLab)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val primary = MaterialTheme.colorScheme.primary
                    val track = MaterialTheme.colorScheme.surfaceVariant
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                        Canvas(modifier = Modifier.size(64.dp)) {
                            drawArc(
                                color = track,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = primary,
                                startAngle = -90f,
                                sweepAngle = 360f * animMastery,
                                useCenter = false,
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "${(masteryFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("150-Word Core Mastery", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            "${coverageStats.introducedCount} introduced • ${coverageStats.masteredCount} mastered • $dueSrsCount SRS due",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "${streakDays}d streak • Tap to open Object Deck",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Image Learning Visual Flashcards (bundled Coil assets — zero broken URLs)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "IMAGE LEARNING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(bundledImageCards, key = { it.id }) { card ->
                        ImageLearnFlashcard(
                            card = card,
                            onTapPronounce = { onSpeakKorean(card.hangul) }
                        )
                    }
                }
            }
        }

        // Newly wired Coach & Weak Spots card (exposes FailureProfiles + PrivacyGate AI Coach)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("learn_coach_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text("Coach & Weak Spots (Privacy-Gated)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    if (failureProfiles.isEmpty()) {
                        Text(
                            "No recurring error tags logged yet. Practice Object Deck, Drama Puzzle, or Action Drills to build your offline profile.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val tagTotals = listOf(
                            "wrong_noun" to failureProfiles.sumOf { it.wrongNounCount },
                            "wrong_particle" to failureProfiles.sumOf { it.wrongParticleCount },
                            "word_order" to failureProfiles.sumOf { it.wordOrderCount },
                            "vowel_misheard" to failureProfiles.sumOf { it.vowelMisheardCount },
                            "hesitation" to failureProfiles.sumOf { it.hesitationCount },
                            "backspace_spike" to failureProfiles.sumOf { it.backspaceSpikeCount }
                        ).filter { it.second > 0 }.sortedByDescending { it.second }.take(3)
                        val summary = if (tagTotals.isEmpty()) {
                            "${failureProfiles.size} word profile(s) tracked."
                        } else {
                            "Top patterns: " + tagTotals.joinToString(" • ") { "${it.first} (${it.second})" }
                        }
                        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (coachInsight != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (if (coachInsight.focusTag.isNotBlank()) "[${coachInsight.focusTag}] " else "") + coachInsight.tip,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Button(
                        onClick = onRequestCoachInsight,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("request_coach_insight_button")
                    ) {
                        Text("Generate Metrics-Only Coach Insight")
                    }
                }
            }
        }

        // Clean 2-column Studio Grid (replaces old 12-chip scroll strip)
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("PRACTICE STUDIOS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                StudioGridRow(
                    left = StudioTileData(Icons.Rounded.AutoAwesome, "Object Deck", "150 core words & puzzle", onOpenCoreGroundingLab, "learn_tile_core"),
                    right = StudioTileData(Icons.Rounded.School, "Curriculum", "Structured sectors", onOpenCurriculum, "learn_tile_curriculum")
                )
                StudioGridRow(
                    left = StudioTileData(Icons.Rounded.Movie, "Drama Lab", ".srt & tone tags", onOpenDramaSnippets, "learn_tile_drama"),
                    right = StudioTileData(Icons.Rounded.AutoStories, "Story Mode", "AI twist + 100 quiz", onOpenStoryMode, "learn_tile_story")
                )
                StudioGridRow(
                    left = StudioTileData(Icons.Rounded.GraphicEq, "Speak", "On-device STT drills", onOpenSpeak, "learn_tile_speak"),
                    right = StudioTileData(Icons.Rounded.Translate, "Translator", "Offline + AI modes", onOpenTranslator, "learn_tile_translate")
                )
                StudioGridRow(
                    left = StudioTileData(Icons.Rounded.MenuBook, "Reading Lab", "Stories & quizzes", onOpenRead, "learn_tile_read"),
                    right = StudioTileData(Icons.Rounded.Replay, "Review Queue", "$dueSrsCount due today", onOpenReviewQueue, "learn_tile_srs")
                )
                StudioGridRow(
                    left = StudioTileData(Icons.Rounded.Keyboard, "Hangul Keyboard", "2-Set Jamo lab", onOpenKeyboard, "learn_tile_keyboard"),
                    right = StudioTileData(Icons.Rounded.Draw, "Handwriting", "Stroke order + ink", onOpenHandwriting, "learn_tile_handwriting")
                )
                StudioGridRow(
                    left = StudioTileData(Icons.Rounded.RecordVoiceOver, "Action Drills", "Say commands in KO", onOpenCommandChallenges, "learn_tile_commands"),
                    right = StudioTileData(Icons.Rounded.MenuBook, "Dictionary", "Offline search", { onOpenImmersionHub(3) }, "learn_tile_dict")
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ImageLearnFlashcard(
    card: ImageLearnCardData,
    onTapPronounce: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(id = card.drawableRes)
    } else null

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(236.dp)
            .clickable(onClick = onTapPronounce)
            .testTag("image_learn_card_${card.id}")
    ) {
        Column {
            AsyncImage(
                model = card.drawableRes,
                contentDescription = card.altDescription,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            )
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(card.categoryLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = "Pronounce ${card.hangul}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(card.hangul, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text(card.romanization, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(card.meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private data class StudioTileData(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit,
    val testTag: String
)

@Composable
private fun StudioGridRow(left: StudioTileData, right: StudioTileData) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StudioGridTile(left, Modifier.weight(1f))
        StudioGridTile(right, Modifier.weight(1f))
    }
}

@Composable
private fun StudioGridTile(data: StudioTileData, modifier: Modifier = Modifier) {
    Surface(
        onClick = data.onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag(data.testTag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = data.icon,
                contentDescription = data.title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(data.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(data.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
