package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.FolderBatchProgress
import com.example.data.model.SortOption
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.batchDataStore: DataStore<Preferences> by preferencesDataStore(name = "batch_gallery_prefs")

class BatchPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val DEFAULT_CHUNK_SIZE = intPreferencesKey("default_chunk_size")
        val CUSTOM_FOLDERS = stringSetPreferencesKey("custom_folders")
        val SAVED_FOLDER_KEYS = stringSetPreferencesKey("saved_folder_keys")

        fun folderName(hash: String) = stringPreferencesKey("fp_name_$hash")
        fun folderLastIdx(hash: String) = intPreferencesKey("fp_last_idx_$hash")
        fun folderChunkSize(hash: String) = intPreferencesKey("fp_chunk_$hash")
        fun folderUpdated(hash: String) = longPreferencesKey("fp_updated_$hash")
        fun folderUploadedIds(hash: String) = stringPreferencesKey("fp_ids_$hash")
    }

    val themeMode: Flow<ThemeMode> = context.batchDataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.DARK)
    }

    val gridColumns: Flow<Int> = context.batchDataStore.data.map { prefs ->
        (prefs[Keys.GRID_COLUMNS] ?: 3).coerceIn(2, 5)
    }

    val sortOption: Flow<SortOption> = context.batchDataStore.data.map { prefs ->
        val raw = prefs[Keys.SORT_OPTION] ?: SortOption.DATE_NEWEST.name
        runCatching { SortOption.valueOf(raw) }.getOrDefault(SortOption.DATE_NEWEST)
    }

    val defaultChunkSize: Flow<Int> = context.batchDataStore.data.map { prefs ->
        (prefs[Keys.DEFAULT_CHUNK_SIZE] ?: 50).coerceIn(1, 500)
    }

    val customFolders: Flow<Set<String>> = context.batchDataStore.data.map { prefs ->
        prefs[Keys.CUSTOM_FOLDERS] ?: emptySet()
    }

    val folderProgressMap: Flow<Map<String, FolderBatchProgress>> =
        context.batchDataStore.data.map { prefs ->
            val keys = prefs[Keys.SAVED_FOLDER_KEYS] ?: emptySet()
            buildMap {
                keys.forEach { folderKey ->
                    val hash = hashKey(folderKey)
                    val name = prefs[Keys.folderName(hash)] ?: folderKey
                    val lastIdx = prefs[Keys.folderLastIdx(hash)] ?: 0
                    val chunkSize = prefs[Keys.folderChunkSize(hash)] ?: 50
                    val updated = prefs[Keys.folderUpdated(hash)] ?: 0L
                    val idsRaw = prefs[Keys.folderUploadedIds(hash)].orEmpty()
                    val ids = if (idsRaw.isBlank()) {
                        emptySet()
                    } else {
                        idsRaw.split(',').mapNotNull { it.toLongOrNull() }.toSet()
                    }
                    put(
                        folderKey,
                        FolderBatchProgress(
                            folderKey = folderKey,
                            folderName = name,
                            lastUploadedIndex = lastIdx,
                            chunkSize = chunkSize,
                            uploadedIds = ids,
                            updatedAtMs = updated,
                        )
                    )
                }
            }
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.batchDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setGridColumns(columns: Int) {
        context.batchDataStore.edit { it[Keys.GRID_COLUMNS] = columns.coerceIn(2, 5) }
    }

    suspend fun setSortOption(option: SortOption) {
        context.batchDataStore.edit { it[Keys.SORT_OPTION] = option.name }
    }

    suspend fun setDefaultChunkSize(size: Int) {
        context.batchDataStore.edit { it[Keys.DEFAULT_CHUNK_SIZE] = size.coerceIn(1, 500) }
    }

    suspend fun addCustomFolder(relativePath: String) {
        val clean = relativePath.trim().trimEnd('/') + "/"
        context.batchDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_FOLDERS] ?: emptySet()
            prefs[Keys.CUSTOM_FOLDERS] = current + clean
        }
    }

    suspend fun recordUploadedBatch(
        folderKey: String,
        folderName: String,
        newlyUploadedIds: Collection<Long>,
        lastUploadedIndex: Int,
        chunkSize: Int,
    ) {
        val hash = hashKey(folderKey)
        context.batchDataStore.edit { prefs ->
            val allKeys = prefs[Keys.SAVED_FOLDER_KEYS] ?: emptySet()
            prefs[Keys.SAVED_FOLDER_KEYS] = allKeys + folderKey

            val existingRaw = prefs[Keys.folderUploadedIds(hash)].orEmpty()
            val merged = LinkedHashSet<Long>()
            if (existingRaw.isNotBlank()) {
                existingRaw.split(',').mapNotNullTo(merged) { it.toLongOrNull() }
            }
            merged.addAll(newlyUploadedIds)
            // Keep preferences compact for low-RAM devices (cap at 15,000 IDs per folder)
            val trimmed = if (merged.size > 15_000) {
                merged.toList().takeLast(15_000)
            } else {
                merged.toList()
            }
            prefs[Keys.folderName(hash)] = folderName
            val prevLast = prefs[Keys.folderLastIdx(hash)] ?: 0
            prefs[Keys.folderLastIdx(hash)] = maxOf(prevLast, lastUploadedIndex)
            prefs[Keys.folderChunkSize(hash)] = chunkSize.coerceIn(1, 500)
            prefs[Keys.folderUpdated(hash)] = System.currentTimeMillis()
            prefs[Keys.folderUploadedIds(hash)] = trimmed.joinToString(",")
        }
    }

    suspend fun clearFolderProgress(folderKey: String) {
        val hash = hashKey(folderKey)
        context.batchDataStore.edit { prefs ->
            val allKeys = prefs[Keys.SAVED_FOLDER_KEYS] ?: emptySet()
            prefs[Keys.SAVED_FOLDER_KEYS] = allKeys - folderKey
            prefs.remove(Keys.folderName(hash))
            prefs.remove(Keys.folderLastIdx(hash))
            prefs.remove(Keys.folderChunkSize(hash))
            prefs.remove(Keys.folderUpdated(hash))
            prefs.remove(Keys.folderUploadedIds(hash))
        }
    }

    private fun hashKey(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }
}
