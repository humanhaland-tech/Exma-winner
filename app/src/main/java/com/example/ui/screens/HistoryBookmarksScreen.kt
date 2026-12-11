package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.StudyPack
import com.example.model.UiState
import com.example.ui.theme.ExaminerGold
import com.example.ui.theme.ExaminerGoldMuted
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RedPenCrimson
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderBright
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VivaCyan
import com.example.util.PdfSummaryExporter

@Composable
fun HistoryBookmarksScreen(
    studyPacksState: UiState<List<StudyPack>>,
    exportingPdf: Boolean,
    onOpenPack: (StudyPack) -> Unit,
    onToggleBookmark: (StudyPack) -> Unit,
    onExportPdf: (StudyPack) -> Unit,
    onDeletePack: (StudyPack) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var onlyBookmarked by remember { mutableStateOf(false) }
    var pendingDeletePack by remember { mutableStateOf<StudyPack?>(null) }

    val allPacks = (studyPacksState as? UiState.Success)?.data.orEmpty()
    val filteredPacks by remember(allPacks, searchQuery, onlyBookmarked) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            allPacks.filter { pack ->
                val matchesBookmark = !onlyBookmarked || pack.bookmarked
                val matchesQuery = q.isEmpty() ||
                    pack.title.lowercase().contains(q) ||
                    pack.detectedLanguage.lowercase().contains(q) ||
                    pack.keyConcepts.any { it.lowercase().contains(q) }
                matchesBookmark && matchesQuery
            }
        }
    }

    pendingDeletePack?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeletePack = null },
            containerColor = StudioCard,
            title = { Text("Delete Study Pack?", color = TextPrimary) },
            text = {
                Text(
                    "Remove \"${target.title}\" and its saved questions permanently?",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePack(target)
                        pendingDeletePack = null
                    },
                    modifier = Modifier.testTag("confirm_delete_pack_button")
                ) {
                    Text("Delete", color = RedPenCrimson, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePack = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .padding(horizontal = 16.dp)
    ) {
        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            placeholder = { Text("Search chapters, concepts, or language...", color = TextMuted) },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = TextSecondary)
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ExaminerGold,
                unfocusedBorderColor = StudioBorderBright,
                focusedContainerColor = StudioCard,
                unfocusedContainerColor = StudioCard,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_input")
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Filter chips: All | Bookmarked
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HistoryFilterChip(
                label = "All Chapters (${allPacks.size})",
                selected = !onlyBookmarked,
                onClick = { onlyBookmarked = false },
                testTag = "filter_all_packs"
            )
            HistoryFilterChip(
                label = "Bookmarked (${allPacks.count { it.bookmarked }})",
                selected = onlyBookmarked,
                onClick = { onlyBookmarked = true },
                testTag = "filter_bookmarked_packs"
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (studyPacksState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ExaminerGold)
                }
            }

            is UiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RedPenCrimson.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, RedPenCrimson.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = studyPacksState.message,
                        color = RedPenCrimson,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            is UiState.Success -> {
                if (filteredPacks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.Bookmarks,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (onlyBookmarked) "No bookmarked chapters yet" else "No matching chapters",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Scan any textbook page on the home screen to build your saved library.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        items(filteredPacks, key = { it.id }) { pack ->
                            HistoryStudyPackCard(
                                pack = pack,
                                exportingPdf = exportingPdf,
                                onOpen = { onOpenPack(pack) },
                                onToggleBookmark = { onToggleBookmark(pack) },
                                onExportPdf = { onExportPdf(pack) },
                                onExportText = {
                                    val summary = PdfSummaryExporter.buildTextSummary(pack)
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "ExamZero: ${pack.title}")
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(intent, "Export Chapter Text")
                                    )
                                },
                                onDelete = { pendingDeletePack = pack }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) ExaminerGoldMuted else StudioCard,
        border = BorderStroke(1.dp, if (selected) ExaminerGold else StudioBorder),
        modifier = Modifier.testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = if (selected) ExaminerGold else TextSecondary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun HistoryStudyPackCard(
    pack: StudyPack,
    exportingPdf: Boolean,
    onOpen: () -> Unit,
    onToggleBookmark: () -> Unit,
    onExportPdf: () -> Unit,
    onExportText: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, if (pack.bookmarked) ExaminerGold.copy(alpha = 0.45f) else StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_pack_${pack.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${pack.detectedLanguage.uppercase()} • ${pack.keyConcepts.size} CONCEPTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = VivaCyan
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = pack.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("bookmark_pack_${pack.id}")
                ) {
                    Icon(
                        imageVector = if (pack.bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (pack.bookmarked) "Unbookmark" else "Bookmark",
                        tint = if (pack.bookmarked) ExaminerGold else TextSecondary
                    )
                }
            }

            if (pack.weakSpots.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${pack.weakSpots.size} weak spot(s) tracked for revision",
                    style = MaterialTheme.typography.bodySmall,
                    color = RedPenCrimson
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onExportPdf,
                    enabled = !exportingPdf,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, StudioBorderBright),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("export_pdf_${pack.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = ExaminerGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PDF", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }

                OutlinedButton(
                    onClick = onExportText,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, StudioBorderBright),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("export_text_${pack.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        tint = VivaCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_pack_${pack.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete study pack",
                        tint = RedPenCrimson
                    )
                }
            }
        }
    }
}
