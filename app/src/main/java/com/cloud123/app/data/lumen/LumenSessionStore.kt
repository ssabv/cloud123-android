package com.cloud123.app.data.lumen

import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.cloud123.app.core.AccountStorage
import com.cloud123.app.core.AccountStorageKeys

internal sealed interface LumenAccess {
    data object NeedsConsent : LumenAccess
    data object Passcode : LumenAccess
    class Ready(val session: LumenSession) : LumenAccess
}

/** 旧版游客会话必须单独确认。拒绝或过期时无需读出凭据。 */
internal fun lumenAccess(
    guest: Boolean,
    confirmed: Boolean,
    expiresAt: Long,
    readBearer: () -> String?,
): LumenAccess {
    if (expiresAt <= System.currentTimeMillis() / 1000) return LumenAccess.Passcode
    if (guest && !confirmed) return LumenAccess.NeedsConsent
    val value = readBearer() ?: return LumenAccess.Passcode
    val session = LumenSession(value, guest, expiresAt)
    return if (session.isValid()) LumenAccess.Ready(session) else LumenAccess.Passcode
}

/** 只保存光影阁签发的登录态。按账号隔离，不加入云盘设置备份。 */
internal class LumenSessionStore(context: Context, owner: String = AccountStorage.namespace) {
    private val prefs = context.applicationContext.getSharedPreferences(
        AccountStorageKeys.preference("cloud123_lumen", owner), Context.MODE_PRIVATE,
    )

    private val cacheRoot = File(context.cacheDir, "lumen/$owner")

    // 每次登录分配独立目录，旧会话的后台写入不能覆盖新会话。
    fun cache(session: LumenSession): LumenCache {
        val id = cacheId() ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("cache_id", it).apply()
        }
        return LumenCache(File(cacheRoot, id)) {
            session.isValid() && prefs.getString("cache_id", null) == id &&
                prefs.getString("bearer", null) == session.bearer
        }
    }

    private fun cacheId() = prefs.getString("cache_id", null)?.takeIf { it.matches(Regex("[a-f0-9-]{36}")) }

    fun confirmGuest(): LumenAccess {
        prefs.edit().putBoolean("guest_confirmed", true).apply()
        return load()
    }

    fun load(): LumenAccess = lumenAccess(
        prefs.getBoolean("guest", false),
        prefs.getBoolean("guest_confirmed", false),
        prefs.getLong("expires", 0),
    ) { prefs.getString("bearer", null) }.also {
        if (it == LumenAccess.Passcode && prefs.contains("bearer")) clear()
    }

    fun savePasscodeSession(session: LumenSession) {
        require(!session.guest)
        clear()
        prefs.edit().putString("bearer", session.bearer)
            .putLong("expires", session.expiresAt).apply()
    }

    fun saveGuestSession(session: LumenSession) {
        require(session.guest)
        clear()
        prefs.edit().putBoolean("guest", true).putBoolean("guest_confirmed", true)
            .putString("bearer", session.bearer).putLong("expires", session.expiresAt).apply()
    }

    fun clear() {
        val old = cacheId()
        prefs.edit().clear().apply()
        if (old != null) CoroutineScope(Dispatchers.IO).launch { LumenCache.discard(File(cacheRoot, old)) }
    }
}
