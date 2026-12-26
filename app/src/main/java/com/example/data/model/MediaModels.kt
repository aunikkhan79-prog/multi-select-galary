package com.example.data.model

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val bucketId: String,
    val bucketName: String,
    val relativePath: String,
    val filePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val dateTakenMs: Long,
    val dateModifiedSec: Long,
    val isVideo: Boolean,
) {
    val sortDateMs: Long
        get() = if (dateTakenMs > 0L) dateTakenMs else dateModifiedSec * 1000L

    val isScreenshot: Boolean
        get() = bucketName.contains("screenshot", ignoreCase = true) ||
            relativePath.contains("screenshot", ignoreCase = true) ||
            displayName.startsWith("Screenshot", ignoreCase = true)

    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width} × ${height}" else "Unknown"

    val folderKey: String
        get() = if (bucketId.isNotBlank()) "$bucketId:$bucketName" else bucketName.ifBlank { "All" }
}

@Immutable
data class AlbumItem(
    val bucketId: String,
    val name: String,
    val relativePath: String,
    val coverUri: Uri?,
    val itemCount: Int,
    val photoCount: Int,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val isCustomEmpty: Boolean = false,
) {
    val folderKey: String
        get() = if (bucketId.isNotBlank()) "$bucketId:$name" else name
}

enum class GalleryTab(val labelEn: String, val labelBn: String) {
    ALL("All", "সব"),
    ALBUMS("Albums", "অ্যালবাম"),
    VIDEOS("Videos", "ভিডিও"),
    FAVORITES("Favorites", "পছন্দ"),
    TOOLS("Tools", "টুলস"),
}

enum class SortOption(val labelEn: String, val labelBn: String) {
    DATE_NEWEST("Date: Newest", "নতুন আগে"),
    DATE_OLDEST("Date: Oldest", "পুরনো আগে"),
    NAME_ASC("Name: A–Z", "নাম A–Z"),
    NAME_DESC("Name: Z–A", "নাম Z–A"),
    SIZE_LARGEST("Size: Largest", "বড় আগে"),
    SIZE_SMALLEST("Size: Smallest", "ছোট আগে"),
}

enum class MediaFilter(val labelEn: String, val labelBn: String, val minSizeBytes: Long = 0L) {
    ALL("All", "সব"),
    PHOTOS("Photos", "ছবি"),
    VIDEOS("Videos", "ভিডিও"),
    SCREENSHOTS("Screenshots", "স্ক্রিনশট"),
    LARGE_20MB("> 20 MB", "২০ MB+"),
    LARGE_50MB("> 50 MB", "৫০ MB+"),
    LARGE_100MB("> 100 MB", "১০০ MB+"),
    ;

    fun sizeThresholdBytes(): Long = when (this) {
        LARGE_20MB -> 20L * 1024L * 1024L
        LARGE_50MB -> 50L * 1024L * 1024L
        LARGE_100MB -> 100L * 1024L * 1024L
        else -> 0L
    }
}

enum class ThemeMode(val labelEn: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
}

enum class TargetRootFolder(val directoryName: String, val label: String) {
    PICTURES("Pictures", "Pictures/"),
    DCIM("DCIM", "DCIM/"),
    MOVIES("Movies", "Movies/"),
}

@Immutable
data class FolderBatchProgress(
    val folderKey: String,
    val folderName: String,
    val lastUploadedIndex: Int,
    val chunkSize: Int,
    val uploadedIds: Set<Long>,
    val updatedAtMs: Long,
)

@Immutable
data class BatchSession(
    val folderKey: String,
    val folderName: String,
    val itemIds: List<Long>,
    val chunkSize: Int,
    val currentChunkIndex: Int,
    val completedChunkIndices: Set<Int>,
    val isPickerReturn: Boolean = false,
) {
    val totalItems: Int get() = itemIds.size
    val totalChunks: Int
        get() = if (totalItems == 0 || chunkSize <= 0) 0
        else (totalItems + chunkSize - 1) / chunkSize

    val isAllDone: Boolean
        get() = totalChunks > 0 && completedChunkIndices.size >= totalChunks

    fun chunkItemIds(chunkIdx: Int): List<Long> {
        if (chunkIdx < 0 || chunkIdx >= totalChunks) return emptyList()
        val start = chunkIdx * chunkSize
        val end = minOf(start + chunkSize, totalItems)
        return itemIds.subList(start, end)
    }

    fun nextPendingChunkIndex(): Int? {
        for (i in 0 until totalChunks) {
            if (i !in completedChunkIndices) return i
        }
        return null
    }
}

@Immutable
data class DuplicateGroup(
    val hashKey: String,
    val sizeBytes: Long,
    val items: List<MediaItem>,
) {
    val reclaimableBytes: Long
        get() = sizeBytes * (items.size - 1).coerceAtLeast(0)
}

@Immutable
data class FileOpProgress(
    val title: String,
    val completed: Int,
    val total: Int,
    val currentFileName: String = "",
) {
    val fraction: Float
        get() = if (total > 0) completed.toFloat() / total.toFloat() else 0f
}

@Immutable
data class PickerRequest(
    val isPickerMode: Boolean = false,
    val action: String = "",
    val mimeType: String = "*/*",
    val allowMultiple: Boolean = false,
    val viewUri: Uri? = null,
) {
    val wantsImagesOnly: Boolean
        get() = mimeType.startsWith("image/") || mimeType == "vnd.android.cursor.dir/image"

    val wantsVideosOnly: Boolean
        get() = mimeType.startsWith("video/") || mimeType == "vnd.android.cursor.dir/video"
}

enum class MediaPermissionState {
    GRANTED,
    PARTIAL,
    DENIED,
}

sealed interface PendingFolderOp {
    val targetRelativePath: String
    val isMove: Boolean

    data class BatchOp(
        val items: List<MediaItem>,
        override val targetRelativePath: String,
        override val isMove: Boolean,
    ) : PendingFolderOp
}

sealed interface UiEvent {
    data class ShowMessage(val text: String) : UiEvent
    data class LaunchShareIntent(val intent: android.content.Intent, val chunkIndexCompleted: Int? = null) : UiEvent
    data class ReturnPickerResult(val uris: List<Uri>, val allowMultiple: Boolean) : UiEvent
    data class LaunchIntentSender(
        val intentSender: android.content.IntentSender,
        val purpose: IntentSenderPurpose,
    ) : UiEvent
}

enum class IntentSenderPurpose {
    DELETE,
    WRITE_MOVE,
    WRITE_RENAME,
}
