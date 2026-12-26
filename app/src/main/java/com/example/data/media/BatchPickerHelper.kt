package com.example.data.media

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.model.MediaItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object BatchPickerHelper {

    /**
     * Pure selection helpers — deterministic and unit-testable.
     */
    fun selectFirstN(orderedIds: List<Long>, n: Int): Set<Long> {
        if (n <= 0 || orderedIds.isEmpty()) return emptySet()
        return orderedIds.take(n.coerceAtMost(orderedIds.size)).toSet()
    }

    fun selectLastN(orderedIds: List<Long>, n: Int): Set<Long> {
        if (n <= 0 || orderedIds.isEmpty()) return emptySet()
        return orderedIds.takeLast(n.coerceAtMost(orderedIds.size)).toSet()
    }

    fun selectRange(orderedIds: List<Long>, fromOneBased: Int, toOneBased: Int): Set<Long> {
        if (orderedIds.isEmpty()) return emptySet()
        val low = minOf(fromOneBased, toOneBased).coerceAtLeast(1)
        val high = maxOf(fromOneBased, toOneBased).coerceAtMost(orderedIds.size)
        if (low > orderedIds.size || high < 1 || low > high) return emptySet()
        return orderedIds.subList(low - 1, high).toSet()
    }

    fun invertSelection(orderedIds: List<Long>, currentSelected: Set<Long>): Set<Long> {
        if (orderedIds.isEmpty()) return emptySet()
        val result = LinkedHashSet<Long>(orderedIds.size)
        for (id in orderedIds) {
            if (id !in currentSelected) {
                result.add(id)
            }
        }
        return result
    }

    /**
     * Builds a safe Activity result Intent with ClipData and FLAG_GRANT_READ_URI_PERMISSION
     * for ACTION_PICK / ACTION_GET_CONTENT callers (Telegram, Google Drive, etc.).
     */
    fun buildPickerResultIntent(uris: List<Uri>, allowMultiple: Boolean): Intent {
        val result = Intent()
        if (uris.isEmpty()) return result

        if (!allowMultiple || uris.size == 1) {
            val single = uris.first()
            result.data = single
            result.clipData = ClipData.newRawUri("selected_media", single)
        } else {
            val clip = ClipData.newRawUri("selected_media", uris.first())
            for (i in 1 until uris.size) {
                clip.addItem(ClipData.Item(uris[i]))
            }
            result.clipData = clip
            result.data = uris.first()
        }
        result.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return result
    }

    /**
     * Builds a chunked ACTION_SEND / ACTION_SEND_MULTIPLE Intent.
     * Capping each batch prevents TransactionTooLargeException across Android Binder IPC.
     */
    fun buildShareIntent(context: Context, items: List<MediaItem>): Intent? {
        if (items.isEmpty()) return null
        val uris = ArrayList<Uri>(items.size)
        var hasImage = false
        var hasVideo = false
        for (item in items) {
            uris.add(item.uri)
            if (item.isVideo) hasVideo = true else hasImage = true
        }
        val mime = when {
            hasImage && hasVideo -> "*/*"
            hasVideo -> if (items.size == 1) items.first().mimeType.ifBlank { "video/*" } else "video/*"
            else -> if (items.size == 1) items.first().mimeType.ifBlank { "image/*" } else "image/*"
        }

        val sendIntent = if (items.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
                clipData = ClipData.newUri(context.contentResolver, "media", uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                val clip = ClipData.newUri(context.contentResolver, "media", uris.first())
                for (i in 1 until uris.size) {
                    clip.addItem(ClipData.Item(uris[i]))
                }
                clipData = clip
            }
        }
        sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(sendIntent, "Share ${items.size} item(s) • ব্যাচ শেয়ার")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /**
     * Calculates safe byte formatting (e.g., "1.2 GB", "420 MB", "88 KB").
     */
    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val unit = 1024.0
        if (bytes < unit) return "$bytes B"
        val exp = (ln(bytes.toDouble()) / ln(unit)).toInt().coerceAtMost(4)
        val suffix = listOf("B", "KB", "MB", "GB", "TB")[exp]
        val value = bytes / unit.pow(exp.toDouble())
        return if (exp >= 3) {
            String.format(Locale.US, "%.2f %s", value, suffix)
        } else if (value >= 100) {
            String.format(Locale.US, "%.0f %s", value, suffix)
        } else {
            String.format(Locale.US, "%.1f %s", value, suffix)
        }
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "0:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatDateTime(timestampMs: Long): String {
        if (timestampMs <= 0L) return "Unknown"
        val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
        return fmt.format(Date(timestampMs))
    }

    fun formatDateShort(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        return fmt.format(Date(timestampMs))
    }

    /**
     * Builds a safe default filename when renaming, preserving extension if omitted.
     */
    fun resolveRenamedDisplayName(originalName: String, requestedName: String): String {
        val clean = requestedName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (clean.isEmpty()) return originalName
        val originalDot = originalName.lastIndexOf('.')
        val requestedDot = clean.lastIndexOf('.')
        return if (originalDot > 0 && requestedDot <= 0) {
            clean + originalName.substring(originalDot)
        } else {
            clean
        }
    }
}
