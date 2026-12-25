package com.cloud123.app.ui.trash

import com.cloud123.app.data.TrashQuery
import com.cloud123.app.model.PanFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashStateReconciliationTest {
    private fun file(id: String) = PanFile(
        id = id, name = "file$id", isFolder = false, size = 1, downloadSize = 1,
        modifiedAt = 0, createdAt = 0, isSystem = false, parentId = "0", etag = "",
        s3KeyFlag = "", downloadUrl = "", thumbnail = "", directLink = 0, liveSize = 0, liveLink = "",
        trashed = true,
    )

    @Test fun successfulRestoreRemovesOnlyRestoredRowsBeforeRefreshCompletes() {
        val items = listOf(file("1"), file("2"), file("3"))
        assertEquals(listOf("1", "3"), removeRestoredTrashItems(items, listOf("2")).map { it.id })
        assertEquals(items.map { it.id }, removeRestoredTrashItems(items, emptyList()).map { it.id })
    }

    @Test fun filteredSelectionCannotSubmitHiddenIds() {
        val items = listOf(file("1"), file("2"), file("3"))
        val selected = TrashUiState(items = items, selectedIds = setOf("1", "2"))
        val matching = selected.withFilter("FILE2")
        assertEquals(setOf("2"), matching.selectedIds)
        assertTrue(matching.allVisibleSelected)
        assertEquals(listOf(file("2")), matching.withFilter("").selectedFiles)
        assertFalse(selected.withFilter("file3").selectionMode)
        assertTrue(selected.withFilter("missing").selectedFiles.isEmpty())
    }

    @Test fun partialRestoreOffersOnlyFailedRowsForDestinationSelection() {
        val files = listOf(file("1"), file("2"))
        val action = TrashAction.Restore(files)
        val state = TrashUiState(items = files + file("3"), action = action, selectedIds = setOf("1", "2"))
        val partial = state.missingPath(action, setOf("2"))
        assertEquals(listOf(file("2"), file("3")), partial.items)
        assertEquals(setOf("2"), partial.selectedIds)
        val retry = partial.action as TrashAction.Restore
        assertEquals(listOf(file("2")), retry.files)
        assertTrue(retry.needsDestination)
        assertTrue(partial.actionError.contains("已还原 1 项"))
        assertEquals(listOf(file("3")), partial.afterRemoval(setOf("2")).items)
    }

    @Test fun failedRefreshOrPendingConfirmationSuspendsPagination() {
        val state = TrashUiState(loading = false, items = listOf(file("1")), next = TrashQuery(page = 2))
        assertTrue(state.canLoadMore)
        assertFalse(state.copy(error = "刷新失败").canLoadMore)
        assertFalse(state.copy(action = TrashAction.Restore(state.items)).canLoadMore)
        assertFalse(state.copy(refreshing = true).canLoadMore)
    }

    @Test fun missingTimeNeverMislabelsAnUpdateAsDeletion() {
        val original = file("1")
        val modified = original.copy(modifiedAt = 1_700_000_000_000L)
        assertEquals("1B", trashMetadata(original))
        assertTrue(trashMetadata(modified).startsWith("更新于"))
        assertTrue(trashMetadata(modified.copy(trashedAt = 1_710_000_000_000L)).startsWith("删除于"))
    }
}
