package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.NavigateNext
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.model.GradeReport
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VivaCyan
import com.example.util.ImageCompressor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StrictGraderScreen(
    pack: StudyPack,
    questionIndex: Int,
    handwrittenUri: Uri?,
    typedAnswer: String,
    isLoading: Boolean,
    report: GradeReport?,
    errorMessage: String?,
    onSelectQuestion: (Int) -> Unit,
    onNextQuestion: () -> Unit,
    onSetHandwrittenUri: (Uri?) -> Unit,
    onTypedAnswerChange: (String) -> Unit,
    onSubmitAnswer: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val questions = pack.writtenQuestions
    val activeQuestion = questions.getOrNull(questionIndex) ?: return
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSetHandwrittenUri(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) onSetHandwrittenUri(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = ImageCompressor.createCameraScanUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            onShowMessage("Camera permission denied. Upload via Gallery or type your answer.")
        }
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val uri = ImageCompressor.createCameraScanUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Question Selector Stepper
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                questions.forEachIndexed { idx, q ->
                    val selected = idx == questionIndex
                    Surface(
                        onClick = { onSelectQuestion(idx) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) ExaminerGoldMuted else StudioCard,
                        border = BorderStroke(1.dp, if (selected) ExaminerGold else StudioBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("grader_q_tab_$idx")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Q${idx + 1} • ${q.marks}M",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = if (selected) ExaminerGold else TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Exam Question Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ExaminerGoldMuted,
                            border = BorderStroke(1.dp, ExaminerGold.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "${activeQuestion.marks} MARKS",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = ExaminerGold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = "QUESTION ${questionIndex + 1} OF ${questions.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = activeQuestion.prompt,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
            }
        }

        // Answer Submission Panel (Handwritten Photo + Typed Fallback)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "SUBMIT YOUR ANSWER",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = ::launchCamera,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, StudioBorderBright),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("grader_snap_camera")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = ExaminerGold, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Snap Answer", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                singlePhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, StudioBorderBright),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("grader_upload_gallery")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = VivaCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Gallery", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (handwrittenUri != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(StudioObsidian)
                        ) {
                            AsyncImage(
                                model = handwrittenUri,
                                contentDescription = "Handwritten answer photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = { onSetHandwrittenUri(null) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(StudioObsidian.copy(alpha = 0.85f))
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove photo", tint = TextPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = typedAnswer,
                        onValueChange = onTypedAnswerChange,
                        placeholder = { Text("Or type your written exam answer here...", color = TextMuted) },
                        minLines = 4,
                        maxLines = 7,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ExaminerGold,
                            unfocusedBorderColor = StudioBorderBright,
                            focusedContainerColor = StudioObsidian,
                            unfocusedContainerColor = StudioObsidian,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grader_typed_answer_input")
                    )

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = RedPenCrimson
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = onSubmitAnswer,
                        enabled = !isLoading && (handwrittenUri != null || typedAnswer.isNotBlank()),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ExaminerGold,
                            contentColor = StudioObsidian,
                            disabledContainerColor = StudioBorder,
                            disabledContentColor = TextMuted
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("grade_my_answer_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = StudioObsidian,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("EXAMINER GRADING...", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily))
                        } else {
                            Icon(Icons.Filled.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("GRADE MY ANSWER", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily))
                        }
                    }
                }
            }
        }

        // Grading Report Card (or Blurry/Illegible Handwriting Guard)
        if (report != null) {
            item {
                if (!report.isLegible) {
                    IllegibleHandwritingCard(
                        reason = report.examinerRedPen,
                        onRetakeCamera = {
                            onSetHandwrittenUri(null)
                            launchCamera()
                        },
                        onPickGallery = {
                            onSetHandwrittenUri(null)
                            singlePhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                } else {
                    GradingReportCard(
                        report = report,
                        onCopyReport = {
                            val reportText = buildString {
                                appendLine("EXAMZERO STRICT GRADER REPORT")
                                appendLine("Chapter: ${pack.title}")
                                appendLine("Score: ${formatScore(report.score)} / ${report.maxMarks}")
                                appendLine("Keywords Hit: ${report.keywordsHit.joinToString(", ").ifBlank { "None" }}")
                                appendLine("Missing Keywords: ${report.missingKeywords.joinToString(", ").ifBlank { "None" }}")
                                appendLine("Examiner's Red Pen: ${report.examinerRedPen}")
                                appendLine("Full-Marks Fix: ${report.fullMarksFix}")
                            }
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("ExamZero Grade Report", reportText))
                            onShowMessage("Grading report copied to clipboard")
                        },
                        onTryNextQuestion = onNextQuestion
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(28.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradingReportCard(
    report: GradeReport,
    onCopyReport: () -> Unit,
    onTryNextQuestion: () -> Unit
) {
    val ratio = if (report.maxMarks > 0) (report.score / report.maxMarks).toFloat().coerceIn(0f, 1f) else 0f
    val animatedSweep by animateFloatAsState(
        targetValue = ratio * 360f,
        animationSpec = tween(durationMillis = 700),
        label = "score_ring_sweep"
    )
    val ringColor = when {
        ratio >= 0.75f -> SurvivalEmerald
        ratio >= 0.45f -> ExaminerGold
        else -> RedPenCrimson
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, ringColor.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("grading_report_card")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(84.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = StudioBorder,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = ringColor,
                                startAngle = -90f,
                                sweepAngle = animatedSweep,
                                useCenter = false,
                                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "${formatScore(report.score)}/${report.maxMarks}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = ringColor
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column {
                        Text(
                            text = "EXAMINER VERDICT",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${formatScore(report.score)} / ${report.maxMarks} MARKS",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = TextPrimary
                        )
                        if (report.xpAwarded > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "+${report.xpAwarded} XP EARNED",
                                style = MaterialTheme.typography.labelSmall,
                                color = ExaminerGold
                            )
                        }
                    }
                }
            }

            // Keywords Hit
            Spacer(modifier = Modifier.height(16.dp))
            Text("KEYWORDS HIT", style = MaterialTheme.typography.labelSmall, color = SurvivalEmerald)
            Spacer(modifier = Modifier.height(6.dp))
            if (report.keywordsHit.isEmpty()) {
                Text("None detected", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    report.keywordsHit.forEach { kw ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = SurvivalEmeraldSurface,
                            border = BorderStroke(1.dp, SurvivalEmerald.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = SurvivalEmerald, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(kw, style = MaterialTheme.typography.bodySmall, color = SurvivalEmerald)
                            }
                        }
                    }
                }
            }

            // Missing Keywords
            Spacer(modifier = Modifier.height(14.dp))
            Text("MISSING KEYWORDS", style = MaterialTheme.typography.labelSmall, color = RedPenCrimson)
            Spacer(modifier = Modifier.height(6.dp))
            if (report.missingKeywords.isEmpty()) {
                Text("None — clean sweep!", style = MaterialTheme.typography.bodySmall, color = SurvivalEmerald)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    report.missingKeywords.forEach { kw ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = RedPenCrimsonSurface,
                            border = BorderStroke(1.dp, RedPenCrimson.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, tint = RedPenCrimson, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(kw, style = MaterialTheme.typography.bodySmall, color = RedPenCrimson)
                            }
                        }
                    }
                }
            }

            // Examiner's Red Pen
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RedPenCrimsonSurface,
                border = BorderStroke(1.dp, RedPenCrimson.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "EXAMINER'S RED PEN",
                        style = MaterialTheme.typography.labelSmall,
                        color = RedPenCrimson
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = report.examinerRedPen,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }

            // The Full-Marks Fix
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ExaminerGoldMuted.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, ExaminerGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = ExaminerGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "THE FULL-MARKS FIX",
                            style = MaterialTheme.typography.labelSmall,
                            color = ExaminerGold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = report.fullMarksFix,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCopyReport,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioBorderBright),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("copy_report_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Report", color = TextPrimary, fontSize = 13.sp)
                }

                Button(
                    onClick = onTryNextQuestion,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ExaminerGold,
                        contentColor = StudioObsidian
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("try_next_question_button")
                ) {
                    Text("Next Q", fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Filled.NavigateNext, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun IllegibleHandwritingCard(
    reason: String,
    onRetakeCamera: () -> Unit,
    onPickGallery: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioCard,
        border = BorderStroke(1.5.dp, ExaminerGold),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("illegible_handwriting_card")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "PHOTO UNREADABLE — NOT SCORED",
                style = MaterialTheme.typography.titleSmall,
                color = ExaminerGold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Retake a sharper, well-lit photo of your handwritten answer so the examiner can grade it fairly.",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            if (reason.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRetakeCamera,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ExaminerGold,
                        contentColor = StudioObsidian
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("retake_clearer_photo_button")
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retake Photo", fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onPickGallery,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioBorderBright),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Pick Clearer", color = TextPrimary, fontSize = 13.sp)
                }
            }
        }
    }
}

private fun formatScore(score: Double): String {
    return if (score % 1.0 == 0.0) score.toInt().toString() else "%.1f".format(score)
}
