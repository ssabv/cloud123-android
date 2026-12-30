package com.cloud123.app.ui

import androidx.compose.ui.unit.dp
import com.cloud123.app.data.FastlinkResultItem
import com.cloud123.app.model.UserProfile
import com.cloud123.app.ui.files.copyable
import com.cloud123.app.ui.mine.MineUiState
import com.cloud123.app.ui.player.TrackOption
import com.cloud123.app.ui.player.subtitleSelectionIndex
import com.cloud123.app.ui.rename.renamePreviewHint
import com.cloud123.app.ui.search.SearchUiState
import com.cloud123.app.ui.search.forQuery
import com.cloud123.app.ui.search.searchTypeColumns
import com.cloud123.app.ui.search.withPaginationError
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrontendRegressionTest {
    @Test fun accountLabelPreservesLoadedProfile() {
        val state = MineUiState(profile = UserProfile())
        assertEquals("普通用户", state.accountLabel)
        assertEquals("普通用户", state.copy(loading = true).accountLabel)
        assertEquals("普通用户", state.copy(error = "刷新失败").accountLabel)
        assertEquals("正在获取账号信息…", MineUiState(loading = true).accountLabel)
        assertEquals("账号信息暂不可用", MineUiState().accountLabel)
    }

    @Test fun onlySuccessfulFastlinksCanBeCopied() {
        val row = FastlinkResultItem("图片", "link", "口令")
        assertTrue(row.copyable)
        assertFalse(row.copy(error = "失败").copyable)
        assertFalse(row.copy(copyText = " ").copyable)
        assertFalse(row.copy(link = "").copyable)
    }

    @Test fun subtitlesHaveOneSelectionOrOff() {
        val track = TrackOption("zh", "中文", "", 3, 0, 0, "zh", true, false)
        val tracks = listOf(track.copy(selected = false), track, track)
        assertEquals(1, subtitleSelectionIndex(tracks, false))
        assertEquals(-1, subtitleSelectionIndex(tracks, true))
        assertEquals(-1, subtitleSelectionIndex(tracks.take(1), false))
        assertEquals(-1, subtitleSelectionIndex(emptyList(), false))
    }

    @Test fun networkExceptionsAreLocalized() {
        assertEquals("网络连接失败，请检查网络后重试", UnknownHostException("host").userMessage("失败"))
        assertEquals("连接超时，请稍后重试", SocketTimeoutException().userMessage("失败"))
        assertEquals("加载失败", "java.lang.IllegalStateException: Not initialized".displayMessage("加载失败"))
        assertEquals("加载失败", "错误 https://example.invalid/".displayMessage("加载失败"))
        assertEquals("验证码已过期", "验证码已过期".displayMessage("加载失败"))
        assertEquals("文件已移动", java.io.FileNotFoundException("/data/file").userMessage("文件已移动"))
        assertEquals("文件超过预览上限", java.io.IOException("文件超过预览上限").userMessage("预览失败"))
    }

    @Test fun searchTypesFitTheAvailableWidthAndScaledLabels() {
        assertEquals(5, searchTypeColumns(328.dp, 42.dp))
        assertEquals(4, searchTypeColumns(288.dp, 56.dp))
        assertEquals(3, searchTypeColumns(288.dp, 84.dp))
        assertEquals(1, searchTypeColumns(40.dp, 84.dp))
        assertEquals(5, searchTypeColumns(768.dp, 42.dp))
    }

    @Test fun renamePreviewExplainsWhyExecutionIsUnavailable() {
        assertEquals("正在计算预览…", renamePreviewHint(false, "", noRules = true, changes = 0))
        assertEquals("预览失败，名称重复", renamePreviewHint(true, "名称重复", noRules = false, changes = 0))
        assertEquals("取消勾选可跳过文件，点铅笔可单独编辑", renamePreviewHint(true, "", noRules = true, changes = 1))
        assertEquals("名称没有变化，请调整规则或勾选项目", renamePreviewHint(true, "", noRules = false, changes = 0))
        assertEquals("2 项将改名，可取消勾选或单独编辑", renamePreviewHint(true, "", noRules = false, changes = 2))
    }

    @Test fun changingSearchQueryDropsStaleResultsAndErrors() {
        val old = SearchUiState(
            query = "旧关键词",
            loading = true,
            searched = true,
            hasMore = true,
            error = "旧错误",
            paginationError = "旧分页错误",
        )
        val next = old.forQuery("新关键词")
        assertEquals("新关键词", next.query)
        assertTrue(next.results.isEmpty())
        assertFalse(next.loading)
        assertFalse(next.searched)
        assertFalse(next.hasMore)
        assertEquals("", next.error)
        assertEquals("", next.paginationError)
    }

    @Test fun pageFailureKeepsTheCursorRetryable() {
        val failed = SearchUiState(loading = true, hasMore = true).withPaginationError("连接超时")
        assertFalse(failed.loading)
        assertTrue(failed.hasMore)
        assertEquals("连接超时", failed.paginationError)
        assertEquals("", failed.error)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotDisplayedAsAnError() {
        CancellationException().userMessage("失败")
    }
}
