package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.R
import com.example.data.media.BatchPickerHelper
import com.example.data.model.MediaItem
import com.example.ui.theme.BadgeScrimDark
import com.example.ui.theme.BadgeSelectedAmber
import com.example.ui.theme.BadgeUploadedGreen
import com.example.ui.theme.JetBrainsMono

@Composable
fun MediaGrid(
    items: List<MediaItem>,
    columns: Int,
    gridState: LazyGridState,
    isSelectionMode: Boolean,
    selectedIds: Set<Long>,
    favoriteIds: Set<Long>,
    uploadedIds: Set<Long>,
    bottomPaddingDp: Int,
    onItemClick: (MediaItem, Int) -> Unit,
    onItemLongClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Lower pixel target size when grid has more columns -> saves RAM on Galaxy A12
    val targetPx = remember(columns) {
        when (columns) {
            2 -> 420
            3 -> 300
            4 -> 220
            else -> 180
        }
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(columns.coerceIn(2, 5)),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 3.dp,
            end = 3.dp,
            top = 4.dp,
            bottom = bottomPaddingDp.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> item.id },
            contentType = { _, item -> if (item.isVideo) "video" else "image" },
        ) { index, item ->
            val isSelected = item.id in selectedIds
            val isFavorite = item.id in favoriteIds
            val isUploaded = item.id in uploadedIds
            MediaGridTile(
                item = item,
                oneBasedIndex = index + 1,
                thumbSizePx = targetPx,
                compact = columns >= 4,
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                isFavorite = isFavorite,
                isUploaded = isUploaded,
                onClick = { onItemClick(item, index) },
                onLongClick = { onItemLongClick(item) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGridTile(
    item: MediaItem,
    oneBasedIndex: Int,
    thumbSizePx: Int,
    compact: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isFavorite: Boolean,
    isUploaded: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(item.uri, thumbSizePx, item.isVideo) {
        ImageRequest.Builder(context)
            .data(item.uri)
            .size(thumbSizePx)
            .apply {
                if (item.isVideo) {
                    videoFrameMillis(500L)
                }
            }
            .build()
    }

    val cdText = stringResource(R.string.cd_media_thumb) + " #$oneBasedIndex ${item.displayName}"
    val borderModifier = if (isSelected) {
        Modifier.border(2.5.dp, BadgeSelectedAmber, RoundedCornerShape(4.dp))
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(borderModifier)
            .semantics { contentDescription = cdText }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isSelected) 2.5.dp else 0.dp)
                .clip(RoundedCornerShape(if (isSelected) 2.dp else 0.dp)),
        )

        // Subtle dark tint overlay when selected
        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BadgeSelectedAmber.copy(alpha = 0.22f))
            )
        }

        // Exact item index badge (#1, #2, ..., #500) during Selection / Range mode
        AnimatedVisibility(
            visible = isSelectionMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSelected) BadgeSelectedAmber else BadgeScrimDark)
                    .padding(horizontal = if (compact) 4.dp else 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "#$oneBasedIndex",
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 9.sp else 10.sp,
                    lineHeight = if (compact) 11.sp else 12.sp,
                    color = if (isSelected) Color(0xFF1A1200) else Color.White,
                )
            }
        }

        // Uploaded batch checkpoint checkmark (survives restart via DataStore)
        if (isUploaded && !isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(if (compact) 18.dp else 22.dp)
                    .clip(CircleShape)
                    .background(BadgeUploadedGreen),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudDone,
                    contentDescription = stringResource(R.string.cd_uploaded),
                    tint = Color.White,
                    modifier = Modifier.size(if (compact) 11.dp else 13.dp),
                )
            }
        } else if (isSelectionMode) {
            // Selection checkbox ring in top-right
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(if (compact) 18.dp else 22.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) BadgeSelectedAmber else Color.Black.copy(alpha = 0.45f)
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.85f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.cd_selected),
                        tint = Color(0xFF1A1200),
                        modifier = Modifier.size(if (compact) 12.dp else 14.dp),
                    )
                }
            }
        }

        // Favorite heart indicator (bottom-left)
        if (isFavorite) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(BadgeScrimDark)
                    .padding(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = stringResource(R.string.cd_favorite),
                    tint = Color(0xFFFB7185),
                    modifier = Modifier.size(if (compact) 10.dp else 12.dp),
                )
            }
        }

        // Video play + duration pill (bottom-right)
        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(BadgeScrimDark)
                    .padding(horizontal = if (compact) 4.dp else 5.dp, vertical = 2.dp),
            ) {
                androidx.compose.foundation.layout.Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_video_badge),
                        tint = Color.White,
                        modifier = Modifier.size(if (compact) 10.dp else 12.dp),
                    )
                    if (!compact && item.durationMs > 0L) {
                        Text(
                            text = BatchPickerHelper.formatDuration(item.durationMs),
                            fontFamily = JetBrainsMono,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        // Subtle "already sent" corner tag if both uploaded & selected
        if (isUploaded && isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(BadgeUploadedGreen)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = stringResource(R.string.cd_uploaded),
                    tint = Color.White,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}
