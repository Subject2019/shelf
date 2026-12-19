package com.echoshelf.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.echoshelf.app.ApiException
import com.echoshelf.app.AppGraph
import com.echoshelf.app.data.Book
import com.echoshelf.app.data.DownloadStatus
import com.echoshelf.app.data.Prefs
import com.echoshelf.app.data.ProgressDto
import com.echoshelf.app.data.SeriesOut
import com.echoshelf.app.ui.components.BookCard
import com.echoshelf.app.ui.components.BookCover
import com.echoshelf.app.ui.components.BookRow
import com.echoshelf.app.ui.components.BrandButton
import com.echoshelf.app.ui.components.DashedBox
import com.echoshelf.app.ui.components.GlassCard
import com.echoshelf.app.ui.theme.ShelfTextFieldColors
import com.echoshelf.app.ui.theme.ShelfTheme
import kotlinx.coroutines.withTimeoutOrNull

private enum class SortMode(val label: String) {
    Added("最近添加"), Title("书名"), Author("作者"), Duration("时长")
}

private enum class StatusFilter(val label: String) {
    All("全部"), InProgress("在听"), Finished("已听完"), Unplayed("未开始")
}

private enum class ViewMode { Grid, List }

private sealed interface ShelfEntry {
    data class Single(val book: Book) : ShelfEntry
    data class SeriesGroup(
        val name: String,
        val books: List<Book>,
        val meta: SeriesOut?,
    ) : ShelfEntry
}

@Composable
fun LibraryScreen(
    graph: AppGraph,
    onOpenBook: (Int) -> Unit,
) {
    val c = ShelfTheme.colors
    var all by remember { mutableStateOf<List<Book>>(emptyList()) }
    var seriesMeta by remember { mutableStateOf<Map<String, SeriesOut>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortMode.Added) }
    var status by remember { mutableStateOf(StatusFilter.All) }
    var view by remember { mutableStateOf(ViewMode.Grid) }
    var selectedSeries by remember { mutableStateOf<String?>(null) }
    var expandedSeries by remember { mutableStateOf(Prefs.openSeries) }
    var reload by remember { mutableStateOf(0) }
    val downloads by graph.downloads.entries.collectAsState()
    val localProgressMap by graph.localProgress.collectAsState()
    val owner = graph.downloads.ownerKey()

    LaunchedEffect(reload) {
        loading = true
        error = null
        runCatching {
            // 限时等待：断网/服务不可达时尽快回落到离线书架，而不是一直转圈。
            val loadedBooks = withTimeoutOrNull(6_000) { graph.books(force = true) }
                ?: throw ApiException("服务未连接")
            val loadedSeries = withTimeoutOrNull(3_000) {
                runCatching { graph.series() }.getOrNull()
            }.orEmpty()
            loadedBooks to loadedSeries
        }.onSuccess { (books, series) ->
            all = books
            seriesMeta = series.associateBy { it.name }
            graph.markOffline(false)
        }.onFailure {
            error = it.message ?: "加载失败"
            graph.markOffline(true)
        }
        loading = false
    }

    val downloadedBooks = remember(downloads, localProgressMap, owner) {
        downloads.values
            .filter { it.owner == owner && it.hasDownloads }
            .sortedByDescending { it.updatedAt }
            .mapNotNull { entry ->
                val detail = graph.downloads.localBook(entry.bookId) ?: return@mapNotNull null
                val local = localProgressMap[detail.id]
                Book(
                    id = detail.id,
                    title = detail.title,
                    author = detail.author,
                    narrator = detail.narrator,
                    seriesName = detail.seriesName,
                    seriesIndex = detail.seriesIndex,
                    language = detail.language,
                    coverUrl = detail.coverUrl,
                    totalDurationSec = detail.totalDurationSec,
                    trackCount = detail.trackCount.coerceAtLeast(detail.tracks.size),
                    sizeBytes = detail.sizeBytes,
                    chapterSource = detail.chapterSource,
                    addedAt = entry.updatedAt,
                    progress = if (local != null) {
                        ProgressDto(positionSec = local.positionSec, percent = local.percent, isFinished = false)
                    } else {
                        detail.progress
                    },
                )
            }
    }

    fun toggleSeries(name: String) {
        val next = if (name in expandedSeries) expandedSeries - name else expandedSeries + name
        expandedSeries = next
        Prefs.openSeries = next
    }

    val q = query.trim().lowercase()
    val hasFilter = q.isNotBlank() || status != StatusFilter.All || selectedSeries != null
    val filtered = remember(all, q, status, sort, selectedSeries) {
        all
            .filter { b ->
                q.isBlank() ||
                    b.title.lowercase().contains(q) ||
                    (b.author ?: "").lowercase().contains(q) ||
                    (b.seriesName ?: "").lowercase().contains(q) ||
                    (b.narrator ?: "").lowercase().contains(q)
            }
            .filter { b ->
                when (status) {
                    StatusFilter.All -> true
                    StatusFilter.Finished -> b.progress?.isFinished == true
                    StatusFilter.InProgress ->
                        (b.progress?.percent ?: 0.0) > 0.0 && b.progress?.isFinished != true
                    StatusFilter.Unplayed -> (b.progress?.percent ?: 0.0) <= 0.0
                }
            }
            .filter { b -> selectedSeries == null || b.seriesName == selectedSeries }
            .let { list ->
                if (selectedSeries != null) {
                    list.sortedWith(
                        compareBy(
                            { it.seriesIndex ?: 999.0 },
                            { it.title.lowercase() },
                        ),
                    )
                } else {
                    when (sort) {
                        SortMode.Title -> list.sortedBy { it.title.lowercase() }
                        SortMode.Author -> list.sortedBy { (it.author ?: "").lowercase() }
                        SortMode.Duration -> list.sortedByDescending { it.totalDurationSec }
                        SortMode.Added -> list.sortedByDescending { it.addedAt }
                    }
                }
            }
    }

    val grouping = q.isBlank() && status == StatusFilter.All && selectedSeries == null
    val entries = remember(filtered, grouping, seriesMeta) {
        if (!grouping) {
            filtered.map { ShelfEntry.Single(it) }
        } else {
            val list = mutableListOf<ShelfEntry>()
            val positions = mutableMapOf<String, Int>()
            for (book in filtered) {
                val name = book.seriesName?.takeIf { it.isNotBlank() }
                val meta = name?.let { seriesMeta[it] }
                if (name == null || meta == null || meta.bookCount < 2) {
                    list.add(ShelfEntry.Single(book))
                    continue
                }
                val at = positions[name]
                if (at == null) {
                    positions[name] = list.size
                    list.add(ShelfEntry.SeriesGroup(name, listOf(book), meta))
                } else {
                    val current = list[at] as ShelfEntry.SeriesGroup
                    list[at] = current.copy(books = current.books + book)
                }
            }
            list.map { entry ->
                if (entry is ShelfEntry.SeriesGroup) {
                    entry.copy(
                        books = entry.books.sortedWith(
                            compareBy({ it.seriesIndex ?: 999.0 }, { it.title.lowercase() }),
                        ),
                    )
                } else {
                    entry
                }
            }
        }
    }

    fun resetFilters() {
        query = ""
        status = StatusFilter.All
        selectedSeries = null
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("书库", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                        Text(
                            when {
                                loading -> "正在读取书籍…"
                                error != null && downloadedBooks.isNotEmpty() ->
                                    "离线模式 · 已下载 ${formatCount(downloadedBooks.size)} 本"
                                else -> "共 ${formatCount(all.size)} 本" + if (hasFilter) "（已筛选）" else ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, c.divider, RoundedCornerShape(50))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ViewButton(
                            icon = Icons.Filled.GridView,
                            label = "网格",
                            active = view == ViewMode.Grid,
                        ) { view = ViewMode.Grid }
                        ViewButton(
                            icon = Icons.Filled.ViewList,
                            label = "列表",
                            active = view == ViewMode.List,
                        ) { view = ViewMode.List }
                    }
                }

                if (selectedSeries != null) {
                    Spacer(Modifier.height(10.dp))
                    SeriesBanner(name = selectedSeries!!) { selectedSeries = null }
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text("搜索书名、作者、系列", color = c.textTertiary, style = MaterialTheme.typography.bodySmall)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = ShelfTextFieldColors(),
                    textStyle = MaterialTheme.typography.bodySmall,
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = if (query.isNotBlank()) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable { query = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "清除搜索", tint = c.textTertiary, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusFilter.entries.forEach { s ->
                        FilterPill(s.label, status == s) { status = s }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("排序", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                    SortMode.entries.forEach { m ->
                        FilterPill(m.label, sort == m) { sort = m }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        when {
            loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.brand.c500, strokeWidth = 2.dp)
                }
            }
            error != null -> {
                if (downloadedBooks.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.warning.copy(alpha = 0.10f))
                                .border(1.dp, c.warning.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "当前处于离线状态",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textPrimary,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    "仅显示至少下载了一章的书；已下载章节可离线播放，未下载章节不可播放。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            Text(
                                "重试联网",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.brand.c500,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { reload += 1 }
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                            )
                        }
                    }
                    if (view == ViewMode.List) {
                        downloadedBooks.forEach { book ->
                            item(key = "offline-${book.id}", span = { GridItemSpan(maxLineSpan) }) {
                                BookRow(
                                    book = book,
                                    coverUrl = graph.auth.absoluteUrl(book.coverUrl),
                                    onClick = { onOpenBook(book.id) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    } else {
                        downloadedBooks.forEach { book ->
                            item(key = "offline-${book.id}") {
                                BookCard(
                                    book = book,
                                    coverUrl = graph.auth.absoluteUrl(book.coverUrl),
                                    onClick = { onOpenBook(book.id) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        DashedBox(Modifier.fillMaxWidth()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("书籍加载失败", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                                Text(
                                    error!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textTertiary,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                                Text(
                                    "离线时请先在联网状态按章节下载；至少下载一章的书会在这里显示。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textTertiary,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                                Spacer(Modifier.height(10.dp))
                                BrandButton("重试", onClick = { reload += 1 })
                            }
                        }
                    }
                }
            }
            entries.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                DashedBox(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (hasFilter) "没有符合条件的书" else "书架还是空的",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                        )
                        Text(
                            if (hasFilter) "换个关键词或清除筛选试试" else "先在服务端登记目录并触发扫描",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textTertiary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        if (hasFilter) {
                            Text(
                                "清除筛选",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.brand.c500,
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { resetFilters() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
            view == ViewMode.List -> entries.forEach { entry ->
                when (entry) {
                    is ShelfEntry.Single -> item(
                        key = "book-${entry.book.id}",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        BookRow(
                            book = entry.book,
                            coverUrl = graph.auth.absoluteUrl(entry.book.coverUrl),
                            onClick = { onOpenBook(entry.book.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is ShelfEntry.SeriesGroup -> item(
                        key = "series-${entry.name}",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        val expanded = entry.name in expandedSeries
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SeriesFolderRow(
                                name = entry.name,
                                total = entry.meta?.bookCount ?: entry.books.size,
                                durationSec = entry.meta?.totalDurationSec ?: 0.0,
                                coverUrl = graph.auth.absoluteUrl(entry.meta?.coverUrl),
                                expanded = expanded,
                                onToggle = { toggleSeries(entry.name) },
                                onOpenAll = { selectedSeries = entry.name },
                            )
                            if (expanded) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    entry.books.forEach { book ->
                                        BookRow(
                                            book = book,
                                            coverUrl = graph.auth.absoluteUrl(book.coverUrl),
                                            onClick = { onOpenBook(book.id) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> entries.forEach { entry ->
                when (entry) {
                    is ShelfEntry.Single -> item(key = "book-${entry.book.id}") {
                        BookCard(
                            book = entry.book,
                            coverUrl = graph.auth.absoluteUrl(entry.book.coverUrl),
                            onClick = { onOpenBook(entry.book.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is ShelfEntry.SeriesGroup -> {
                        val expanded = entry.name in expandedSeries
                        val total = entry.meta?.bookCount ?: entry.books.size
                        val durationSec = entry.meta?.totalDurationSec ?: 0.0
                        val coverUrl = graph.auth.absoluteUrl(entry.meta?.coverUrl)
                        if (expanded) {
                            item(
                                key = "series-${entry.name}",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                SeriesShelfCard(
                                    name = entry.name,
                                    books = entry.books,
                                    total = total,
                                    durationSec = durationSec,
                                    coverUrl = coverUrl,
                                    onCollapse = { toggleSeries(entry.name) },
                                    onOpenAll = { selectedSeries = entry.name },
                                    onOpenBook = onOpenBook,
                                    graph = graph,
                                )
                            }
                        } else {
                            item(key = "series-${entry.name}") {
                                SeriesFolderCard(
                                    name = entry.name,
                                    total = total,
                                    durationSec = durationSec,
                                    coverUrl = coverUrl,
                                    onToggle = { toggleSeries(entry.name) },
                                    onOpenAll = { selectedSeries = entry.name },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesBanner(name: String, onClear: () -> Unit) {
    val c = ShelfTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.brand.c500.copy(alpha = 0.10f))
            .border(1.dp, c.brand.c500.copy(alpha = 0.30f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Bookmarks,
            contentDescription = null,
            tint = c.brand.c500,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "系列：$name",
            style = MaterialTheme.typography.labelSmall,
            color = c.brand.c500,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            "查看全部书",
            style = MaterialTheme.typography.labelSmall,
            color = c.textSecondary,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onClear)
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SeriesFolderCard(
    name: String,
    total: Int,
    durationSec: Double,
    coverUrl: String?,
    onToggle: () -> Unit,
    onOpenAll: () -> Unit,
) {
    val c = ShelfTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Column {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            // 后面两层「纸」向右下错开，形成一叠文件夹的层次
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, top = 10.dp)
                    .clip(shape)
                    .background(c.card)
                    .border(1.dp, c.cardBorder, shape),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 5.dp, top = 5.dp, end = 5.dp, bottom = 5.dp)
                    .clip(shape)
                    .background(c.card)
                    .border(1.dp, c.cardBorder, shape),
            )
            GlassCard(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 10.dp, bottom = 10.dp)
                    .clickable(onClick = onToggle),
                shape = shape,
            ) {
                Box(Modifier.fillMaxSize()) {
                    BookCover(
                        title = name,
                        coverUrl = coverUrl,
                        modifier = Modifier.fillMaxSize(),
                        shape = shape,
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.50f))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Bookmarks,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text("系列", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                    Text(
                        "$total 卷",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.50f))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                    Text(
                        "点击展开",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "$total 卷 · ${formatDuration(durationSec)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenAll),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = "查看系列全部卷",
                    tint = c.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun SeriesShelfCard(
    name: String,
    books: List<Book>,
    total: Int,
    durationSec: Double,
    coverUrl: String?,
    onCollapse: () -> Unit,
    onOpenAll: () -> Unit,
    onOpenBook: (Int) -> Unit,
    graph: AppGraph,
) {
    val c = ShelfTheme.colors
    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BookCover(
                    title = name,
                    coverUrl = coverUrl,
                    modifier = Modifier.size(32.dp),
                    shape = RoundedCornerShape(8.dp),
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenAll)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        name,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = "查看系列全部卷",
                        tint = c.textTertiary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    "$total 卷 · ${formatDuration(durationSec)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, c.divider, RoundedCornerShape(50))
                        .clickable(onClick = onCollapse)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        "收起",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            books.chunked(2).forEachIndexed { rowIndex, rowBooks ->
                if (rowIndex > 0) Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowBooks.forEach { book ->
                        BookCard(
                            book = book,
                            coverUrl = graph.auth.absoluteUrl(book.coverUrl),
                            onClick = { onOpenBook(book.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowBooks.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SeriesFolderRow(
    name: String,
    total: Int,
    durationSec: Double,
    coverUrl: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenAll: () -> Unit,
) {
    val c = ShelfTheme.colors
    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(56.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 4.dp, top = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.card)
                        .border(1.dp, c.cardBorder, RoundedCornerShape(8.dp)),
                )
                BookCover(
                    title = name,
                    coverUrl = coverUrl,
                    modifier = Modifier.fillMaxSize().padding(end = 4.dp, bottom = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggle)
                    .padding(vertical = 2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Bookmarks,
                        contentDescription = null,
                        tint = c.brand.c500,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    "$total 卷 · ${formatDuration(durationSec)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, c.divider, RoundedCornerShape(50))
                    .clickable(onClick = onOpenAll)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
                Text(
                    "查看全部",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "收起系列" else "展开系列",
                    tint = c.textSecondary,
                    modifier = Modifier.size(18.dp).rotate(if (expanded) 180f else 0f),
                )
            }
        }
    }
}

@Composable
private fun FilterPill(text: String, active: Boolean, onClick: () -> Unit) {
    val c = ShelfTheme.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (active) c.brand.c500.copy(alpha = 0.12f) else c.chipBg.copy(alpha = 0.5f))
            .border(1.dp, if (active) c.brand.c500.copy(alpha = 0.30f) else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (active) c.brand.c500 else c.textSecondary,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ViewButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val c = ShelfTheme.colors
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(50))
            .background(if (active) c.brand.c500 else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (active) c.onBrand else c.textSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}
