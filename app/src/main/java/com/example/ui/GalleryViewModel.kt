package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BatchGalleryApp
import com.example.data.media.BatchPickerHelper
import com.example.data.media.DeleteOutcome
import com.example.data.media.RenameOutcome
import com.example.data.media.TransferOutcome
import com.example.data.model.AlbumItem
import com.example.data.model.BatchSession
import com.example.data.model.DuplicateGroup
import com.example.data.model.FileOpProgress
import com.example.data.model.FolderBatchProgress
import com.example.data.model.GalleryTab
import com.example.data.model.IntentSenderPurpose
import com.example.data.model.MediaFilter
import com.example.data.model.MediaItem
import com.example.data.model.MediaPermissionState
import com.example.data.model.PickerRequest
import com.example.data.model.SortOption
import com.example.data.model.TargetRootFolder
import com.example.data.model.ThemeMode
import com.example.data.model.UiEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GalleryUiState(
    val permissionState: MediaPermissionState = MediaPermissionState.DENIED,
    val canManageMedia: Boolean = false,
    val isLoading: Boolean = false,
    val pickerRequest: PickerRequest = PickerRequest(),
    val activeTab: GalleryTab = GalleryTab.ALL,
    val openedAlbum: AlbumItem? = null,
    val allMedia: List<MediaItem> = emptyList(),
    val visibleItems: List<MediaItem> = emptyList(),
    val albums: List<AlbumItem> = emptyList(),
    val favoriteIds: Set<Long> = emptySet(),
    val sortOption: SortOption = SortOption.DATE_NEWEST,
    val activeFilter: MediaFilter = MediaFilter.ALL,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val gridColumns: Int = 3,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val isSelectionMode: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),
    val defaultChunkSize: Int = 50,
    val folderProgressMap: Map<String, FolderBatchProgress> = emptyMap(),
    val activeBatchSession: BatchSession? = null,
    val showBatchSheet: Boolean = false,
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val hasScannedDuplicates: Boolean = false,
    val isScanningDuplicates: Boolean = false,
    val fileOpProgress: FileOpProgress? = null,
    val viewerItems: List<MediaItem> = emptyList(),
    val viewerStartIndex: Int = -1,
    val externalViewUri: Uri? = null,
    val customFolders: Set<String> = emptySet(),
) {
    val activeFolderKey: String
        get() = openedAlbum?.folderKey ?: when (activeTab) {
            GalleryTab.VIDEOS -> "__videos__"
            GalleryTab.FAVORITES -> "__favorites__"
            else -> "__all_media__"
        }

    val activeFolderName: String
        get() = openedAlbum?.name ?: when (activeTab) {
            GalleryTab.VIDEOS -> "Videos"
            GalleryTab.FAVORITES -> "Favorites"
            else -> "All Media"
        }

    val activeFolderProgress: FolderBatchProgress?
        get() = folderProgressMap[activeFolderKey]

    val uploadedIdsInActiveFolder: Set<Long>
        get() = activeFolderProgress?.uploadedIds ?: emptySet()

    val selectedCount: Int get() = selectedIds.size

    val selectedTotalBytes: Long
        get() {
            if (selectedIds.isEmpty()) return 0L
            var sum = 0L
            for (item in visibleItems) {
                if (item.id in selectedIds) sum += item.sizeBytes
            }
            if (sum == 0L) {
                for (item in allMedia) {
                    if (item.id in selectedIds) sum += item.sizeBytes
                }
            }
            return sum
        }

    val totalStorageBytes: Long
        get() = allMedia.sumOf { it.sizeBytes }

    val photoCount: Int
        get() = allMedia.count { !it.isVideo }

    val videoCount: Int
        get() = allMedia.count { it.isVideo }

    val isViewerOpen: Boolean
        get() = (viewerItems.isNotEmpty() && viewerStartIndex >= 0) || externalViewUri != null
}

@OptIn(FlowPreview::class)
class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as BatchGalleryApp
    private val mediaRepo = app.mediaStoreRepository
    private val favoritesRepo = app.favoritesRepository
    private val prefsRepo = app.batchPreferencesRepository

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var observerJob: Job? = null
    private var recomputeJob: Job? = null
    private var pendingDeleteIds: List<Long> = emptyList()
    private var pendingRenamePair: Pair<MediaItem, String>? = null
    private var pendingBatchChunkIndex: Int? = null

    init {
        refreshPermissionState()
        observePreferences()
        observeFavorites()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            prefsRepo.themeMode.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
        viewModelScope.launch {
            prefsRepo.gridColumns.collect { cols ->
                _uiState.update { it.copy(gridColumns = cols) }
            }
        }
        viewModelScope.launch {
            prefsRepo.sortOption.collect { sort ->
                _uiState.update { it.copy(sortOption = sort) }
                recomputeDerivedLists()
            }
        }
        viewModelScope.launch {
            prefsRepo.defaultChunkSize.collect { size ->
                _uiState.update { it.copy(defaultChunkSize = size) }
            }
        }
        viewModelScope.launch {
            prefsRepo.customFolders.collect { folders ->
                _uiState.update { it.copy(customFolders = folders) }
                recomputeDerivedLists()
            }
        }
        viewModelScope.launch {
            prefsRepo.folderProgressMap.collect { map ->
                _uiState.update { it.copy(folderProgressMap = map) }
            }
        }
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            favoritesRepo.favoriteIds.collect { ids ->
                _uiState.update { it.copy(favoriteIds = ids) }
                recomputeDerivedLists()
            }
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action.orEmpty()
        val mime = intent.type ?: "*/*"
        when (action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri != null) {
                    _uiState.update {
                        it.copy(
                            externalViewUri = uri,
                            pickerRequest = PickerRequest(
                                isPickerMode = false,
                                action = action,
                                mimeType = mime,
                                viewUri = uri,
                            ),
                        )
                    }
                }
            }
            Intent.ACTION_PICK, Intent.ACTION_GET_CONTENT -> {
                val allowMultiple = intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
                _uiState.update {
                    it.copy(
                        pickerRequest = PickerRequest(
                            isPickerMode = true,
                            action = action,
                            mimeType = mime,
                            allowMultiple = allowMultiple,
                        ),
                        isSelectionMode = allowMultiple,
                        activeTab = if (mime.startsWith("video/") || mime == "vnd.android.cursor.dir/video") {
                            GalleryTab.VIDEOS
                        } else {
                            GalleryTab.ALL
                        },
                        activeFilter = when {
                            mime.startsWith("image/") || mime == "vnd.android.cursor.dir/image" -> MediaFilter.PHOTOS
                            mime.startsWith("video/") || mime == "vnd.android.cursor.dir/video" -> MediaFilter.VIDEOS
                            else -> MediaFilter.ALL
                        },
                    )
                }
                recomputeDerivedLists()
            }
        }
    }

    fun refreshPermissionState() {
        val ctx = getApplication<Application>()
        val state = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val hasImages = hasPermission(ctx, Manifest.permission.READ_MEDIA_IMAGES)
                val hasVideos = hasPermission(ctx, Manifest.permission.READ_MEDIA_VIDEO)
                val hasSelected = hasPermission(ctx, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                when {
                    hasImages || hasVideos -> MediaPermissionState.GRANTED
                    hasSelected -> MediaPermissionState.PARTIAL
                    else -> MediaPermissionState.DENIED
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val hasImages = hasPermission(ctx, Manifest.permission.READ_MEDIA_IMAGES)
                val hasVideos = hasPermission(ctx, Manifest.permission.READ_MEDIA_VIDEO)
                if (hasImages || hasVideos) MediaPermissionState.GRANTED else MediaPermissionState.DENIED
            }
            else -> {
                if (hasPermission(ctx, Manifest.permission.READ_EXTERNAL_STORAGE)) {
                    MediaPermissionState.GRANTED
                } else {
                    MediaPermissionState.DENIED
                }
            }
        }
        val canManage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(ctx)
        _uiState.update { it.copy(permissionState = state, canManageMedia = canManage) }

        if (state != MediaPermissionState.DENIED) {
            startMediaObserverIfNeeded()
            reloadMedia()
        }
    }

    private fun hasPermission(context: Application, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun startMediaObserverIfNeeded() {
        if (observerJob?.isActive == true) return
        observerJob = viewModelScope.launch {
            mediaRepo.observeMediaChanges()
                .debounce(450L)
                .collect {
                    reloadMedia(showSpinner = _uiState.value.allMedia.isEmpty())
                }
        }
    }

    fun reloadMedia(showSpinner: Boolean = true) {
        viewModelScope.launch {
            if (showSpinner) {
                _uiState.update { it.copy(isLoading = true) }
            }
            val loaded = mediaRepo.loadAllMedia()
            _uiState.update { current ->
                val validIds = loaded.mapTo(HashSet()) { it.id }
                current.copy(
                    allMedia = loaded,
                    isLoading = false,
                    selectedIds = current.selectedIds.filterTo(LinkedHashSet()) { it in validIds },
                )
            }
            recomputeDerivedLists()
        }
    }

    private fun recomputeDerivedLists() {
        recomputeJob?.cancel()
        recomputeJob = viewModelScope.launch(Dispatchers.Default) {
            val state = _uiState.value
            val all = state.allMedia
            val albums = buildAlbums(all, state.customFolders, state.pickerRequest)
            val refreshedOpenedAlbum = state.openedAlbum?.let { open ->
                albums.firstOrNull { it.folderKey == open.folderKey } ?: open.copy(itemCount = 0)
            }
            val filtered = computeVisibleItems(state, all)
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        albums = albums,
                        openedAlbum = refreshedOpenedAlbum,
                        visibleItems = filtered,
                    )
                }
            }
        }
    }

    private fun buildAlbums(
        all: List<MediaItem>,
        customFolders: Set<String>,
        pickerRequest: PickerRequest,
    ): List<AlbumItem> {
        val scoped = when {
            pickerRequest.wantsImagesOnly -> all.filter { !it.isVideo }
            pickerRequest.wantsVideosOnly -> all.filter { it.isVideo }
            else -> all
        }
        val grouped = scoped.groupBy { it.folderKey }
        val result = ArrayList<AlbumItem>(grouped.size + customFolders.size)
        val seenRelPaths = HashSet<String>()

        for ((_, items) in grouped) {
            val first = items.firstOrNull() ?: continue
            val rel = first.relativePath
            if (rel.isNotBlank()) seenRelPaths.add(rel.lowercase())
            result.add(
                AlbumItem(
                    bucketId = first.bucketId,
                    name = first.bucketName,
                    relativePath = rel,
                    coverUri = first.uri,
                    itemCount = items.size,
                    photoCount = items.count { !it.isVideo },
                    videoCount = items.count { it.isVideo },
                    totalSizeBytes = items.sumOf { it.sizeBytes },
                )
            )
        }

        for (rel in customFolders) {
            if (rel.lowercase() !in seenRelPaths) {
                val cleanName = rel.trimEnd('/').substringAfterLast('/')
                result.add(
                    AlbumItem(
                        bucketId = "custom_$rel",
                        name = cleanName,
                        relativePath = rel,
                        coverUri = null,
                        itemCount = 0,
                        photoCount = 0,
                        videoCount = 0,
                        totalSizeBytes = 0L,
                        isCustomEmpty = true,
                    )
                )
            }
        }

        result.sortWith(
            compareByDescending<AlbumItem> { it.name.equals("Camera", ignoreCase = true) }
                .thenByDescending { it.itemCount }
                .thenBy { it.name.lowercase() }
        )
        return result
    }

    private fun computeVisibleItems(state: GalleryUiState, all: List<MediaItem>): List<MediaItem> {
        val base: List<MediaItem> = when {
            state.openedAlbum != null -> {
                val target = state.openedAlbum
                if (target.isCustomEmpty) emptyList()
                else all.filter { it.folderKey == target.folderKey }
            }
            state.activeTab == GalleryTab.VIDEOS -> all.filter { it.isVideo }
            state.activeTab == GalleryTab.FAVORITES -> all.filter { it.id in state.favoriteIds }
            else -> all
        }

        val afterPicker = when {
            state.pickerRequest.wantsImagesOnly -> base.filter { !it.isVideo }
            state.pickerRequest.wantsVideosOnly -> base.filter { it.isVideo }
            else -> base
        }

        val afterFilter = when (state.activeFilter) {
            MediaFilter.ALL -> afterPicker
            MediaFilter.PHOTOS -> afterPicker.filter { !it.isVideo }
            MediaFilter.VIDEOS -> afterPicker.filter { it.isVideo }
            MediaFilter.SCREENSHOTS -> afterPicker.filter { it.isScreenshot }
            MediaFilter.LARGE_20MB,
            MediaFilter.LARGE_50MB,
            MediaFilter.LARGE_100MB,
            -> {
                val threshold = state.activeFilter.sizeThresholdBytes()
                afterPicker.filter { it.sizeBytes >= threshold }
            }
        }

        val query = state.searchQuery.trim()
        val afterSearch = if (query.isEmpty()) {
            afterFilter
        } else {
            val q = query.lowercase()
            afterFilter.filter { item ->
                item.displayName.lowercase().contains(q) ||
                    item.bucketName.lowercase().contains(q) ||
                    BatchPickerHelper.formatDateShort(item.sortDateMs).lowercase().contains(q)
            }
        }

        return when (state.sortOption) {
            SortOption.DATE_NEWEST -> afterSearch.sortedByDescending { it.sortDateMs }
            SortOption.DATE_OLDEST -> afterSearch.sortedBy { it.sortDateMs }
            SortOption.NAME_ASC -> afterSearch.sortedBy { it.displayName.lowercase() }
            SortOption.NAME_DESC -> afterSearch.sortedByDescending { it.displayName.lowercase() }
            SortOption.SIZE_LARGEST -> afterSearch.sortedByDescending { it.sizeBytes }
            SortOption.SIZE_SMALLEST -> afterSearch.sortedBy { it.sizeBytes }
        }
    }

    // --- Navigation & View Controls ---

    fun selectTab(tab: GalleryTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                openedAlbum = null,
                selectedIds = if (it.pickerRequest.isPickerMode && it.pickerRequest.allowMultiple) it.selectedIds else emptySet(),
                isSelectionMode = it.pickerRequest.isPickerMode && it.pickerRequest.allowMultiple,
            )
        }
        recomputeDerivedLists()
    }

    fun openAlbum(album: AlbumItem) {
        _uiState.update {
            it.copy(
                openedAlbum = album,
                selectedIds = if (it.pickerRequest.isPickerMode && it.pickerRequest.allowMultiple) it.selectedIds else emptySet(),
                isSelectionMode = it.pickerRequest.isPickerMode && it.pickerRequest.allowMultiple,
            )
        }
        recomputeDerivedLists()
    }

    fun closeAlbum() {
        _uiState.update {
            it.copy(
                openedAlbum = null,
                selectedIds = if (it.pickerRequest.isPickerMode && it.pickerRequest.allowMultiple) it.selectedIds else emptySet(),
                isSelectionMode = it.pickerRequest.isPickerMode && it.pickerRequest.allowMultiple,
            )
        }
        recomputeDerivedLists()
    }

    fun cycleGridColumns() {
        val next = when (_uiState.value.gridColumns) {
            2 -> 3
            3 -> 4
            4 -> 5
            else -> 2
        }
        viewModelScope.launch { prefsRepo.setGridColumns(next) }
    }

    fun setGridColumns(columns: Int) {
        viewModelScope.launch { prefsRepo.setGridColumns(columns) }
    }

    fun toggleTheme() {
        val current = _uiState.value.themeMode
        val next = if (current == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
        viewModelScope.launch { prefsRepo.setThemeMode(next) }
    }

    fun setSortOption(option: SortOption) {
        viewModelScope.launch { prefsRepo.setSortOption(option) }
    }

    fun setFilter(filter: MediaFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
        recomputeDerivedLists()
    }

    fun setSearchActive(active: Boolean) {
        _uiState.update {
            it.copy(
                isSearchActive = active,
                searchQuery = if (!active) "" else it.searchQuery,
            )
        }
        if (!active) recomputeDerivedLists()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        recomputeDerivedLists()
    }

    // --- Selection & Smart Batch Picker ---

    fun toggleSelectionMode() {
        val current = _uiState.value
        val next = !current.isSelectionMode
        _uiState.update {
            it.copy(
                isSelectionMode = next,
                selectedIds = if (!next) emptySet() else it.selectedIds,
            )
        }
    }

    fun onMediaClicked(item: MediaItem, index: Int) {
        val state = _uiState.value
        if (state.pickerRequest.isPickerMode && !state.pickerRequest.allowMultiple && !state.isSelectionMode) {
            _events.tryEmit(UiEvent.ReturnPickerResult(listOf(item.uri), allowMultiple = false))
            return
        }
        if (state.isSelectionMode || (state.pickerRequest.isPickerMode && state.pickerRequest.allowMultiple)) {
            toggleSelectItem(item.id)
        } else {
            openViewer(state.visibleItems, index)
        }
    }

    fun onMediaLongClicked(item: MediaItem) {
        _uiState.update { current ->
            val updated = current.selectedIds.toMutableSet()
            updated.add(item.id)
            current.copy(isSelectionMode = true, selectedIds = updated)
        }
    }

    fun toggleSelectItem(id: Long) {
        _uiState.update { current ->
            val updated = current.selectedIds.toMutableSet()
            if (!updated.add(id)) updated.remove(id)
            val stayInSelection = current.pickerRequest.isPickerMode && current.pickerRequest.allowMultiple
            current.copy(
                selectedIds = updated,
                isSelectionMode = stayInSelection || updated.isNotEmpty() || current.isSelectionMode,
            )
        }
    }

    fun selectFirstN(n: Int) {
        val ids = _uiState.value.visibleItems.map { it.id }
        val picked = BatchPickerHelper.selectFirstN(ids, n)
        _uiState.update { it.copy(isSelectionMode = true, selectedIds = picked) }
        _events.tryEmit(UiEvent.ShowMessage("Selected first ${picked.size} items (#1–#${picked.size})"))
    }

    fun selectLastN(n: Int) {
        val ids = _uiState.value.visibleItems.map { it.id }
        val picked = BatchPickerHelper.selectLastN(ids, n)
        val startIdx = (ids.size - picked.size + 1).coerceAtLeast(1)
        _uiState.update { it.copy(isSelectionMode = true, selectedIds = picked) }
        _events.tryEmit(UiEvent.ShowMessage("Selected last ${picked.size} items (#$startIdx–#${ids.size})"))
    }

    fun selectRange(fromOneBased: Int, toOneBased: Int) {
        val ids = _uiState.value.visibleItems.map { it.id }
        val picked = BatchPickerHelper.selectRange(ids, fromOneBased, toOneBased)
        val low = minOf(fromOneBased, toOneBased).coerceAtLeast(1)
        val high = maxOf(fromOneBased, toOneBased).coerceAtMost(ids.size)
        _uiState.update { it.copy(isSelectionMode = true, selectedIds = picked) }
        if (picked.isNotEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("Selected range #$low–#$high (${picked.size} items)"))
        } else {
            _events.tryEmit(UiEvent.ShowMessage("Range is outside available items (1–${ids.size})"))
        }
    }

    fun selectNextFromLastCheckpoint(count: Int) {
        val state = _uiState.value
        val last = state.activeFolderProgress?.lastUploadedIndex ?: 0
        val start = (last + 1).coerceAtMost(state.visibleItems.size.coerceAtLeast(1))
        val end = (start + count - 1).coerceAtMost(state.visibleItems.size)
        if (state.visibleItems.isEmpty() || last >= state.visibleItems.size) {
            _events.tryEmit(UiEvent.ShowMessage("All items in this folder are past the checkpoint."))
            return
        }
        selectRange(start, end)
    }

    fun selectAllVisible() {
        val ids = _uiState.value.visibleItems.mapTo(LinkedHashSet()) { it.id }
        _uiState.update { it.copy(isSelectionMode = true, selectedIds = ids) }
    }

    fun invertSelection() {
        val ids = _uiState.value.visibleItems.map { it.id }
        val inverted = BatchPickerHelper.invertSelection(ids, _uiState.value.selectedIds)
        _uiState.update { it.copy(isSelectionMode = true, selectedIds = inverted) }
    }

    fun clearSelection() {
        val stayPicker = _uiState.value.pickerRequest.isPickerMode && _uiState.value.pickerRequest.allowMultiple
        _uiState.update {
            it.copy(
                selectedIds = emptySet(),
                isSelectionMode = stayPicker,
            )
        }
    }

    // --- Chunked Batch Share Queue & Picker Return ---

    fun setBatchSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showBatchSheet = visible) }
    }

    fun startOrUpdateBatchSession(chunkSize: Int) {
        val state = _uiState.value
        val cleanChunk = chunkSize.coerceIn(1, 500)
        viewModelScope.launch { prefsRepo.setDefaultChunkSize(cleanChunk) }

        val orderedSelected = state.visibleItems
            .filter { it.id in state.selectedIds }
            .ifEmpty { state.allMedia.filter { it.id in state.selectedIds } }
            .map { it.id }

        if (orderedSelected.isEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("Select at least 1 item first."))
            return
        }

        val session = BatchSession(
            folderKey = state.activeFolderKey,
            folderName = state.activeFolderName,
            itemIds = orderedSelected,
            chunkSize = cleanChunk,
            currentChunkIndex = 0,
            completedChunkIndices = emptySet(),
            isPickerReturn = false,
        )
        _uiState.update { it.copy(activeBatchSession = session, showBatchSheet = true) }
    }

    fun sendChunk(chunkIndex: Int) {
        val state = _uiState.value
        val session = state.activeBatchSession ?: return
        val chunkIds = session.chunkItemIds(chunkIndex)
        if (chunkIds.isEmpty()) return

        val idLookup = state.allMedia.associateBy { it.id }
        val chunkItems = chunkIds.mapNotNull { idLookup[it] }
        if (chunkItems.isEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("Selected files are no longer available."))
            return
        }

        val shareIntent = BatchPickerHelper.buildShareIntent(app, chunkItems) ?: return
        pendingBatchChunkIndex = chunkIndex
        _uiState.update {
            it.copy(
                activeBatchSession = session.copy(currentChunkIndex = chunkIndex),
            )
        }
        _events.tryEmit(UiEvent.LaunchShareIntent(shareIntent, chunkIndexCompleted = chunkIndex))
    }

    fun sendNextPendingChunk() {
        val session = _uiState.value.activeBatchSession ?: return
        val next = session.nextPendingChunkIndex()
        if (next == null) {
            _events.tryEmit(UiEvent.ShowMessage("All batches completed!"))
            return
        }
        sendChunk(next)
    }

    fun markChunkCompleted(chunkIndex: Int) {
        val state = _uiState.value
        val session = state.activeBatchSession ?: return
        if (chunkIndex !in 0 until session.totalChunks) return

        val chunkIds = session.chunkItemIds(chunkIndex)
        val completedSet = session.completedChunkIndices + chunkIndex
        val nextIdx = (chunkIndex + 1).coerceAtMost((session.totalChunks - 1).coerceAtLeast(0))
        val updatedSession = session.copy(
            currentChunkIndex = nextIdx,
            completedChunkIndices = completedSet,
        )
        _uiState.update { it.copy(activeBatchSession = updatedSession) }

        // Compute highest 1-based index uploaded in current visible view
        val visibleOrder = state.visibleItems.mapIndexed { idx, item -> item.id to (idx + 1) }.toMap()
        val highestIdx = chunkIds.mapNotNull { visibleOrder[it] }.maxOrNull()
            ?: ((chunkIndex + 1) * session.chunkSize).coerceAtMost(session.totalItems)

        viewModelScope.launch {
            prefsRepo.recordUploadedBatch(
                folderKey = session.folderKey,
                folderName = session.folderName,
                newlyUploadedIds = chunkIds,
                lastUploadedIndex = highestIdx,
                chunkSize = session.chunkSize,
            )
        }
        pendingBatchChunkIndex = null
    }

    fun onShareIntentReturned() {
        val chunk = pendingBatchChunkIndex ?: return
        markChunkCompleted(chunk)
    }

    fun resetBatchSession() {
        _uiState.update { it.copy(activeBatchSession = null, showBatchSheet = false) }
    }

    fun resetFolderUploadedMarks(folderKey: String) {
        viewModelScope.launch {
            prefsRepo.clearFolderProgress(folderKey)
            _events.tryEmit(UiEvent.ShowMessage("Cleared uploaded checkpoints for folder."))
        }
    }

    fun returnSelectedToPicker() {
        val state = _uiState.value
        val selectedItems = state.visibleItems
            .filter { it.id in state.selectedIds }
            .ifEmpty { state.allMedia.filter { it.id in state.selectedIds } }
        if (selectedItems.isEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("Select at least 1 item to return."))
            return
        }
        _events.tryEmit(
            UiEvent.ReturnPickerResult(
                uris = selectedItems.map { it.uri },
                allowMultiple = state.pickerRequest.allowMultiple || selectedItems.size > 1,
            )
        )
    }

    fun shareSelectedDirectly() {
        val state = _uiState.value
        val selectedItems = state.visibleItems
            .filter { it.id in state.selectedIds }
            .ifEmpty { state.allMedia.filter { it.id in state.selectedIds } }
        if (selectedItems.isEmpty()) return
        if (selectedItems.size > 100) {
            // Automatically open Chunked Share Queue to avoid TransactionTooLargeException
            startOrUpdateBatchSession(state.defaultChunkSize)
            return
        }
        val intent = BatchPickerHelper.buildShareIntent(app, selectedItems) ?: return
        _events.tryEmit(UiEvent.LaunchShareIntent(intent))
    }

    fun shareSingleItem(item: MediaItem) {
        val intent = BatchPickerHelper.buildShareIntent(app, listOf(item)) ?: return
        _events.tryEmit(UiEvent.LaunchShareIntent(intent))
    }

    // --- Favorites ---

    fun toggleFavorite(item: MediaItem) {
        val isFav = item.id in _uiState.value.favoriteIds
        viewModelScope.launch {
            favoritesRepo.toggleFavorite(item.id, item.uri.toString(), isFav)
        }
    }

    fun toggleFavoriteSelected() {
        val state = _uiState.value
        val selected = state.allMedia.filter { it.id in state.selectedIds }
        if (selected.isEmpty()) return
        val allAlreadyFav = selected.all { it.id in state.favoriteIds }
        viewModelScope.launch {
            favoritesRepo.setFavorites(
                items = selected.map { it.id to it.uri.toString() },
                favorite = !allAlreadyFav,
            )
            _events.tryEmit(
                UiEvent.ShowMessage(
                    if (allAlreadyFav) "Removed ${selected.size} from Favorites"
                    else "Added ${selected.size} to Favorites"
                )
            )
        }
    }

    // --- Folder Creation, Move, Copy, Rename, Delete ---

    fun createNewFolder(root: TargetRootFolder, name: String) {
        viewModelScope.launch {
            mediaRepo.createFolder(root.directoryName, name).fold(
                onSuccess = { relPath ->
                    prefsRepo.addCustomFolder(relPath)
                    _events.tryEmit(UiEvent.ShowMessage("Created folder: $relPath"))
                },
                onFailure = { err ->
                    _events.tryEmit(UiEvent.ShowMessage(err.message ?: "Failed to create folder"))
                }
            )
        }
    }

    fun moveOrCopySelected(targetRelativePath: String, isMove: Boolean) {
        val state = _uiState.value
        val items = state.allMedia.filter { it.id in state.selectedIds }
        if (items.isEmpty()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    fileOpProgress = FileOpProgress(
                        title = if (isMove) "Moving ${items.size} items…" else "Copying ${items.size} items…",
                        completed = 0,
                        total = items.size,
                    )
                )
            }
            val outcome = mediaRepo.copyOrMoveItems(items, targetRelativePath, isMove) { progress ->
                _uiState.update { it.copy(fileOpProgress = progress) }
            }
            _uiState.update { it.copy(fileOpProgress = null) }
            when (outcome) {
                is TransferOutcome.Completed -> {
                    clearSelection()
                    reloadMedia(showSpinner = false)
                    val verb = if (isMove) "Moved" else "Copied"
                    val msg = if (outcome.failed > 0) {
                        "$verb ${outcome.succeeded} items (${outcome.failed} failed)"
                    } else {
                        "$verb ${outcome.succeeded} items to $targetRelativePath"
                    }
                    _events.tryEmit(UiEvent.ShowMessage(msg))
                }
                is TransferOutcome.NeedsPermission -> {
                    _events.tryEmit(
                        UiEvent.LaunchIntentSender(
                            intentSender = outcome.intentSender,
                            purpose = IntentSenderPurpose.WRITE_MOVE,
                        )
                    )
                }
                is TransferOutcome.Failed -> {
                    _events.tryEmit(UiEvent.ShowMessage(outcome.message))
                }
            }
        }
    }

    fun renameItem(item: MediaItem, requestedName: String) {
        viewModelScope.launch {
            when (val outcome = mediaRepo.renameItem(item, requestedName)) {
                is RenameOutcome.Renamed -> {
                    _events.tryEmit(UiEvent.ShowMessage("Renamed to ${outcome.newName}"))
                    reloadMedia(showSpinner = false)
                    updateViewerItemName(item.id, outcome.newName)
                }
                is RenameOutcome.NeedsPermission -> {
                    pendingRenamePair = item to requestedName
                    _events.tryEmit(
                        UiEvent.LaunchIntentSender(
                            intentSender = outcome.intentSender,
                            purpose = IntentSenderPurpose.WRITE_RENAME,
                        )
                    )
                }
                is RenameOutcome.Failed -> {
                    _events.tryEmit(UiEvent.ShowMessage(outcome.message))
                }
            }
        }
    }

    private fun updateViewerItemName(id: Long, newName: String) {
        _uiState.update { state ->
            state.copy(
                viewerItems = state.viewerItems.map {
                    if (it.id == id) it.copy(displayName = newName) else it
                }
            )
        }
    }

    fun deleteItems(items: List<MediaItem>) {
        if (items.isEmpty()) return
        pendingDeleteIds = items.map { it.id }
        viewModelScope.launch {
            when (val outcome = mediaRepo.deleteItems(items)) {
                is DeleteOutcome.Deleted -> {
                    favoritesRepo.removeMissing(pendingDeleteIds)
                    pendingDeleteIds = emptyList()
                    clearSelection()
                    reloadMedia(showSpinner = false)
                    removeDeletedFromViewer(items.mapTo(HashSet()) { it.id })
                    removeDeletedFromDuplicates(items.mapTo(HashSet()) { it.id })
                    _events.tryEmit(UiEvent.ShowMessage("Deleted ${outcome.count} item(s)"))
                }
                is DeleteOutcome.NeedsPermission -> {
                    _events.tryEmit(
                        UiEvent.LaunchIntentSender(
                            intentSender = outcome.intentSender,
                            purpose = IntentSenderPurpose.DELETE,
                        )
                    )
                }
                is DeleteOutcome.Failed -> {
                    pendingDeleteIds = emptyList()
                    _events.tryEmit(UiEvent.ShowMessage(outcome.message))
                }
            }
        }
    }

    fun deleteSelected() {
        val state = _uiState.value
        val items = state.allMedia.filter { it.id in state.selectedIds }
        deleteItems(items)
    }

    fun onIntentSenderResult(purpose: IntentSenderPurpose, granted: Boolean) {
        if (!granted) {
            pendingDeleteIds = emptyList()
            pendingRenamePair = null
            _events.tryEmit(UiEvent.ShowMessage("Action cancelled by user."))
            return
        }
        when (purpose) {
            IntentSenderPurpose.DELETE -> {
                val ids = pendingDeleteIds.toSet()
                pendingDeleteIds = emptyList()
                viewModelScope.launch {
                    favoritesRepo.removeMissing(ids.toList())
                }
                clearSelection()
                removeDeletedFromViewer(ids)
                removeDeletedFromDuplicates(ids)
                reloadMedia(showSpinner = false)
                _events.tryEmit(UiEvent.ShowMessage("Deleted ${ids.size} item(s)"))
            }
            IntentSenderPurpose.WRITE_MOVE -> {
                clearSelection()
                reloadMedia(showSpinner = false)
                _events.tryEmit(UiEvent.ShowMessage("Move completed."))
            }
            IntentSenderPurpose.WRITE_RENAME -> {
                val pending = pendingRenamePair
                pendingRenamePair = null
                if (pending != null) {
                    renameItem(pending.first, pending.second)
                }
            }
        }
    }

    private fun removeDeletedFromViewer(deletedIds: Set<Long>) {
        _uiState.update { state ->
            if (state.viewerItems.isEmpty()) return@update state
            val remaining = state.viewerItems.filter { it.id !in deletedIds }
            if (remaining.isEmpty()) {
                state.copy(viewerItems = emptyList(), viewerStartIndex = -1)
            } else {
                state.copy(
                    viewerItems = remaining,
                    viewerStartIndex = state.viewerStartIndex.coerceIn(0, remaining.lastIndex),
                )
            }
        }
    }

    private fun removeDeletedFromDuplicates(deletedIds: Set<Long>) {
        _uiState.update { state ->
            if (state.duplicateGroups.isEmpty()) return@update state
            val updated = state.duplicateGroups.mapNotNull { grp ->
                val left = grp.items.filter { it.id !in deletedIds }
                if (left.size >= 2) grp.copy(items = left) else null
            }
            state.copy(duplicateGroups = updated)
        }
    }

    // --- Duplicate File Finder ---

    fun scanDuplicates() {
        val state = _uiState.value
        if (state.isScanningDuplicates) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanningDuplicates = true,
                    fileOpProgress = FileOpProgress(
                        title = "Scanning duplicates…",
                        completed = 0,
                        total = state.allMedia.size.coerceAtLeast(1),
                    ),
                )
            }
            val groups = mediaRepo.findDuplicates(state.allMedia) { progress ->
                _uiState.update { it.copy(fileOpProgress = progress) }
            }
            _uiState.update {
                it.copy(
                    duplicateGroups = groups,
                    hasScannedDuplicates = true,
                    isScanningDuplicates = false,
                    fileOpProgress = null,
                )
            }
            val reclaim = groups.sumOf { it.reclaimableBytes }
            _events.tryEmit(
                UiEvent.ShowMessage(
                    if (groups.isEmpty()) "No duplicate files found!"
                    else "Found ${groups.size} duplicate group(s) • Save ${BatchPickerHelper.formatSize(reclaim)}"
                )
            )
        }
    }

    fun deleteDuplicateExtras(group: DuplicateGroup) {
        if (group.items.size < 2) return
        // Keep the oldest original item (index 0) and delete the remaining copies
        deleteItems(group.items.drop(1))
    }

    fun deleteAllDuplicateExtras() {
        val extras = _uiState.value.duplicateGroups.flatMap { it.items.drop(1) }
        if (extras.isEmpty()) return
        deleteItems(extras)
    }

    // --- Media Viewer ---

    fun openViewer(items: List<MediaItem>, startIndex: Int) {
        if (items.isEmpty() || startIndex !in items.indices) return
        _uiState.update {
            it.copy(
                viewerItems = items,
                viewerStartIndex = startIndex,
                externalViewUri = null,
            )
        }
    }

    fun closeViewer() {
        _uiState.update {
            it.copy(
                viewerItems = emptyList(),
                viewerStartIndex = -1,
                externalViewUri = null,
            )
        }
    }

    fun showMessage(text: String) {
        _events.tryEmit(UiEvent.ShowMessage(text))
    }
}
