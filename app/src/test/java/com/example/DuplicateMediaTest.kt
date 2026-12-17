package com.example

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.DuplicateMediaRepository
import com.example.model.DuplicateMediaFilter
import com.example.model.DuplicateScanResult
import com.example.model.MediaAccessLevel
import com.example.model.MediaItem
import com.example.model.MediaType
import com.example.ui.DuplicatesScreenContent
import com.example.ui.DuplicatesUiState
import com.example.ui.theme.BlueCleanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "es")
class DuplicateMediaTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun groupExactDuplicates_keepsOldestAsOriginalAndBlocksOriginalDeletion() {
        val original = MediaItem(
            id = 10L,
            uri = Uri.parse("content://media/external/images/media/10"),
            displayName = "IMG_001.jpg",
            sizeBytes = 2_000_000L,
            dateAddedSeconds = 1000L,
            mimeType = "image/jpeg",
            bucketName = "Camera",
            mediaType = MediaType.IMAGE,
            contentHash = "abc123",
        )
        val duplicate1 = MediaItem(
            id = 20L,
            uri = Uri.parse("content://media/external/images/media/20"),
            displayName = "IMG_001 (1).jpg",
            sizeBytes = 2_000_000L,
            dateAddedSeconds = 2000L,
            mimeType = "image/jpeg",
            bucketName = "Download",
            mediaType = MediaType.IMAGE,
            contentHash = "abc123",
        )
        val differentHashSameSize = MediaItem(
            id = 30L,
            uri = Uri.parse("content://media/external/images/media/30"),
            displayName = "IMG_OTHER.jpg",
            sizeBytes = 2_000_000L,
            dateAddedSeconds = 3000L,
            mimeType = "image/jpeg",
            bucketName = "Camera",
            mediaType = MediaType.IMAGE,
            contentHash = "zzz999",
        )

        val groups = DuplicateMediaRepository.groupExactDuplicates(
            listOf(duplicate1, original, differentHashSameSize),
        )

        assertEquals(1, groups.size)
        val group = groups.first()
        assertEquals(original.id, group.original.id)
        assertEquals(listOf(duplicate1), group.duplicates)
        assertEquals(2_000_000L, group.recoverableBytes)

        // Even if someone tries to pass original.uri + duplicate1.uri, filter MUST keep only duplicate1.uri
        val safeDeletable = DuplicateMediaRepository.filterDeletableDuplicateUris(
            groups = groups,
            selectedUris = setOf(original.uri, duplicate1.uri),
        )
        assertEquals(listOf(duplicate1.uri), safeDeletable)
        assertFalse(original.uri in safeDeletable)
    }

    @Test
    fun duplicatesScreen_showsPermissionCardWhenAccessNone() {
        var requested = false
        composeRule.setContent {
            BlueCleanTheme {
                DuplicatesScreenContent(
                    uiState = DuplicatesUiState(accessLevel = MediaAccessLevel.NONE),
                    onRequestPermissions = { requested = true },
                    onRefresh = {},
                    onFilterSelected = {},
                    onToggleDuplicate = {},
                    onToggleSelectAll = {},
                    onDeleteSelected = {},
                    onDismissStatus = {},
                    loadThumbnail = { null },
                )
            }
        }

        composeRule.onNodeWithTag("duplicates_permission_card").assertIsDisplayed()
        composeRule.onNodeWithText("Acceso a fotos y videos").assertIsDisplayed()
        composeRule.onNodeWithTag("grant_media_permission_button").performClick()
        assertTrue(requested)
    }

    @Test
    fun duplicatesScreen_protectsOriginalAndSelectsOnlyDuplicate() {
        val original = MediaItem(
            id = 1L,
            uri = Uri.parse("content://media/external/video/media/1"),
            displayName = "VID_100.mp4",
            sizeBytes = 10L * 1024L * 1024L,
            dateAddedSeconds = 500L,
            mimeType = "video/mp4",
            bucketName = "Camera",
            mediaType = MediaType.VIDEO,
            contentHash = "vidhash",
        )
        val duplicate = MediaItem(
            id = 2L,
            uri = Uri.parse("content://media/external/video/media/2"),
            displayName = "VID_100_copia.mp4",
            sizeBytes = 10L * 1024L * 1024L,
            dateAddedSeconds = 900L,
            mimeType = "video/mp4",
            bucketName = "WhatsApp Video",
            mediaType = MediaType.VIDEO,
            contentHash = "vidhash",
        )
        val groups = DuplicateMediaRepository.groupExactDuplicates(listOf(original, duplicate))

        composeRule.setContent {
            BlueCleanTheme {
                DuplicatesScreenContent(
                    uiState = DuplicatesUiState(
                        accessLevel = MediaAccessLevel.FULL,
                        selectedFilter = DuplicateMediaFilter.ALL,
                        scanResult = DuplicateScanResult(
                            scannedImagesCount = 12,
                            scannedVideosCount = 4,
                            groups = groups,
                        ),
                        selectedDuplicateUris = setOf(duplicate.uri),
                    ),
                    onRequestPermissions = {},
                    onRefresh = {},
                    onFilterSelected = {},
                    onToggleDuplicate = {},
                    onToggleSelectAll = {},
                    onDeleteSelected = {},
                    onDismissStatus = {},
                    loadThumbnail = { null },
                )
            }
        }

        composeRule.onNodeWithTag("original_media_row_1").assertIsDisplayed()
        composeRule.onNodeWithText("Original · Se conserva").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicates_list").performScrollToNode(hasTestTag("duplicate_media_row_2"))
        composeRule.onNodeWithTag("duplicate_media_row_2").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_checkbox_2").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_checkbox_1").assertDoesNotExist()
        composeRule.onNodeWithTag("delete_selected_duplicates_button").assertIsDisplayed()
    }
}
