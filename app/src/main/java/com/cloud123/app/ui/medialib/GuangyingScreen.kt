package com.cloud123.app.ui.medialib

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cloud123.app.AppGraph
import com.cloud123.app.data.LibraryFile
import com.cloud123.app.data.lumen.LumenApi
import com.cloud123.app.data.lumen.LumenCache
import com.cloud123.app.data.lumen.LumenEntry
import com.cloud123.app.data.lumen.LumenError
import com.cloud123.app.data.lumen.LumenIndex
import com.cloud123.app.data.lumen.LumenPlayback
import com.cloud123.app.data.lumen.LumenSelection
import com.cloud123.app.data.lumen.LumenSession
import com.cloud123.app.data.lumen.LumenSessionStore
import com.cloud123.app.data.lumen.MAX_LUMEN_POSTERS
import com.cloud123.app.data.lumen.PanLumenCloud
import com.cloud123.app.data.lumen.isLumenIndexFresh
import com.cloud123.app.data.lumen.lumenImage
import com.cloud123.app.data.lumen.posterKey
import com.cloud123.app.data.SharedLinkRef
import com.cloud123.app.data.lumen.LumenAccess
import com.cloud123.app.data.lumen.LumenPlaylist
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import com.cloud123.app.ui.components.NoticeAction
import com.cloud123.app.ui.components.FormError
import com.cloud123.app.ui.components.ActionStyle
import com.cloud123.app.ui.components.ActionButton
import com.cloud123.app.ui.components.CollectionError
import com.cloud123.app.ui.components.CollectionNotice
import com.cloud123.app.ui.components.noticeViewport
import com.cloud123.app.ui.components.CloudSearch
import com.cloud123.app.ui.components.PageIconButton
import com.cloud123.app.ui.components.PageMessage
import com.cloud123.app.ui.components.PageScaffold
import com.cloud123.app.ui.files.AppSheet
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.MiuixSymbols
import com.cloud123.app.ui.theme.Space
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal const val GUANGYING_FILTER = "lumen"

/** 失败记录跨越卡片的移出和重建。主动刷新或五分钟后允许重新请求。 */
internal class PosterFailures(private val now: () -> Long = { android.os.SystemClock.elapsedRealtime() }) {
    private val failures = linkedMapOf<String, Long>()
    fun record(key: String) {
        failures.remove(key)
        failures[key] = now()
        if (failures.size > 2048) failures.remove(failures.keys.first())
    }
    fun blocked(key: String): Boolean {
        val failedAt = failures[key] ?: return false
        if (now() - failedAt in 0L until 300_000L) return true
        failures.remove(key)
        return false
    }
    fun clear() = failures.clear()
}

internal class GuangyingState(private val scope: CoroutineScope) {
    val api = LumenApi()
    val playback = LumenPlayback(PanLumenCloud(AppGraph.sharedLinks))
    private val store = LumenSessionStore(AppGraph.appContext)
    var access by mutableStateOf(store.load())
        private set
    val session get() = (access as? LumenAccess.Ready)?.session
    var cache: LumenCache? = session?.let(store::cache)
        private set
    var share by mutableStateOf<SharedLinkRef?>(null)
    var selection by mutableStateOf<LumenSelection?>(null)
    var index by mutableStateOf<LumenIndex?>(null)
    var selected by mutableStateOf<LumenEntry?>(null)
    var detail by mutableStateOf<LumenEntry?>(null)
    var quota by mutableStateOf(api.quota)
    var error by mutableStateOf("")
    var query by mutableStateOf("")
    var refresh by mutableStateOf(0)
    var loadedAt = 0L
    private var restoreJob: Job? = null
    private var posterWrite: Job? = null
    private val posters = linkedMapOf<String, String>()
    val posterFailures = PosterFailures()
    val scrapeLimit = Semaphore(3)

    // 媒体库预读和用户打开光影阁共用一次磁盘读取。先恢复补图地址，再显示片单。
    suspend fun restoreLocal() {
        val current = cache ?: return
        val guest = session?.guest ?: return
        val job = restoreJob ?: scope.launch {
            val paths = current.posters()
            val local = current.index(guest)
            val checkedAt = if (local != null) current.indexCheckedAt() else 0L
            if (current !== cache) return@launch
            posters.putAll(paths)
            loadedAt = checkedAt
            index = local
        }.also { restoreJob = it }
        job.join()
    }

    fun savedPoster(key: String): String? =
        posters[key]?.takeUnless { posterFailures.blocked(lumenImage(it, "w342")) }

    fun updatePoster(current: LumenCache?, key: String, path: String?) {
        if (current == null || cache !== current || posters[key] == path) return
        posters.remove(key)
        if (path != null) posters[key] = path
        if (posters.size > MAX_LUMEN_POSTERS) posters.remove(posters.keys.first())
        if (posterWrite?.isActive == true) return
        // 海报卡片滚出屏幕后仍完成写入。写入期间有其他补图成功时合并到下一份快照。
        posterWrite = scope.launch {
            do {
                val snapshot = posters.toMap()
                current.savePosters(snapshot)
            } while (current === cache && snapshot != posters)
        }
    }

    fun confirmGuest() {
        access = store.confirmGuest()
        cache = session?.let(store::cache)
    }

    fun closeDetail() {
        selected = null
        detail = null
        share = null
        selection = null
    }

    fun changeSession(next: LumenSession?) {
        restoreJob?.cancel()
        restoreJob = null
        posterWrite?.cancel()
        posterWrite = null
        if (next == null) store.clear()
        else if (next.guest) store.saveGuestSession(next)
        else store.savePasscodeSession(next)
        access = if (next == null) LumenAccess.Passcode else LumenAccess.Ready(next)
        cache = next?.let(store::cache)
        quota = null
        closeDetail()
        index = null
        posters.clear()
        posterFailures.clear()
        query = ""
        error = ""
        loadedAt = 0
        refresh = 0
    }

    fun failure(e: Exception, fallback: String): String {
        if (e is CancellationException) throw e
        quota = if (session?.guest == true) api.quota else null
        if (e is LumenError && e.status == 401 && session != null) {
            changeSession(null)
            error = "光影阁登录已过期，请重新登录"
            return error
        }
        if (e is java.net.SocketTimeoutException) return "光影阁请求超时，请稍后重试"
        return (e as? LumenError)?.message ?: fallback
    }
}

@Composable
internal fun GuangyingScreen(
    state: GuangyingState,
    bottomClearance: Dp,
    tmdbKey: String,
    onFilter: (String) -> Unit,
    onPlayShared: (LumenPlaylist) -> Unit,
    onOpenSharedLink: (SharedLinkRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 在挂载海报、额度和详情请求之前拦截旧版游客会话。
    if (state.access == LumenAccess.NeedsConsent) {
        OverlayDialog(show = true, title = "使用光影阁游客模式？", onDismissRequest = { onFilter("all") }) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(
                    "继续后会使用本机已有的光影阁游客会话访问 lumen.wg4k.com，不会向该站发送 123 云盘登录令牌。" +
                        "游客每天可转存 3 个链接，整部剧按 1 个链接计算。获取播放资源也可能占用额度。",
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                )
                TextButton("同意并加载海报墙", onClick = state::confirmGuest, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColorsPrimary())
                TextButton("仅用口令登录", onClick = { state.changeSession(null) }, modifier = Modifier.fillMaxWidth())
            }
        }
        return
    }
    val session = state.session
    val selected = state.selected
    val grid = rememberLazyGridState()
    var loading by remember { mutableStateOf(false) }
    var accountOpen by remember { mutableStateOf(false) }
    LaunchedEffect(state.query) { grid.scrollToItem(0) }
    LaunchedEffect(session, state.refresh) {
        if (session == null) return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (!session.isValid()) {
            state.changeSession(null)
            state.error = "光影阁登录已过期，请重新登录"
            return@LaunchedEffect
        }
        loading = true
        state.error = ""
        try {
            val cache = state.cache
            state.restoreLocal()
            if (state.session !== session) return@LaunchedEffect
            val previous = state.index
            if (previous == null || !isLumenIndexFresh(state.loadedAt, now)) {
                val updated = state.api.index(session, previous)
                state.index = updated
                state.loadedAt = System.currentTimeMillis()
                if (updated !== previous) cache?.saveIndex(updated) else cache?.markIndexChecked(state.loadedAt)
            }
            if (session.guest && state.quota == null) {
                try {
                    state.quota = state.api.guestQuota(session)
                } catch (e: Exception) {
                    // 额度读取失败不应遮挡可用的海报墙。
                    if (e is CancellationException || (e is LumenError && e.status == 401)) throw e
                }
            }
        } catch (e: Exception) {
            state.error = state.failure(e, "海报墙加载失败，请检查网络后重试")
        } finally {
            loading = false
        }
    }
    if (session != null && selected != null) {
        GuangyingDetail(state, session, selected, tmdbKey, onPlayShared, onOpenSharedLink, modifier)
        return
    }
    PageScaffold(
        title = "媒体库",
        modifier = modifier,
        actions = {
            if (session != null) {
                PageIconButton(onClick = {
                    state.posterFailures.clear()
                    state.loadedAt = 0
                    state.refresh++
                }, enabled = !loading) {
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
        val retry: () -> Unit = {
            state.loadedAt = 0
            state.refresh++
        }
        if (state.error.isNotBlank() && entries.isNotEmpty()) {
            PageMessage(state.error, actionLabel = "重试", onAction = retry)
        }
        if (visible.isEmpty()) {
            val viewport = Modifier.padding(bottom = bottomClearance)
            when {
                loading && entries.isEmpty() -> PosterGridPlaceholder(bottomClearance)
                state.error.isNotBlank() && entries.isEmpty() -> CollectionError(
                    title = "海报墙加载失败",
                    message = state.error,
                    modifier = viewport.noticeViewport(),
                    onRetry = retry,
                )
                query.isNotBlank() -> CollectionNotice(
                    icon = MiuixSymbols.search,
                    title = "没有匹配的影片",
                    modifier = viewport.noticeViewport(),
                ) {
                    NoticeAction("清除关键词") { state.query = "" }
                }
                else -> CollectionNotice(
                    icon = MiuixSymbols.video,
                    title = "光影阁暂无影片",
                    modifier = viewport.noticeViewport(),
                )
            }
        } else {
            LazyVerticalGrid(
                columns = PosterColumns, state = grid, modifier = Modifier.fillMaxSize(),
                contentPadding = posterGridPadding(bottomClearance),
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
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var guestConsentOpen by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = Space.md, vertical = Space.sm).padding(bottom = bottomClearance),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(modifier = Modifier.widthIn(max = 448.dp).fillMaxWidth(), insideMargin = PaddingValues(Space.md)) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text("登录光影阁", fontSize = FontSize.heading, fontWeight = FontWeight.SemiBold)
                Text(
                    "口令仅用于本次登录。请勿输入云盘密码或登录令牌。",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = FontSize.sub,
                    lineHeight = 20.sp,
                )
                TextField(
                    value = input, onValueChange = { if (!busy && it.length <= 4096) input = it },
                    label = "光影阁口令", singleLine = true, useLabelAsPlaceholder = true,
                    modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                if (state.error.isNotBlank()) FormError(state.error)
                ActionButton(
                    text = if (busy) "登录中…" else "登录并加载海报墙",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && input.isNotBlank(),
                    onClick = {
                        if (!busy) {
                            busy = true
                            state.error = ""
                            scope.launch {
                                try {
                                    val next = state.api.login(input.trim())
                                    input = ""
                                    state.changeSession(next)
                                } catch (e: Exception) {
                                    state.error = state.failure(e, "登录失败，请检查网络和登录信息")
                                } finally { busy = false }
                            }
                        }
                    },
                )
                ActionButton(
                    text = "游客模式（使用 123 登录令牌验证）",
                    modifier = Modifier.fillMaxWidth(),
                    style = ActionStyle.Secondary,
                    enabled = !busy,
                    onClick = { state.error = ""; guestConsentOpen = true },
                )
            }
        }
    }
    if (guestConsentOpen) {
        OverlayDialog(
            show = true,
            title = "确认使用游客模式？",
            onDismissRequest = { guestConsentOpen = false },
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(
                    "确认后，应用会把当前 123 云盘登录令牌发送给第三方光影阁（lumen.wg4k.com）验证。" +
                        "持有这个令牌可以访问你的云盘。若不愿授权，请返回使用光影阁口令登录。" +
                        "游客每天最多转存 3 个链接，整部剧按 1 个链接计，获取播放资源也可能占用额度。",
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                )
                TextButton(
                    "确认并继续",
                    onClick = {
                        if (busy) return@TextButton
                        guestConsentOpen = false
                        busy = true
                        state.error = ""
                        scope.launch {
                            try {
                                val panToken = AppGraph.auth.currentTokenOrNull()
                                if (panToken == null) {
                                    state.error = "请先登录 123 云盘后再使用游客模式"
                                    return@launch
                                }
                                val guest = state.api.guestSession(panToken)
                                AppGraph.auth.ensureCurrent(panToken)
                                state.changeSession(guest)
                            } catch (e: Exception) {
                                state.error = state.failure(e, "游客登录失败，请检查网络后重试")
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                TextButton(
                    "拒绝并返回口令登录",
                    onClick = { guestConsentOpen = false },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                )
            }
        }
    }
}

@Composable
private fun GuangyingPoster(entry: LumenEntry, state: GuangyingState, tmdbKey: String) {
    val item = entry.item
    val cache = state.cache
    val primary = lumenImage(item.posterPath, "w342")
    val failures = state.posterFailures
    val lookupKey = entry.posterKey()
    var poster by remember(cache, lookupKey, state.refresh) {
        mutableStateOf(primary.takeUnless(failures::blocked).orEmpty())
    }
    var fallback by remember(cache, lookupKey, state.refresh) {
        mutableStateOf(state.savedPoster(lookupKey))
    }
    // 优先使用索引中已刮削的图片。只为可见且缺图的条目补图，不批量拉光影阁详情。
    LaunchedEffect(cache, lookupKey, poster, fallback, tmdbKey, state.refresh) {
        if (poster.isNotEmpty() || fallback != null || tmdbKey.isBlank() || failures.blocked(lookupKey)) return@LaunchedEffect
        try {
            val path = state.scrapeLimit.withPermit {
                if (item.tmdbId > 0) AppGraph.tmdb.details(tmdbKey, item.tmdbId, item.mediaType).posterPath
                else AppGraph.tmdb.search(tmdbKey, item.title, item.year.ifBlank { null }, item.mediaType)
                    .firstOrNull { it.title == item.title || it.originalTitle == item.title }?.posterPath.orEmpty()
            }
            val url = lumenImage(path, "w342")
            if (url.isBlank() || failures.blocked(url)) {
                failures.record(lookupKey)
            } else {
                fallback = path
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failures.record(lookupKey)
        }
    }
    // 重启后直接展示上次成功的补图。手动刷新允许重试原图。
    val replacement = fallback?.takeIf { poster.isBlank() || state.refresh == 0 }
    val shown = replacement?.let { lumenImage(it, "w342") } ?: poster
    PosterCard(item, shown, onImageSuccess = {
        state.updatePoster(cache, lookupKey, replacement)
    }, onImageError = { invalid ->
        val saved = state.savedPoster(lookupKey)
        failures.record(shown)
        if (replacement == null) poster = "" else {
            if (invalid && saved == replacement) state.updatePoster(cache, lookupKey, null)
            else failures.record(lookupKey)
            fallback = null
        }
    }) {
        state.selected = if (replacement != null) {
            entry.copy(item = item.copy(posterPath = replacement))
        } else entry
    }
}

@Composable
private fun GuangyingDetail(
    state: GuangyingState,
    session: LumenSession,
    entry: LumenEntry,
    tmdbKey: String,
    onPlayShared: (LumenPlaylist) -> Unit,
    onOpenSharedLink: (SharedLinkRef) -> Unit,
    modifier: Modifier,
) {
    val detail = state.detail ?: entry
    var picking by remember { mutableStateOf(false) }
    var confirmTransfer by remember(entry.id, session) { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var detailError by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(entry.id, session) {
        if (state.detail != null) return@LaunchedEffect
        try {
            val cache = state.cache
            val cached = cache?.detail(entry.id)
            if (cached != null) state.detail = cached
            val updated = state.api.detail(session, entry)
            state.detail = updated
            if (updated != cached) cache?.saveDetail(updated)
        } catch (e: Exception) {
            detailError = state.failure(e, "详情更新失败，已保留现有信息")
        }
    }

    var cachedEpisodes by remember(entry.id, session) { mutableStateOf(emptyList<LibraryFile>()) }
    LaunchedEffect(entry.id, session) {
        if (state.selection == null) cachedEpisodes = state.cache?.episodes(entry.id).orEmpty()
    }

    // 仅给已打开且缺少横幅的详情补图，不按标题猜测，也不阻塞播放。
    LaunchedEffect(entry.id, state.detail, tmdbKey) {
        val loaded = state.detail ?: return@LaunchedEffect
        val item = loaded.item
        if (tmdbKey.isBlank() || item.tmdbId <= 0 || lumenImage(item.backdropPath, "w780").isNotEmpty()) {
            return@LaunchedEffect
        }
        try {
            val path = state.scrapeLimit.withPermit {
                AppGraph.tmdb.details(tmdbKey, item.tmdbId, item.mediaType).backdropPath
            }
            if (lumenImage(path, "w780").isNotBlank() && state.detail === loaded) {
                state.detail = loaded.copy(item = item.copy(backdropPath = path))
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // 没有可用横幅时由媒体库详情组件使用海报。
        }
    }

    // 同一详情内播放、选集和转存复用一次资源请求，离开详情后释放。
    suspend fun share(): SharedLinkRef = state.share ?: state.api.requestShare(session, entry.id).also {
        state.share = it
        if (session.guest) state.quota = state.api.quota
    }

    fun play(file: LibraryFile? = null, refreshEpisodes: Boolean = false) {
        if (progress.isNotEmpty()) return
        // 缓存只用于选集展示。选中后重新核对文件，打开列表不消耗新的游客额度。
        if (!refreshEpisodes && file == null && state.selection == null && cachedEpisodes.size > 1) {
            picking = true
            return
        }
        progress = "读取中…"
        error = ""
        picking = false
        scope.launch {
            try {
                val options = state.selection ?: state.playback.prepare(detail, share()).also {
                    state.selection = it
                    state.cache?.saveEpisodes(it)
                }
                val target = when {
                    refreshEpisodes -> null
                    file == null -> options.videos.singleOrNull()
                    else -> options.matchEpisode(file)
                }
                if (target == null) {
                    if (file != null) error = "分享内容已更新，请重新选择剧集"
                    picking = true
                } else {
                    ensureActive()
                    onPlayShared(state.playback.playlist(options, target))
                }
            } catch (e: Exception) {
                error = state.failure(e, "无法读取分享，请检查资源状态后重试")
            } finally {
                progress = ""
            }
        }
    }

    fun transfer() {
        if (progress.isNotEmpty()) return
        progress = "准备转存…"
        error = ""
        scope.launch {
            try {
                val ref = share()
                ensureActive()
                onOpenSharedLink(ref)
            } catch (e: Exception) {
                error = state.failure(e, "未能准备转存，请稍后重试")
            } finally {
                progress = ""
            }
        }
    }

    val close = { if (progress.isEmpty()) state.closeDetail() }
    BackHandler(enabled = !picking && !confirmTransfer, onBack = close)
    val item = detail.item
    // 详情可能再次返回已失败的原图，优先沿用海报墙补齐的路径。
    val posterPath = state.savedPoster(detail.posterKey()) ?: if (state.posterFailures.blocked(lumenImage(item.posterPath, "w342"))) {
        entry.item.posterPath
    } else item.posterPath
    val multiple = state.selection?.let { it.videos.size > 1 }
        ?: (cachedEpisodes.size > 1 || detail.fileCount > 1 || item.mediaType == "tv")
    Box(modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        MediaDetailContent(
            item = item.copy(posterPath = posterPath),
            imageUrl = ::lumenImage,
            continuation = null, recordFor = { null }, onBack = close,
            onOpenFolder = null, onRematch = null, onPlay = { play() },
            playEnabled = progress.isEmpty(),
            playLabel = if (multiple) "选集播放" else "直接播放",
            onSaveShare = {
                if (session.guest && state.share == null) confirmTransfer = true else transfer()
            },
            saveEnabled = progress.isEmpty(),
            additionalInfo = {
                Column(Modifier.padding(top = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    if (progress.isNotEmpty()) Text(progress, fontSize = FontSize.sub)
                    if (error.isNotBlank()) PageMessage(error)
                    if (detailError.isNotBlank()) PageMessage(detailError)
                    Text("播放直接读取分享视频，不会自动转存。" +
                        if (session.guest) "游客每天可转存 3 个链接，整部剧按 1 个链接计算，获取播放资源也可能占用额度。" else "",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = FontSize.caption)
                    if (detail.specs.isNotBlank()) Text(detail.specs, fontSize = FontSize.sub)
                    if (detail.credits.isNotBlank()) Text(detail.credits, fontSize = FontSize.sub)
                }
            },
        )
        if (session.guest && confirmTransfer) {
            OverlayDialog(show = true, title = "获取分享并选择转存内容？", onDismissRequest = { confirmTransfer = false }) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text(
                        "游客每天最多转存 3 个链接。获取分享可能消耗游客额度，即使随后取消转存也可能计入。进入分享页后可全选或勾选部分内容，确认目标目录后才会转存。",
                        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    )
                    TextButton("继续", onClick = {
                        confirmTransfer = false
                        transfer()
                    }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.textButtonColorsPrimary())
                    TextButton("取消", onClick = { confirmTransfer = false }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (picking) {
            val videos = state.selection?.videos ?: cachedEpisodes
            AppSheet(onDismiss = { picking = false }) {
                Text("选择要播放的视频", fontSize = FontSize.title, fontWeight = FontWeight.Bold)
                if (state.selection == null) {
                    TextButton("刷新选集", onClick = { play(refreshEpisodes = true) }, modifier = Modifier.fillMaxWidth())
                } else if (error.isNotEmpty()) PageMessage(error)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                    items(videos, key = { it.id }) { file -> EpisodeRow(file, null) { play(file) } }
                }
            }
        }
    }
}
