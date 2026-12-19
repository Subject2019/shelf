package com.echoshelf.app.data

import android.content.Context
import android.os.Build
import com.echoshelf.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

/**
 * 会话与服务器地址。用 SharedPreferences 是为了拦截器/播放器能同步读取；
 * 后续可平滑换成 EncryptedSharedPreferences（键名不变）。
 */
class AuthStore(context: Context) {
    private val prefs = context.getSharedPreferences("shelf_session", Context.MODE_PRIVATE)

    /** 登录/退出时递增，AppRoot 用它切回登录页并清掉旧页面栈。 */
    val sessionVersion = MutableStateFlow(0L)

    var serverUrl: String
        get() = prefs.getString(KEY_SERVER, DEFAULT_SERVER)?.trimEnd('/') ?: DEFAULT_SERVER
        set(value) {
            prefs.edit().putString(KEY_SERVER, value.trim().trimEnd('/')).apply()
        }

    val hasSavedServer: Boolean get() = prefs.contains(KEY_SERVER)
    val accessToken: String? get() = prefs.getString(KEY_ACCESS, null)
    val refreshToken: String? get() = prefs.getString(KEY_REFRESH, null)
    val username: String? get() = prefs.getString(KEY_USERNAME, null)
    val displayName: String? get() = prefs.getString(KEY_DISPLAY_NAME, null)
    val role: String get() = prefs.getString(KEY_ROLE, "listener") ?: "listener"
    val libraryCount: Int get() = prefs.getInt(KEY_LIBRARIES, 0)
    val isLoggedIn: Boolean get() = !refreshToken.isNullOrBlank()

    val deviceId: String
        get() = prefs.getString(KEY_DEVICE, null) ?: run {
            val id = "android-" + UUID.randomUUID().toString().replace("-", "").take(12)
            prefs.edit().putString(KEY_DEVICE, id).apply()
            id
        }

    fun deviceInfo(): DeviceInfo = DeviceInfo(
        id = deviceId,
        name = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        os = "Android ${Build.VERSION.RELEASE}",
        appVersion = BuildConfig.VERSION_NAME,
        screen = null,
    )

    fun saveSession(response: TokenResponse) {
        prefs.edit()
            .putString(KEY_ACCESS, response.accessToken)
            .putString(KEY_REFRESH, response.refreshToken)
            .putString(KEY_USERNAME, response.user.username)
            .putString(KEY_DISPLAY_NAME, response.user.displayName)
            .putString(KEY_ROLE, response.user.role)
            .putInt(KEY_LIBRARIES, response.user.libraries.size)
            .apply()
        sessionVersion.value += 1
    }

    fun clear() {
        prefs.edit()
            .remove(KEY_ACCESS)
            .remove(KEY_REFRESH)
            .remove(KEY_USERNAME)
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_ROLE)
            .remove(KEY_LIBRARIES)
            .apply()
        sessionVersion.value += 1
    }

    /** https://host/ → https://host/api/v1/ */
    fun apiBaseUrl(): String = serverUrl.trimEnd('/') + "/api/v1/"

    fun absoluteUrl(path: String?): String? {
        if (path.isNullOrBlank()) return null
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        if (path.startsWith("file://") || path.startsWith("content://")) return path
        return serverUrl.trimEnd('/') + "/" + path.trimStart('/')
    }

    companion object {
        const val DEFAULT_SERVER = "http://192.168.1.10:8080"
        private const val KEY_SERVER = "server_url"
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_USERNAME = "username"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_ROLE = "role"
        private const val KEY_LIBRARIES = "library_count"
        private const val KEY_DEVICE = "device_id"
    }
}
