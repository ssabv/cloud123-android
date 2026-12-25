package com.cloud123.app.ui.trash

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloud123.app.data.FileApi
import com.cloud123.app.data.MissingRestorePath
import com.cloud123.app.data.TrashQuery
import com.cloud123.app.data.TrashSort
import com.cloud123.app.data.VerifyApi
import com.cloud123.app.model.Crumb
import com.cloud123.app.model.PanFile
import com.cloud123.app.ui.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal fun removeRestoredTrashItems(items: List<PanFile>, restoredIds: Collection<String>): List<PanFile> {
    if (restoredIds.isEmpty()) return items
    val restored = restoredIds.toSet()
    return items.filterNot { it.id in restored }
}

/** 弹窗、验证和实际请求共享同一组项目，确认时不再读取可变的选择集。 */
internal sealed interface TrashAction {
    data class Restore(
        val files: List<PanFile>,
        val destination: Crumb? = null,
        val needsDestination: Boolean = false,
    ) : TrashAction
    data class Delete(val files: List<PanFile>) : TrashAction
    data object Clear : TrashAction
}

internal data class TrashUiState(
    val items: List<PanFile> = emptyList(),
    val query: TrashQuery = TrashQuery(),
    val next: TrashQuery? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String = "",
    val paginationError: String = "",
    val filter: String = "",
    val selectedIds: Set<String> = emptySet(),
    val action: TrashAction? = null,
    val busy: Boolean = false,
    val actionError: String = "",
    val verifyPassport: String? = null,
    val message: String = "",
) {
    val selectionMode get() = selectedIds.isNotEmpty()
    val visibleItems: List<PanFile>
        get() = if (filter.isBlank()) items else items.filter { it.name.contains(filter, ignoreCase = true) }
    val selectedFiles get() = visibleItems.filter { it.id in selectedIds }
    val allVisibleSelected get() = selectionMode && visibleItems.all { it.id in selectedIds }
    val canLoadMore get() = next != null && !loading && !refreshing && !loadingMore && error.isEmpty() && action == null

    fun withFilter(text: String): TrashUiState {
        val filtered = copy(filter = text)
        if (!selectionMode) return filtered
        return filtered.copy(selectedIds = filtered.selectedFiles.mapTo(mutableSetOf()) { it.id })
    }

    fun afterRemoval(ids: Set<String>): TrashUiState {
        val remaining = removeRestoredTrashItems(items, ids)
        return copy(
            items = remaining,
            selectedIds = selectedIds - ids,
            next = next?.afterRemoval(remaining.size),
        )
    }

    fun missingPath(restore: TrashAction.Restore, failed: Set<String>): TrashUiState {
        val pending = restore.files.filter { it.id in failed }
        val restored = restore.files.map { it.id }.toSet() - failed
        val prefix = if (restored.isEmpty()) "" else "已还原 ${restored.size} 项。"
        return afterRemoval(restored).copy(
            action = TrashAction.Restore(pending, needsDestination = true),
            actionError = "${prefix}${pending.size} 项的原路径不存在，请选择其他还原位置。",
        )
    }
}

internal class TrashViewModel(
    private val api: FileApi,
    private val passport: suspend () -> String,
) : ViewModel() {
    var state by mutableStateOf(TrashUiState())
        private set

    private var listJob: Job? = null

    fun open() {
        if (state.action != null) return
        state = TrashUiState(query = state.query)
        reload()
    }

    fun setSort(sort: TrashSort) {
        if (state.action != null) return
        val ascending = sort == state.query.sort && !state.query.ascending
        state = TrashUiState(query = TrashQuery(sort, ascending), filter = state.filter)
        reload()
    }

    fun reload() {
        if (state.action != null) return
        listJob?.cancel()
        val query = state.query
        state = state.copy(
            loading = state.items.isEmpty(), refreshing = state.items.isNotEmpty(),
            loadingMore = false, error = "", paginationError = "",
        )
        listJob = viewModelScope.launch {
            try {
                val result = api.trashList(query)
                ensureActive()
                state = state.copy(
                    items = result.files, next = result.next, loading = false, refreshing = false,
                    selectedIds = state.selectedIds.intersect(result.files.map { it.id }.toSet()),
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                ensureActive()
                state = state.copy(loading = false, refreshing = false, error = error.userMessage("加载失败，请重试"))
            }
        }
    }

    fun loadMore() {
        val query = state.next ?: return
        if (!state.canLoadMore) return
        state = state.copy(loadingMore = true, paginationError = "")
        listJob = viewModelScope.launch {
            try {
                val result = api.trashList(query)
                ensureActive()
                state = state.copy(items = result.appendTo(state.items), next = result.next, loadingMore = false)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                ensureActive()
                state = state.copy(loadingMore = false, paginationError = error.userMessage("回收站分页失败，请重试"))
            }
        }
    }

    fun setFilter(text: String) {
        if (state.action == null) state = state.withFilter(text)
    }

    fun toggleSelection(file: PanFile) {
        if (state.action != null || state.refreshing) return
        val next = if (file.id in state.selectedIds) state.selectedIds - file.id else state.selectedIds + file.id
        state = state.copy(selectedIds = next)
    }

    fun selectAll() {
        if (state.action != null || state.refreshing) return
        val selected = if (state.allVisibleSelected) emptySet() else state.visibleItems.mapTo(mutableSetOf()) { it.id }
        state = state.copy(selectedIds = selected)
    }

    fun clearSelection() {
        state = state.copy(selectedIds = emptySet())
    }

    fun prepare(action: TrashAction) {
        if (state.busy || state.refreshing || state.verifyPassport != null) return
        val targets = when (action) {
            is TrashAction.Restore -> action.files
            is TrashAction.Delete -> action.files
            TrashAction.Clear -> emptyList()
        }
        if (action != TrashAction.Clear && targets.isEmpty()) return
        if (targets.size > FileApi.MAX_ACTION_ITEMS) {
            state = state.copy(message = "一次最多操作 ${FileApi.MAX_ACTION_ITEMS} 项，请分批选择")
            return
        }
        listJob?.cancel()
        state = state.copy(action = action, loadingMore = false, actionError = "", message = "")
    }

    fun dismiss() {
        if (!state.busy) state = state.copy(action = null, actionError = "", verifyPassport = null)
    }

    fun clearMessage() {
        state = state.copy(message = "")
    }

    fun confirm() {
        val action = state.action ?: return
        if (state.busy || state.verifyPassport != null || action is TrashAction.Restore && action.needsDestination) return
        viewModelScope.launch { perform(action, "") }
    }

    suspend fun confirmVerified(code: String): String {
        val action = state.action ?: return "操作已取消"
        if (state.busy || state.verifyPassport == null || code.isBlank()) return "请重新进行安全验证"
        perform(action, code)
        return state.actionError
    }

    private suspend fun perform(action: TrashAction, code: String) {
        state = state.copy(busy = true, actionError = "")
        try {
            when (action) {
                is TrashAction.Restore -> {
                    val ids = action.files.map { it.id }
                    api.restore(ids, action.destination?.id)
                    currentCoroutineContext().ensureActive()
                    state = state.afterRemoval(ids.toSet()).copy(message = "已还原 ${ids.size} 项")
                }
                is TrashAction.Delete -> {
                    val ids = action.files.map { it.id }
                    api.deleteForever(ids, code)
                    currentCoroutineContext().ensureActive()
                    state = state.afterRemoval(ids.toSet()).copy(message = "已彻底删除 ${ids.size} 项")
                }
                TrashAction.Clear -> {
                    api.clearTrash(code)
                    currentCoroutineContext().ensureActive()
                    state = TrashUiState(query = state.query, loading = false, message = "回收站已清空")
                }
            }
            state = state.copy(action = null, verifyPassport = null, selectedIds = emptySet())
            if (state.items.isEmpty() && state.next != null) reload()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            when {
                action is TrashAction.Restore && error is MissingRestorePath -> state = state.missingPath(action, error.ids)
                action !is TrashAction.Restore && code.isEmpty() && VerifyApi.needsVerify(error) -> requestVerification()
                else -> state = state.copy(actionError = error.userMessage("操作失败，请重试"))
            }
        } finally {
            state = state.copy(busy = false)
        }
    }

    private suspend fun requestVerification() {
        try {
            val phone = passport().trim()
            currentCoroutineContext().ensureActive()
            state = if (phone.isBlank()) state.copy(actionError = "账号未绑定手机号，暂时无法完成安全验证")
            else state.copy(verifyPassport = phone)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            state = state.copy(actionError = error.userMessage("获取账号信息失败，请重试"))
        }
    }
}
