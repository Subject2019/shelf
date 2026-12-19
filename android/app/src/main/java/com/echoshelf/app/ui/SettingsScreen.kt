package com.echoshelf.app.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echoshelf.app.AppGraph
import com.echoshelf.app.BuildConfig
import com.echoshelf.app.data.DownloadEntry
import com.echoshelf.app.data.DownloadStatus
import com.echoshelf.app.data.Health
import com.echoshelf.app.data.Prefs
import com.echoshelf.app.ui.components.BrandButton
import com.echoshelf.app.ui.components.GlassCard
import com.echoshelf.app.ui.components.TagChip
import com.echoshelf.app.ui.theme.BRAND_BASES
import com.echoshelf.app.ui.theme.ShelfTheme
import kotlinx.coroutines.launch

private val RATE_OPTIONS = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

@Composable
fun SettingsScreen(
    graph: AppGraph,
    themeMode: String,
    brandIndex: Int,
    onThemeModeChange: (String) -> Unit,
    onBrandIndexChange: (Int) -> Unit,
    onLogout: () -> Unit,
) {
    val c = ShelfTheme.colors
    val scope = rememberCoroutineScope()
    val dark = themeMode != "light"

    var rate by remember { mutableStateOf(Prefs.defaultRate) }
    var skipIntro by remember { mutableStateOf(Prefs.skipIntro) }
    var skipOutro by remember { mutableStateOf(Prefs.skipOutro) }
    var autoNext by remember { mutableStateOf(Prefs.autoNext) }
    var introSecText by remember {
        mutableStateOf(Prefs.skipIntroSec.takeIf { it > 0 }?.toString() ?: "")
    }
    var outroSecText by remember {
        mutableStateOf(Prefs.skipOutroSec.takeIf { it > 0 }?.toString() ?: "")
    }
    var health by remember { mutableStateOf<Health?>(null) }
    var healthLoading by remember { mutableStateOf(true) }
    var healthError by remember { mutableStateOf<String?>(null) }
    var healthReload by remember { mutableStateOf(0) }
    var loggingOut by remember { mutableStateOf(false) }
    val allDownloads by graph.downloads.entries.collectAsState()
    val downloadOwner = graph.downloads.ownerKey()
    val downloads = remember(allDownloads, downloadOwner) {
        allDownloads.values
            .filter { it.owner == downloadOwner }
            .sortedByDescending { it.updatedAt }
    }

    LaunchedEffect(healthReload) {
        healthLoading = true
        healthError = null
        runCatching { graph.health() }
            .onSuccess { health = it }
            .onFailure { healthError = it.message ?: "服务未连接" }
        healthLoading = false
    }

    fun doLogout() {
        if (loggingOut) return
        loggingOut = true
        scope.launch {
            runCatching { graph.logout() }
            onLogout()
            loggingOut = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text("设置", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            Text(
                "外观与播放偏好保存在这台设备上，不影响其他设备。",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }

        // —— 外观 ——
        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("外观", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)

                Spacer(Modifier.height(14.dp))
                Text("模式", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, c.divider, RoundedCornerShape(50))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    listOf("dark" to "深色", "light" to "浅色").forEach { (value, label) ->
                        val active = if (value == "light") !dark else dark
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) c.brand.c500 else Color.Transparent)
                                .clickable { onThemeModeChange(value) }
                                .padding(horizontal = 18.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) c.onBrand else c.textSecondary,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("主题色", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BRAND_BASES.forEachIndexed { index, base ->
                        val selected = brandIndex == index
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .then(
                                    if (selected) Modifier.border(2.dp, c.brand.c500, CircleShape)
                                    else Modifier,
                                )
                                .clickable { onBrandIndexChange(index) }
                                .padding(if (selected) 4.dp else 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 26.dp else 30.dp)
                                    .clip(CircleShape)
                                    .background(base),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                // 预览面板在深色模式下用实色下沉底并加描边：原来的半透明白叠在玻璃卡片上几乎看不出边界。
                val previewShape = RoundedCornerShape(12.dp)
                val previewBg = if (c.dark) Color(0xFF0F1318) else Color(0xFFF4F4F5)
                val previewBorder = if (c.dark) Color.White.copy(alpha = 0.10f) else Color(0xFFE4E4E7).copy(alpha = 0.8f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(previewShape)
                        .background(previewBg)
                        .border(1.dp, previewBorder, previewShape)
                        .padding(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("预览", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        Text(
                            "主题色 · ${brandIndex + 1}/6",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(c.brand.c500)
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                "主按钮",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.onBrand,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        TagChip("标签", brand = true)
                        TagChip("描边", brand = true)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(c.trackBg),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.66f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(c.brand.c500),
                            )
                        }
                    }
                }
            }
        }

        // —— 播放偏好 ——
        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("播放偏好", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(12.dp))
                Text(
                    "默认倍速（播放器里也能随时改）",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                RATE_OPTIONS.chunked(4).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        row.forEach { option ->
                            val active = kotlin.math.abs(rate - option) < 0.01f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (active) c.brand.c500.copy(alpha = 0.10f) else Color.Transparent,
                                    )
                                    .border(
                                        1.dp,
                                        if (active) c.brand.c500 else c.divider,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable {
                                        rate = option
                                        if (graph.player.activeBookId.value != null) {
                                            graph.player.setRate(option)
                                        } else {
                                            Prefs.defaultRate = option
                                        }
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${option}×",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) c.brand.c500 else c.textSecondary,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }

                Spacer(Modifier.height(6.dp))
                SettingToggle(
                    title = "自动跳过片头",
                    hint = "每集（每个音频文件）开头跳过设定的秒数",
                    checked = skipIntro,
                ) {
                    skipIntro = it
                    Prefs.skipIntro = it
                }
                if (skipIntro) {
                    SecInputRow(
                        label = "片头跳过",
                        text = introSecText,
                        onTextChange = {
                            val cleaned = it.filter { ch -> ch.isDigit() }.take(3)
                            introSecText = cleaned
                            Prefs.skipIntroSec = cleaned.toIntOrNull() ?: 0
                        },
                    )
                }

                Spacer(Modifier.height(10.dp))
                SettingToggle(
                    title = "自动跳过片尾",
                    hint = "每集（每个音频文件）结尾前按设定的秒数切到下一集（需要开启自动连播）",
                    checked = skipOutro,
                ) {
                    skipOutro = it
                    Prefs.skipOutro = it
                }
                if (skipOutro) {
                    SecInputRow(
                        label = "片尾跳过",
                        text = outroSecText,
                        onTextChange = {
                            val cleaned = it.filter { ch -> ch.isDigit() }.take(3)
                            outroSecText = cleaned
                            Prefs.skipOutroSec = cleaned.toIntOrNull() ?: 0
                        },
                    )
                }

                Spacer(Modifier.height(10.dp))
                SettingToggle(
                    title = "自动连播下一集",
                    hint = "关闭后一集播完会停在结尾，不再自动继续",
                    checked = autoNext,
                ) {
                    autoNext = it
                    Prefs.autoNext = it
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    "秒数按「每个音频文件（每一集）」生效，对多音频文件的书逐集跳过；单个大文件（内含章节）只在整本开头/结尾生效。填 0 表示沿用书籍自身设置。",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textTertiary,
                )
            }
        }

        // —— 离线下载 ——
        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("离线下载", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    if (downloads.isNotEmpty()) {
                        val total = downloads.sumOf { it.downloadedBytes }
                        Text(
                            "已占用 ${formatSize(total)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (downloads.isEmpty()) {
                    Text(
                        "还没有下载的书籍。在书籍详情页点「下载全部」或章节行的下载图标即可按章节离线缓存，断网也能在书库中打开并播放已下载章节。",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                } else {
                    downloads.forEachIndexed { index, entry ->
                        if (index > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(c.divider)
                                    .padding(vertical = 0.dp),
                            )
                        }
                        DownloadEntryRow(
                            graph = graph,
                            entry = entry,
                        )
                    }
                }
            }
        }

        // —— 账号 ——
        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("账号", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCell(
                        "用户名",
                        graph.auth.username ?: "—",
                        Modifier.weight(1f),
                    )
                    InfoCell(
                        "显示名",
                        graph.auth.displayName ?: "—",
                        Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCell(
                        "角色",
                        when (graph.auth.role) {
                            "admin" -> "管理员"
                            "editor" -> "上传者"
                            else -> "听众"
                        },
                        Modifier.weight(1f),
                    )
                    InfoCell(
                        "可见书库",
                        "${graph.auth.libraryCount} 个",
                        Modifier.weight(1f),
                    )
                }
            }
        }

        // —— 服务 ——
        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("服务", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text(
                        if (healthLoading) "读取中…" else "刷新",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (healthLoading) c.textTertiary else c.brand.c500,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !healthLoading) { healthReload += 1 }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCell("运行模式", "远程服务", Modifier.weight(1f))
                    InfoCell("版本", health?.version?.takeIf { it.isNotBlank() } ?: "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCell("数据库", if (health?.db == "ok") "正常" else "—", Modifier.weight(1f))
                    InfoCell(
                        "音频引擎",
                        when {
                            health == null -> "—"
                            health!!.ffmpeg -> "可用"
                            else -> "缺失"
                        },
                        Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCell(
                        "书籍数量",
                        health?.let { "${formatCount(it.books)} 本" } ?: "—",
                        Modifier.weight(1f),
                    )
                    InfoCell("作者", "subject", Modifier.weight(1f))
                }
                if (healthError != null) {
                    Text(
                        "服务未连接：${healthError!!}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.warning,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                Text(
                    "服务器：${graph.auth.serverUrl}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = 10.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "shelf · 作者 subject · © 2026",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textTertiary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        // —— 本机设备 ——
        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("本机设备", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCell(
                        "设备名称",
                        "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                        Modifier.weight(1f),
                    )
                    InfoCell("客户端版本", BuildConfig.VERSION_NAME, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                InfoCell("设备 ID", graph.auth.deviceId, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text(
                    "后台播放提示：国产 ROM 建议在系统设置中允许本应用自启动，并关闭电池优化。",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textTertiary,
                )
            }
        }

        Spacer(Modifier.height(2.dp))
        BrandButton(
            text = if (loggingOut) "正在退出…" else "退出登录",
            onClick = { doLogout() },
            enabled = !loggingOut,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DownloadEntryRow(graph: AppGraph, entry: DownloadEntry) {
    val c = ShelfTheme.colors
    val downloading = entry.status == DownloadStatus.DOWNLOADING
    val hasDone = entry.hasDownloads
    val allDone = entry.allDone
    val failed = entry.status == DownloadStatus.FAILED || entry.failedSelected.isNotEmpty()
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    entry.title.ifBlank { "书籍 #${entry.bookId}" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        downloading -> {
                            val percent = (entry.progress * 100).toInt()
                            "下载中 ${entry.doneChapters}/${entry.totalChapters} 章 · $percent%"
                        }
                        failed -> entry.message?.takeIf { it.isNotBlank() } ?: "下载失败"
                        hasDone && allDone -> "已下载全部 ${entry.totalChapters} 章 · ${formatSize(entry.downloadedBytes)}"
                        hasDone -> "已下载 ${entry.doneChapters}/${entry.totalChapters} 章 · ${formatSize(entry.downloadedBytes)}"
                        else -> entry.message?.takeIf { it.isNotBlank() } ?: "已暂停"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (failed) c.warning else c.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                downloading -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "暂停",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { graph.downloads.pause(entry.bookId) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                    Text(
                        "删除",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.warning,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { graph.downloads.remove(entry.bookId) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                }
                failed -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "继续",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.brand.c500,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { graph.downloads.resume(entry.bookId) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                    Text(
                        "删除",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.warning,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { graph.downloads.remove(entry.bookId) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                }
                hasDone && !allDone -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "补全",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.brand.c500,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { graph.downloads.resume(entry.bookId) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                    Text(
                        "删除",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.warning,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { graph.downloads.remove(entry.bookId) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                }
                hasDone -> Text(
                    "删除",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.warning,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { graph.downloads.remove(entry.bookId) }
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                )
                else -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "继续",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.brand.c500,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { graph.downloads.resume(entry.bookId) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                    Text(
                        "删除",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.warning,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { graph.downloads.remove(entry.bookId) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                }
            }
        }
        if (downloading) {
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.trackBg),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(entry.progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(c.brandGradient),
                )
            }
        }
    }
}

@Composable
private fun SettingToggle(
    title: String,
    hint: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val c = ShelfTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
            Text(
                hint,
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = c.brand.c500,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = c.trackBg,
                uncheckedBorderColor = Color.Transparent,
            ),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun SecInputRow(label: String, text: String, onTextChange: (String) -> Unit) {
    val c = ShelfTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
        BasicTextField(
            value = text,
            onValueChange = onTextChange,
            singleLine = true,
            textStyle = TextStyle(
                color = c.textPrimary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(c.brand.c500),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .width(64.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.inputBg)
                .border(1.dp, c.inputBorder, RoundedCornerShape(8.dp)),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (text.isEmpty()) {
                        Text(
                            "0",
                            style = TextStyle(color = c.textTertiary, fontSize = 13.sp),
                        )
                    }
                    innerTextField()
                }
            },
        )
        Text("秒", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
        Text(
            "0 = 沿用书籍设置",
            style = MaterialTheme.typography.labelSmall,
            color = c.textTertiary,
        )
    }
}

@Composable
private fun InfoCell(label: String, value: String, modifier: Modifier = Modifier) {
    val c = ShelfTheme.colors
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = c.textPrimary,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
