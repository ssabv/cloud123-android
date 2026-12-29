package com.cloud123.app.ui.medialib

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cloud123.app.AppGraph
import com.cloud123.app.data.LibraryFile
import com.cloud123.app.data.SaveResultPending
import com.cloud123.app.data.lumen.LumenApi
import com.cloud123.app.data.lumen.LumenEntry
import com.cloud123.app.data.lumen.LumenError
import com.cloud123.app.data.lumen.LumenIndex
import com.cloud123.app.data.lumen.LumenPlayback
import com.cloud123.app.data.lumen.LumenSelection
import com.cloud123.app.data.lumen.LumenSession
import com.cloud123.app.data.lumen.LumenSessionStore
import com.cloud123.app.data.lumen.PanLumenCloud
import com.cloud123.app.data.lumen.lumenImage
import com.cloud123.app.model.PanFile
import com.cloud123.app.ui.components.CloudSearch
import com.cloud123.app.ui.components.PageIconButton
import com.cloud123.app.ui.components.PageMessage
import com.cloud123.app.ui.components.PageScaffold
import com.cloud123.app.ui.files.AppSheet
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.MiuixSymbols
import com.cloud123.app.ui.theme.Space
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal const val GUANGYING_FILTER = "lumen"

internal class GuangyingState {
    val api = LumenApi()
    val playback = LumenPlayback(PanLumenCloud(AppGraph.sharedLinks, AppGraph.files))
    private val store = LumenSessionStore(AppGraph.appContext)
    var session by mutableStateOf(store.load())
        private set
    var index by mutableStateOf<LumenIndex?>(null)
    var selected by mutableStateOf<LumenEntry?>(null)
    var detail by mutableStateOf<LumenEntry?>(null)
    var quota by mutableStateOf(api.quota)
    var error by mutableStateOf("")
    var query by mutableStateOf("")
    var refresh by mutableStateOf(0)
    var loadedAt = 0L
    val posters = mutableMapOf<String, String>()
    val scrapeLimit = Semaphore(3)

    fun changeSession(next: LumenSession?) {
        if (next == null) store.clear() else store.save(next)
        session = next
        quota = api.quota
        selected = null
        detail = null
        index = null
        posters.clear()
        query = ""
        error = ""
        loadedAt = 0
    }

    fun failure(e: Exception, fallback: String): String {
        if (e is CancellationException) throw e
        quota = api.quota
        if (e is LumenError && e.status == 401 && session != null) {
            changeSession(null)
            error = "光影阁登录已过期，请重新登录"
            return error
        }
        return (e as? LumenError)?.message ?: fallback
    }
}

@Composable
internal fun GuangyingScreen(
    state: GuangyingState,
    bottomClearance: Dp,
    tmdbKey: String,
    onFilter: (String) -> Unit,
    onPlayMedia: (PanFile, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = state.session
    val selected = state.selected
    val grid = rememberLazyGridState()
    var loading by remember { mutableStateOf(false) }
    var accountOpen by remember { mutableStateOf(false) }
    LaunchedEffect(state.query) { grid.scrollToItem(0) }
    LaunchedEffect(session, state.refresh) {
        if (session == null) return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (session.expiresAt <= now / 1000) {
            state.changeSession(null)
            state.error = "光影阁登录已过期，请重新登录"
            return@LaunchedEffect
        }
        // 保留上次索引和滚动位置，频繁切换标签时不重复消耗请求次数。
        if (state.index != null && now - state.loadedAt in 0L..300_000L) return@LaunchedEffect
        loading = true
        state.error = ""
        try {
            state.index = state.api.index(session, state.index)
            state.loadedAt = System.currentTimeMillis()
        } catch (e: Exception) {
            state.error = state.failure(e, "海报墙加载失败，请检查网络后重试")
        } finally {
            loading = false
        }
    }
    if (session != null && selected != null) {
        GuangyingDetail(state, session, selected, onPlayMedia, modifier)
        return
    }
    PageScaffold(
        title = "媒体库",
        modifier = modifier,
        actions = {
            if (session != null) {
                PageIconButton(onClick = { state.loadedAt = 0; state.refresh++ }, enabled = !loading) {
                    Icon(MiuixSymbols.refresh, "刷新光影阁")
                }
                PageIconButton(onClick = { accountOpen = true }) { Icon(MiuixSymbols.settings, "光影阁登录设置") }
            }
        },
    ) {
        LibraryFilters(GUANGYING_FILTER, onFilter)
        if (session == null) {
            GuangyingLogin(state, bottomClearance)
            return@PageScaffold
        }
        if (accountOpen) {
            AppSheet(onDismiss = { accountOpen = false }) {
                Text(if (session.guest) "光影阁 · 游客模式" else "光影阁 · 口令模式", fontSize = FontSize.title)
                TextButton("退出光影阁并切换登录", onClick = {
                    accountOpen = false
                    state.changeSession(null)
                }, modifier = Modifier.fillMaxWidth().padding(top = Space.md))
            }
        }
        CloudSearch(state.query, { state.query = it }, "搜索光影阁片名、年份或类型")
        val entries = state.index?.entries.orEmpty()
        val query = state.query.trim()
        val visible = remember(entries, query) {
            if (query.isEmpty()) entries else entries.filter { entry ->
                val item = entry.item
                item.title.contains(query, true) || item.originalTitle.contains(query, true) ||
                    item.year.contains(query) || item.genres.contains(query, true)
            }
        }
        val quota = state.quota
        val mode = when {
            !session.guest -> "口令模式"
            quota != null -> "游客今日剩余 ${quota.remaining} 部 · 全站剩余 ${quota.poolRemaining} 部"
            else -> "游客模式"
        }
        Text("${visible.size} 部 · $mode", modifier = Modifier.padding(horizontal = Space.lg, vertical = Space.sm),
            fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        if (state.error.isNotBlank()) {
            PageMessage(state.error, actionLabel = "重试", onAction = { state.loadedAt = 0; state.refresh++ })
        }
        if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (loading) CircularProgressIndicator()
                else if (state.error.isBlank()) Text(if (query.isBlank()) "光影阁暂无影片" else "没有匹配的影片")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(92.dp), state = grid, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Space.sm, end = Space.sm, bottom = bottomClearance + 18.dp),
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                items(visible, key = { it.id }) { entry -> GuangyingPoster(entry, state, tmdbKey) }
            }
        }
    }
}

@Composable
private fun GuangyingLogin(state: GuangyingState, bottomClearance: Dp) {
    val scope = rememberCoroutineScope()
    var guest by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.lg).padding(bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text("登录光影阁", fontSize = FontSize.title, fontWeight = FontWeight.Bold)
        Text(
            if (guest) "仅接受光影阁签发的游客令牌。请勿输入云盘账号、密码或登录令牌。"
            else "使用光影阁口令加载海报墙。口令只用于登录，本机仅保存登录状态。",
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = FontSize.sub,
        )
        TextField(
            value = input, onValueChange = { if (!busy && it.length <= 4096) input = it },
            label = if (guest) "光影阁游客令牌" else "光影阁口令", singleLine = true,
            modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        if (state.error.isNotBlank()) PageMessage(state.error)
        TextButton(
            text = if (busy) "登录中…" else "登录并加载海报墙",
            modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.textButtonColorsPrimary(),
            enabled = !busy && input.isNotBlank(),
            onClick = {
                if (!busy) {
                    busy = true
                    state.error = ""
                    scope.launch {
                        try {
                            val next = if (guest) state.api.guestSession(input.trim()) else state.api.login(input.trim())
                            input = ""
                            state.changeSession(next)
                        } catch (e: Exception) {
                            state.error = state.failure(e, "登录失败，请检查网络和登录信息")
                        } finally { busy = false }
                    }
                }
            },
        )
        TextButton(
            if (guest) "使用光影阁口令" else "已有光影阁游客令牌",
            enabled = !busy, modifier = Modifier.fillMaxWidth(),
            onClick = { guest = !guest; input = ""; state.error = "" },
        )
    }
}

@Composable
private fun GuangyingPoster(entry: LumenEntry, state: GuangyingState, tmdbKey: String) {
    val item = entry.item
    var failed by remember(item.posterPath) { mutableStateOf(false) }
    var fallback by remember(item.key) { mutableStateOf(state.posters[entry.id]) }
    val poster = if (failed) "" else lumenImage(item.posterPath, "w342")
    // 优先使用索引中已刮削的图片。只为可见且缺图的条目补图，不批量拉光影阁详情。
    LaunchedEffect(entry.id, poster, tmdbKey) {
        if (poster.isNotEmpty() || fallback != null || tmdbKey.isBlank()) return@LaunchedEffect
        try {
            val path = state.scrapeLimit.withPermit {
                if (item.tmdbId > 0) AppGraph.tmdb.details(tmdbKey, item.tmdbId, item.mediaType).posterPath
                else AppGraph.tmdb.search(tmdbKey, item.title, item.year.ifBlank { null }, item.mediaType)
                    .firstOrNull { it.title == item.title || it.originalTitle == item.title }?.posterPath.orEmpty()
            }
            state.posters[entry.id] = path
            fallback = path
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { /* 保留可点击的占位海报。 */ }
    }
    PosterCard(item, poster.ifBlank { lumenImage(fallback.orEmpty(), "w342") }, onImageError = { failed = true }) {
        state.selected = if (poster.isBlank() && !fallback.isNullOrBlank()) {
            entry.copy(item = item.copy(posterPath = fallback.orEmpty()))
        } else entry
    }
}

@Composable
private fun GuangyingDetail(
    state: GuangyingState,
    session: LumenSession,
    entry: LumenEntry,
    onPlayMedia: (PanFile, String) -> Unit,
    modifier: Modifier,
) {
    val detail = state.detail ?: entry
    var selection by remember(entry.id) { mutableStateOf<LumenSelection?>(null) }
    var picking by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf(false) }
    var detailError by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(entry.id, session) {
        if (state.detail != null) return@LaunchedEffect
        try {
            state.detail = state.api.detail(session, entry)
        } catch (e: Exception) {
            detailError = state.failure(e, "详情加载失败，已显示海报墙中的信息")
        }
    }

    fun play(file: LibraryFile? = null) {
        if (progress.isNotEmpty() || pending) return
        progress = "正在读取播放列表…"
        error = ""
        picking = false
        scope.launch {
            try {
                val options = selection ?: run {
                    val ref = state.api.transfer(session, entry.id)
                    state.quota = state.api.quota
                    state.playback.prepare(entry, ref).also { selection = it }
                }
                val target = file ?: options.videos.singleOrNull()
                if (target == null) {
                    picking = true
                    return@launch
                }
                progress = "正在转存并核对文件…"
                val saved = state.playback.saveForPlayback(options, target)
                ensureActive()
                onPlayMedia(saved, saved.parentId)
            } catch (e: SaveResultPending) {
                pending = true
                error = "上次转存结果尚未确认。请先检查云盘中的「光影阁」目录，避免重复转存。"
            } catch (e: Exception) {
                error = state.failure(e, "无法播放，请检查资源状态和云盘空间后重试")
            } finally {
                progress = ""
            }
        }
    }

    val close = {
        if (progress.isEmpty()) {
            state.selected = null
            state.detail = null
        }
    }
    BackHandler(enabled = !picking, onBack = close)
    val item = detail.item
    val poster = lumenImage(item.posterPath, "w500")
    val multiple = selection?.let { it.videos.size > 1 } ?: (detail.fileCount > 1 || item.mediaType == "tv")
    Box(modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        MediaDetailContent(
            item = item, image = lumenImage(item.backdropPath, "w1280").ifBlank { poster }, poster = poster,
            continuation = null, recordFor = { null }, onBack = close,
            onOpenFolder = null, onRematch = null, onPlay = { play() },
            playEnabled = progress.isBlank() && !pending,
            playLabel = progress.ifBlank { if (multiple) "选集播放" else "转存并播放" },
            additionalInfo = {
                Column(Modifier.padding(top = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    if (error.isNotBlank()) PageMessage(error)
                    if (pending) {
                        TextButton("已核对目录，允许重试", onClick = {
                            val ref = selection?.ref ?: return@TextButton
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { AppGraph.sharedLinks.clearSavePending(ref.shareKey) }
                                    pending = false
                                    error = ""
                                } catch (cancel: CancellationException) { throw cancel }
                                catch (_: Exception) { error = "未能解除转存保护，请稍后再试" }
                            }
                        })
                    }
                    if (detailError.isNotBlank()) PageMessage(detailError)
                    val note = if (session.guest) "点击播放会申请游客额度，同部当天只计一次。" else ""
                    Text(note + "仅将所选视频转存到「我的云盘 / 光影阁」后播放。",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = FontSize.caption)
                    if (detail.specs.isNotBlank()) Text(detail.specs, fontSize = FontSize.sub)
                    if (detail.credits.isNotBlank()) Text(detail.credits, fontSize = FontSize.sub)
                }
            },
        )
        if (picking) {
            val options = selection ?: return@Box
            AppSheet(onDismiss = { picking = false }) {
                Text("选择要转存并播放的视频", fontSize = FontSize.title, fontWeight = FontWeight.Bold)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                    items(options.videos, key = { it.id }) { file -> EpisodeRow(file, null) { play(file) } }
                }
            }
        }
    }
}
