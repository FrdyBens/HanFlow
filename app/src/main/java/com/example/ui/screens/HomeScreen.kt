package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.curriculum.CurriculumRepository
import com.example.data.curriculum.Lesson
import com.example.data.curriculum.Sector
import com.example.data.db.LessonProgressEntity
import com.example.data.db.SectorExamEntity
import com.example.ui.components.HanjiCard
import com.example.ui.components.PillStat
import com.example.ui.components.SectionHeader
import com.example.ui.viewmodel.HanFlowDashboardState

@Composable
fun HomeScreen(
    state: HanFlowDashboardState,
    onOpenLesson: (String) -> Unit,
    onOpenSectorExam: (Int) -> Unit,
    onOpenReviewQueue: () -> Unit,
    onOpenKeyboardLab: () -> Unit,
    onOpenHandwritingLab: () -> Unit,
    onOpenCommandChallenges: () -> Unit,
    onOpenImmersionHub: (Int) -> Unit,
    onOpenSongStudio: () -> Unit = {},
    onOpenDramaSnippets: () -> Unit = {},
    onOpenStoryMode: () -> Unit = {},
    onOpenCoreGroundingLab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sectors = CurriculumRepository.sectors

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header + Hero Illustration Banner
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "한글 • HANFLOW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Your Korean Studio",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (state.settings.hasApiKey) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (state.settings.hasApiKey) Icons.Filled.Psychology else Icons.Filled.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (state.settings.hasApiKey) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = if (state.settings.hasApiKey) "AI Ready" else "Offline OK",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.settings.hasApiKey) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        // Hero Banner Card with generated Seoul Study Desk illustration
        item {
            val nextLesson = CurriculumRepository.allLessons()
                .firstOrNull { state.lessonProgress[it.id]?.microQuizPassed != true }
                ?: CurriculumRepository.allLessons().first()

            Surface(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_seoul_study),
                        contentDescription = "Sunlit Seoul study desk with Hangul notebook and celadon teacup",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x18142761),
                                        Color(0xDD142761)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "CONTINUE JOURNEY • SECTOR ${nextLesson.sectorId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFDCE4FA)
                        )
                        Text(
                            text = nextLesson.title,
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onOpenLesson(nextLesson.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF142761)
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("continue_lesson_button")
                            ) {
                                Text("Start Lesson", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = "${nextLesson.durationMin} min • ${nextLesson.items.size} cards",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFEAE2D6)
                            )
                        }
                    }
                }
            }
        }

        // Streak / XP / SRS Due / Tokens Saved Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PillStat(
                    icon = { Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp)) },
                    value = "${state.stats.streakDays}d",
                    label = "Streak",
                    modifier = Modifier.weight(1f)
                )
                PillStat(
                    icon = { Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                    value = "${state.stats.totalXp}",
                    label = "XP",
                    modifier = Modifier.weight(1f)
                )
                PillStat(
                    icon = { Icon(Icons.Filled.Replay, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp)) },
                    value = "${state.dueSrsCount}",
                    label = "SRS Due",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Practice Studios Horizontal Strip
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.AutoStories,
                        title = "Story",
                        subtitle = "AI twist + 100 quiz",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = onOpenStoryMode,
                        testTag = "open_story_mode_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.RecordVoiceOver,
                        title = "Action Challenges",
                        subtitle = "Tell someone in KO",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onOpenCommandChallenges,
                        testTag = "open_command_challenges_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.MusicNote,
                        title = "Song Lyric Studio",
                        subtitle = "Unlimited local player",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onOpenSongStudio,
                        testTag = "open_song_studio_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.Movie,
                        title = "Drama Snippets",
                        subtitle = ".srt & tone tags",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = onOpenDramaSnippets,
                        testTag = "open_drama_snippets_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.AutoAwesome,
                        title = "Core Grounding Lab",
                        subtitle = "150 words • drama puzzle",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = onOpenCoreGroundingLab,
                        testTag = "open_core_grounding_lab_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.PlayCircle,
                        title = "YouTube Phrases",
                        subtitle = "Break-time immersion",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = { onOpenImmersionHub(0) },
                        testTag = "open_youtube_phrases_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.Replay,
                        title = "Review Queue",
                        subtitle = if (state.dueSrsCount > 0) "${state.dueSrsCount} weak spots due" else "All caught up",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = onOpenReviewQueue,
                        testTag = "open_review_queue_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.Hearing,
                        title = "Ear Drills",
                        subtitle = "Minimal pairs & 연음",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { onOpenImmersionHub(1) },
                        testTag = "open_ear_drills_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.Schedule,
                        title = "Numbers & Time",
                        subtitle = "Native vs Sino ₩",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { onOpenImmersionHub(2) },
                        testTag = "open_numbers_lab_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.MenuBook,
                        title = "Offline Dictionary",
                        subtitle = "Conjugations & search",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { onOpenImmersionHub(3) },
                        testTag = "open_dictionary_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.Keyboard,
                        title = "Hangul Keyboard",
                        subtitle = "2-Set Jamo lab",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onOpenKeyboardLab,
                        testTag = "open_keyboard_lab_button"
                    )
                }
                item {
                    QuickStudioChip(
                        icon = Icons.Filled.Draw,
                        title = "Handwriting Lab",
                        subtitle = "Stroke order + ink",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = onOpenHandwritingLab,
                        testTag = "open_handwriting_lab_button"
                    )
                }
            }
        }

        // Curriculum Roadmap Header
        item {
            SectionHeader(
                eyebrow = "Structured Curriculum",
                title = "Foundations to Sentences"
            )
        }

        // Sectors
        items(sectors, key = { it.id }) { sector ->
            val examState = state.sectorExams[sector.id]
            val unlocked = sector.id == 1 || (examState?.unlocked == true)
            SectorCard(
                sector = sector,
                unlocked = unlocked,
                examState = examState,
                lessonProgress = state.lessonProgress,
                onOpenLesson = onOpenLesson,
                onOpenExam = { onOpenSectorExam(sector.id) }
            )
        }
    }
}

@Composable
private fun QuickStudioChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(22.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = contentColor)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = contentColor.copy(alpha = 0.8f))
            }
        }
    }
}

@Composable
private fun SectorCard(
    sector: Sector,
    unlocked: Boolean,
    examState: SectorExamEntity?,
    lessonProgress: Map<String, LessonProgressEntity>,
    onOpenLesson: (String) -> Unit,
    onOpenExam: () -> Unit
) {
    val passedCount = sector.lessons.count { lessonProgress[it.id]?.microQuizPassed == true }
    val progress = if (sector.lessons.isEmpty()) 0f else passedCount.toFloat() / sector.lessons.size.toFloat()

    HanjiCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SECTOR ${sector.id} • ${sector.koreanTitle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sector.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (!unlocked) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Locked — pass previous sector exam",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(18.dp)
                    )
                }
            } else if (examState?.passed == true) {
                Icon(
                    imageVector = Icons.Filled.WorkspacePremium,
                    contentDescription = "Sector exam passed",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = sector.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .weight(1f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Text(
                text = "$passedCount/${sector.lessons.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(12.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            sector.lessons.forEach { lesson ->
                LessonRowItem(
                    lesson = lesson,
                    progress = lessonProgress[lesson.id],
                    enabled = unlocked,
                    onClick = { onOpenLesson(lesson.id) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
            onClick = onOpenExam,
            enabled = unlocked,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("sector_exam_button_${sector.id}")
        ) {
            Icon(Icons.Filled.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            val label = when {
                !unlocked -> "Pass Sector ${sector.id - 1} Exam to Unlock"
                examState?.passed == true -> "Retake Sector Exam (Best: ${examState.bestScorePercent}%)"
                else -> "Take Sector ${sector.id} Exam (${sector.examPassPercent}% to Unlock Next)"
            }
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun LessonRowItem(
    lesson: Lesson,
    progress: LessonProgressEntity?,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val passed = progress?.microQuizPassed == true
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = if (passed) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.55f else 0.3f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lesson_row_${lesson.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (passed) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.surface
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (passed) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "Completed", tint = Color.White, modifier = Modifier.size(20.dp))
                } else {
                    Text(
                        text = "${lesson.order}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = lesson.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = lesson.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (passed) "${progress?.bestScorePercent ?: 100}%" else "${lesson.durationMin}m",
                style = MaterialTheme.typography.labelSmall,
                color = if (passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
