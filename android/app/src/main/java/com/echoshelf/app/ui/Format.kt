package com.echoshelf.app.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 时长、数字与相对时间格式化，与 Web 端 lib/format.ts 对齐。 */

fun formatDuration(totalSec: Double): String {
    if (!totalSec.isFinite() || totalSec <= 0.0) return "—"
    val total = kotlin.math.round(totalSec).toLong()
    val hours = total / 3600
    val minutes = kotlin.math.round((total % 3600) / 60.0).toLong()
    return if (hours > 0) "${hours} 小时 ${minutes} 分" else "${minutes} 分"
}

fun formatClock(totalSec: Double): String {
    if (!totalSec.isFinite() || totalSec < 0.0) return "0:00"
    val total = totalSec.toLong()
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val secs = total % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, secs)
    } else {
        "%d:%02d".format(minutes, secs)
    }
}

fun formatCount(value: Int): String = "%,d".format(Locale.CHINA, value)

fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "—"
    val mb = bytes / 1024.0 / 1024.0
    return if (mb >= 1024) "%.1f GB".format(mb / 1024.0) else "%.0f MB".format(mb)
}

fun formatDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return "—"
    return SimpleDateFormat("yyyy/MM/dd", Locale.CHINA).format(Date(epochSeconds * 1000))
}

fun formatRelative(epochSeconds: Long): String {
    if (epochSeconds <= 0) return "—"
    val diff = System.currentTimeMillis() / 1000 - epochSeconds
    return when {
        diff < 60 -> "刚刚"
        diff < 3600 -> "${diff / 60} 分钟前"
        diff < 86400 -> "${diff / 3600} 小时前"
        diff < 86400 * 7 -> "${diff / 86400} 天前"
        else -> SimpleDateFormat("yyyy/MM/dd", Locale.CHINA).format(Date(epochSeconds * 1000))
    }
}

fun initialOf(text: String): String = text.trim().firstOrNull()?.toString() ?: "书"
