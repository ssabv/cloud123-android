package com.cloud123.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.cloud123.app.ui.files.FilesScreen
import com.cloud123.app.ui.login.LoginScreen
import com.cloud123.app.ui.login.LoginContent
import com.cloud123.app.ui.components.PublicDisclosureDialog
import com.cloud123.app.ui.components.PublicDisclosureDocument
import com.cloud123.app.ui.settings.SettingsScreen
import com.cloud123.app.ui.settings.PasswordSettingsScreen
import com.cloud123.app.ui.search.SearchScreen
import com.cloud123.app.ui.trash.TrashScreen
import com.cloud123.app.ui.share.ShareListScreen
import com.cloud123.app.ui.share.SharedLinkScreen
import com.cloud123.app.ui.mount.MountScreen
import com.cloud123.app.ui.device.DevicesScreen
import com.cloud123.app.ui.player.PlaybackSettingsScreen
import com.cloud123.app.ui.player.PlaybackHistoryScreen
import com.cloud123.app.ui.mine.AccountSecurityScreen
import com.cloud123.app.ui.community.CommunityScreen
import com.cloud123.app.ui.library.FavoritesScreen
import com.cloud123.app.ui.library.TagsScreen
import com.cloud123.app.ui.rename.BatchRenameScreen
import com.cloud123.app.model.PanFile
import com.cloud123.app.ui.medialib.GuangyingScreen
import com.cloud123.app.ui.medialib.GuangyingState
import com.cloud123.app.ui.medialib.MediaLibraryScreen
import com.cloud123.app.ui.mine.MineScreen
import com.cloud123.app.ui.theme.Cloud123Theme
import com.cloud123.app.ui.transfer.TransferScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class ShotsTest {
    @get:Rule val rule = createComposeRule()
    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { Cloud123Theme { Box(Modifier.size(412.dp, 915.dp)) { content() } } }
        rule.waitForIdle()
        Thread.sleep(850)
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("shots").apply { mkdirs() }
        FileOutputStream(File(dir, name)).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun files() = shot("04-files.png") { FilesScreen(bottomClearance = 0.dp) }
    @Test fun medialib() = shot("05-medialib.png") {
        MediaLibraryScreen(onPlayShared = {}, onOpenSharedLink = {}, bottomClearance = 0.dp,
            onPlayMedia = { _, _ -> }, onOpenFolder = {}, onOpenOrganize = {}, onImmersiveChange = {})
    }
    @Test fun transfer() = shot("06-transfer.png") { TransferScreen(bottomClearance = 0.dp) }
    @Test fun mine() = shot("07-mine.png") {
        MineScreen(bottomClearance = 0.dp, onLogout = {}, onOpenTrash = {}, onOpenSettings = {})
    }
    @Test fun guangying() = shot("08-guangying.png") {
        GuangyingScreen(state = GuangyingState(CoroutineScope(Dispatchers.Main)),
            bottomClearance = 0.dp, tmdbKey = "", onFilter = {}, onPlayShared = {}, onOpenSharedLink = {})
    }
    @Test fun login() = shot("01-login.png") { LoginScreen() }
    @Test fun email() = shot("02-email.png") {
        LoginContent("@", "", enabled = false, busy = false, errorText = "", onPassportChange = {}, onPasswordChange = {}, submit = {})
    }
    @Test fun privacy() {
        rule.setContent { Cloud123Theme { PublicDisclosureDialog(PublicDisclosureDocument.PRIVACY) {} } }
        rule.waitForIdle()
        val dir = File("shots").apply { mkdirs() }
        val bmp = rule.onNode(androidx.compose.ui.test.isRoot() and androidx.compose.ui.test.hasAnyDescendant(androidx.compose.ui.test.hasText("知道了"))).captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "03-privacy.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun settings() = shot("09-settings.png") { SettingsScreen({}, {}, {}, {}, {}) }
    @Test fun search() = shot("10-search.png") { SearchScreen(onClose = {}) }
    @Test fun trash() = shot("11-trash.png") { TrashScreen(onClose = {}) }
    @Test fun share() = shot("12-shares.png") { ShareListScreen(onClose = {}) }
    @Test fun shared() = shot("13-shared-link.png") { SharedLinkScreen(onClose = {}) }
    @Test fun mount() = shot("15-mount.png") { MountScreen(onClose = {}) }
    @Test fun devices() = shot("16-devices.png") { DevicesScreen(onClose = {}) }
    @Test fun controls() = shot("17-playback-settings.png") { PlaybackSettingsScreen(onClose = {}) }
    @Test fun history() = shot("18-playback-history.png") { PlaybackHistoryScreen({}, { _, _ -> }) }
    @Test fun account() = shot("19-account.png") { AccountSecurityScreen({}, {}, {}, {}) }
    @Test fun community() = shot("20-community.png") { CommunityScreen({}, {}) }
    @Test fun favorites() = shot("21-favorites.png") { FavoritesScreen(onClose = {}) }
    @Test fun tags() = shot("22-tags.png") { TagsScreen(onClose = {}) }
    @Test fun passwordPage() = shot("24-password.png") { PasswordSettingsScreen(onClose = {}) }
    @Test fun rename() = shot("25-batch-rename.png") {
        val files = listOf("Show.S01E01.mkv", "Show.S01E02.mkv", "电影.2026.2160p.mkv").mapIndexed { i, name ->
            PanFile(i.toString(), name, false, 256, 256, 0, 0, false, "0", "", "", "", "", 0, 0, "")
        }
        BatchRenameScreen(files, "", "", {}, {})
    }
    @Test fun compact() = shot("26-compact.png") {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f, 1.5f),
        ) {
            Box(Modifier.size(320.dp, 700.dp)) { PasswordSettingsScreen(onClose = {}) }
        }
    }
    @Test fun dark() = shot("27-dark.png") { Cloud123Theme(darkTheme = true) { SharedLinkScreen(onClose = {}) } }
}
