package com.example.data.media

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.database.ContentObserver
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.example.data.model.DuplicateGroup
import com.example.data.model.FileOpProgress
import com.example.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

sealed interface DeleteOutcome {
    data class Deleted(val count: Int) : DeleteOutcome
    data class NeedsPermission(val intentSender: IntentSender) : DeleteOutcome
    data class Failed(val message: String) : DeleteOutcome
}

sealed interface RenameOutcome {
    data class Renamed(val newName: String) : RenameOutcome
    data class NeedsPermission(val intentSender: IntentSender) : RenameOutcome
    data class Failed(val message: String) : RenameOutcome
}

sealed interface TransferOutcome {
    data class Completed(val succeeded: Int, val failed: Int) : TransferOutcome
    data class NeedsPermission(val intentSender: IntentSender) : TransferOutcome
    data class Failed(val message: String) : TransferOutcome
}

class MediaStoreRepository(private val context: Context) {

    private val resolver: ContentResolver get() = context.contentResolver

    fun observeMediaChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
        resolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
        trySend(Unit)
        awaitClose {
            resolver.unregisterContentObserver(observer)
        }
    }.conflate()

    suspend fun loadAllMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        val images = queryCollection(isVideo = false)
        val videos = queryCollection(isVideo = true)
        val combined = ArrayList<MediaItem>(images.size + videos.size)
        combined.addAll(images)
        combined.addAll(videos)
        combined.sortByDescending { it.sortDateMs }
        combined
    }

    private fun queryCollection(isVideo: Boolean): List<MediaItem> {
        val collection = if (isVideo) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
        }

        val projectionList = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATA,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.MediaColumns.RELATIVE_PATH)
            projectionList.add(MediaStore.MediaColumns.DATE_TAKEN)
        } else if (isVideo) {
            projectionList.add(MediaStore.Video.VideoColumns.DATE_TAKEN)
        } else {
            projectionList.add(MediaStore.Images.ImageColumns.DATE_TAKEN)
        }
        if (isVideo) {
            projectionList.add(MediaStore.Video.VideoColumns.DURATION)
        }

        val result = ArrayList<MediaItem>()
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"

        runCatching {
            resolver.query(collection, projectionList.toTypedArray(), null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val bucketIdCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val dateModCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else -1
                val dateTakenCol = cursor.getColumnIndex(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.MediaColumns.DATE_TAKEN
                    } else if (isVideo) {
                        MediaStore.Video.VideoColumns.DATE_TAKEN
                    } else {
                        MediaStore.Images.ImageColumns.DATE_TAKEN
                    }
                )
                val durationCol = if (isVideo) {
                    cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else "media_$id"
                    val bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol).orEmpty() else ""
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val relPath = if (relPathCol >= 0) {
                        cursor.getString(relPathCol).orEmpty()
                    } else {
                        deriveRelativePath(filePath)
                    }
                    val bucketName = if (bucketNameCol >= 0) {
                        cursor.getString(bucketNameCol).orEmpty().ifBlank {
                            relPath.trimEnd('/').substringAfterLast('/', "Storage")
                        }
                    } else {
                        "Storage"
                    }
                    val mime = if (mimeCol >= 0) {
                        cursor.getString(mimeCol).orEmpty().ifBlank {
                            if (isVideo) "video/*" else "image/*"
                        }
                    } else {
                        if (isVideo) "video/*" else "image/*"
                    }
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
                    val dateMod = if (dateModCol >= 0) cursor.getLong(dateModCol) else dateAdded
                    val dateTaken = if (dateTakenCol >= 0) cursor.getLong(dateTakenCol) else 0L
                    val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L

                    result.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = displayName,
                            bucketId = bucketId,
                            bucketName = bucketName,
                            relativePath = relPath,
                            filePath = filePath,
                            mimeType = mime,
                            sizeBytes = size,
                            width = width,
                            height = height,
                            durationMs = duration,
                            dateTakenMs = dateTaken,
                            dateModifiedSec = dateMod,
                            isVideo = isVideo,
                        )
                    )
                }
            }
        }
        return result
    }

    private fun deriveRelativePath(fullPath: String): String {
        val marker = "/storage/emulated/0/"
        return if (fullPath.startsWith(marker)) {
            val sub = fullPath.removePrefix(marker)
            val idx = sub.lastIndexOf('/')
            if (idx > 0) sub.substring(0, idx + 1) else ""
        } else {
            val parent = File(fullPath).parent ?: ""
            if (parent.isNotBlank()) "${File(parent).name}/" else ""
        }
    }

    suspend fun createFolder(rootDirName: String, folderName: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = folderName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
                require(safeName.isNotBlank()) { "Folder name cannot be empty" }
                val relativePath = "$rootDirName/$safeName/"
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    val dir = File(Environment.getExternalStoragePublicDirectory(rootDirName), safeName)
                    if (!dir.exists()) {
                        dir.mkdirs()
                    }
                } else {
                    // Best-effort physical directory creation; MediaStore will materialize when files are added.
                    runCatching {
                        val dir = File(Environment.getExternalStoragePublicDirectory(rootDirName), safeName)
                        if (!dir.exists()) dir.mkdirs()
                    }
                }
                relativePath
            }
        }

    suspend fun copyOrMoveItems(
        items: List<MediaItem>,
        targetRelativePath: String,
        isMove: Boolean,
        onProgress: (FileOpProgress) -> Unit,
    ): TransferOutcome = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext TransferOutcome.Completed(0, 0)
        val cleanTarget = targetRelativePath.trim().trimEnd('/') + "/"

        var succeeded = 0
        var failed = 0
        val toDeleteAfterMove = ArrayList<MediaItem>()

        for ((index, item) in items.withIndex()) {
            onProgress(
                FileOpProgress(
                    title = if (isMove) "Moving media…" else "Copying media…",
                    completed = index,
                    total = items.size,
                    currentFileName = item.displayName,
                )
            )
            // Skip items already in target directory during Move
            if (isMove && item.relativePath.equals(cleanTarget, ignoreCase = true)) {
                succeeded++
                continue
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val ok = copyItemScopedStorage(item, cleanTarget)
                if (ok) {
                    succeeded++
                    if (isMove) toDeleteAfterMove.add(item)
                } else {
                    failed++
                }
            } else {
                val ok = copyOrMoveLegacy(item, cleanTarget, isMove)
                if (ok) succeeded++ else failed++
            }
        }

        // Remove source items after verified copy on Android 10+
        if (isMove && toDeleteAfterMove.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uris = toDeleteAfterMove.map { it.uri }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Attempt direct delete if app owns or holds MANAGE_MEDIA; otherwise ask system permission
                val remaining = ArrayList<Uri>()
                for (uri in uris) {
                    val deleted = runCatching { resolver.delete(uri, null, null) > 0 }.getOrDefault(false)
                    if (!deleted) remaining.add(uri)
                }
                if (remaining.isNotEmpty()) {
                    val pi = MediaStore.createDeleteRequest(resolver, remaining)
                    return@withContext TransferOutcome.NeedsPermission(pi.intentSender)
                }
            } else {
                for (uri in uris) {
                    try {
                        resolver.delete(uri, null, null)
                    } catch (e: RecoverableSecurityException) {
                        return@withContext TransferOutcome.NeedsPermission(e.userAction.actionIntent.intentSender)
                    } catch (_: Exception) {
                        failed++
                    }
                }
            }
        }

        onProgress(
            FileOpProgress(
                title = if (isMove) "Move complete" else "Copy complete",
                completed = items.size,
                total = items.size,
            )
        )
        TransferOutcome.Completed(succeeded = succeeded, failed = failed)
    }

    private fun copyItemScopedStorage(item: MediaItem, targetRelativePath: String): Boolean {
        val collection = if (item.isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, targetRelativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val destUri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return false
        return try {
            resolver.openInputStream(item.uri)?.use { input ->
                resolver.openOutputStream(destUri)?.use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                } ?: throw IllegalStateException("Unable to open output stream")
            } ?: throw IllegalStateException("Unable to open input stream")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(destUri, publish, null, null)
            }
            true
        } catch (_: Exception) {
            runCatching { resolver.delete(destUri, null, null) }
            false
        }
    }

    private fun copyOrMoveLegacy(item: MediaItem, targetRelativePath: String, isMove: Boolean): Boolean {
        return try {
            val destDir = File(Environment.getExternalStorageDirectory(), targetRelativePath.trimEnd('/'))
            if (!destDir.exists()) destDir.mkdirs()
            val destFile = resolveUniqueFile(destDir, item.displayName)
            val srcFile = if (item.filePath.isNotBlank()) File(item.filePath) else null
            if (srcFile != null && srcFile.exists()) {
                if (isMove && srcFile.renameTo(destFile)) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(srcFile.absolutePath, destFile.absolutePath),
                        null,
                        null,
                    )
                    return true
                }
                FileInputStream(srcFile).use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                if (isMove) {
                    srcFile.delete()
                }
            } else {
                resolver.openInputStream(item.uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: return false
                if (isMove) {
                    resolver.delete(item.uri, null, null)
                }
            }
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), null, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveUniqueFile(dir: File, displayName: String): File {
        var candidate = File(dir, displayName)
        if (!candidate.exists()) return candidate
        val dot = displayName.lastIndexOf('.')
        val base = if (dot > 0) displayName.substring(0, dot) else displayName
        val ext = if (dot > 0) displayName.substring(dot) else ""
        var counter = 1
        while (candidate.exists() && counter < 5000) {
            candidate = File(dir, "${base}_$counter$ext")
            counter++
        }
        return candidate
    }

    suspend fun renameItem(item: MediaItem, requestedName: String): RenameOutcome =
        withContext(Dispatchers.IO) {
            val newName = BatchPickerHelper.resolveRenamedDisplayName(item.displayName, requestedName)
            if (newName == item.displayName) return@withContext RenameOutcome.Renamed(newName)
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, newName)
                }
                val updated = resolver.update(item.uri, values, null, null)
                if (updated > 0) {
                    RenameOutcome.Renamed(newName)
                } else {
                    RenameOutcome.Failed("Could not rename ${item.displayName}")
                }
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val pi = MediaStore.createWriteRequest(resolver, listOf(item.uri))
                    RenameOutcome.NeedsPermission(pi.intentSender)
                } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    RenameOutcome.NeedsPermission(e.userAction.actionIntent.intentSender)
                } else {
                    RenameOutcome.Failed(e.message ?: "Permission denied")
                }
            } catch (e: Exception) {
                RenameOutcome.Failed(e.message ?: "Rename failed")
            }
        }

    suspend fun deleteItems(items: List<MediaItem>): DeleteOutcome = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext DeleteOutcome.Deleted(0)
        val uris = items.map { it.uri }

        // On Android 11+, if MANAGE_MEDIA is granted we still prefer createDeleteRequest or direct delete
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val canManage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                MediaStore.canManageMedia(context)
            if (canManage) {
                var deletedCount = 0
                for (uri in uris) {
                    val ok = runCatching { resolver.delete(uri, null, null) > 0 }.getOrDefault(false)
                    if (ok) deletedCount++
                }
                return@withContext DeleteOutcome.Deleted(deletedCount)
            }
            return@withContext try {
                val pi = MediaStore.createDeleteRequest(resolver, uris)
                DeleteOutcome.NeedsPermission(pi.intentSender)
            } catch (e: Exception) {
                DeleteOutcome.Failed(e.message ?: "Unable to request deletion")
            }
        }

        var deleted = 0
        for (uri in uris) {
            try {
                if (resolver.delete(uri, null, null) > 0) deleted++
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    return@withContext DeleteOutcome.NeedsPermission(e.userAction.actionIntent.intentSender)
                }
            } catch (_: Exception) {
            }
        }
        DeleteOutcome.Deleted(deleted)
    }

    /**
     * Memory-safe Duplicate File Finder:
     * 1. Group all media by identical exact file size (> 0 bytes).
     * 2. For size-collision candidates, compute a partial SHA-256 hash using up to 64 KB
     *    from head, middle, and tail — fast even for huge videos on 4 GB RAM phones.
     */
    suspend fun findDuplicates(
        items: List<MediaItem>,
        onProgress: (FileOpProgress) -> Unit,
    ): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        val bySize = items
            .filter { it.sizeBytes > 0L }
            .groupBy { it.sizeBytes }
            .filter { it.value.size >= 2 }

        val candidateList = bySize.values.flatten()
        if (candidateList.isEmpty()) return@withContext emptyList()

        val hashBuckets = HashMap<String, MutableList<MediaItem>>()
        for ((idx, item) in candidateList.withIndex()) {
            if (idx % 5 == 0 || idx == candidateList.lastIndex) {
                onProgress(
                    FileOpProgress(
                        title = "Scanning duplicates…",
                        completed = idx + 1,
                        total = candidateList.size,
                        currentFileName = item.displayName,
                    )
                )
            }
            val partialHash = computePartialHash(item) ?: continue
            val key = "${item.sizeBytes}:$partialHash"
            hashBuckets.getOrPut(key) { mutableListOf() }.add(item)
        }

        hashBuckets.entries
            .filter { it.value.size >= 2 }
            .map { (key, list) ->
                DuplicateGroup(
                    hashKey = key,
                    sizeBytes = list.first().sizeBytes,
                    items = list.sortedBy { it.sortDateMs },
                )
            }
            .sortedByDescending { it.reclaimableBytes }
    }

    private fun computePartialHash(item: MediaItem): String? {
        val chunkSize = 64 * 1024
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(chunkSize)
        return try {
            resolver.openAssetFileDescriptor(item.uri, "r")?.use { afd ->
                FileInputStream(afd.fileDescriptor).use { fis ->
                    val channel = fis.channel
                    val fileSize = item.sizeBytes.coerceAtLeast(0L)
                    // Head 64 KB
                    channel.position(0L)
                    val headRead = fis.read(buffer, 0, chunkSize)
                    if (headRead > 0) digest.update(buffer, 0, headRead)

                    // Middle 64 KB
                    if (fileSize > chunkSize * 2L) {
                        channel.position(fileSize / 2L)
                        val midRead = fis.read(buffer, 0, chunkSize)
                        if (midRead > 0) digest.update(buffer, 0, midRead)
                    }

                    // Tail 64 KB
                    if (fileSize > chunkSize.toLong()) {
                        val tailPos = (fileSize - chunkSize).coerceAtLeast(0L)
                        channel.position(tailPos)
                        val tailRead = fis.read(buffer, 0, chunkSize)
                        if (tailRead > 0) digest.update(buffer, 0, tailRead)
                    }
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }.take(24)
        } catch (_: Exception) {
            null
        }
    }
}
