package com.example.ui

import android.app.Application
import android.app.RecoverableSecurityException
import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DuplicateMediaRepository
import com.example.data.MediaPermissionHelper
import com.example.model.DuplicateDeleteResult
import com.example.model.DuplicateMediaFilter
import com.example.model.DuplicateMediaGroup
import com.example.model.DuplicateScanResult
import com.example.model.MediaAccessLevel
import com.example.model.MediaItem
import com.example.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DuplicatesUiState(
    val accessLevel: MediaAccessLevel = MediaAccessLevel.NONE,
    val isScanning: Boolean = false,
    val isDeleting: Boolean = false,
    val selectedFilter: DuplicateMediaFilter = DuplicateMediaFilter.ALL,
    val scanResult: DuplicateScanResult = DuplicateScanResult(),
    val selectedDuplicateUris: Set<Uri> = emptySet(),
    val deleteResult: DuplicateDeleteResult? = null,
    val showCanceledNotice: Boolean = false,
) {
    val visibleGroups: List<DuplicateMediaGroup>
        get() = when (selectedFilter) {
            DuplicateMediaFilter.ALL -> scanResult.groups
            DuplicateMediaFilter.IMAGES -> scanResult.groups.filter { it.mediaType == MediaType.IMAGE }
            DuplicateMediaFilter.VIDEOS -> scanResult.groups.filter { it.mediaType == MediaType.VIDEO }
        }

    val selectedCount: Int
        get() {
            val allowed = visibleGroups.flatMap { group -> group.duplicates.map { it.uri } }.toSet()
            return selectedDuplicateUris.count { it in allowed }
        }

    val selectedBytes: Long
        get() {
            val visibleDuplicateItems = visibleGroups.flatMap { it.duplicates }
            return visibleDuplicateItems
                .filter { it.uri in selectedDuplicateUris }
                .sumOf { it.sizeBytes }
        }

    val allVisibleSelected: Boolean
        get() {
            val visibleUris = visibleGroups.flatMap { group -> group.duplicates.map { it.uri } }
            return visibleUris.isNotEmpty() && visibleUris.all { it in selectedDuplicateUris }
        }
}

sealed interface DeleteMediaAction {
    data class LaunchIntentSender(
        val intentSender: IntentSender,
        val pendingUris: List<Uri>,
        val expectedFreedBytes: Long,
    ) : DeleteMediaAction

    data class ConfirmLegacyDelete(
        val uris: List<Uri>,
        val expectedFreedBytes: Long,
    ) : DeleteMediaAction
}

class DuplicatesViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DuplicateMediaRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(DuplicatesUiState())
    val uiState: StateFlow<DuplicatesUiState> = _uiState.asStateFlow()

    private var pendingLegacyQueue: List<Uri> = emptyList()
    private var pendingLegacyDeletedCount: Int = 0
    private var pendingLegacyDeletedBytes: Long = 0L

    fun refreshAccessAndScanIfGranted() {
        val context = getApplication<Application>().applicationContext
        val level = MediaPermissionHelper.checkMediaAccessLevel(context)
        _uiState.update { it.copy(accessLevel = level) }
        if (level != MediaAccessLevel.NONE) {
            scanDuplicates()
        }
    }

    fun scanDuplicates() {
        val context = getApplication<Application>().applicationContext
        val level = MediaPermissionHelper.checkMediaAccessLevel(context)
        if (level == MediaAccessLevel.NONE) {
            _uiState.update {
                it.copy(
                    accessLevel = MediaAccessLevel.NONE,
                    isScanning = false,
                    scanResult = DuplicateScanResult(),
                    selectedDuplicateUris = emptySet(),
                )
            }
            return
        }
        if (_uiState.value.isScanning) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    accessLevel = level,
                    isScanning = true,
                    showCanceledNotice = false,
                )
            }
            val result = repository.scanForDuplicates()
            val defaultSelected = result.groups
                .flatMap { group -> group.duplicates.map { it.uri } }
                .toSet()

            _uiState.update {
                it.copy(
                    isScanning = false,
                    scanResult = result,
                    selectedDuplicateUris = defaultSelected,
                )
            }
        }
    }

    suspend fun loadThumbnail(item: MediaItem, sizePx: Int = 160): Bitmap? {
        return repository.loadThumbnail(item, sizePx)
    }

    fun onFilterSelected(filter: DuplicateMediaFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun toggleDuplicateSelection(uri: Uri) {
        val state = _uiState.value
        val isAllowedDuplicate = state.scanResult.groups.any { group ->
            group.duplicates.any { it.uri == uri }
        }
        if (!isAllowedDuplicate) return

        _uiState.update { current ->
            val updated = if (uri in current.selectedDuplicateUris) {
                current.selectedDuplicateUris - uri
            } else {
                current.selectedDuplicateUris + uri
            }
            current.copy(selectedDuplicateUris = updated, showCanceledNotice = false)
        }
    }

    fun toggleSelectAllVisible() {
        _uiState.update { current ->
            val visibleUris = current.visibleGroups.flatMap { group -> group.duplicates.map { it.uri } }.toSet()
            val updated = if (current.allVisibleSelected) {
                current.selectedDuplicateUris - visibleUris
            } else {
                current.selectedDuplicateUris + visibleUris
            }
            current.copy(selectedDuplicateUris = updated, showCanceledNotice = false)
        }
    }

    fun buildDeleteAction(): DeleteMediaAction? {
        val state = _uiState.value
        if (state.isDeleting || state.isScanning) return null

        val visibleSelectedUris = DuplicateMediaRepository.filterDeletableDuplicateUris(
            groups = state.visibleGroups,
            selectedUris = state.selectedDuplicateUris,
        )
        if (visibleSelectedUris.isEmpty()) return null

        val freedBytes = state.visibleGroups
            .flatMap { it.duplicates }
            .filter { it.uri in visibleSelectedUris }
            .sumOf { it.sizeBytes }

        val context = getApplication<Application>().applicationContext
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, visibleSelectedUris)
            DeleteMediaAction.LaunchIntentSender(
                intentSender = pendingIntent.intentSender,
                pendingUris = visibleSelectedUris,
                expectedFreedBytes = freedBytes,
            )
        } else {
            DeleteMediaAction.ConfirmLegacyDelete(
                uris = visibleSelectedUris,
                expectedFreedBytes = freedBytes,
            )
        }
    }

    fun onMediaStoreDeleteResult(
        confirmed: Boolean,
        deletedCount: Int,
        freedBytes: Long,
    ) {
        if (!confirmed) {
            _uiState.update { it.copy(showCanceledNotice = true, isDeleting = false) }
            return
        }
        _uiState.update {
            it.copy(
                isDeleting = false,
                deleteResult = DuplicateDeleteResult(deletedCount = deletedCount, freedBytes = freedBytes),
                showCanceledNotice = false,
            )
        }
        scanDuplicates()
    }

    fun startLegacyDelete(
        uris: List<Uri>,
        onRecoverableSecurityRequired: (IntentSender) -> Unit,
    ) {
        val state = _uiState.value
        val safeUris = DuplicateMediaRepository.filterDeletableDuplicateUris(
            groups = state.scanResult.groups,
            selectedUris = uris.toSet(),
        )
        if (safeUris.isEmpty()) return

        pendingLegacyQueue = safeUris
        pendingLegacyDeletedCount = 0
        pendingLegacyDeletedBytes = 0L
        _uiState.update { it.copy(isDeleting = true, showCanceledNotice = false) }
        processNextLegacyDeletion(onRecoverableSecurityRequired)
    }

    fun continueLegacyDeleteAfterConsent(
        granted: Boolean,
        onRecoverableSecurityRequired: (IntentSender) -> Unit,
    ) {
        val currentUri = pendingLegacyQueue.firstOrNull()
        if (!granted || currentUri == null) {
            pendingLegacyQueue = emptyList()
            _uiState.update { it.copy(isDeleting = false, showCanceledNotice = !granted) }
            if (pendingLegacyDeletedCount > 0) {
                onMediaStoreDeleteResult(
                    confirmed = true,
                    deletedCount = pendingLegacyDeletedCount,
                    freedBytes = pendingLegacyDeletedBytes,
                )
            }
            return
        }
        processNextLegacyDeletion(onRecoverableSecurityRequired)
    }

    private fun processNextLegacyDeletion(
        onRecoverableSecurityRequired: (IntentSender) -> Unit,
    ) {
        val context = getApplication<Application>().applicationContext
        val sizeByUri = _uiState.value.scanResult.groups
            .flatMap { it.duplicates }
            .associate { it.uri to it.sizeBytes }

        viewModelScope.launch {
            while (pendingLegacyQueue.isNotEmpty()) {
                val uri = pendingLegacyQueue.first()
                var needsConsentSender: IntentSender? = null
                val deletedRows = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.delete(uri, null, null)
                    } catch (securityException: SecurityException) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                            securityException is RecoverableSecurityException
                        ) {
                            needsConsentSender = securityException.userAction.actionIntent.intentSender
                        }
                        0
                    }
                }
                if (needsConsentSender != null) {
                    onRecoverableSecurityRequired(needsConsentSender!!)
                    return@launch
                }
                pendingLegacyQueue = pendingLegacyQueue.drop(1)
                if (deletedRows > 0) {
                    pendingLegacyDeletedCount += 1
                    pendingLegacyDeletedBytes += (sizeByUri[uri] ?: 0L)
                }
            }

            if (pendingLegacyDeletedCount > 0) {
                onMediaStoreDeleteResult(
                    confirmed = true,
                    deletedCount = pendingLegacyDeletedCount,
                    freedBytes = pendingLegacyDeletedBytes,
                )
            } else {
                _uiState.update { it.copy(isDeleting = false, showCanceledNotice = true) }
            }
        }
    }

    fun dismissStatusMessages() {
        _uiState.update { it.copy(deleteResult = null, showCanceledNotice = false) }
    }
}
