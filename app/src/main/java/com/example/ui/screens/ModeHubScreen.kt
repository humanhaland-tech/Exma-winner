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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.StudyPack
import com.example.ui.theme.ExaminerGold
import com.example.ui.theme.ExaminerGoldMuted
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RedPenCrimson
import com.example.ui.theme.RedPenCrimsonSurface
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderBright
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.SurvivalEmerald
import com.example.ui.theme.SurvivalEmeraldSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VivaCyan
import com.example.ui.theme.VivaCyanSurface

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModeHubScreen(
    pack: StudyPack,
    exportingPdf: Boolean,
    onToggleBookmark: () -> Unit,
    onExportPdf: () -> Unit,
    onLaunchGrader: () -> Unit,
    onLaunchViva: () -> Unit,
    onLaunchSurvival: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Chapter Summary Header Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "STUDY PACK UNLOCKED • ${pack.detectedLanguage.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ExaminerGold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = pack.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                        }

                        IconButton(
                            onClick = onToggleBookmark,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mode_hub_bookmark_button")
                        ) {
                            Icon(
                                imageVector = if (pack.bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                contentDescription = if (pack.bookmarked) "Remove bookmark" else "Bookmark chapter",
                                tint = if (pack.bookmarked) ExaminerGold else TextSecondary
                            )
                        }
                    }

                    if (pack.keyConcepts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pack.keyConcepts.take(6).forEach { concept ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = StudioObsidian,
                                    border = BorderStroke(1.dp, StudioBorder)
                                ) {
                                    Text(
                                        text = concept,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = onExportPdf,
                        enabled = !exportingPdf,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioBorderBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("mode_hub_export_pdf_button")
                    ) {
                        if (exportingPdf) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = ExaminerGold,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generating PDF...", color = TextPrimary)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.PictureAsPdf,
                                contentDescription = null,
                                tint = ExaminerGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "EXPORT PRINTABLE PDF SUMMARY",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "SELECT TRAINING MODE",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // Mode 1: Strict Exam Grader
        item {
            TrainingModeLaunchCard(
                badge = "MODE 01 • ${pack.writtenQuestions.size} QUESTIONS",
                title = "STRICT EXAM GRADER",
                description = "Snap your handwritten notebook answer or type it for ruthless red-pen marking & full-marks fixes.",
                accentColor = ExaminerGold,
                surfaceAccent = ExaminerGoldMuted,
                icon = Icons.Filled.EditNote,
                testTag = "launch_strict_grader",
                onClick = onLaunchGrader
            )
        }

        // Mode 2: 60-Second Voice Viva
        item {
            TrainingModeLaunchCard(
                badge = "MODE 02 • 60S ORAL GRILLING",
                title = "60-SECOND VOICE VIVA",
                description = "Rapid-fire spoken oral interrogation with live readiness meter, instant verdicts & weak-spot audit.",
                accentColor = VivaCyan,
                surfaceAccent = VivaCyanSurface,
                icon = Icons.Filled.GraphicEq,
                testTag = "launch_voice_viva",
                onClick = onLaunchViva
            )
        }

        // Mode 3: 3-Strike Survival
        item {
            TrainingModeLaunchCard(
                badge = "MODE 03 • ${pack.survivalQuestions.size} CONCEPTS • 3 HEARTS",
                title = "3-STRIKE SURVIVAL",
                description = "Zero-mercy active recall squeezer. Miss a question, lose a heart, and face it again until mastered.",
                accentColor = SurvivalEmerald,
                surfaceAccent = SurvivalEmeraldSurface,
                icon = Icons.Filled.Favorite,
                testTag = "launch_survival_mode",
                onClick = onLaunchSurvival
            )
        }

        // Weak Spots Exposed Preview (if any accumulated from prior modes)
        if (pack.weakSpots.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RedPenCrimsonSurface,
                    border = BorderStroke(1.dp, RedPenCrimson.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "EXPOSED WEAK SPOTS (${pack.weakSpots.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = RedPenCrimson
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        pack.weakSpots.take(4).forEach { spot ->
                            Text(
                                text = "• $spot",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun TrainingModeLaunchCard(
    badge: String,
    title: String,
    description: String,
    accentColor: Color,
    surfaceAccent: Color,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(surfaceAccent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily
                    ),
                    color = accentColor
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = "Start $title",
                tint = accentColor
            )
        }
    }
}
