package com.echoshelf.app.data

import android.content.Context
import android.content.SharedPreferences
import com.echoshelf.app.ShelfApp

/**
 * 本地偏好（主题、播放偏好）。用 SharedPreferences，键名与 Web 端 localStorage 对齐，
 * 方便将来统一行为。
 */
object Prefs {
    private val prefs: SharedPreferences
        get() = ShelfApp.instance.getSharedPreferences("shelf_prefs", Context.MODE_PRIVATE)

    // —— 外观：明暗 + 主题色（0..5） ——
    var themeMode: String
        get() = prefs.getString("theme_mode", "dark") ?: "dark"
        set(v) = prefs.edit().putString("theme_mode", v).apply()

    var brandIndex: Int
        get() = prefs.getInt("brand_index", 0).coerceIn(0, 5)
        set(v) = prefs.edit().putInt("brand_index", v.coerceIn(0, 5)).apply()

    // —— 播放偏好（与 Web player.ts 对齐） ——
    var skipIntro: Boolean
        get() = prefs.getBoolean("skip_intro", true)
        set(v) = prefs.edit().putBoolean("skip_intro", v).apply()

    var skipOutro: Boolean
        get() = prefs.getBoolean("skip_outro", true)
        set(v) = prefs.edit().putBoolean("skip_outro", v).apply()

    var autoNext: Boolean
        get() = prefs.getBoolean("auto_next", true)
        set(v) = prefs.edit().putBoolean("auto_next", v).apply()

    var defaultRate: Float
        get() = prefs.getFloat("default_rate", 1f)
        set(v) = prefs.edit().putFloat("default_rate", v).apply()

    var skipIntroSec: Int
        get() = prefs.getInt("skip_intro_sec", 0)
        set(v) = prefs.edit().putInt("skip_intro_sec", v.coerceIn(0, 600)).apply()

    var skipOutroSec: Int
        get() = prefs.getInt("skip_outro_sec", 0)
        set(v) = prefs.edit().putInt("skip_outro_sec", v.coerceIn(0, 600)).apply()

    // —— 书库展开的系列（与 Web 的 echoshelf.open_series 对齐） ——
    var openSeries: Set<String>
        get() = prefs.getStringSet("open_series", emptySet())?.toSet() ?: emptySet()
        set(v) = prefs.edit().putStringSet("open_series", v.toSet()).apply()

    // —— 最近一次播放进度的本机缓存，划掉重进后播放页可立即显示并继续 ——
    var lastPlayedJson: String?
        get() = prefs.getString("last_played_json", null)
        set(v) {
            if (v == null) prefs.edit().remove("last_played_json").apply()
            else prefs.edit().putString("last_played_json", v).apply()
        }

    // —— 分书本机进度缓存（离线多本书各自续听） ——
    var localProgressJson: String?
        get() = prefs.getString("local_progress_json", null)
        set(v) {
            if (v == null) prefs.edit().remove("local_progress_json").apply()
            else prefs.edit().putString("local_progress_json", v).apply()
        }
}
