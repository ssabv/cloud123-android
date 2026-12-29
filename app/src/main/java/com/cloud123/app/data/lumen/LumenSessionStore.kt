package com.cloud123.app.data.lumen

import android.content.Context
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
    if (value.isBlank() || value.any { it.code !in 33..126 }) return LumenAccess.Passcode
    if (guest && (!value.startsWith("g1.") || value.length <= 3)) return LumenAccess.Passcode
    return LumenAccess.Ready(LumenSession(value, guest, expiresAt))
}

/** 只保存光影阁签发的登录态。按账号隔离，不加入云盘设置备份。 */
internal class LumenSessionStore(context: Context, owner: String = AccountStorage.namespace) {
    private val prefs = context.applicationContext.getSharedPreferences(
        AccountStorageKeys.preference("cloud123_lumen", owner), Context.MODE_PRIVATE,
    )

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
        prefs.edit().clear().putString("bearer", session.bearer)
            .putLong("expires", session.expiresAt).apply()
    }

    fun saveGuestSession(session: LumenSession) {
        require(session.guest)
        prefs.edit().clear().putBoolean("guest", true).putBoolean("guest_confirmed", true)
            .putString("bearer", session.bearer).putLong("expires", session.expiresAt).apply()
    }

    fun clear() = prefs.edit().clear().apply()
}
