package com.cloud123.app.ui.share

import com.cloud123.app.data.SharedLinkRef
import com.cloud123.app.data.lumen.displayLabel
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Test

class SharedLinkPrivacyTest {
    @Test fun hidesSourceDetailsInLabelsAndKeepsNormalNames() {
        val ref = SharedLinkRef("Example-Ab1", "demo")
        assertEquals("分享", ref.displayLabel("来源 ${ref.shareKey}", "分享"))
        assertEquals("分享", ref.displayLabel("目录/${ref.sharePwd.uppercase()}/第一集.mp4", "分享"))
        assertEquals("分享", ref.copy(sharePwd = "").displayLabel("提取码已附在片名中", "分享"))
        assertEquals("分享", ref.displayLabel("提取码 ${ref.sharePwd}", "分享"))
        assertEquals("分享", ref.displayLabel("https://example.org/series", "分享"))
        assertEquals("示例剧集", ref.copy(sharePwd = "").displayLabel("示例剧集", "分享"))
    }

    @Test fun privateErrorsDoNotEchoServiceMessages() {
        val error = IllegalStateException("服务端返回了原始分享信息")
        assertEquals("搜索失败", error.shareFailureMessage(true, "搜索失败"))
        assertEquals(error.message, error.shareFailureMessage(false, "搜索失败"))
    }

    @Test fun automatedShareTimeoutIsActionableAndStillHidesNetworkDetails() {
        val timeout = java.net.SocketTimeoutException("https://example.org/private")
        assertEquals("查询超时，请刷新后重试", timeout.shareFailureMessage(true, "分享不存在或已失效"))
    }

    @Test(expected = CancellationException::class)
    fun hiddenErrorsStillPropagateCancellation() {
        CancellationException("cancelled").shareFailureMessage(true, "转存失败")
    }
}
