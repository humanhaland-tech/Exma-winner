package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.StudyPack
import com.example.model.SurvivalOutcome
import com.example.model.SurvivalSessionState
import com.example.ui.theme.ExaminerGold
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RedPenCrimson
import com.example.ui.theme.RedPenCrimsonSurface
import com.example.ui.theme.StreakAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderBright
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.SurvivalEmerald
import com.example.ui.theme.SurvivalEmeraldSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.ShareCardExporter
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SurvivalScreen(
    pack: StudyPack,
    state: SurvivalSessionState,
    onSelectOption: (Int) -> Unit,
    onRetryMistakesOnly: () -> Unit,
    onRestartFull: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(state.shakeCounter) {
        if (state.shakeCounter > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val offsets = listOf(-18f, 18f, -12f, 12f, -6f, 0f)
            for (target in offsets) {
                shakeOffset.animateTo(target, animationSpec = tween(42))
            }
        }
    }

    when (state.outcome) {
        SurvivalOutcome.KNOCKOUT -> {
            SurvivalKnockoutScreen(
                state = state,
                onRetryMistakesOnly = onRetryMistakesOnly,
                onRestartFull = onRestartFull
            )
            return
        }

        SurvivalOutcome.SURVIVED -> {
            SurvivalVictoryScreen(
                pack = pack,
                state = state,
                onShareVisualCard = {
                    scope.launch {
                        ShareCardExporter.shareSurvivalResultCard(
                            context = context,
                            chapterTitle = pack.title,
                            accuracyPercent = state.accuracyPercent,
                            heartsLeft = state.heartsLeft,
                            xpAwarded = state.xpAwarded
                        )
                    }
                },
                onCopyShareCard = {
                    val hearts = "❤️".repeat(state.heartsLeft) + "🖤".repeat((3 - state.heartsLeft).coerceAtLeast(0))
                    val shareText = "EXAMZERO • Chapter Cleared $hearts | ${state.accuracyPercent}% Accuracy (${pack.title})"
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("ExamZero Survival Share Card", shareText))
                    onShowMessage("Share text copied to clipboard")
                },
                onPlayAgain = onRestartFull
            )
            return
        }

        SurvivalOutcome.PLAYING -> Unit
    }

    val question = state.currentQuestion ?: return
    val feedback = state.feedback

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hearts + Cleared Counter + Streak HUD
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.testTag("survival_hearts_row")
                    ) {
                        for (i in 1..3) {
                            val alive = i <= state.heartsLeft
                            Icon(
                                imageVector = if (alive) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (alive) "Heart remaining" else "Heart lost",
                                tint = if (alive) RedPenCrimson else TextMuted,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Text(
                        text = "CLEARED: ${state.clearedIds.size} / ${state.totalUniqueCount}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = SurvivalEmerald,
                        modifier = Modifier.testTag("survival_cleared_counter")
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (state.streak > 0) StreakAmber else TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${state.streak}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = if (state.streak > 0) StreakAmber else TextMuted
                        )
                    }
                }
            }
        }

        // Question Card
        item {
            val borderColor = when {
                feedback == null -> StudioBorder
                feedback.correct -> SurvivalEmerald
                else -> RedPenCrimson
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioCard,
                border = BorderStroke(1.5.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    val isRequeued = question.id in state.missedIds
                    Text(
                        text = if (isRequeued) "RE-QUEUED MISTAKE • MASTER IT" else "ACTIVE RECALL CHECK",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRequeued) RedPenCrimson else ExaminerGold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = question.question,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }
            }
        }

        // 4 Tall (56dp+) Option Cards
        items(question.options.size) { idx ->
            val optionText = question.options[idx]
            val letter = listOf("A", "B", "C", "D").getOrElse(idx) { "${idx + 1}" }

            val bgColor = when {
                feedback == null -> StudioCard
                idx == question.correctIndex -> SurvivalEmeraldSurface
                idx == feedback.selectedOptionIndex && !feedback.correct -> RedPenCrimsonSurface
                else -> StudioCard
            }
            val borderColor = when {
                feedback == null -> StudioBorderBright
                idx == question.correctIndex -> SurvivalEmerald
                idx == feedback.selectedOptionIndex && !feedback.correct -> RedPenCrimson
                else -> StudioBorder
            }

            Surface(
                onClick = { onSelectOption(idx) },
                enabled = feedback == null,
                shape = RoundedCornerShape(14.dp),
                color = bgColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .testTag("survival_option_$idx")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioObsidian),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = ExaminerGold
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = optionText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary
                    )
                }
            }
        }

        // Instant Crimson 1-line Correction Banner on Wrong Answer
        if (feedback != null && !feedback.correct) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RedPenCrimsonSurface,
                    border = BorderStroke(1.dp, RedPenCrimson),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("survival_correction_banner")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "HEART SHATTERED • RE-QUEUED IN DECK",
                            style = MaterialTheme.typography.labelSmall,
                            color = RedPenCrimson
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = feedback.correction,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun SurvivalKnockoutScreen(
    state: SurvivalSessionState,
    onRetryMistakesOnly: () -> Unit,
    onRestartFull: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 560.dp)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = StudioCard,
            border = BorderStroke(1.dp, RedPenCrimson.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("survival_knockout_card")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = RedPenCrimson,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "KNOCKOUT",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        letterSpacing = 2.sp
                    ),
                    color = RedPenCrimson
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "All 3 hearts shattered. Cleared ${state.clearedIds.size}/${state.totalUniqueCount} concepts (${state.accuracyPercent}% accuracy).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = onRetryMistakesOnly,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ExaminerGold,
                        contentColor = StudioObsidian
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("retry_mistakes_only_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "RETRY MISTAKES ONLY (${state.missedIds.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onRestartFull,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioBorderBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("survival_full_restart_button")
                ) {
                    Text("Restart Full Deck", color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun SurvivalVictoryScreen(
    pack: StudyPack,
    state: SurvivalSessionState,
    onShareVisualCard: () -> Unit,
    onCopyShareCard: () -> Unit,
    onPlayAgain: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 560.dp)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = StudioCard,
            border = BorderStroke(1.dp, SurvivalEmerald.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("survival_victory_card")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = ExaminerGold,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "CHAPTER SURVIVED",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        letterSpacing = 1.5.sp
                    ),
                    color = SurvivalEmerald,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = pack.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ACCURACY", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = "${state.accuracyPercent}%",
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = SurvivalEmerald
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("HEARTS LEFT", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row {
                            for (i in 1..3) {
                                Icon(
                                    imageVector = if (i <= state.heartsLeft) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (i <= state.heartsLeft) RedPenCrimson else TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("XP EARNED", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = "+${state.xpAwarded}",
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = ExaminerGold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = onShareVisualCard,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurvivalEmerald,
                        contentColor = StudioObsidian
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("share_survival_visual_card")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SHARE RESULT CARD", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily))
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onCopyShareCard,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioBorderBright),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("copy_survival_share_card")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Text", color = TextPrimary)
                    }

                    OutlinedButton(
                        onClick = onPlayAgain,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioBorderBright),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Play Again", color = TextPrimary)
                    }
                }
            }
        }
    }
}
