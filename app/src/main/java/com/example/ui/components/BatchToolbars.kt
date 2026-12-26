package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.media.BatchPickerHelper
import com.example.data.model.BatchSession
import com.example.data.model.FolderBatchProgress
import com.example.ui.theme.BadgeSelectedAmber
import com.example.ui.theme.BadgeUploadedGreen
import com.example.ui.theme.JetBrainsMono

/**
 * Floating Smart Batch Quick-Select toolbar:
 * Select First N, Select Last N, Select Range (# to #), Resume Checkpoint, Select All, Invert, Clear.
 */
@Composable
fun FloatingQuickSelectBar(
    visibleCount: Int,
    selectedCount: Int,
    selectedTotalBytes: Long,
    isPickerMode: Boolean,
    folderProgress: FolderBatchProgress?,
    onOpenFirstNDialog: () -> Unit,
    onOpenLastNDialog: () -> Unit,
    onOpenRangeDialog: () -> Unit,
    onResumeFromCheckpoint: () -> Unit,
    onSelectAll: () -> Unit,
    onInvert: () -> Unit,
    onClear: () -> Unit,
    onOpenBatchQueue: () -> Unit,
    onReturnPicker: () -> Unit,
    onShareDirect: () -> Unit,
    onMoveSelected: () -> Unit,
    onCopySelected: () -> Unit,
    onFavoriteSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header: selected count • total size + primary CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$selectedCount / $visibleCount selected",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = BatchPickerHelper.formatSize(selectedTotalBytes) +
                            if (selectedCount > 100) " • Use Chunk Share" else "",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selectedCount > 100) BadgeSelectedAmber else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }

                if (isPickerMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (selectedCount > 50) {
                            OutlinedButton(
                                onClick = onOpenBatchQueue,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("picker_chunk_share_btn"),
                            ) {
                                Text("Chunks")
                            }
                        }
                        Button(
                            onClick = onReturnPicker,
                            enabled = selectedCount > 0,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("picker_return_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send ($selectedCount)")
                        }
                    }
                } else if (selectedCount > 0) {
                    Button(
                        onClick = onOpenBatchQueue,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("open_chunk_queue_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chunk Share")
                    }
                }
            }

            // Quick-select chips row (Bengali + English labels)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickChip(
                    label = "প্রথম N টি",
                    icon = Icons.Filled.FormatListNumbered,
                    testTag = "quick_first_n_chip",
                    onClick = onOpenFirstNDialog,
                )
                QuickChip(
                    label = "শেষ N টি",
                    icon = Icons.Filled.FormatListNumbered,
                    testTag = "quick_last_n_chip",
                    onClick = onOpenLastNDialog,
                )
                QuickChip(
                    label = "রেঞ্জ #–#",
                    icon = Icons.Filled.FilterList,
                    testTag = "quick_range_chip",
                    onClick = onOpenRangeDialog,
                )
                if (folderProgress != null && folderProgress.lastUploadedIndex > 0) {
                    QuickChip(
                        label = "Resume #${folderProgress.lastUploadedIndex + 1}+",
                        icon = Icons.Filled.Refresh,
                        highlight = BadgeUploadedGreen,
                        testTag = "quick_resume_chip",
                        onClick = onResumeFromCheckpoint,
                    )
                }
                QuickChip(
                    label = "All",
                    icon = Icons.Filled.SelectAll,
                    testTag = "quick_all_chip",
                    onClick = onSelectAll,
                )
                QuickChip(
                    label = "Invert",
                    icon = Icons.Filled.FlipToBack,
                    testTag = "quick_invert_chip",
                    onClick = onInvert,
                )
                QuickChip(
                    label = "Clear",
                    icon = Icons.Filled.Close,
                    testTag = "quick_clear_chip",
                    onClick = onClear,
                )
            }

            // Batch file action icons row (when items are selected and not strictly picking)
            if (selectedCount > 0 && !isPickerMode) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BatchIconAction(
                        label = "Share",
                        icon = Icons.Filled.Share,
                        testTag = "batch_share_action",
                        onClick = onShareDirect,
                    )
                    BatchIconAction(
                        label = "Move",
                        icon = Icons.AutoMirrored.Filled.DriveFileMove,
                        testTag = "batch_move_action",
                        onClick = onMoveSelected,
                    )
                    BatchIconAction(
                        label = "Copy",
                        icon = Icons.Filled.ContentCopy,
                        testTag = "batch_copy_action",
                        onClick = onCopySelected,
                    )
                    BatchIconAction(
                        label = "Fav",
                        icon = Icons.Filled.Favorite,
                        testTag = "batch_fav_action",
                        onClick = onFavoriteSelected,
                    )
                    BatchIconAction(
                        label = "Delete",
                        icon = Icons.Filled.Delete,
                        tint = MaterialTheme.colorScheme.error,
                        testTag = "batch_delete_action",
                        onClick = onDeleteSelected,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    highlight: Color? = null,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = highlight?.copy(alpha = 0.2f) ?: MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = highlight ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = highlight ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BatchIconAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
        )
    }
}

/**
 * Chunked Share Queue Bottom Sheet:
 * Prevents Android Binder TransactionTooLargeException by splitting large selections
 * (e.g., 500 items for Telegram/Google Drive) into safe chunks (25 / 50 / 100 / custom)
 * and remembering completed batches with green checkmarks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchChunkShareSheet(
    session: BatchSession?,
    defaultChunkSize: Int,
    selectedCount: Int,
    selectedTotalBytes: Long,
    folderProgress: FolderBatchProgress?,
    onSetChunkSize: (Int) -> Unit,
    onSendChunk: (Int) -> Unit,
    onSendNextChunk: () -> Unit,
    onMarkChunkDone: (Int) -> Unit,
    onResetUploadedMarks: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customChunkInput by remember(defaultChunkSize) { mutableStateOf(defaultChunkSize.toString()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Smart Chunk Share • ব্যাচ শেয়ার কিউ",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "$selectedCount items • ${BatchPickerHelper.formatSize(selectedTotalBytes)}",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            // Chunk size presets
            Text(
                text = "Items per batch (Prevents Telegram/Drive crash)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(25, 50, 75, 100, 150).forEach { preset ->
                    FilterChip(
                        selected = (session?.chunkSize ?: defaultChunkSize) == preset,
                        onClick = {
                            customChunkInput = preset.toString()
                            onSetChunkSize(preset)
                        },
                        label = { Text("$preset / batch") },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = customChunkInput,
                    onValueChange = { customChunkInput = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Custom chunk") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = {
                        val value = customChunkInput.toIntOrNull()?.coerceIn(1, 500) ?: 50
                        onSetChunkSize(value)
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Apply")
                }
            }

            if (session != null && session.totalChunks > 0) {
                val doneCount = session.completedChunkIndices.size
                val fraction = doneCount.toFloat() / session.totalChunks.toFloat()

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${session.folderName}: Batch $doneCount / ${session.totalChunks} done",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${(fraction * 100).toInt()}%",
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelLarge,
                                color = BadgeUploadedGreen,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = BadgeUploadedGreen,
                        )

                        // Individual batch rows (max 6 visible scroll-free or compact pills)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val maxDisplay = minOf(session.totalChunks, 12)
                            for (i in 0 until maxDisplay) {
                                val start = i * session.chunkSize + 1
                                val end = minOf((i + 1) * session.chunkSize, session.totalItems)
                                val isDone = i in session.completedChunkIndices
                                val isNext = i == session.nextPendingChunkIndex()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            when {
                                                isDone -> BadgeUploadedGreen.copy(alpha = 0.14f)
                                                isNext -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                            }
                                        )
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (isDone) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = BadgeUploadedGreen,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Text(
                                            text = "Batch ${i + 1}  (#$start–#$end)",
                                            fontFamily = JetBrainsMono,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (!isDone) {
                                            TextButton(onClick = { onMarkChunkDone(i) }) {
                                                Text("Done")
                                            }
                                        }
                                        Button(
                                            onClick = { onSendChunk(i) },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = if (isDone) {
                                                ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                                )
                                            } else {
                                                ButtonDefaults.buttonColors()
                                            },
                                        ) {
                                            Text(if (isDone) "Resend" else "Send")
                                        }
                                    }
                                }
                            }
                            if (session.totalChunks > maxDisplay) {
                                Text(
                                    text = "+ ${session.totalChunks - maxDisplay} more batches queued",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Primary Next Batch action
                Button(
                    onClick = onSendNextChunk,
                    enabled = !session.isAllDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("send_next_batch_btn"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    val next = session.nextPendingChunkIndex()
                    Text(
                        text = if (next == null) "All Batches Completed ✓"
                        else "Send Next Batch (Batch ${next + 1})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (folderProgress != null && folderProgress.uploadedIds.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Saved checkpoint: ${folderProgress.uploadedIds.size} uploaded (last #${folderProgress.lastUploadedIndex})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onResetUploadedMarks) {
                        Text("Reset Marks", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
