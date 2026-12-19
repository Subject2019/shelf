package com.echoshelf.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echoshelf.app.AppGraph
import com.echoshelf.app.data.Book
import com.echoshelf.app.data.DownloadStatus
import com.echoshelf.app.data.Health
import com.echoshelf.app.data.ListeningStats
import com.echoshelf.app.ui.components.BookCard
import com.echoshelf.app.ui.components.BrandButton
import com.echoshelf.app.ui.components.DashedBox
import com.echoshelf.app.ui.components.Dot
import com.echoshelf.app.ui.components.GhostButton
import com.echoshelf.app.ui.components.GlassCard
import com.echoshelf.app.ui.theme.ShelfTheme
import kotlinx.coroutines.launch

private val STEPS = listOf(
    "登记书库" to "填好音频目录后扫描，全程只读，不改动原始文件。",
    "自动入库" to "识别标签、CUE 与内嵌章节；重复扫描幂等，不会产生重复书籍。",
    "多端续听" to "网页与手机共享同一份进度，换设备接着上次的位置。",
)

@Composable
fun HomeScreen(
    graph: AppGraph,
    onOpenBook: (Int) -> Unit,
    onOpenLibrary: () -> Unit,
) {
    val c = ShelfTheme.colors
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var health by remember { mutableStateOf<Health?>(null) }
    var healthLoading by remember { mutableStateOf(true) }
    var books by remember { mutableStateOf<List<Book>>(emptyList()) }
    var booksLoading by remember { mutableStateOf(true) }
    var booksError by remember { mutableStateOf<String?>(null) }
    var stats by remember { mutableStateOf<ListeningStats?>(null) }
    var statsError by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    val allDownloads by graph.downloads.entries.collectAsState()
    val owner = graph.downloads.ownerKey()
    val hasOfflineBooks = remember(allDownloads, owner) {
        allDownloads.values.any { it.owner == owner && it.hasDownloads }
    }

    LaunchedEffect(reload) {
        healthLoading = true
        booksLoading = true
        statsError = false
        launch {
            health = runCatching { graph.health() }.getOrNull()
            healthLoading = false
        }
        launch {
            runCatching { graph.books(force = reload > 0) }
                .onSuccess { books = it; booksError = null }
                .onFailure { booksError = it.message ?: "加载失败" }
            booksLoading = false
        }
        launch {
            runCatching { graph.stats(7) }
                .onSuccess { stats = it }
                .onFailure { statsError = true }
        }
    }

    val online = health?.status == "ok"
    val recent = remember(books) { books.sortedByDescending { it.addedAt }.take(8) }
    val statusText = when {
        healthLoading -> "正在连接服务"
        online -> "服务在线"
        else -> "服务未连接"
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 14.dp,
            bottom = 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // —— Hero ——
        item(span = { GridItemSpan(maxLineSpan) }) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    c.brand.c500.copy(alpha = if (c.dark) 0.18f else 0.12f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                ) {
                    Column(Modifier.padding(22.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(c.brand.c500.copy(alpha = 0.10f))
                                .border(1.dp, c.brand.c500.copy(alpha = 0.30f), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Dot(active = online)
                            Text(
                                statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.brand.c500,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(
                            "把有声书",
                            style = MaterialTheme.typography.headlineLarge,
                            color = c.textPrimary,
                        )
                        Text(
                            "搬回自己的书架",
                            style = TextStyle(
                                brush = c.brandGradient,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )

                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BrandButton(
                                text = "进入书库",
                                onClick = onOpenLibrary,
                                modifier = Modifier.weight(1f),
                            )
                            GhostButton(
                                text = "刷新状态",
                                onClick = {
                                    reload += 1
                                    scope.launch {
                                        runCatching { gridState.animateScrollToItem(1) }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        val who = graph.auth.displayName ?: graph.auth.username
                        if (!who.isNullOrBlank()) {
                            Text(
                                "已登录为 $who",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
            }
        }

        // —— 服务状态 4 卡片 ——
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusCard(
                        label = "书籍",
                        value = health?.let { formatCount(it.books) } ?: "—",
                        hint = "已入库",
                        modifier = Modifier.weight(1f),
                    )
                    StatusCard(
                        label = "书库",
                        value = health?.let { formatCount(it.libraries) } ?: "—",
                        hint = "已登记",
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusCard(
                        label = "数据库",
                        value = if (health?.db == "ok") "正常" else "—",
                        hint = "SQLite · WAL",
                        modifier = Modifier.weight(1f),
                    )
                    StatusCard(
                        label = "音频引擎",
                        value = when {
                            health == null -> "—"
                            health!!.ffmpeg -> "可用"
                            else -> "缺失"
                        },
                        hint = "ffmpeg / ffprobe",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // —— 收听统计 ——
        item(span = { GridItemSpan(maxLineSpan) }) {
            ListeningCard(stats = stats, error = statsError)
        }

        // —— 最近添加 ——
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("最近添加", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                    Text(
                        "扫描入库后按添加时间倒序",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
                Text(
                    "全部书籍",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.brand.c500,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenLibrary)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        when {
            booksLoading -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.brand.c500, strokeWidth = 2.dp)
                }
            }
            booksError != null -> item(span = { GridItemSpan(maxLineSpan) }) {
                DashedBox(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "书架加载失败：${booksError!!}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                        Spacer(Modifier.height(10.dp))
                        BrandButton("重试", onClick = { reload += 1 })
                        if (hasOfflineBooks) {
                            Text(
                                "离线查看已下载书籍",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.brand.c500,
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenLibrary)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
            recent.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                DashedBox(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("书架还是空的", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                        Text(
                            "在服务端登记音频目录并触发扫描即可入库。",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textTertiary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            else -> items(recent, key = { it.id }, span = { GridItemSpan(1) }) { book ->
                BookCard(
                    book = book,
                    coverUrl = graph.auth.absoluteUrl(book.coverUrl),
                    onClick = { onOpenBook(book.id) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // —— 三步说明 ——
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                STEPS.forEachIndexed { index, (title, detail) ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "0${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.brand.c500,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                title,
                                style = MaterialTheme.typography.titleMedium,
                                color = c.textPrimary,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            Text(
                                detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    val c = ShelfTheme.colors
    GlassCard(modifier = modifier, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
            Text(
                value,
                style = MaterialTheme.typography.headlineMedium,
                color = c.textPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                hint,
                style = MaterialTheme.typography.labelSmall,
                color = c.textTertiary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun ListeningCard(stats: ListeningStats?, error: Boolean) {
    val c = ShelfTheme.colors
    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Headphones,
                    contentDescription = null,
                    tint = c.brand.c500,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text("收听统计", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                if (error) {
                    Spacer(Modifier.width(8.dp))
                    Text("统计加载失败", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCell("今日收听", stats?.let { formatDuration(it.todaySec.toDouble()) } ?: "—", "自然播放累计", Modifier.weight(1f))
                MetricCell("连续天数", stats?.let { "${it.streakDays} 天" } ?: "—", "今天没听也不算断签", Modifier.weight(1f))
                MetricCell("累计收听", stats?.let { formatDuration(it.totalSec.toDouble()) } ?: "—", "全部书籍合计", Modifier.weight(1f))
            }

            val days = stats?.days ?: emptyList()
            if (days.isNotEmpty()) {
                val peak = days.maxOfOrNull { it.seconds }?.coerceAtLeast(1L) ?: 1L
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("最近 7 天", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    Text(
                        "${days.first().day.drop(5)} — ${days.last().day.drop(5)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textTertiary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(60.dp).padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    days.forEach { day ->
                        val fraction = (day.seconds.toFloat() / peak.toFloat()).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(
                                        if (day.seconds > 0) maxOf(0.08f, fraction) else 0.04f,
                                    )
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (day.seconds > 0) c.brand.c500.copy(alpha = 0.72f)
                                        else c.textTertiary.copy(alpha = 0.24f),
                                    ),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    days.forEach { day ->
                        Text(
                            day.day.takeLast(2),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textTertiary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCell(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    val c = ShelfTheme.colors
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            color = c.textPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(hint, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
    }
}
