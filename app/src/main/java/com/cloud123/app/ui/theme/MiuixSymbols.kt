package com.cloud123.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.AddFolder
import top.yukonga.miuix.kmp.icon.symbol.Ai
import top.yukonga.miuix.kmp.icon.symbol.Album1
import top.yukonga.miuix.kmp.icon.symbol.AppData
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.BackupData
import top.yukonga.miuix.kmp.icon.symbol.Bookmark
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.CinematicEffect
import top.yukonga.miuix.kmp.icon.symbol.Clear
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.CloudFill
import top.yukonga.miuix.kmp.icon.symbol.Compress
import top.yukonga.miuix.kmp.icon.symbol.Computer
import top.yukonga.miuix.kmp.icon.symbol.Community
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Cycle
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.DisplayBrightness
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.DoodlePen
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Earphones
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.EditSubtitle
import top.yukonga.miuix.kmp.icon.symbol.Error1
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.FitToScreen
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.FolderFill
import top.yukonga.miuix.kmp.icon.symbol.Forward
import top.yukonga.miuix.kmp.icon.symbol.FullScreen
import top.yukonga.miuix.kmp.icon.symbol.GameConsole
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.HtmlViewer
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.JumpNext
import top.yukonga.miuix.kmp.icon.symbol.JumpPrevious
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Menu
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.MoreConnections
import top.yukonga.miuix.kmp.icon.symbol.MoveFile
import top.yukonga.miuix.kmp.icon.symbol.Movie
import top.yukonga.miuix.kmp.icon.symbol.Music1
import top.yukonga.miuix.kmp.icon.symbol.Music2
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Paste
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Phone
import top.yukonga.miuix.kmp.icon.symbol.Photos
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.PlaybackSpeed
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.icon.symbol.Power
import top.yukonga.miuix.kmp.icon.symbol.Profile
import top.yukonga.miuix.kmp.icon.symbol.PrivacySecurity
import top.yukonga.miuix.kmp.icon.symbol.Processor
import top.yukonga.miuix.kmp.icon.symbol.Prohibit
import top.yukonga.miuix.kmp.icon.symbol.QuotationMarks
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Remove1
import top.yukonga.miuix.kmp.icon.symbol.Replace
import top.yukonga.miuix.kmp.icon.symbol.Rocket
import top.yukonga.miuix.kmp.icon.symbol.ScreenSize
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Security1
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.icon.symbol.Sleep
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.icon.symbol.Sort2
import top.yukonga.miuix.kmp.icon.symbol.Tags
import top.yukonga.miuix.kmp.icon.symbol.Tasks
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.icon.symbol.Timer
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.icon.symbol.Tv
import top.yukonga.miuix.kmp.icon.symbol.Undo
import top.yukonga.miuix.kmp.icon.symbol.Unlock
import top.yukonga.miuix.kmp.icon.symbol.UploadCloud
import top.yukonga.miuix.kmp.icon.symbol.VolumeUp
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.icon.symbol.Import
import top.yukonga.miuix.kmp.icon.symbol.SubtractSetCircleBottom
import top.yukonga.miuix.kmp.icon.symbol.Video

/** Sharing the vector avoids decoding the same symbol for each file row or recomposition. */
internal object MiuixSymbols {
    val transfer by lazy {
        ImageVector.Builder("Transfer", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 8f); lineTo(7f, 4f); lineTo(11f, 8f)
                moveTo(7f, 4f); verticalLineTo(19f)
                moveTo(13f, 16f); lineTo(17f, 20f); lineTo(21f, 16f)
                moveTo(17f, 20f); verticalLineTo(5f)
            }
        }.build()
    }
    val add by lazy { MiuixIcons.Symbol.Add.toImageVector() }
    val addFolder by lazy { MiuixIcons.Symbol.AddFolder.toImageVector() }
    val ai by lazy { MiuixIcons.Symbol.Ai.toImageVector() }
    val album1 by lazy { MiuixIcons.Symbol.Album1.toImageVector() }
    val appData by lazy { MiuixIcons.Symbol.AppData.toImageVector() }
    val back by lazy { MiuixIcons.Symbol.Back.toImageVector() }
    val backupData by lazy { MiuixIcons.Symbol.BackupData.toImageVector() }
    val bookmark by lazy { MiuixIcons.Symbol.Bookmark.toImageVector() }
    val chevronBackward by lazy { MiuixIcons.Symbol.ChevronBackward.toImageVector() }
    val chevronForward by lazy { MiuixIcons.Symbol.ChevronForward.toImageVector() }
    val cinematicEffect by lazy { MiuixIcons.Symbol.CinematicEffect.toImageVector() }
    val clear by lazy { MiuixIcons.Symbol.Clear.toImageVector() }
    val close1 by lazy { MiuixIcons.Symbol.Close1.toImageVector() }
    val cloudFill by lazy { MiuixIcons.Symbol.CloudFill.toImageVector() }
    val compress by lazy { MiuixIcons.Symbol.Compress.toImageVector() }
    val computer by lazy { MiuixIcons.Symbol.Computer.toImageVector() }
    val copy by lazy { MiuixIcons.Symbol.Copy.toImageVector() }
    val cycle by lazy { MiuixIcons.Symbol.Cycle.toImageVector() }
    val delete by lazy { MiuixIcons.Symbol.Delete.toImageVector() }
    val displayBrightness by lazy { MiuixIcons.Symbol.DisplayBrightness.toImageVector() }
    val document by lazy { MiuixIcons.Symbol.Document.toImageVector() }
    val doodlePen by lazy { MiuixIcons.Symbol.DoodlePen.toImageVector() }
    val download by lazy { MiuixIcons.Symbol.Download.toImageVector() }
    val earphones by lazy { MiuixIcons.Symbol.Earphones.toImageVector() }
    val edit by lazy { MiuixIcons.Symbol.Edit.toImageVector() }
    val editSubtitle by lazy { MiuixIcons.Symbol.EditSubtitle.toImageVector() }
    val error1 by lazy { MiuixIcons.Symbol.Error1.toImageVector() }
    // Miuix 的 ExpandLess / ExpandMore1 符号实际是「退出/进入全屏」四角框，不能当折叠箭头用。
    val expandLess by lazy {
        ImageVector.Builder("ChevronUp", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6.5f, 14f); lineTo(12f, 8.5f); lineTo(17.5f, 14f)
            }
        }.build()
    }
    val expandMore1 by lazy {
        ImageVector.Builder("ChevronDown", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6.5f, 10f); lineTo(12f, 15.5f); lineTo(17.5f, 10f)
            }
        }.build()
    }
    val favorites by lazy { MiuixIcons.Symbol.Favorites.toImageVector() }
    val favoritesFill by lazy { MiuixIcons.Symbol.FavoritesFill.toImageVector() }
    val file by lazy { MiuixIcons.Symbol.File.toImageVector() }
    val filter by lazy { MiuixIcons.Symbol.Filter.toImageVector() }
    val fitToScreen by lazy { MiuixIcons.Symbol.FitToScreen.toImageVector() }
    val folder by lazy { MiuixIcons.Symbol.Folder.toImageVector() }
    val folderFill by lazy { MiuixIcons.Symbol.FolderFill.toImageVector() }
    val forward by lazy { MiuixIcons.Symbol.Forward.toImageVector() }
    val fullScreen by lazy { MiuixIcons.Symbol.FullScreen.toImageVector() }
    val gameConsole by lazy { MiuixIcons.Symbol.GameConsole.toImageVector() }
    val gridView by lazy { MiuixIcons.Symbol.GridView.toImageVector() }
    val hide by lazy { MiuixIcons.Symbol.Hide.toImageVector() }
    val htmlViewer by lazy { MiuixIcons.Symbol.HtmlViewer.toImageVector() }
    val image by lazy { MiuixIcons.Symbol.Image.toImageVector() }
    val info by lazy { MiuixIcons.Symbol.Info.toImageVector() }
    // In rc06 these symbols point left and right in the opposite order to their names.
    val jumpNext by lazy { MiuixIcons.Symbol.JumpPrevious.toImageVector() }
    val jumpPrevious by lazy { MiuixIcons.Symbol.JumpNext.toImageVector() }
    val link by lazy { MiuixIcons.Symbol.Link.toImageVector() }
    val listView by lazy { MiuixIcons.Symbol.ListView.toImageVector() }
    val lock by lazy { MiuixIcons.Symbol.Lock.toImageVector() }
    val menu by lazy { MiuixIcons.Symbol.Menu.toImageVector() }
    val more by lazy { MiuixIcons.Symbol.More.toImageVector() }
    val moreConnections by lazy { MiuixIcons.Symbol.MoreConnections.toImageVector() }
    val moveFile by lazy { MiuixIcons.Symbol.MoveFile.toImageVector() }
    val movie by lazy { MiuixIcons.Symbol.Movie.toImageVector() }
    val music1 by lazy { MiuixIcons.Symbol.Music1.toImageVector() }
    val music2 by lazy { MiuixIcons.Symbol.Music2.toImageVector() }
    val notes by lazy { MiuixIcons.Symbol.Notes.toImageVector() }
    val ok by lazy { MiuixIcons.Symbol.Ok.toImageVector() }
    val paste by lazy { MiuixIcons.Symbol.Paste.toImageVector() }
    // Miuix 的 SubtractSetCircleBottom 图形实际是居中的横线减号（真正的缩小/分隔线符号）。
    val minus by lazy { MiuixIcons.Symbol.SubtractSetCircleBottom.toImageVector() }
    val pause by lazy { MiuixIcons.Symbol.Pause.toImageVector() }
    // Miuix 原生 Phone 是电话听筒，设备与「跟随系统」需要手机轮廓；按 2f 线宽自绘线框手机。
    val phone by lazy {
        ImageVector.Builder("PhoneMobile", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(8.2f, 2.5f); lineTo(15.8f, 2.5f)
                arcToRelative(2.8f, 2.8f, 0f, false, true, 2.8f, 2.8f)
                lineTo(18.6f, 18.7f)
                arcToRelative(2.8f, 2.8f, 0f, false, true, -2.8f, 2.8f)
                lineTo(8.2f, 21.5f)
                arcToRelative(2.8f, 2.8f, 0f, false, true, -2.8f, -2.8f)
                lineTo(5.4f, 5.3f)
                arcToRelative(2.8f, 2.8f, 0f, false, true, 2.8f, -2.8f)
                close()
                moveTo(10f, 18.2f); lineTo(14f, 18.2f)
            }
        }.build()
    }
    // Miuix 原生 Profile 是卡通吉祥物头（带尖耳），Contacts 才是线框人形轮廓。
    val profileOutline by lazy { MiuixIcons.Symbol.Contacts.toImageVector() }
    val community by lazy { MiuixIcons.Symbol.Community.toImageVector() }
    // 线框弯月（深色模式）：与浅色太阳 displayBrightness 配对。
    val moon by lazy {
        ImageVector.Builder("Moon", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(21f, 12.79f)
                arcToRelative(9f, 9f, 0f, true, true, -9.79f, -9.79f)
                arcToRelative(7f, 7f, 0f, false, false, 9.79f, 9.79f)
                close()
            }
        }.build()
    }
    val photos by lazy { MiuixIcons.Symbol.Photos.toImageVector() }
    val play by lazy { MiuixIcons.Symbol.Play.toImageVector() }
    val playbackSpeed by lazy { MiuixIcons.Symbol.PlaybackSpeed.toImageVector() }
    val playlist by lazy { MiuixIcons.Symbol.Playlist.toImageVector() }
    val power by lazy { MiuixIcons.Symbol.Power.toImageVector() }
    val privacySecurity by lazy { MiuixIcons.Symbol.PrivacySecurity.toImageVector() }
    val processor by lazy { MiuixIcons.Symbol.Processor.toImageVector() }
    val profile by lazy { MiuixIcons.Symbol.Profile.toImageVector() }
    val prohibit by lazy { MiuixIcons.Symbol.Prohibit.toImageVector() }
    val quotationMarks by lazy { MiuixIcons.Symbol.QuotationMarks.toImageVector() }
    val refresh by lazy { MiuixIcons.Symbol.Refresh.toImageVector() }
    val remove1 by lazy { MiuixIcons.Symbol.Remove1.toImageVector() }
    val replace by lazy { MiuixIcons.Symbol.Replace.toImageVector() }
    val rocket by lazy { MiuixIcons.Symbol.Rocket.toImageVector() }
    val screenSize by lazy { MiuixIcons.Symbol.ScreenSize.toImageVector() }
    val search by lazy { MiuixIcons.Symbol.Search.toImageVector() }
    val security1 by lazy { MiuixIcons.Symbol.Security1.toImageVector() }
    val settings by lazy { MiuixIcons.Symbol.Settings.toImageVector() }
    val share by lazy { MiuixIcons.Symbol.Share.toImageVector() }
    val show by lazy { MiuixIcons.Symbol.Show.toImageVector() }
    val sleep by lazy { MiuixIcons.Symbol.Sleep.toImageVector() }
    val sort1 by lazy { MiuixIcons.Symbol.Sort1.toImageVector() }
    val sort2 by lazy { MiuixIcons.Symbol.Sort2.toImageVector() }
    val tags by lazy { MiuixIcons.Symbol.Tags.toImageVector() }
    val tasks by lazy { MiuixIcons.Symbol.Tasks.toImageVector() }
    val theme by lazy { MiuixIcons.Symbol.Theme.toImageVector() }
    val timer by lazy { MiuixIcons.Symbol.Timer.toImageVector() }
    val tune by lazy { MiuixIcons.Symbol.Tune.toImageVector() }
    val tv by lazy { MiuixIcons.Symbol.Tv.toImageVector() }
    val undo by lazy { MiuixIcons.Symbol.Undo.toImageVector() }
    val unlock by lazy { MiuixIcons.Symbol.Unlock.toImageVector() }
    val uploadCloud by lazy { MiuixIcons.Symbol.UploadCloud.toImageVector() }
    val volumeUp by lazy { MiuixIcons.Symbol.VolumeUp.toImageVector() }
    val video by lazy { MiuixIcons.Symbol.Video.toImageVector() }
    // Miuix 没有循环/随机播放图标（Cycle 是六瓣花），按 Miuix 2f 圆角线宽自绘。
    val repeat by lazy {
        ImageVector.Builder("Repeat", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 11f); lineTo(4f, 6f); lineTo(20f, 6f)
                moveTo(16.5f, 2.5f); lineTo(20f, 6f); lineTo(16.5f, 9.5f)
                moveTo(20f, 13f); lineTo(20f, 18f); lineTo(4f, 18f)
                moveTo(7.5f, 14.5f); lineTo(4f, 18f); lineTo(7.5f, 21.5f)
            }
        }.build()
    }
    val shuffle by lazy {
        ImageVector.Builder("Shuffle", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 6f); lineTo(7f, 6f); lineTo(17f, 18f); lineTo(21f, 18f)
                moveTo(18f, 15f); lineTo(21f, 18f); lineTo(18f, 21f)
                moveTo(3f, 18f); lineTo(7f, 18f); lineTo(11.1f, 13.1f)
                moveTo(12.9f, 10.9f); lineTo(17f, 6f); lineTo(21f, 6f)
                moveTo(18f, 3f); lineTo(21f, 6f); lineTo(18f, 9f)
            }
        }.build()
    }
    // Miuix 的 Import 图形是箭头向右出框（导出方向）；这里提供其镜像的「箭头入框」作导入。
    val exportData by lazy { MiuixIcons.Symbol.Import.toImageVector() }
    val importData by lazy {
        ImageVector.Builder("ImportData", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15f, 3.5f); lineTo(4.5f, 3.5f); lineTo(4.5f, 20.5f); lineTo(15f, 20.5f)
                moveTo(21f, 12f); lineTo(10.5f, 12f)
                moveTo(14.5f, 8.5f); lineTo(10.5f, 12f); lineTo(14.5f, 15.5f)
            }
        }.build()
    }
}
