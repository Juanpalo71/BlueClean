package com.example.ui

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.CacheRepository
import com.example.data.MediaPermissionHelper
import com.example.model.DuplicateMediaFilter
import com.example.model.DuplicateMediaGroup
import com.example.model.MediaAccessLevel
import com.example.model.MediaItem
import com.example.model.MediaType

@Composable
fun DuplicatesTabPage(
    viewModel: DuplicatesViewModel = viewModel(),
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDeleteRequest by remember { mutableStateOf<DeleteMediaAction.LaunchIntentSender?>(null) }
    var pendingLegacyConfirm by remember { mutableStateOf<DeleteMediaAction.ConfirmLegacyDelete?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.refreshAccessAndScanIfGranted()
    }

    val mediaStoreDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val pending = pendingDeleteRequest
        pendingDeleteRequest = null
        viewModel.onMediaStoreDeleteResult(
            confirmed = result.resultCode == Activity.RESULT_OK,
            deletedCount = pending?.pendingUris?.size ?: 0,
            freedBytes = pending?.expectedFreedBytes ?: 0L,
        )
    }

    lateinit var recoverableLauncher: androidx.activity.compose.ManagedActivityResultLauncher<IntentSenderRequest, androidx.activity.result.ActivityResult>
    recoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.continueLegacyDeleteAfterConsent(
            granted = result.resultCode == Activity.RESULT_OK,
            onRecoverableSecurityRequired = { sender ->
                recoverableLauncher.launch(IntentSenderRequest.Builder(sender).build())
            },
        )
    }

    LaunchedEffect(Unit) {
        viewModel.refreshAccessAndScanIfGranted()
    }

    DuplicatesScreenContent(
        uiState = uiState,
        onRequestPermissions = {
            permissionLauncher.launch(MediaPermissionHelper.requiredMediaPermissions())
        },
        onRefresh = { viewModel.scanDuplicates() },
        onFilterSelected = { viewModel.onFilterSelected(it) },
        onToggleDuplicate = { viewModel.toggleDuplicateSelection(it) },
        onToggleSelectAll = { viewModel.toggleSelectAllVisible() },
        onDeleteSelected = {
            when (val action = viewModel.buildDeleteAction()) {
                is DeleteMediaAction.LaunchIntentSender -> {
                    pendingDeleteRequest = action
                    mediaStoreDeleteLauncher.launch(
                        IntentSenderRequest.Builder(action.intentSender).build(),
                    )
                }
                is DeleteMediaAction.ConfirmLegacyDelete -> {
                    pendingLegacyConfirm = action
                }
                null -> Unit
            }
        },
        onDismissStatus = { viewModel.dismissStatusMessages() },
        loadThumbnail = { item -> viewModel.loadThumbnail(item) },
        modifier = modifier,
    )

    val confirmLegacy = pendingLegacyConfirm
    if (confirmLegacy != null) {
        AlertDialog(
            onDismissRequest = { pendingLegacyConfirm = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.duplicates_delete_confirm_title),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.duplicates_delete_confirm_body,
                        confirmLegacy.uris.size,
                        CacheRepository.formatBytes(confirmLegacy.expectedFreedBytes),
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingLegacyConfirm = null
                        viewModel.startLegacyDelete(
                            uris = confirmLegacy.uris,
                            onRecoverableSecurityRequired = { sender ->
                                recoverableLauncher.launch(IntentSenderRequest.Builder(sender).build())
                            },
                        )
                    },
                ) {
                    Text(stringResource(R.string.duplicates_delete_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLegacyConfirm = null }) {
                    Text(stringResource(R.string.duplicates_delete_cancel_action))
                }
            },
        )
    }
}

@Composable
fun DuplicatesScreenContent(
    uiState: DuplicatesUiState,
    onRequestPermissions: () -> Unit,
    onRefresh: () -> Unit,
    onFilterSelected: (DuplicateMediaFilter) -> Unit,
    onToggleDuplicate: (Uri) -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onDismissStatus: () -> Unit,
    loadThumbnail: suspend (MediaItem) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val showBottomDeleteBar = uiState.accessLevel != MediaAccessLevel.NONE &&
        !uiState.isScanning &&
        uiState.visibleGroups.isNotEmpty()

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                uiState.accessLevel == MediaAccessLevel.NONE -> {
                    MediaPermissionPromptCard(
                        onGrantClick = onRequestPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(16.dp),
                    )
                }

                uiState.isScanning -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp)
                            .testTag("duplicates_scanning_state"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.duplicates_scanning),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.duplicates_scan_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp)
                            .testTag("duplicates_list"),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 16.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (uiState.accessLevel == MediaAccessLevel.PARTIAL) {
                            item(key = "partial_access_banner") {
                                PartialAccessCard(onChooseMore = onRequestPermissions)
                            }
                        }

                        uiState.deleteResult?.let { deleted ->
                            item(key = "delete_success_banner") {
                                DeleteStatusCard(
                                    message = stringResource(
                                        R.string.duplicates_delete_success_format,
                                        deleted.deletedCount,
                                        CacheRepository.formatBytes(deleted.freedBytes),
                                    ),
                                    isSuccess = true,
                                    onDismiss = onDismissStatus,
                                )
                            }
                        }

                        if (uiState.showCanceledNotice) {
                            item(key = "delete_canceled_banner") {
                                DeleteStatusCard(
                                    message = stringResource(R.string.duplicates_delete_canceled),
                                    isSuccess = false,
                                    onDismiss = onDismissStatus,
                                )
                            }
                        }

                        item(key = "filters_row") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = uiState.selectedFilter == DuplicateMediaFilter.ALL,
                                    onClick = { onFilterSelected(DuplicateMediaFilter.ALL) },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.duplicates_filter_all),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    modifier = Modifier.testTag("duplicates_filter_all"),
                                )
                                FilterChip(
                                    selected = uiState.selectedFilter == DuplicateMediaFilter.IMAGES,
                                    onClick = { onFilterSelected(DuplicateMediaFilter.IMAGES) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Image,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.duplicates_filter_images),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    modifier = Modifier.testTag("duplicates_filter_images"),
                                )
                                FilterChip(
                                    selected = uiState.selectedFilter == DuplicateMediaFilter.VIDEOS,
                                    onClick = { onFilterSelected(DuplicateMediaFilter.VIDEOS) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.VideoLibrary,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.duplicates_filter_videos),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    modifier = Modifier.testTag("duplicates_filter_videos"),
                                )
                            }
                        }

                        val groups = uiState.visibleGroups
                        if (groups.isEmpty()) {
                            item(key = "empty_duplicates") {
                                EmptyDuplicatesState(
                                    imagesCount = uiState.scanResult.scannedImagesCount,
                                    videosCount = uiState.scanResult.scannedVideosCount,
                                    onRescan = onRefresh,
                                )
                            }
                        } else {
                            item(key = "summary_card") {
                                val dupCount = groups.sumOf { it.duplicates.size }
                                val recoverable = groups.sumOf { it.recoverableBytes }
                                DuplicatesSummaryCard(
                                    duplicateCount = dupCount,
                                    groupCount = groups.size,
                                    recoverableBytes = recoverable,
                                    allSelected = uiState.allVisibleSelected,
                                    onToggleSelectAll = onToggleSelectAll,
                                )
                            }

                            items(
                                items = groups,
                                key = { it.groupKey },
                            ) { group ->
                                DuplicateGroupCard(
                                    group = group,
                                    selectedUris = uiState.selectedDuplicateUris,
                                    onToggleDuplicate = onToggleDuplicate,
                                    loadThumbnail = loadThumbnail,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showBottomDeleteBar) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Button(
                    onClick = onDeleteSelected,
                    enabled = uiState.selectedCount > 0 && !uiState.isDeleting,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .heightIn(min = 48.dp)
                        .testTag("delete_selected_duplicates_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.selectedCount > 0) {
                            stringResource(
                                R.string.duplicates_delete_cta_format,
                                uiState.selectedCount,
                                CacheRepository.formatBytes(uiState.selectedBytes),
                            )
                        } else {
                            stringResource(R.string.duplicates_delete_none_selected)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaPermissionPromptCard(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        modifier = modifier.testTag("duplicates_permission_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PermMedia,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(14.dp),
                )
            }
            Text(
                text = stringResource(R.string.duplicates_permission_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.duplicates_permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onGrantClick,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("grant_media_permission_button"),
            ) {
                Text(
                    text = stringResource(R.string.duplicates_permission_cta),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun PartialAccessCard(
    onChooseMore: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.duplicates_partial_access_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.duplicates_partial_access_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onChooseMore,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("choose_more_media_button"),
            ) {
                Text(
                    text = stringResource(R.string.duplicates_choose_more),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun DeleteStatusCard(
    message: String,
    isSuccess: Boolean,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSuccess) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_dismiss))
            }
        }
    }
}

@Composable
private fun EmptyDuplicatesState(
    imagesCount: Int,
    videosCount: Int,
    onRescan: () -> Unit,
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("duplicates_empty_state"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.PhotoLibrary,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = stringResource(R.string.duplicates_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.duplicates_empty_body, imagesCount, videosCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            OutlinedButton(
                onClick = onRescan,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(stringResource(R.string.duplicates_scan_again))
            }
        }
    }
}

@Composable
private fun DuplicatesSummaryCard(
    duplicateCount: Int,
    groupCount: Int,
    recoverableBytes: Long,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.duplicates_summary_recoverable_format,
                        CacheRepository.formatBytes(recoverableBytes),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(
                        R.string.duplicates_summary_counts_format,
                        duplicateCount,
                        groupCount,
                        groupCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onToggleSelectAll,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("toggle_select_all_duplicates_button"),
            ) {
                Text(
                    text = stringResource(
                        if (allSelected) R.string.duplicates_deselect_all else R.string.duplicates_select_all,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateMediaGroup,
    selectedUris: Set<Uri>,
    onToggleDuplicate: (Uri) -> Unit,
    loadThumbnail: suspend (MediaItem) -> Bitmap?,
) {
    val totalCopies = 1 + group.duplicates.size
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("duplicate_group_card_${group.original.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        R.string.duplicates_group_copies_format,
                        totalCopies,
                        CacheRepository.formatBytes(group.sizeBytes),
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        text = stringResource(
                            if (group.mediaType == MediaType.VIDEO) {
                                R.string.duplicates_video_label
                            } else {
                                R.string.duplicates_photo_label
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            OriginalMediaRow(
                item = group.original,
                loadThumbnail = loadThumbnail,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

            group.duplicates.forEach { duplicate ->
                DuplicateCopyRow(
                    item = duplicate,
                    checked = duplicate.uri in selectedUris,
                    onToggle = { onToggleDuplicate(duplicate.uri) },
                    loadThumbnail = loadThumbnail,
                )
            }
        }
    }
}

@Composable
private fun OriginalMediaRow(
    item: MediaItem,
    loadThumbnail: suspend (MediaItem) -> Bitmap?,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .testTag("original_media_row_${item.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MediaThumbnailBox(item = item, loadThumbnail = loadThumbnail)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.duplicates_original_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.bucketName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DuplicateCopyRow(
    item: MediaItem,
    checked: Boolean,
    onToggle: () -> Unit,
    loadThumbnail: suspend (MediaItem) -> Bitmap?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("duplicate_media_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MediaThumbnailBox(item = item, loadThumbnail = loadThumbnail)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.duplicates_copy_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.bucketName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            modifier = Modifier.testTag("duplicate_checkbox_${item.id}"),
        )
    }
}

@Composable
private fun MediaThumbnailBox(
    item: MediaItem,
    loadThumbnail: suspend (MediaItem) -> Bitmap?,
) {
    val thumbnail by produceState<Bitmap?>(initialValue = null, key1 = item.uri) {
        value = loadThumbnail(item)
    }

    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = thumbnail
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = if (item.mediaType == MediaType.VIDEO) {
                    Icons.Rounded.VideoLibrary
                } else {
                    Icons.Rounded.Image
                },
                contentDescription = item.displayName,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }

        if (item.mediaType == MediaType.VIDEO && bmp != null) {
            Icon(
                imageVector = Icons.Rounded.PlayCircleOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
