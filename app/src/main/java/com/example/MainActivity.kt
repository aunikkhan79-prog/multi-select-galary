package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.media.BatchPickerHelper
import com.example.data.model.IntentSenderPurpose
import com.example.data.model.ThemeMode
import com.example.data.model.UiEvent
import com.example.ui.BatchGalleryAppScreen
import com.example.ui.GalleryViewModel
import com.example.ui.theme.BatchGalleryTheme

class MainActivity : ComponentActivity() {

    private val viewModel: GalleryViewModel by viewModels()
    private var lastIntentSenderPurpose: IntentSenderPurpose = IntentSenderPurpose.DELETE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val snackbarHostState = remember { SnackbarHostState() }

            val darkTheme = when (state.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            // Runtime Media Permissions launcher (Android 14+, 13, 12/lower)
            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions(),
            ) {
                viewModel.refreshPermissionState()
            }

            // Share launcher so returning from Telegram/Google Drive auto-marks batch completed
            val shareLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) {
                viewModel.onShareIntentReturned()
            }

            // Scoped storage IntentSender launcher (createDeleteRequest / createWriteRequest)
            val intentSenderLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult(),
            ) { result ->
                viewModel.onIntentSenderResult(
                    purpose = lastIntentSenderPurpose,
                    granted = result.resultCode == Activity.RESULT_OK,
                )
            }

            LaunchedEffect(Unit) {
                viewModel.events.collect { event ->
                    when (event) {
                        is UiEvent.ShowMessage -> {
                            snackbarHostState.showSnackbar(event.text)
                        }
                        is UiEvent.LaunchShareIntent -> {
                            runCatching {
                                shareLauncher.launch(event.intent)
                            }.onFailure {
                                viewModel.showMessage("No app available to handle sharing.")
                            }
                        }
                        is UiEvent.ReturnPickerResult -> {
                            val resultIntent = BatchPickerHelper.buildPickerResultIntent(
                                uris = event.uris,
                                allowMultiple = event.allowMultiple,
                            )
                            setResult(Activity.RESULT_OK, resultIntent)
                            finish()
                        }
                        is UiEvent.LaunchIntentSender -> {
                            lastIntentSenderPurpose = event.purpose
                            val req = IntentSenderRequest.Builder(event.intentSender).build()
                            runCatching {
                                intentSenderLauncher.launch(req)
                            }.onFailure {
                                viewModel.showMessage("Unable to launch system permission dialog.")
                            }
                        }
                    }
                }
            }

            BatchGalleryTheme(darkTheme = darkTheme) {
                BatchGalleryAppScreen(
                    state = state,
                    snackbarHostState = snackbarHostState,
                    onRequestPermissions = {
                        permissionLauncher.launch(requiredMediaPermissions())
                    },
                    onOpenAppSettings = { openAppDetailsSettings() },
                    onOpenManageMediaSettings = { openManageMediaSettings() },
                    onSelectTab = viewModel::selectTab,
                    onOpenAlbum = viewModel::openAlbum,
                    onCloseAlbum = viewModel::closeAlbum,
                    onCycleColumns = viewModel::cycleGridColumns,
                    onSetColumns = viewModel::setGridColumns,
                    onToggleTheme = viewModel::toggleTheme,
                    onSelectSort = viewModel::setSortOption,
                    onSelectFilter = viewModel::setFilter,
                    onSetSearchActive = viewModel::setSearchActive,
                    onUpdateSearchQuery = viewModel::updateSearchQuery,
                    onToggleSelectionMode = viewModel::toggleSelectionMode,
                    onMediaClick = viewModel::onMediaClicked,
                    onMediaLongClick = viewModel::onMediaLongClicked,
                    onSelectFirstN = viewModel::selectFirstN,
                    onSelectLastN = viewModel::selectLastN,
                    onSelectRange = viewModel::selectRange,
                    onResumeFromCheckpoint = {
                        viewModel.selectNextFromLastCheckpoint(state.defaultChunkSize)
                    },
                    onSelectAll = viewModel::selectAllVisible,
                    onInvertSelection = viewModel::invertSelection,
                    onClearSelection = viewModel::clearSelection,
                    onSetBatchSheetVisible = viewModel::setBatchSheetVisible,
                    onStartOrUpdateBatchSession = viewModel::startOrUpdateBatchSession,
                    onSendChunk = viewModel::sendChunk,
                    onSendNextChunk = viewModel::sendNextPendingChunk,
                    onMarkChunkDone = viewModel::markChunkCompleted,
                    onResetFolderMarks = viewModel::resetFolderUploadedMarks,
                    onReturnPicker = viewModel::returnSelectedToPicker,
                    onShareDirect = viewModel::shareSelectedDirectly,
                    onShareSingle = viewModel::shareSingleItem,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onToggleFavoriteSelected = viewModel::toggleFavoriteSelected,
                    onCreateNewFolder = viewModel::createNewFolder,
                    onMoveOrCopySelected = viewModel::moveOrCopySelected,
                    onRenameItem = viewModel::renameItem,
                    onDeleteSelected = viewModel::deleteSelected,
                    onDeleteItems = viewModel::deleteItems,
                    onScanDuplicates = viewModel::scanDuplicates,
                    onDeleteDuplicateExtras = viewModel::deleteDuplicateExtras,
                    onDeleteAllDuplicates = viewModel::deleteAllDuplicateExtras,
                    onOpenViewer = viewModel::openViewer,
                    onCloseViewer = {
                        if (state.externalViewUri != null && state.viewerItems.isEmpty()) {
                            finish()
                        } else {
                            viewModel.closeViewer()
                        }
                    },
                    onCancelPicker = {
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissionState()
    }

    private fun requiredMediaPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            )
        }
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        runCatching { startActivity(intent) }
    }

    private fun openManageMediaSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            runCatching { startActivity(intent) }.onFailure { openAppDetailsSettings() }
        } else {
            openAppDetailsSettings()
        }
    }
}
