package com.echoshelf.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echoshelf.app.AppGraph
import com.echoshelf.app.data.Bookmark
import com.echoshelf.app.data.Chapter
import com.echoshelf.app.data.ProgressHistoryItem
import com.echoshelf.app.ui.components.BookCover
import com.echoshelf.app.ui.components.BrandButton
import com.echoshelf.app.ui.components.GhostButton
import com.echoshelf.app.ui.components.GlassCard
import com.echoshelf.app.ui.components.PauseBars
import com.echoshelf.app.ui.theme.ShelfTextFieldColors
import com.echoshelf.app.ui.theme.ShelfTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val RATES = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

private enum class PlayerSheet { Sleep, Rate, Volume }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    graph: AppGraph,
    onBack: () -> Unit,
    onBrowseLibrary: () -> Unit,
) {
    val c = ShelfTheme.colors
    val state by graph.player.state.collectAsState()
    val scope = rememberCoroutineScope()
    val book = state.bookDetail

    var scrub by remember { mutableStateOf<Float?>(null) }
    var tab by remember { mutableStateOf(0) }
    var bookmarks by remember { mutableStateOf<List<Bookmark>>(emptyList()) }
    var bookmarkReload by remember { mutableStateOf(0) }
    var history by remember { mutableStateOf<List<ProgressHistoryItem>>(emptyList()) }
    var historyLoading by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Int?>(null) }
    var draft by remember { mutableStateOf("") }
    var justAdded by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(book == null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var restoreAttempt by remember { mutableStateOf(0) }

    val bookId = book?.id
    val chapters = state.chapters
    val positionSec = state.positionSec
    val chapterIndex = remember(chapters, positionSec) {
        var idx = 0
        for (i in chapters.indices) {
            if (chapters[i].startSec <= positionSec + 0.01) idx = i else break
        }
        idx
    }

    fun chapterOf(value: Double): Chapter? {
        var found: Chapter? = chapters.firstOrNull()
        for (chapter in chapters) {
            if (chapter.startSec <= value + 0.01) found = chapter else break
        }
        return found
    }

    // 没有正在播放的书时，把上次的进度直接装载成暂停态，复用同一个播放页。
    LaunchedEffect(bookId, restoreAttempt) {
        if (bookId != null) return@LaunchedEffect
        restoring = true
        restoreError = null
        var target = graph.lastPlayed.value
        if (target == null) {
            graph.refreshLastPlayed()
            target = graph.lastPlayed.value
        } else {
            // 本机缓存先立即恢复，服务端记录在后台刷新。
            scope.launch { graph.refreshLastPlayed() }
        }
        val snapshot = target
        if (snapshot != null) {
            runCatching {
                val loaded = graph.bookForOffline(snapshot.bookId)
                val list = loaded.chapters
                    ?: runCatching { graph.chaptersAll(snapshot.bookId) }.getOrDefault(emptyList())
                graph.player.play(
                    loaded.copy(chapters = list),
                    startSec = snapshot.positionSec,
                    autoPlay = false,
                    allowLocalFallback = true,
                )
            }.onFailure {
                restoreError = it.message ?: "载入上次播放失败"
            }
        }
        restoring = false
    }

    LaunchedEffect(state.bookId) {
        scrub = null
        tab = 0
        editingId = null
        bookmarks = emptyList()
        history = emptyList()
        bookmarkReload += 1
    }

    LaunchedEffect(bookId, bookmarkReload) {
        val id = bookId ?: return@LaunchedEffect
        runCatching { graph.bookmarks(id) }.onSuccess { bookmarks = it }
    }

    LaunchedEffect(tab, bookId) {
        if (tab != 2) return@LaunchedEffect
        val id = bookId ?: return@LaunchedEffect
        historyLoading = true
        runCatching { graph.progressHistory(id) }.onSuccess { history = it.items }
        historyLoading = false
    }

    LaunchedEffect(justAdded) {
        if (justAdded) {
            delay(1600)
            justAdded = false
        }
    }

    fun addBookmark(note: String?) {
        val id = bookId ?: return
        val ch = chapters.getOrNull(chapterIndex)
        scope.launch {
            runCatching {
                graph.createBookmark(
                    bookId = id,
                    positionSec = (positionSec * 10).roundToInt() / 10.0,
                    trackId = state.trackId,
                    note = note ?: ch?.title,
                )
            }.onSuccess {
                justAdded = true
                bookmarkReload += 1
            }
        }
    }

    fun updateBookmark(bookmarkId: Int, note: String?) {
        scope.launch {
            runCatching { graph.updateBookmark(bookmarkId, note?.trim()?.takeIf { it.isNotEmpty() }) }
                .onSuccess {
                    editingId = null
                    bookmarkReload += 1
                }
        }
    }

    fun removeBookmark(bookmarkId: Int) {
        scope.launch {
            runCatching { graph.deleteBookmark(bookmarkId) }
                .onSuccess { bookmarkReload += 1 }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // —— 顶部标题栏 ——
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.ArrowBack,
                    contentDescription = "收起",
                    tint = c.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("播放", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                if (book != null) {
                    val statusText = buildString {
                        append(if (state.playing) "正在播放" else "已暂停")
                        if (state.segmentTitle.isNotBlank()) append(" · ${state.segmentTitle}")
                        if (state.localOnly) append(" · 离线")
                        if (state.rate != 1f) append(" · ${state.rate}×")
                        if (state.buffering) append(" · 缓冲中…")
                    }
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (book != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, c.divider, RoundedCornerShape(50))
                        .clickable { showPicker = true }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Bookmarks,
                        contentDescription = null,
                        tint = c.brand.c500,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "加入书单",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textPrimary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        if (book == null) {
            Box(
                Modifier.fillMaxSize().padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    restoring -> CircularProgressIndicator(
                        color = c.brand.c500,
                        strokeWidth = 2.dp,
                    )
                    restoreError != null -> Column(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "上次的进度暂时打不开",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.textPrimary,
                        )
                        Text(
                            restoreError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.warning,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Spacer(Modifier.height(20.dp))
                        BrandButton("重试", onClick = { restoreAttempt += 1 })
                        Spacer(Modifier.height(8.dp))
                        GhostButton(
                            text = "去书库",
                            onClick = onBrowseLibrary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> Column(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(c.brand.c500.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Headphones,
                                contentDescription = null,
                                tint = c.brand.c500,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Text(
                            "还没有正在播放的书",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.textPrimary,
                            modifier = Modifier.padding(top = 18.dp),
                        )
                        Text(
                            "到书库挑一本，点封面就能开始；进度会自动保存。",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Spacer(Modifier.height(20.dp))
                        BrandButton("去书库", onClick = onBrowseLibrary)
                    }
                }
            }
            return@Column
        }

        val segmentDuration = state.segmentDurationSec.coerceAtLeast(0.0)
        val segmentPosition = (positionSec - state.segmentStartSec).coerceIn(0.0, segmentDuration)
        val sliderMax = segmentDuration.toFloat().coerceAtLeast(1f)
        val shown = (scrub ?: segmentPosition.toFloat()).coerceIn(0f, sliderMax)
        val coverUrl = state.coverUrl

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
        ) {
            // —— 播放主体 ——
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BookCover(
                            title = state.bookTitle,
                            coverUrl = coverUrl,
                            modifier = Modifier
                                .width(216.dp)
                                .aspectRatio(1f)
                                .shadow(20.dp, RoundedCornerShape(28.dp)),
                            shape = RoundedCornerShape(28.dp),
                        )

                        Text(
                            state.bookTitle.ifBlank { "未在播放" },
                            style = MaterialTheme.typography.titleLarge,
                            color = c.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 20.dp),
                        )
                        Text(
                            state.author.ifBlank { "未知作者" },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Text(
                            state.segmentTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.brand.c500,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        if (state.error != null) {
                            Text(
                                state.error!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.warning,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        Slider(
                            value = shown,
                            onValueChange = { scrub = it },
                            onValueChangeFinished = {
                                scrub?.let { value ->
                                    graph.player.seekTo(state.segmentStartSec + value.toDouble())
                                }
                                scrub = null
                            },
                            valueRange = 0f..sliderMax,
                            colors = SliderDefaults.colors(
                                thumbColor = c.brand.c500,
                                activeTrackColor = c.brand.c500,
                                inactiveTrackColor = c.trackBg,
                                activeTickColor = Color.Transparent,
                                inactiveTickColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                formatClock(shown.toDouble()),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary,
                            )
                            Text(
                                "-${formatClock((sliderMax - shown).toDouble())}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary,
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SkipButton(
                                icon = Icons.Filled.SkipPrevious,
                                contentDescription = "上一章",
                                enabled = state.canPrev,
                            ) { graph.player.prevChapter() }
                            SkipSecondsButton(back = true) { graph.player.skip(-15.0) }
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(c.brandGradient)
                                    .clickable { graph.player.toggle() },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.buffering && !state.playing) {
                                    CircularProgressIndicator(
                                        color = c.onBrand,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(24.dp),
                                    )
                                } else if (state.playing) {
                                    PauseBars(color = c.onBrand, modifier = Modifier.size(26.dp))
                                } else {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "播放",
                                        tint = c.onBrand,
                                        modifier = Modifier.size(34.dp),
                                    )
                                }
                            }
                            SkipSecondsButton(back = false) { graph.player.skip(15.0) }
                            SkipButton(
                                icon = Icons.Filled.SkipNext,
                                contentDescription = "下一章",
                                enabled = state.canNext,
                            ) { graph.player.nextChapter() }
                        }

                        // —— 四工具栏 ——
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 18.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(c.chipBg)
                                .padding(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val sleepLabel = when {
                                state.sleepAtSegmentEnd -> "本章结束"
                                state.sleepRemainingSec != null -> {
                                    val rem = state.sleepRemainingSec ?: 0
                                    "%d:%02d".format(rem / 60, rem % 60)
                                }
                                else -> "定时"
                            }
                            ToolButton(
                                label = sleepLabel,
                                active = state.sleepAtSegmentEnd || state.sleepRemainingSec != null,
                                modifier = Modifier.weight(1f),
                            ) { sheet = PlayerSheet.Sleep }
                            ToolButton(
                                label = "${state.rate}×",
                                subLabel = "倍速",
                                active = state.rate != 1f,
                                modifier = Modifier.weight(1f),
                            ) { sheet = PlayerSheet.Rate }
                            ToolButton(
                                icon = if (state.volume <= 0.001f) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                label = "${(state.volume * 100).roundToInt()}%",
                                active = false,
                                modifier = Modifier.weight(1f),
                            ) { sheet = PlayerSheet.Volume }
                            ToolButton(
                                icon = if (justAdded) Icons.Filled.Check else Icons.Filled.BookmarkBorder,
                                label = if (justAdded) "已添加" else "书签",
                                active = justAdded,
                                activeColor = if (justAdded) c.success else c.brand.c500,
                                modifier = Modifier.weight(1f),
                            ) { addBookmark(null) }
                        }
                    }
                }
            }

            // —— 章节 / 书签 / 进度面板 ——
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth()) {
                            PanelTab("章节", chapters.size, tab == 0, Modifier.weight(1f)) {
                                tab = 0
                            }
                            PanelTab("书签", bookmarks.size, tab == 1, Modifier.weight(1f)) {
                                tab = 1
                            }
                            PanelTab("进度", history.size, tab == 2, Modifier.weight(1f)) {
                                tab = 2
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))

                        Box(Modifier.fillMaxWidth().height(340.dp)) {
                            when (tab) {
                                0 -> ChapterPanel(
                                    chapters = chapters,
                                    currentIndex = chapterIndex,
                                    unavailable = state.unavailableChapterIdxs,
                                    onSeek = { graph.player.seekTo(it) },
                                )
                                1 -> BookmarkPanel(
                                    positionSec = positionSec,
                                    bookmarks = bookmarks,
                                    chapterOf = { chapterOf(it) },
                                    editingId = editingId,
                                    draft = draft,
                                    onDraftChange = { draft = it },
                                    onAdd = { addBookmark(null) },
                                    onStartEdit = { bm ->
                                        editingId = bm.id
                                        draft = bm.note ?: ""
                                    },
                                    onCancelEdit = { editingId = null },
                                    onSaveEdit = { bm -> updateBookmark(bm.id, draft) },
                                    onDelete = { bm -> removeBookmark(bm.id) },
                                    onSeek = { graph.player.seekTo(it) },
                                )
                                else -> HistoryPanel(
                                    history = history,
                                    loading = historyLoading,
                                    chapterOf = { chapterOf(it) },
                                    onSeek = { graph.player.seekTo(it) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // —— 底部弹层：定时 / 倍速 / 音量 ——
    if (sheet != null) {
        val sheetBg = if (c.dark) Color(0xFF161A20) else Color.White
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            containerColor = sheetBg,
            contentColor = c.textPrimary,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                when (sheet) {
                    PlayerSheet.Sleep -> {
                        Text(
                            "定时关闭",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
                        val options = listOf(
                            "关闭" to { graph.player.setSleep(null) },
                            "15 分钟" to { graph.player.setSleep(15) },
                            "30 分钟" to { graph.player.setSleep(30) },
                            "45 分钟" to { graph.player.setSleep(45) },
                            "60 分钟" to { graph.player.setSleep(60) },
                            "本章结束" to { graph.player.setSleep(null, atSegmentEnd = true) },
                        )
                        options.forEachIndexed { index, (label, action) ->
                            val active = when {
                                index == 0 -> state.sleepRemainingSec == null && !state.sleepAtSegmentEnd
                                index == 5 -> state.sleepAtSegmentEnd
                                else -> state.sleepRemainingSec != null
                            }
                            SheetRow(label, active) {
                                action()
                                sheet = null
                            }
                        }
                    }
                    PlayerSheet.Rate -> {
                        Text(
                            "播放倍速",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
                        RATES.chunked(4).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { rate ->
                                    val active = kotlin.math.abs(state.rate - rate) < 0.01f
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (active) c.brand.c500.copy(alpha = 0.12f) else c.chipBg,
                                            )
                                            .border(
                                                1.dp,
                                                if (active) c.brand.c500.copy(alpha = 0.4f) else c.divider,
                                                RoundedCornerShape(10.dp),
                                            )
                                            .clickable {
                                                graph.player.setRate(rate)
                                                sheet = null
                                            }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "${rate}×",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (active) c.brand.c500 else c.textSecondary,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    PlayerSheet.Volume -> {
                        Text(
                            "音量",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        graph.player.setVolume(if (state.volume > 0.001f) 0f else 1f)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (state.volume <= 0.001f) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                    contentDescription = if (state.volume <= 0.001f) "取消静音" else "静音",
                                    tint = c.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Slider(
                                value = state.volume.coerceIn(0f, 1f),
                                onValueChange = { graph.player.setVolume(it) },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = c.brand.c500,
                                    activeTrackColor = c.brand.c500,
                                    inactiveTrackColor = c.trackBg,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${(state.volume * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textSecondary,
                                modifier = Modifier.width(42.dp),
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                    null -> Unit
                }
            }
        }
    }

    if (showPicker && bookId != null) {
        CollectionPickerSheet(
            graph = graph,
            bookId = bookId,
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun SkipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = ShelfTheme.colors
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (enabled) c.textPrimary.copy(alpha = 0.78f) else c.textTertiary.copy(alpha = 0.35f),
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun SkipSecondsButton(back: Boolean, onClick: () -> Unit) {
    val c = ShelfTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Refresh,
            contentDescription = if (back) "后退 15 秒" else "前进 15 秒",
            tint = c.textPrimary.copy(alpha = 0.78f),
            modifier = Modifier
                .size(27.dp)
                .graphicsLayer { if (back) scaleX = -1f },
        )
        Text(
            "15",
            style = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
            color = if (back) c.textPrimary else c.textPrimary,
        )
    }
}

@Composable
private fun ToolButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    subLabel: String? = null,
    active: Boolean = false,
    activeColor: Color? = null,
    onClick: () -> Unit,
) {
    val c = ShelfTheme.colors
    val tint = when {
        active -> activeColor ?: c.brand.c500
        else -> c.textSecondary
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        } else {
            Box(Modifier.height(19.dp), contentAlignment = Alignment.Center) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = tint,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        Text(
            subLabel ?: label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PanelTab(
    label: String,
    count: Int,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = ShelfTheme.colors
    Box(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) c.brand.c500 else c.textSecondary,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "$count",
                style = MaterialTheme.typography.labelSmall,
                color = if (active) c.brand.c500.copy(alpha = 0.7f) else c.textTertiary,
            )
        }
    }
}

@Composable
private fun ChapterPanel(
    chapters: List<Chapter>,
    currentIndex: Int,
    unavailable: Set<Int>,
    onSeek: (Double) -> Unit,
) {
    val c = ShelfTheme.colors
    if (chapters.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "这本书没有章节信息，可拖动进度条定位",
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
            )
        }
        return
    }
    val listState = rememberLazyListState()
    LaunchedEffect(currentIndex, chapters.size) {
        if (chapters.isNotEmpty()) {
            runCatching {
                listState.animateScrollToItem(currentIndex.coerceIn(0, chapters.lastIndex))
            }
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        itemsIndexed(chapters, key = { _, ch -> ch.id }) { index, chapter ->
            val active = index == currentIndex
            val disabled = chapter.idx in unavailable
            val length = (chapter.endSec ?: chapter.startSec) - chapter.startSec
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 1.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) c.brand.c500.copy(alpha = 0.10f) else Color.Transparent)
                    .clickable(enabled = !disabled) { onSeek(chapter.startSec) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    "%02d".format(index + 1),
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        active -> c.brand.c500
                        disabled -> c.textTertiary.copy(alpha = 0.5f)
                        else -> c.textTertiary
                    },
                    modifier = Modifier.width(26.dp).padding(top = 2.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        chapter.title.ifBlank { "第 ${index + 1} 章" },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            active -> c.brand.c500
                            disabled -> c.textTertiary.copy(alpha = 0.7f)
                            else -> c.textPrimary
                        },
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatClock(chapter.startSec) +
                            (if (length > 0) " · ${formatClock(length)}" else "") +
                            (if (disabled) " · 未下载" else ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (disabled) c.textTertiary.copy(alpha = 0.7f) else c.textSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (active) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, start = 6.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(c.brand.c500),
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarkPanel(
    positionSec: Double,
    bookmarks: List<Bookmark>,
    chapterOf: (Double) -> Chapter?,
    editingId: Int?,
    draft: String,
    onDraftChange: (String) -> Unit,
    onAdd: () -> Unit,
    onStartEdit: (Bookmark) -> Unit,
    onCancelEdit: () -> Unit,
    onSaveEdit: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    onSeek: (Double) -> Unit,
) {
    val c = ShelfTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 10.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, c.brand.c500.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onAdd)
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.BookmarkBorder,
                        contentDescription = null,
                        tint = c.brand.c500,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "在 ${formatClock(positionSec)} 添加书签",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.brand.c500,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        if (bookmarks.isEmpty()) {
            item {
                Text(
                    "还没有书签。播放到想记的地方点上面的按钮。",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
        items(bookmarks, key = { it.id }) { bm ->
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSeek(bm.positionSec) }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            formatClock(bm.positionSec),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.brand.c500,
                            modifier = Modifier.width(48.dp).padding(top = 1.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                bm.note?.takeIf { it.isNotBlank() } ?: "未命名书签",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val chTitle = chapterOf(bm.positionSec)?.title.orEmpty()
                            if (chTitle.isNotBlank()) {
                                Text(
                                    chTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { onStartEdit(bm) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "编辑备注",
                                tint = c.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { onDelete(bm) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "删除书签",
                                tint = c.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
                if (editingId == bm.id) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = onDraftChange,
                            placeholder = {
                                Text("备注", color = c.textTertiary, style = MaterialTheme.typography.labelSmall)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            colors = ShelfTextFieldColors(),
                            textStyle = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "保存",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.brand.c500,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSaveEdit(bm) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                        Text(
                            "取消",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onCancelEdit() }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryPanel(
    history: List<ProgressHistoryItem>,
    loading: Boolean,
    chapterOf: (Double) -> Chapter?,
    onSeek: (Double) -> Unit,
) {
    val c = ShelfTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 10.dp),
    ) {
        item {
            Text(
                "位置变化超过阈值时自动记一个点，最多保留 7 个；误拖进度条后可回到这里。",
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        if (loading) {
            item {
                Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.brand.c500, strokeWidth = 2.dp)
                }
            }
        } else if (history.isEmpty()) {
            item {
                Text(
                    "还没有回溯点",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            itemsIndexed(history, key = { _, item -> item.id }) { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeek(item.positionSec) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        formatClock(item.positionSec),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.brand.c500,
                        modifier = Modifier.width(48.dp).padding(top = 1.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            chapterOf(item.positionSec)?.title ?: "未识别章节",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            if (index == 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(c.brand.c500.copy(alpha = 0.12f))
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        "当前",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.brand.c500,
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                formatRelative(item.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "恢复",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textTertiary,
                        )
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = c.textTertiary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetRow(label: String, active: Boolean, onClick: () -> Unit) {
    val c = ShelfTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) c.brand.c500.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (active) c.brand.c500 else c.textPrimary,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
