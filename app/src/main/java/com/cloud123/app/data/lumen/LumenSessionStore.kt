package com.cloud123.app.data.lumen

import android.content.Context
import com.cloud123.app.core.AccountStorage
import com.cloud123.app.core.AccountStorageKeys

/** 只保存光影阁签发的登录态。按账号隔离，不加入云盘设置备份。 */
internal class LumenSessionStore(context: Context, owner: String = AccountStorage.namespace) {
    private val prefs = context.applicationContext.getSharedPreferences(
        AccountStorageKeys.preference("cloud123_lumen", owner), Context.MODE_PRIVATE,
    )

    fun load(): LumenSession? {
        val expires = prefs.getLong("expires", 0)
        val bearer = prefs.getString("bearer", null) ?: return null
        if (expires <= System.currentTimeMillis() / 1000 || bearer.isBlank()) {
            clear()
            return null
        }
        return LumenSession(bearer, prefs.getBoolean("guest", false), expires)
    }

    fun save(session: LumenSession) {
        prefs.edit().putString("bearer", session.bearer)
            .putLong("expires", session.expiresAt).putBoolean("guest", session.guest).apply()
    }

    fun clear() = prefs.edit().clear().apply()
}
