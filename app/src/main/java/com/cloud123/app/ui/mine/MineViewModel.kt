package com.cloud123.app.ui.mine

import com.cloud123.app.core.AuthExpiredException
import com.cloud123.app.ui.userMessage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloud123.app.core.ApiException
import com.cloud123.app.data.IdentifyProfile
import com.cloud123.app.data.ModifyPassportGate
import com.cloud123.app.data.UserApi
import com.cloud123.app.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

data class MineUiState(
    val profile: UserProfile? = null,
    val loading: Boolean = false,
    val error: String = "",
) {
    val accountLabel: String
        get() = profile?.vipLabel ?: if (loading) "正在获取账号信息…" else "账号信息暂不可用"
}

class MineViewModel(private val users: UserApi) : ViewModel() {
    var state by mutableStateOf(MineUiState())
        private set

    /** 昵称/邮箱/手机号等资料写操作进行中，页面据此禁用交互。 */
    var saving by mutableStateOf(false)
        private set

    private var profileRequest: Deferred<UserProfile>? = null

    private fun requestProfile(expectedUid: Long? = null): Deferred<UserProfile> {
        profileRequest?.takeIf { it.isActive }?.let { return it }
        state = state.copy(loading = true, error = "")
        return viewModelScope.async {
            try {
                val profile = users.profile()
                require(profile.uid > 0) { "服务端未返回有效 UID" }
                if (expectedUid != null && profile.uid != expectedUid) throw AuthExpiredException()
                state = MineUiState(profile = profile)
                profile
            } catch (cancel: CancellationException) {
                state = state.copy(loading = false)
                throw cancel
            } catch (error: Exception) {
                state = state.copy(loading = false, error = error.userMessage("暂时无法刷新账号信息，请稍后重试"))
                throw error
            }
        }.also { profileRequest = it }
    }

    /** 身份核验始终使用在线结果。个人页和账号子页可以复用同一次请求。 */
    internal suspend fun verifyProfile(expectedUid: Long?): UserProfile = requestProfile(expectedUid).await()

    fun reload() {
        if (!saving && !state.loading) requestProfile()
    }

    private suspend fun refreshProfile() {
        profileRequest?.join()
        requestProfile().await()
    }

    suspend fun ensureProfile(): UserProfile = state.profile ?: requestProfile().await()

    suspend fun updateNickname(nickname: String) {
        saving = true
        try {
            users.modifyNickname(nickname.trim())
            refreshProfile()
        } finally {
            saving = false
        }
    }

    suspend fun updateAvatar(data: ByteArray, fileName: String, contentType: String) {
        saving = true
        try {
            users.uploadAvatar(data, fileName, contentType)
            refreshProfile()
        } finally {
            saving = false
        }
    }

    suspend fun sendMailCode(mail: String, type: Int) {
        users.sendMailCode(mail, type)
    }

    suspend fun updateEmail(mail: String, code: String, type: Int) {
        saving = true
        try {
            users.updateEmail(mail, code, type)
            refreshProfile()
        } finally {
            saving = false
        }
    }

    fun passport(): String = state.profile?.passport?.trim().orEmpty()

    suspend fun sendPasswordCode(validate: String = "") {
        val passport = passport()
        if (passport.isEmpty()) throw ApiException("当前账号缺少绑定手机号，无法修改密码")
        users.sendPasswordCode(passport, validate)
    }

    suspend fun resetPassword(password: String, code: String) {
        val passport = passport()
        if (passport.isEmpty()) throw ApiException("当前账号缺少绑定手机号，无法修改密码")
        users.resetPassword(passport, password, code)
    }

    suspend fun modifyPassportGate(): ModifyPassportGate = users.modifyPassportGate()

    suspend fun identifyProfile(): IdentifyProfile = users.identifyProfile()

    suspend fun changePhone(newPhone: String, certName: String, certNo: String) {
        val passport = passport()
        if (passport.isEmpty()) throw ApiException("当前账号缺少绑定手机号")
        saving = true
        try {
            users.changePassport(passport, newPhone, certName, certNo)
            refreshProfile()
        } finally {
            saving = false
        }
    }
}
