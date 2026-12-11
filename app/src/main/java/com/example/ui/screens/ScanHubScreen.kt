package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.model.LanguageMode
import com.example.model.ScanUiState
import com.example.model.StudyPack
import com.example.model.UserProgressStats
import com.example.ui.theme.ExaminerGold
import com.example.ui.theme.ExaminerGoldMuted
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RedPenCrimson
import com.example.ui.theme.StreakAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderBright
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.SurvivalEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VivaCyan
import com.example.util.ImageCompressor

@Composable
fun ScanHubScreen(
    selectedImages: List<Uri>,
    pastedNotes: String,
    usePasteTab: Boolean,
    languageMode: LanguageMode,
    scanState: ScanUiState,
    userStats: UserProgressStats,
    recentPacks: List<StudyPack>,
    onTogglePasteTab: (Boolean) -> Unit,
    onSelectLanguage: (LanguageMode) -> Unit,
    onAddImages: (List<Uri>) -> Unit,
    onRemoveImage: (Uri) -> Unit,
    onPastedNotesChange: (String) -> Unit,
    onAnalyzeClick: () -> Unit,
    onCancelScan: () -> Unit,
    onOpenPack: (StudyPack) -> Unit,
    onOpenHistory: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    // Zero-permission Android Photo Picker (up to 3 images)
    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddImages(uris)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onAddImages(listOf(uri))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = ImageCompressor.createCameraScanUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            onShowMessage("Camera permission denied. Use Gallery to upload photos.")
        }
    }

    fun launchCameraCapture() {
        if (selectedImages.size >= 3) {
            onShowMessage("Maximum 3 pages per scan. Remove a photo first.")
            return
        }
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Lightweight Streak & XP Tracker Bar
        item {
            StreakXpCompactBar(stats = userStats)
        }

        // Core Scan / Analyze Card
        item {
            AnimatedContent(targetState = scanState, label = "scan_card_transition") { state ->
                when (state) {
                    is ScanUiState.Analyzing -> {
                        TransparentLoaderCard(
                            state = state,
                            onCancel = onCancelScan
                        )
                    }

                    is ScanUiState.Error -> {
                        ScanErrorCard(
                            message = state.message,
                            onRetry = onAnalyzeClick,
                            onDismiss = onCancelScan
                        )
                    }

                    ScanUiState.Idle -> {
                        InstantScanInputCard(
                            selectedImages = selectedImages,
                            pastedNotes = pastedNotes,
                            usePasteTab = usePasteTab,
                            languageMode = languageMode,
                            onTogglePasteTab = onTogglePasteTab,
                            onSelectLanguage = onSelectLanguage,
                            onLaunchCamera = ::launchCameraCapture,
                            onLaunchGallery = {
                                if (selectedImages.size >= 3) {
                                    onShowMessage("Maximum 3 pages per scan.")
                                } else {
                                    multiPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            },
                            onRemoveImage = onRemoveImage,
                            onPastedNotesChange = onPastedNotesChange,
                            onAnalyzeClick = onAnalyzeClick
                        )
                    }
                }
            }
        }

        // Compact Recent Chapters Strip (instant revisit without rescanning)
        if (recentPacks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RECENT CHAPTERS",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "HISTORY & BOOKMARKS →",
                        style = MaterialTheme.typography.labelSmall,
                        color = ExaminerGold,
                        modifier = Modifier
                            .clickable(onClick = onOpenHistory)
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("scan_hub_view_all_history")
                    )
                }
            }

            items(recentPacks.take(4), key = { it.id }) { pack ->
                CompactChapterCard(pack = pack, onClick = { onOpenPack(pack) })
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun StreakXpCompactBar(stats: UserProgressStats) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_streak_xp_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocalFireDepartment,
                        contentDescription = null,
                        tint = if (stats.currentStreak > 0) StreakAmber else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${stats.currentStreak} DAY STREAK",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (stats.currentStreak > 0) StreakAmber else TextSecondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ExaminerGoldMuted
                    ) {
                        Text(
                            text = stats.rankTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = ExaminerGold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = "${stats.totalXp} XP",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = ExaminerGold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { stats.rankProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = ExaminerGold,
                trackColor = StudioBorder
            )
        }
    }
}

@Composable
private fun InstantScanInputCard(
    selectedImages: List<Uri>,
    pastedNotes: String,
    usePasteTab: Boolean,
    languageMode: LanguageMode,
    onTogglePasteTab: (Boolean) -> Unit,
    onSelectLanguage: (LanguageMode) -> Unit,
    onLaunchCamera: () -> Unit,
    onLaunchGallery: () -> Unit,
    onRemoveImage: (Uri) -> Unit,
    onPastedNotesChange: (String) -> Unit,
    onAnalyzeClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "INSTANT SCAN HUB",
                style = MaterialTheme.typography.titleSmall,
                color = ExaminerGold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Scan 1–3 pages once to unlock Grader, Voice Viva & Survival.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Mode toggle tabs: Scan Photos | Paste Notes
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioObsidian,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    ScanTabButton(
                        label = "Scan Photos (${selectedImages.size}/3)",
                        selected = !usePasteTab,
                        onClick = { onTogglePasteTab(false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_scan_photos")
                    )
                    ScanTabButton(
                        label = "Paste Notes",
                        selected = usePasteTab,
                        onClick = { onTogglePasteTab(true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_paste_notes")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!usePasteTab) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onLaunchCamera,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioBorderBright),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("scan_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = "Capture with Camera",
                            tint = ExaminerGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Camera", color = TextPrimary)
                    }

                    OutlinedButton(
                        onClick = onLaunchGallery,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioBorderBright),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("scan_gallery_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = "Upload from Gallery",
                            tint = VivaCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Gallery", color = TextPrimary)
                    }
                }

                if (selectedImages.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(selectedImages, key = { it.toString() }) { uri ->
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(StudioCardElevated)
                            ) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Scanned note page",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = { onRemoveImage(uri) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(StudioObsidian.copy(alpha = 0.8f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove page",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = pastedNotes,
                    onValueChange = onPastedNotesChange,
                    placeholder = {
                        Text(
                            "Paste textbook excerpt, formulas, or lecture notes here...",
                            color = TextMuted
                        )
                    },
                    minLines = 5,
                    maxLines = 8,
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
                        .testTag("paste_notes_input")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Compact Language Pill Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "LANGUAGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LanguageMode.entries.forEach { mode ->
                        val active = languageMode == mode
                        Surface(
                            onClick = { onSelectLanguage(mode) },
                            shape = RoundedCornerShape(20.dp),
                            color = if (active) ExaminerGoldMuted else StudioObsidian,
                            border = BorderStroke(
                                1.dp,
                                if (active) ExaminerGold else StudioBorder
                            ),
                            modifier = Modifier.testTag("language_pill_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) ExaminerGold else TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            val canAnalyze = selectedImages.isNotEmpty() || pastedNotes.isNotBlank()
            Button(
                onClick = onAnalyzeClick,
                enabled = canAnalyze,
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
                    .testTag("analyze_notes_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ANALYZE NOTES",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        letterSpacing = 1.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun ScanTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) StudioCardElevated else StudioObsidian,
        border = if (selected) BorderStroke(1.dp, StudioBorderBright) else null,
        modifier = modifier.height(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TransparentLoaderCard(
    state: ScanUiState.Analyzing,
    onCancel: () -> Unit
) {
    val steps = listOf(
        "Compressing image...",
        "Extracting key concepts...",
        "Building exam pack..."
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, ExaminerGold.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scan_loader_card")
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = ExaminerGold,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "ANALYZING SCAN",
                        style = MaterialTheme.typography.titleSmall,
                        color = ExaminerGold
                    )
                }

                Text(
                    text = "%02ds".format(state.elapsedSeconds),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = VivaCyan
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            steps.forEachIndexed { idx, label ->
                val done = idx < state.stepIndex
                val active = idx == state.stepIndex
                Row(
                    modifier = Modifier.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = when {
                            done -> SurvivalEmerald
                            active -> ExaminerGold
                            else -> StudioBorderBright
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (active) state.stepLabel else label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = when {
                            done -> SurvivalEmerald
                            active -> TextPrimary
                            else -> TextMuted
                        },
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StudioBorderBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cancel_scan_button")
            ) {
                Text("Cancel", color = TextSecondary)
            }
        }
    }
}

@Composable
private fun ScanErrorCard(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, RedPenCrimson.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scan_error_card")
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = RedPenCrimson,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ANALYSIS INTERRUPTED",
                    style = MaterialTheme.typography.titleSmall,
                    color = RedPenCrimson
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Edit Input", color = TextSecondary)
                }
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ExaminerGold,
                        contentColor = StudioObsidian
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("retry_scan_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun CompactChapterCard(
    pack: StudyPack,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_pack_${pack.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (pack.bookmarked) Icons.Filled.Bookmark else Icons.Filled.Description,
                    contentDescription = null,
                    tint = if (pack.bookmarked) ExaminerGold else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = pack.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${pack.keyConcepts.size} concepts • ${pack.writtenQuestions.size} written • ${pack.survivalQuestions.size} survival",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = "Open chapter",
                tint = TextMuted
            )
        }
    }
}
