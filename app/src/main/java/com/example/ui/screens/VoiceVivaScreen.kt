package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.model.StudyPack
import com.example.model.VivaOutcomeGrade
import com.example.model.VivaSessionState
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VivaCyan
import com.example.ui.theme.VivaCyanSurface
import com.example.util.ShareCardExporter
import com.example.util.VivaSpeechController
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VoiceVivaScreen(
    pack: StudyPack,
    vivaState: VivaSessionState,
    speakEvents: SharedFlow<String>,
    audioMuted: Boolean,
    onSpeakingChanged: (Boolean) -> Unit,
    onListeningChanged: (Boolean) -> Unit,
    onVoiceLevelChanged: (Float) -> Unit,
    onSpeechError: (String?) -> Unit,
    onDraftTextChange: (String) -> Unit,
    onSubmitAnswer: (String) -> Unit,
    onFinishEarly: () -> Unit,
    onRestartViva: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var localeWarning by remember { mutableStateOf<String?>(null) }

    val speechController = remember(context) {
        VivaSpeechController(
            context = context,
            onSpeakingChanged = onSpeakingChanged,
            onListeningChanged = onListeningChanged,
            onVoiceLevelChanged = onVoiceLevelChanged,
            onTranscriptResult = { spoken -> onSubmitAnswer(spoken) },
            onSpeechError = { err -> onSpeechError(err) },
            onLocaleWarningChanged = { warn -> localeWarning = warn }
        )
    }

    LaunchedEffect(pack.detectedLanguageCode, pack.detectedLanguage) {
        speechController.setLanguageCode(pack.detectedLanguageCode, pack.detectedLanguage)
    }

    LaunchedEffect(audioMuted) {
        speechController.muted = audioMuted
        if (audioMuted) speechController.stopSpeaking()
    }

    LaunchedEffect(vivaState.finished) {
        if (vivaState.finished) {
            speechController.stopListening()
            speechController.stopSpeaking()
        }
    }

    LaunchedEffect(speakEvents) {
        speakEvents.collect { line ->
            if (!audioMuted && !vivaState.finished) {
                speechController.speak(line)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { speechController.release() }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            speechController.startListening()
        } else {
            onSpeechError("Microphone permission denied. Type your viva answers below.")
        }
    }

    fun toggleMicrophoneOrInterrupt() {
        if (vivaState.evaluating || vivaState.finished) return
        if (vivaState.listening) {
            speechController.stopListening()
            return
        }
        // Immediately stop TTS if examiner is mid-sentence and switch to listening
        if (vivaState.speaking) {
            speechController.stopSpeaking()
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            speechController.startListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (vivaState.finished) {
        VivaEndScreen(
            pack = pack,
            state = vivaState,
            onShareVisualCard = {
                scope.launch {
                    val accentHex = when (vivaState.finalGrade) {
                        VivaOutcomeGrade.EXAM_READY -> "#10B981"
                        VivaOutcomeGrade.BORDERLINE -> "#D4AF6A"
                        VivaOutcomeGrade.NOT_READY -> "#EF4444"
                    }
                    ShareCardExporter.shareVivaResultCard(
                        context = context,
                        chapterTitle = pack.title,
                        gradeLabel = vivaState.finalGrade.label,
                        readinessPercent = vivaState.readinessPercent,
                        turnsAnswered = vivaState.turnCount,
                        weakSpotsCount = vivaState.weakSpots.size,
                        accentHex = accentHex
                    )
                }
            },
            onCopyText = {
                val share = buildString {
                    appendLine("EXAMZERO • 60s VOICE VIVA")
                    appendLine("Chapter: ${pack.title}")
                    appendLine("Grade: ${vivaState.finalGrade.label} | Readiness: ${vivaState.readinessPercent}%")
                    appendLine("Turns Answered: ${vivaState.turnCount} | Weak Spots Exposed: ${vivaState.weakSpots.size}")
                }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ExamZero Voice Viva Result", share))
                onShowMessage("Viva result text copied")
            },
            onRestart = onRestartViva
        )
        return
    }

    val timerPaused = vivaState.speaking || vivaState.evaluating
    val timerUrgent = vivaState.secondsLeft <= 10
    val timerColor = when {
        timerPaused -> ExaminerGold
        timerUrgent -> RedPenCrimson
        else -> VivaCyan
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Fair Countdown + Readiness Meter HUD
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, if (timerUrgent && !timerPaused) RedPenCrimson.copy(alpha = 0.6f) else StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "TIME REMAINING",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                if (timerPaused) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = ExaminerGoldMuted
                                    ) {
                                        Text(
                                            text = "PAUSED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ExaminerGold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${vivaState.secondsLeft}s",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = timerColor,
                                modifier = Modifier.testTag("viva_countdown_timer")
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "READINESS",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "${vivaState.readinessPercent}%",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = when {
                                    vivaState.readinessPercent >= 75 -> SurvivalEmerald
                                    vivaState.readinessPercent >= 45 -> ExaminerGold
                                    else -> RedPenCrimson
                                },
                                modifier = Modifier.testTag("viva_readiness_meter")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LinearProgressIndicator(
                        progress = { vivaState.readinessPercent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = VivaCyan,
                        trackColor = StudioBorder
                    )
                }
            }
        }

        // Inline Locale Voice Pack Notice (if device lacks matching TTS/STT pack)
        if (localeWarning != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ExaminerGoldMuted.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, ExaminerGold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = localeWarning.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Central Tappable Pulsing Soundwave / Orb Visualizer (tap to interrupt TTS & speak)
        item {
            VivaSoundwaveOrb(
                isListening = vivaState.listening,
                isSpeaking = vivaState.speaking,
                isEvaluating = vivaState.evaluating,
                voiceLevel = vivaState.voiceLevel,
                onTapOrb = ::toggleMicrophoneOrInterrupt
            )
        }

        // Examiner Reaction + Current Question Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, VivaCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    if (vivaState.lastVerdict.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VivaCyanSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = vivaState.lastVerdict,
                                style = MaterialTheme.typography.bodySmall,
                                color = VivaCyan,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Text(
                        text = when {
                            vivaState.evaluating -> "EXAMINER EVALUATING (TIMER PAUSED)"
                            vivaState.speaking -> "EXAMINER SPEAKING (TAP ORB TO INTERRUPT)"
                            else -> "EXAMINER ASKS • ${pack.detectedLanguageCode.uppercase()}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ExaminerGold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = vivaState.currentQuestion,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }
            }
        }

        // Big Tap-to-Speak Mic Button (interrupts TTS immediately if speaking)
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = ::toggleMicrophoneOrInterrupt,
                    enabled = !vivaState.evaluating,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (vivaState.listening) RedPenCrimson else VivaCyan,
                        contentColor = StudioObsidian
                    ),
                    modifier = Modifier
                        .size(76.dp)
                        .testTag("viva_mic_button")
                ) {
                    if (vivaState.evaluating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = StudioObsidian,
                            strokeWidth = 3.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (vivaState.listening) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (vivaState.listening) "Stop speaking" else "Tap to speak",
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        vivaState.evaluating -> "GRADING RESPONSE..."
                        vivaState.listening -> "LISTENING — TAP TO SUBMIT"
                        vivaState.speaking -> "TAP MIC OR ORB TO INTERRUPT & SPEAK"
                        else -> "TAP TO SPEAK"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily
                    ),
                    color = if (vivaState.listening) RedPenCrimson else VivaCyan,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Instant Compact Text Fallback Input
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = vivaState.draftTextAnswer,
                    onValueChange = onDraftTextChange,
                    singleLine = true,
                    placeholder = { Text("Quick type fallback...", color = TextMuted) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VivaCyan,
                        unfocusedBorderColor = StudioBorderBright,
                        focusedContainerColor = StudioCard,
                        unfocusedContainerColor = StudioCard,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("viva_text_fallback_input")
                )
                Surface(
                    onClick = { onSubmitAnswer(vivaState.draftTextAnswer) },
                    shape = RoundedCornerShape(12.dp),
                    color = ExaminerGold,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("viva_text_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send typed viva answer",
                            tint = StudioObsidian
                        )
                    }
                }
            }
        }

        if (vivaState.errorMessage != null) {
            item {
                Text(
                    text = vivaState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = RedPenCrimson,
                    textAlign = TextAlign.Center
                )
            }
        }

        item {
            OutlinedButton(
                onClick = onFinishEarly,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, StudioBorderBright),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("viva_finish_early_button")
            ) {
                Text("Finish Viva & View Grade", color = TextSecondary)
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun VivaSoundwaveOrb(
    isListening: Boolean,
    isSpeaking: Boolean,
    isEvaluating: Boolean,
    voiceLevel: Float,
    onTapOrb: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "viva_orb")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening) 950 else 1700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_pulse"
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )

    val orbColor = when {
        isListening -> RedPenCrimson
        isEvaluating -> ExaminerGold
        else -> VivaCyan
    }

    Box(
        modifier = Modifier
            .size(164.dp)
            .clip(CircleShape)
            .semantics { contentDescription = "Voice Viva soundwave orb, tap to speak or interrupt" }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTapOrb
            )
            .testTag("viva_soundwave_orb"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.27f
            val activeBoost = if (isListening || isSpeaking) (voiceLevel * 18f + 10f) else 4f

            for (i in 0..2) {
                val p = (pulse + i * 0.33f) % 1f
                val r = baseRadius + p * (size.minDimension * 0.24f) + activeBoost * 0.3f
                drawCircle(
                    color = orbColor.copy(alpha = (1f - p) * 0.42f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            val barCount = 24
            for (i in 0 until barCount) {
                val angle = (i.toFloat() / barCount) * 2.0 * Math.PI
                val wave = if (isListening || isSpeaking || isEvaluating) {
                    (0.5f + 0.5f * sin(wavePhase + i * 0.7f)) * (14f + voiceLevel * 14f)
                } else {
                    4f
                }
                val startR = baseRadius + 4f
                val endR = startR + wave
                drawLine(
                    color = orbColor.copy(alpha = 0.85f),
                    start = Offset(
                        center.x + (cos(angle) * startR).toFloat(),
                        center.y + (sin(angle) * startR).toFloat()
                    ),
                    end = Offset(
                        center.x + (cos(angle) * endR).toFloat(),
                        center.y + (sin(angle) * endR).toFloat()
                    ),
                    strokeWidth = 3.dp.toPx()
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(orbColor.copy(alpha = 0.9f), orbColor.copy(alpha = 0.22f)),
                    center = center,
                    radius = baseRadius
                ),
                radius = baseRadius,
                center = center
            )
        }
    }
}

@Composable
private fun VivaEndScreen(
    pack: StudyPack,
    state: VivaSessionState,
    onShareVisualCard: () -> Unit,
    onCopyText: () -> Unit,
    onRestart: () -> Unit
) {
    val gradeColor = when (state.finalGrade) {
        VivaOutcomeGrade.EXAM_READY -> SurvivalEmerald
        VivaOutcomeGrade.BORDERLINE -> ExaminerGold
        VivaOutcomeGrade.NOT_READY -> RedPenCrimson
    }
    val gradeBg = when (state.finalGrade) {
        VivaOutcomeGrade.EXAM_READY -> SurvivalEmeraldSurface
        VivaOutcomeGrade.BORDERLINE -> ExaminerGold.copy(alpha = 0.14f)
        VivaOutcomeGrade.NOT_READY -> RedPenCrimsonSurface
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, gradeColor.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("viva_end_card")
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("VOICE VIVA COMPLETE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = gradeBg,
                        border = BorderStroke(1.dp, gradeColor)
                    ) {
                        Text(
                            text = state.finalGrade.label,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                letterSpacing = 1.5.sp
                            ),
                            color = gradeColor,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "READINESS: ${state.readinessPercent}%  •  +${state.xpAwarded} XP",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily
                        ),
                        color = ExaminerGold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${state.turnCount} oral responses graded on ${pack.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "WEAK SPOTS EXPOSED",
                        style = MaterialTheme.typography.titleSmall,
                        color = RedPenCrimson
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (state.weakSpots.isEmpty()) {
                        Text(
                            text = "No major weak spots exposed during this session. Crisp delivery!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SurvivalEmerald
                        )
                    } else {
                        state.weakSpots.forEach { spot ->
                            Text(
                                text = "✕  $spot",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onShareVisualCard,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ExaminerGold,
                    contentColor = StudioObsidian
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("viva_share_visual_card_button")
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("SHARE RESULT CARD", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily))
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCopyText,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioBorderBright),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("viva_copy_result_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Text", color = TextPrimary)
                }

                OutlinedButton(
                    onClick = onRestart,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, VivaCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("viva_restart_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = VivaCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Run Again", color = VivaCyan)
                }
            }
        }
    }
}
