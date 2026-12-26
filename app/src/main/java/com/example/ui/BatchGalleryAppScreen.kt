package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GalleryTab
import com.example.data.model.MediaFilter
import com.example.data.model.MediaItem
import com.example.data.model.MediaPermissionState
import com.example.data.model.ThemeMode
import com.example.ui.components.AlbumsScreen
import com.example.ui.components.BatchChunkShareSheet
import com.example.ui.components.CreateFolderDialog
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.FileProgressDialog
import com.example.ui.components.FloatingQuickSelectBar
import com.example.ui.components.FolderDestinationDialog
import com.example.ui.components.MediaGrid
import com.example.ui.components.MediaViewerOverlay
import com.example.ui.components.PermissionGateScreen
import com.example.ui.components.RenameDialog
import com.example.ui.components.SelectCountDialog
import com.example.ui.components.SelectRangeDialog
import com.example.ui.components.SortAndFilterSheet
import com.example.ui.components.ToolsScreen
import com.example.ui.theme.BadgeSelectedAmber
import com.example.ui.theme.JetBrainsMono

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchGalleryAppScreen(
    state: GalleryUiState,
    snackbarHostState: SnackbarHostState,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenManageMediaSettings: () -> Unit,
    onSelectTab: (GalleryTab) -> Unit,
    onOpenAlbum: (com.example.data.model.AlbumItem) -> Unit,
    onCloseAlbum: () -> Unit,
    onCycleColumns: () -> Unit,
    onSetColumns: (Int) -> Unit,
    onToggleTheme: () -> Unit,
    onSelectSort: (com.example.data.model.SortOption) -> Unit,
    onSelectFilter: (MediaFilter) -> Unit,
    onSetSearchActive: (Boolean) -> Unit,
    onUpdateSearchQuery: (String) -> Unit,
    onToggleSelectionMode: () -> Unit,
    onMediaClick: (MediaItem, Int) -> Unit,
    onMediaLongClick: (MediaItem) -> Unit,
    onSelectFirstN: (Int) -> Unit,
    onSelectLastN: (Int) -> Unit,
    onSelectRange: (Int, Int) -> Unit,
    onResumeFromCheckpoint: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onClearSelection: () -> Unit,
    onSetBatchSheetVisible: (Boolean) -> Unit,
    onStartOrUpdateBatchSession: (Int) -> Unit,
    onSendChunk: (Int) -> Unit,
    onSendNextChunk: () -> Unit,
    onMarkChunkDone: (Int) -> Unit,
    onResetFolderMarks: (String) -> Unit,
    onReturnPicker: () -> Unit,
    onShareDirect: () -> Unit,
    onShareSingle: (MediaItem) -> Unit,
    onToggleFavorite: (MediaItem) -> Unit,
    onToggleFavoriteSelected: () -> Unit,
    onCreateNewFolder: (com.example.data.model.TargetRootFolder, String) -> Unit,
    onMoveOrCopySelected: (String, Boolean) -> Unit,
    onRenameItem: (MediaItem, String) -> Unit,
    onDeleteSelected: () -> Unit,
    onDeleteItems: (List<MediaItem>) -> Unit,
    onScanDuplicates: () -> Unit,
    onDeleteDuplicateExtras: (com.example.data.model.DuplicateGroup) -> Unit,
    onDeleteAllDuplicates: () -> Unit,
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
    onCloseViewer: () -> Unit,
    onCancelPicker: () -> Unit,
) {
    // Dialog states
    var showFirstNDialog by remember { mutableStateOf(false) }
    var showLastNDialog by remember { mutableStateOf(false) }
    var showRangeDialog by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showFolderDestDialog by remember { mutableStateOf<Boolean?>(null) } // true=move, false=copy
    var showDeleteConfirm by remember { mutableStateOf<List<MediaItem>?>(null) }
    var itemToRename by remember { mutableStateOf<MediaItem?>(null) }

    val gridState = rememberLazyGridState()

    // Back handling for nested states (opened album / selection mode / search)
    BackHandler(
        enabled = !state.isViewerOpen && (
            state.isSearchActive ||
                state.openedAlbum != null ||
                (state.isSelectionMode && !state.pickerRequest.isPickerMode)
            )
    ) {
        when {
            state.isSearchActive -> onSetSearchActive(false)
            state.openedAlbum != null -> onCloseAlbum()
            state.isSelectionMode && !state.pickerRequest.isPickerMode -> onClearSelection()
        }
    }

    // Show permission onboarding if completely denied (and not viewing an external URI)
    if (state.permissionState == MediaPermissionState.DENIED && state.externalViewUri == null) {
        PermissionGateScreen(
            onRequestPermissions = onRequestPermissions,
            onOpenSettings = onOpenAppSettings,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        val showGridToolbar = state.activeTab != GalleryTab.TOOLS &&
            !(state.activeTab == GalleryTab.ALBUMS && state.openedAlbum == null)

        val navContent: @Composable () -> Unit = {
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    GalleryTab.entries.forEach { tab ->
                        val selected = state.activeTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onSelectTab(tab) },
                            icon = { TabIcon(tab, selected) },
                            label = { Text(tab.labelEn, maxLines = 1) },
                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxSize()) {
            navContent()

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .windowInsetsPadding(WindowInsets.statusBars),
                    ) {
                        if (state.isSearchActive) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = { onSetSearchActive(false) }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                                OutlinedTextField(
                                    value = state.searchQuery,
                                    onValueChange = onUpdateSearchQuery,
                                    placeholder = { Text(stringResource(R.string.search_hint)) },
                                    singleLine = true,
                                    trailingIcon = {
                                        if (state.searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { onUpdateSearchQuery("") }) {
                                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("search_input"),
                                )
                            }
                        } else {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                                navigationIcon = {
                                    when {
                                        state.openedAlbum != null -> {
                                            IconButton(onClick = onCloseAlbum) {
                                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                            }
                                        }
                                        state.pickerRequest.isPickerMode -> {
                                            IconButton(onClick = onCancelPicker) {
                                                Icon(Icons.Filled.Close, contentDescription = "Cancel picker")
                                            }
                                        }
                                    }
                                },
                                title = {
                                    Column {
                                        Text(
                                            text = state.openedAlbum?.name ?: when {
                                                state.pickerRequest.isPickerMode -> "Select Media"
                                                state.activeTab == GalleryTab.ALL -> "BatchGallery"
                                                else -> "${state.activeTab.labelEn} • ${state.activeTab.labelBn}"
                                            },
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (showGridToolbar) {
                                            Text(
                                                text = "${state.visibleItems.size} items • ${state.sortOption.labelEn}",
                                                fontFamily = JetBrainsMono,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                },
                                actions = {
                                    if (showGridToolbar) {
                                        IconButton(
                                            onClick = onToggleSelectionMode,
                                            modifier = Modifier.testTag("toggle_select_mode_btn"),
                                        ) {
                                            Icon(
                                                imageVector = if (state.isSelectionMode) Icons.Filled.CheckBox
                                                else Icons.Filled.CheckBoxOutlineBlank,
                                                contentDescription = stringResource(R.string.cd_selection_mode),
                                                tint = if (state.isSelectionMode) BadgeSelectedAmber
                                                else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        IconButton(
                                            onClick = { onSetSearchActive(true) },
                                            modifier = Modifier.testTag("search_open_btn"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Search,
                                                contentDescription = stringResource(R.string.cd_search),
                                            )
                                        }
                                        IconButton(
                                            onClick = onCycleColumns,
                                            modifier = Modifier.testTag("cycle_columns_btn"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.GridView,
                                                contentDescription = "Columns (${state.gridColumns})",
                                            )
                                        }
                                        IconButton(
                                            onClick = { showSortSheet = true },
                                            modifier = Modifier.testTag("sort_filter_btn"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.FilterList,
                                                contentDescription = stringResource(R.string.action_sort),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = onToggleTheme,
                                        modifier = Modifier.testTag("toggle_theme_btn"),
                                    ) {
                                        Icon(
                                            imageVector = if (state.themeMode == ThemeMode.DARK) Icons.Filled.LightMode
                                            else Icons.Filled.DarkMode,
                                            contentDescription = stringResource(R.string.cd_toggle_theme),
                                        )
                                    }
                                },
                            )
                        }

                        // Picker Mode Indicator Banner
                        if (state.pickerRequest.isPickerMode) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (state.pickerRequest.allowMultiple) {
                                        "Picker Mode (Multi) • Use #1–N / Range / Chunks then tap Send"
                                    } else {
                                        "Picker Mode • Tap a photo or video to return it"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }
                        }

                        // Android 14+ Partial Access Banner
                        if (state.permissionState == MediaPermissionState.PARTIAL) {
                            Surface(
                                color = BadgeSelectedAmber.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onRequestPermissions),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Partial media access active",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    TextButton(onClick = onRequestPermissions) {
                                        Text("Allow More")
                                    }
                                }
                            }
                        }

                        // Quick Filter Chips Bar (compact, scrollable)
                        if (showGridToolbar && !state.isSelectionMode) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MediaFilter.entries.forEach { filter ->
                                    FilterChip(
                                        selected = state.activeFilter == filter,
                                        onClick = { onSelectFilter(filter) },
                                        label = { Text(filter.labelEn, style = MaterialTheme.typography.labelMedium) },
                                    )
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!useNavRail && !state.isSelectionMode) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                        ) {
                            GalleryTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { onSelectTab(tab) },
                                    icon = { TabIcon(tab, selected) },
                                    label = { Text(tab.labelEn, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when {
                        state.activeTab == GalleryTab.TOOLS -> {
                            ToolsScreen(
                                totalItems = state.allMedia.size,
                                photoCount = state.photoCount,
                                videoCount = state.videoCount,
                                totalStorageBytes = state.totalStorageBytes,
                                themeMode = state.themeMode,
                                canManageMedia = state.canManageMedia,
                                duplicateGroups = state.duplicateGroups,
                                hasScannedDuplicates = state.hasScannedDuplicates,
                                isScanningDuplicates = state.isScanningDuplicates,
                                folderProgressList = state.folderProgressMap.values
                                    .sortedByDescending { it.updatedAtMs },
                                onToggleTheme = onToggleTheme,
                                onOpenManageMediaSettings = onOpenManageMediaSettings,
                                onScanDuplicates = onScanDuplicates,
                                onDeleteDuplicateExtras = { grp ->
                                    showDeleteConfirm = grp.items.drop(1)
                                },
                                onDeleteAllDuplicates = {
                                    val extras = state.duplicateGroups.flatMap { it.items.drop(1) }
                                    if (extras.isNotEmpty()) showDeleteConfirm = extras
                                },
                                onResetFolderProgress = onResetFolderMarks,
                                onCreateNewFolder = { showCreateFolderDialog = true },
                                onOpenDuplicatePreview = { item ->
                                    onOpenViewer(listOf(item), 0)
                                },
                            )
                        }
                        state.activeTab == GalleryTab.ALBUMS && state.openedAlbum == null -> {
                            AlbumsScreen(
                                albums = state.albums,
                                folderProgressMap = state.folderProgressMap,
                                onAlbumClick = onOpenAlbum,
                                onCreateNewFolder = { showCreateFolderDialog = true },
                            )
                        }
                        state.isLoading && state.visibleItems.isEmpty() -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                        state.visibleItems.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (state.activeTab == GalleryTab.FAVORITES) {
                                        stringResource(R.string.empty_favorites)
                                    } else {
                                        stringResource(R.string.empty_media)
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        else -> {
                            MediaGrid(
                                items = state.visibleItems,
                                columns = state.gridColumns,
                                gridState = gridState,
                                isSelectionMode = state.isSelectionMode,
                                selectedIds = state.selectedIds,
                                favoriteIds = state.favoriteIds,
                                uploadedIds = state.uploadedIdsInActiveFolder,
                                bottomPaddingDp = if (state.isSelectionMode) 210 else 24,
                                onItemClick = onMediaClick,
                                onItemLongClick = onMediaLongClick,
                            )
                        }
                    }

                    // Floating Smart Batch Quick-Select Toolbar
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showGridToolbar && state.isSelectionMode,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        FloatingQuickSelectBar(
                            visibleCount = state.visibleItems.size,
                            selectedCount = state.selectedCount,
                            selectedTotalBytes = state.selectedTotalBytes,
                            isPickerMode = state.pickerRequest.isPickerMode,
                            folderProgress = state.activeFolderProgress,
                            onOpenFirstNDialog = { showFirstNDialog = true },
                            onOpenLastNDialog = { showLastNDialog = true },
                            onOpenRangeDialog = { showRangeDialog = true },
                            onResumeFromCheckpoint = onResumeFromCheckpoint,
                            onSelectAll = onSelectAll,
                            onInvert = onInvertSelection,
                            onClear = onClearSelection,
                            onOpenBatchQueue = {
                                onStartOrUpdateBatchSession(state.defaultChunkSize)
                            },
                            onReturnPicker = onReturnPicker,
                            onShareDirect = onShareDirect,
                            onMoveSelected = { showFolderDestDialog = true },
                            onCopySelected = { showFolderDestDialog = false },
                            onFavoriteSelected = onToggleFavoriteSelected,
                            onDeleteSelected = {
                                val selected = state.allMedia.filter { it.id in state.selectedIds }
                                if (selected.isNotEmpty()) showDeleteConfirm = selected
                            },
                        )
                    }
                }
            }
        }
    }

    // Fullscreen Media Viewer & Media3 ExoPlayer Overlay
    if (state.isViewerOpen) {
        MediaViewerOverlay(
            items = state.viewerItems,
            startIndex = state.viewerStartIndex,
            externalUri = state.externalViewUri,
            favoriteIds = state.favoriteIds,
            onClose = onCloseViewer,
            onToggleFavorite = onToggleFavorite,
            onShare = onShareSingle,
            onRequestRename = { itemToRename = it },
            onRequestDelete = { showDeleteConfirm = listOf(it) },
        )
    }

    // Smart Batch Chunked Share Bottom Sheet
    if (state.showBatchSheet) {
        BatchChunkShareSheet(
            session = state.activeBatchSession,
            defaultChunkSize = state.defaultChunkSize,
            selectedCount = state.selectedCount,
            selectedTotalBytes = state.selectedTotalBytes,
            folderProgress = state.activeFolderProgress,
            onSetChunkSize = onStartOrUpdateBatchSession,
            onSendChunk = onSendChunk,
            onSendNextChunk = onSendNextChunk,
            onMarkChunkDone = onMarkChunkDone,
            onResetUploadedMarks = { onResetFolderMarks(state.activeFolderKey) },
            onDismiss = { onSetBatchSheetVisible(false) },
        )
    }

    // Dialogs
    if (showFirstNDialog) {
        SelectCountDialog(
            title = "প্রথম N টি সিলেক্ট • Select First N",
            subtitle = "Select items from #1 up to N in the current sorted view.",
            maxCount = state.visibleItems.size,
            onConfirm = onSelectFirstN,
            onDismiss = { showFirstNDialog = false },
        )
    }
    if (showLastNDialog) {
        SelectCountDialog(
            title = "শেষ N টি সিলেক্ট • Select Last N",
            subtitle = "Select the last N items in the current sorted view.",
            maxCount = state.visibleItems.size,
            onConfirm = onSelectLastN,
            onDismiss = { showLastNDialog = false },
        )
    }
    if (showRangeDialog) {
        val suggested = (state.activeFolderProgress?.lastUploadedIndex ?: 0) + 1
        SelectRangeDialog(
            maxCount = state.visibleItems.size,
            suggestedStart = suggested.coerceIn(1, state.visibleItems.size.coerceAtLeast(1)),
            onConfirm = onSelectRange,
            onDismiss = { showRangeDialog = false },
        )
    }
    if (showSortSheet) {
        SortAndFilterSheet(
            currentSort = state.sortOption,
            currentFilter = state.activeFilter,
            currentColumns = state.gridColumns,
            onSelectSort = onSelectSort,
            onSelectFilter = onSelectFilter,
            onSelectColumns = onSetColumns,
            onDismiss = { showSortSheet = false },
        )
    }
    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onCreate = onCreateNewFolder,
            onDismiss = { showCreateFolderDialog = false },
        )
    }
    showFolderDestDialog?.let { isMove ->
        FolderDestinationDialog(
            title = if (isMove) "Move ${state.selectedCount} item(s) to…" else "Copy ${state.selectedCount} item(s) to…",
            albums = state.albums,
            onSelectPath = { relPath -> onMoveOrCopySelected(relPath, isMove) },
            onCreateNewFolder = {
                showFolderDestDialog = null
                showCreateFolderDialog = true
            },
            onDismiss = { showFolderDestDialog = null },
        )
    }
    itemToRename?.let { item ->
        RenameDialog(
            currentName = item.displayName,
            onConfirm = { newName -> onRenameItem(item, newName) },
            onDismiss = { itemToRename = null },
        )
    }
    showDeleteConfirm?.let { pending ->
        DeleteConfirmDialog(
            count = pending.size,
            onConfirm = { onDeleteItems(pending) },
            onDismiss = { showDeleteConfirm = null },
        )
    }
    state.fileOpProgress?.let { progress ->
        FileProgressDialog(progress = progress)
    }
}

@Composable
private fun TabIcon(tab: GalleryTab, selected: Boolean) {
    val icon = when (tab) {
        GalleryTab.ALL -> if (selected) Icons.Filled.PhotoLibrary else Icons.Outlined.PhotoLibrary
        GalleryTab.ALBUMS -> if (selected) Icons.Filled.Folder else Icons.Outlined.Folder
        GalleryTab.VIDEOS -> if (selected) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary
        GalleryTab.FAVORITES -> if (selected) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder
        GalleryTab.TOOLS -> if (selected) Icons.Filled.Build else Icons.Outlined.Build
    }
    Icon(imageVector = icon, contentDescription = tab.labelEn)
}
