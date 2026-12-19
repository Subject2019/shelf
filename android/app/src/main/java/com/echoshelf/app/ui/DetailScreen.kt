package com.echoshelf.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.echoshelf.app.AppGraph
import com.echoshelf.app.data.BookDetail
import com.echoshelf.app.data.Chapter
import com.echoshelf.app.data.DownloadEntry
import com.echoshelf.app.data.DownloadStatus
import com.echoshelf.app.data.ProgressOut
import com.echoshelf.app.data.Track
import com.echoshelf.app.ui.components.BookCover
import com.echoshelf.app.ui.components.BrandButton
import com.echoshelf.app.ui.components.GhostButton
import com.echoshelf.app.ui.components.GlassCard
import com.echoshelf.app.ui.components.TagChip
import com.echoshelf.app.ui.theme.ShelfTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    graph: AppGraph,
    bookId: Int,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val c = ShelfTheme.colors
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<BookDetail?>(null) }
    var chapters by remember { mutableStateOf<List<Chapter>>(emptyList()) }
    var progress by remember { mutableStateOf<ProgressOut?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var expandedChapters by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var playError by remember { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    val activeBookId by graph.player.activeBookId.collectAsState()
    val lastPlayed by graph.lastPlayed.collectAsState()
    val localProgressMap by graph.localProgress.collectAsState()
    val allDownloads by graph.downloads.entries.collectAsState()
    val download = allDownloads[graph.downloads.keyFor(bookId)]
    val offline by graph.offline.collectAsState()

    LaunchedEffect(bookId, reload) {
        loading = true
        loadError = null
        progress = null
        runCatching { graph.bookForOffline(bookId) }
            .onSuccess { loaded ->
                detail = loaded
                val list = loaded.chapters
                    ?: withTimeoutOrNull(4_000) {
                        runCatching { graph.chaptersAll(bookId) }.getOrNull()
                    }.orEmpty()
                chapters = list
            }
            .onFailure { loadError = it.message ?: "加载失败" }
        loading = false
    }

    // 进度单独拉取并限时：离线时不要卡住详情页渲染，下面的展示会自动回落到本机最近进度。
    LaunchedEffect(bookId, reload) {
        progress = withTimeoutOrNull(2_000) {
            runCatching { graph.progress(bookId) }.getOrNull()
        }
    }

    fun play(positionSec: Double? = null) {
        val book = detail ?: return
        if (playing) return
        playing = true
        playError = null
        scope.launch {
            val resolved = book.copy(chapters = chapters)
            runCatching {
                graph.player.play(resolved, startSec = positionSec)
            }.onSuccess {
                onOpenPlayer()
            }.onFailure {
                playError = it.message ?: "播放失败"
            }
            playing = false
        }
    }

    if (loading || detail == null) {
        Column(Modifier.fillMaxSize()) {
            BackLink(onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (loading) {
                    CircularProgressIndicator(color = c.brand.c500, strokeWidth = 2.dp)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("找不到这本书", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                        Text(
                            loadError ?: "可能已被移除",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        Spacer(Modifier.height(16.dp))
                        BrandButton("返回书库", onClick = onBack)
                    }
                }
            }
        }
        return
    }

    val book = detail!!
    val coverUrl = graph.auth.absoluteUrl(book.coverUrl)
    val localLast = lastPlayed?.takeIf { it.bookId == book.id }
    val localSaved = localProgressMap[book.id]
    val savedPos = (
        progress?.positionSec
            ?: localProgressMap[book.id]?.positionSec
            ?: localLast?.positionSec
            ?: book.progress?.positionSec
            ?: 0.0
        ).coerceAtLeast(0.0)
    val isFinished = progress?.isFinished ?: book.progress?.isFinished ?: false
    val percent = when {
        isFinished -> 0.0
        progress != null && book.totalDurationSec > 0 ->
            (progress!!.positionSec / book.totalDurationSec * 100.0)
        localSaved != null -> localSaved.percent
        localLast != null -> localLast.percent
        else -> book.progress?.percent ?: 0.0
    }.coerceIn(0.0, 100.0)
    val downloadedIdxs = download?.chapters?.filter { it.done }?.map { it.idx }?.toSet() ?: emptySet()
    val hasDownloaded = downloadedIdxs.isNotEmpty()
    val isCurrent = activeBookId == book.id
    val sortedTracks = remember(book.tracks) {
        book.tracks.sortedWith(compareBy({ it.discNo }, { it.trackNo }))
    }
    val trackOffsets = remember(sortedTracks) {
        var sum = 0.0
        sortedTracks.map { track ->
            val at = sum
            sum += track.durationSec
            track to at
        }
    }
    val activeChapterId = remember(chapters, savedPos, isFinished) {
        if (isFinished || chapters.isEmpty()) null
        else chapters.lastOrNull { it.startSec <= savedPos + 0.01 }?.id
    }
    val visibleChapters = if (expandedChapters) chapters else chapters.take(8)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item { BackLink(onBack) }

        // —— 封面 ——
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                c.brand.c500.copy(alpha = if (c.dark) 0.24f else 0.16f),
                                Color.Transparent,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                BookCover(
                    title = book.title,
                    coverUrl = coverUrl,
                    modifier = Modifier
                        .size(212.dp)
                        .shadow(18.dp, RoundedCornerShape(24.dp)),
                    shape = RoundedCornerShape(24.dp),
                )
            }
            if (book.coverUrl == null) {
                Text(
                    "没有找到封面，暂用书名渐变代替。",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textTertiary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
        }

        // —— 基本信息 ——
        item {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp)) {
                Text(
                    book.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!book.subtitle.isNullOrBlank()) {
                    Text(
                        book.subtitle!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                val byline = buildString {
                    append(book.author ?: "未知作者")
                    if (!book.narrator.isNullOrBlank()) append(" · 演播 ${book.narrator}")
                }
                Text(
                    byline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (book.isMissing && !hasDownloaded) {
                    Box(
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.warning.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            "源文件已不在原路径，重新扫描前无法播放",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.warning,
                        )
                    }
                }
            }
        }

        // —— 统计 2x2 ——
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBox("总时长", formatDuration(book.totalDurationSec), Modifier.weight(1f))
                    StatBox("音轨", "${book.trackCount} 轨", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBox(
                        "章节",
                        if (chapters.isNotEmpty()) "${chapters.size} 章" else "—",
                        Modifier.weight(1f),
                    )
                    StatBox("大小", formatSize(book.sizeBytes), Modifier.weight(1f))
                }
            }
        }

        // —— 标签 ——
        item {
            val tags = buildList {
                book.publisher?.takeIf { it.isNotBlank() }?.let { add(it) }
                book.publishYear?.let { add("$it 年") }
                book.language?.takeIf { it.isNotBlank() }?.let { add(it) }
                book.chapterSource?.let { add("章节：${chapterSourceLabel(it)}") }
                book.relDir?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            if (book.seriesName != null || tags.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!book.seriesName.isNullOrBlank()) {
                        val indexLabel = book.seriesIndex?.let { idx ->
                            if (idx == idx.toLong().toDouble()) " · 第 ${idx.toInt()} 卷"
                            else " · 第 ${"%.1f".format(idx)} 卷"
                        } ?: ""
                        TagChip("${book.seriesName}$indexLabel", brand = true)
                    }
                    tags.forEach { TagChip(it) }
                }
            }
        }

        // —— 操作区 ——
        item {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp)) {
                BrandButton(
                    text = when {
                        playing -> "准备中…"
                        savedPos > 5.0 -> "继续收听 · ${formatClock(savedPos)}"
                        else -> "开始播放"
                    },
                    onClick = { play(null) },
                    enabled = !playing && (!book.isMissing || hasDownloaded),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                if (isCurrent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GhostButton(
                            text = "打开播放页",
                            onClick = onOpenPlayer,
                            modifier = Modifier.weight(1f),
                        )
                        GhostButton(
                            text = "加入书单",
                            onClick = { showPicker = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    GhostButton(
                        text = "加入书单",
                        onClick = { showPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (chapters.isNotEmpty() || download != null) {
                    Spacer(Modifier.height(8.dp))
                    DownloadPanel(
                        graph = graph,
                        book = book,
                        chapters = chapters,
                        entry = download,
                        offline = offline,
                    )
                }
                if (playError != null) {
                    Text(
                        playError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.warning,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (percent > 0.0) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(c.trackBg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((percent / 100.0).toFloat().coerceIn(0f, 1f))
                                .height(4.dp)
                                .background(c.brandGradient),
                        )
                    }
                    Text(
                        "已听 ${percent.toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        // —— 简介 ——
        item {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 18.dp)) {
                Text("简介", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                if (!book.description.isNullOrBlank()) {
                    Text(
                        book.description!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.25f,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                } else {
                    Text(
                        "音频文件里没有简介。",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        // —— 章节 / 音频文件 ——
        if (chapters.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 20.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("章节", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "共 ${formatCount(chapters.size)} 章",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                        )
                    }
                    if (chapters.size > 8) {
                        Text(
                            if (expandedChapters) "收起" else "展开全部 ${chapters.size} 章",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { expandedChapters = !expandedChapters }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            items(visibleChapters, key = { it.id }) { chapter ->
                val index = chapters.indexOf(chapter)
                val length = ((chapter.endSec ?: chapter.startSec) - chapter.startSec)
                val active = chapter.id == activeChapterId
                val state = download?.chapters?.firstOrNull { it.idx == chapter.idx }
                val downloadedHere = state?.done == true
                val failedHere = state?.failed == true
                val pendingHere = state?.selected == true && !downloadedHere && !failedHere
                val unavailable = offline && !downloadedHere
                val canPlayHere = !playing && (!book.isMissing || hasDownloaded) && !unavailable
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) c.brand.c500.copy(alpha = 0.10f) else Color.Transparent)
                        .clickable(enabled = canPlayHere) { play(chapter.startSec) }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "%02d".format(index + 1),
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            active -> c.brand.c500
                            unavailable -> c.textTertiary.copy(alpha = 0.55f)
                            else -> c.textTertiary
                        },
                        modifier = Modifier.width(26.dp),
                    )
                    Text(
                        chapter.title.ifBlank { "第 ${index + 1} 章" },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            active -> c.brand.c500
                            unavailable -> c.textTertiary
                            else -> c.textPrimary
                        },
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Text(
                        if (length > 0) formatClock(length) else formatClock(chapter.startSec),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                    )
                    Spacer(Modifier.width(6.dp))
                    val chapterDownloading = pendingHere && download?.status == DownloadStatus.DOWNLOADING
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (!offline && !downloadedHere && !chapterDownloading) {
                                    Modifier.clickable {
                                        graph.downloads.downloadChapter(book, chapters, chapter.idx)
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            downloadedHere -> Icon(
                                Icons.Filled.DownloadDone,
                                contentDescription = "已下载",
                                tint = c.success,
                                modifier = Modifier.size(17.dp),
                            )
                            chapterDownloading -> CircularProgressIndicator(
                                color = c.brand.c500,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.size(15.dp),
                            )
                            failedHere -> Icon(
                                Icons.Filled.Refresh,
                                contentDescription = "重试下载本章",
                                tint = c.warning,
                                modifier = Modifier.size(17.dp),
                            )
                            unavailable -> Icon(
                                Icons.Filled.Download,
                                contentDescription = "未下载，离线不可播放",
                                tint = c.textTertiary.copy(alpha = 0.5f),
                                modifier = Modifier.size(17.dp),
                            )
                            else -> Icon(
                                Icons.Filled.Download,
                                contentDescription = "下载本章",
                                tint = c.brand.c500.copy(alpha = 0.85f),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
        } else if (trackOffsets.isNotEmpty()) {
            item {
                Text(
                    "音频文件",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 6.dp),
                )
            }
            items(trackOffsets, key = { it.first.id }) { pair ->
                val track = pair.first
                val startAt = pair.second
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !playing && !offline && (!book.isMissing || hasDownloaded)) { play(startAt) }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = c.brand.c500.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        track.title.ifBlank { "第 ${track.trackNo} 轨" },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                    )
                    Text(
                        formatClock(track.durationSec),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                    )
                }
            }
        }
    }

    if (showPicker) {
        CollectionPickerSheet(
            graph = graph,
            bookId = bookId,
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun DownloadPanel(
    graph: AppGraph,
    book: BookDetail,
    chapters: List<Chapter>,
    entry: DownloadEntry?,
    offline: Boolean,
) {
    val c = ShelfTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val status = entry?.status
    val downloading = status == DownloadStatus.DOWNLOADING
    val hasDone = entry?.hasDownloads == true
    val allDone = entry?.chapters?.isNotEmpty() == true && entry.chapters.all { it.done }
    val failed = status == DownloadStatus.FAILED || entry?.chapters?.any { it.failed } == true
    val doneCount = entry?.doneChapters ?: 0
    val totalCount = entry?.totalChapters?.takeIf { it > 0 } ?: chapters.size
    val bg = when {
        hasDone && allDone -> c.success.copy(alpha = 0.10f)
        failed -> c.warning.copy(alpha = 0.08f)
        else -> c.chipBg
    }
    val borderColor = when {
        hasDone && allDone -> c.success.copy(alpha = 0.35f)
        failed -> c.warning.copy(alpha = 0.35f)
        else -> c.divider
    }
    val title = when {
        entry == null -> "按章节下载"
        downloading -> "正在下载章节"
        failed -> if (hasDone) "部分章节下载失败" else "下载中断"
        hasDone && allDone -> "已下载全部章节"
        hasDone -> "已下载 $doneCount/$totalCount 章"
        else -> entry.message?.takeIf { it.isNotBlank() } ?: "下载已暂停"
    }
    val detailText = when {
        entry == null -> when {
            offline -> "当前离线，联网后可按章下载"
            chapters.isEmpty() -> "这本书没有章节目录，暂不支持离线下载"
            else -> buildString {
                append("共 $totalCount 章 · 可在下方章节行点下载图标单独下载")
                if (book.sizeBytes > 0) append(" · 整本约 ${formatSize(book.sizeBytes)}")
            }
        }
        downloading -> {
            val percent = (entry.progress * 100).toInt()
            "$doneCount/$totalCount 章已完成 · $percent% · 已下载 ${formatSize(entry.downloadedBytes)}"
        }
        failed -> entry.message?.takeIf { it.isNotBlank() } ?: "点击继续可重试失败章节"
        hasDone -> "已占用 ${formatSize(entry.downloadedBytes)} · 断网可离线播放已下载章节"
        else -> entry.message?.takeIf { it.isNotBlank() } ?: "点击继续可从断点续传"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            hasDone && allDone -> c.success.copy(alpha = 0.14f)
                            else -> c.brand.c500.copy(alpha = 0.12f)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (hasDone && allDone) {
                    Icon(
                        Icons.Filled.DownloadDone,
                        contentDescription = null,
                        tint = c.success,
                        modifier = Modifier.size(19.dp),
                    )
                } else {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = null,
                        tint = if (failed) c.warning else c.brand.c500,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    detailText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (failed) c.warning else c.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            when {
                entry == null -> if (!offline && chapters.isNotEmpty()) {
                    ActionText("下载全部", c.brand.c500) {
                        graph.downloads.downloadAll(book, chapters)
                    }
                }
                downloading -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionText("暂停", c.textSecondary) {
                        graph.downloads.pause(book.id)
                    }
                    ActionText("删除", c.warning) {
                        graph.downloads.remove(book.id)
                    }
                }
                failed -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionText("继续", c.brand.c500) {
                        graph.downloads.resume(book.id)
                    }
                    ActionText("删除", c.warning) {
                        graph.downloads.remove(book.id)
                    }
                }
                hasDone && allDone -> ActionText("删除", c.warning) {
                    graph.downloads.remove(book.id)
                }
                hasDone && !allDone -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionText("补全剩余", c.brand.c500) {
                        graph.downloads.downloadRemaining(book, chapters)
                    }
                    ActionText("删除", c.warning) {
                        graph.downloads.remove(book.id)
                    }
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionText("继续", c.brand.c500) {
                        graph.downloads.resume(book.id)
                    }
                    ActionText("删除", c.warning) {
                        graph.downloads.remove(book.id)
                    }
                }
            }
        }
        if (downloading) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.trackBg),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((entry?.progress ?: 0f).coerceIn(0f, 1f))
                        .height(4.dp)
                        .background(c.brandGradient),
                )
            }
        }
    }
}

@Composable
private fun ActionText(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
    )
}

@Composable
private fun BackLink(onBack: () -> Unit) {
    val c = ShelfTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onBack)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.ChevronLeft,
                contentDescription = "返回",
                tint = c.textSecondary,
                modifier = Modifier.size(18.dp),
            )
            Text("返回书库", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    val c = ShelfTheme.colors
    GlassCard(modifier = modifier, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

private fun chapterSourceLabel(source: String): String = when (source) {
    "embedded" -> "内嵌"
    "cue" -> "CUE"
    "track" -> "按轨"
    "virtual" -> "自动切分"
    else -> source
}
