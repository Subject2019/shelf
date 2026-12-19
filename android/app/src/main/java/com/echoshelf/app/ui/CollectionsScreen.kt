package com.echoshelf.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.echoshelf.app.AppGraph
import com.echoshelf.app.data.CollectionOut
import com.echoshelf.app.ui.components.BookCover
import com.echoshelf.app.ui.components.DashedBox
import com.echoshelf.app.ui.components.GlassCard
import com.echoshelf.app.ui.theme.ShelfTextFieldColors
import com.echoshelf.app.ui.theme.ShelfTheme
import kotlinx.coroutines.launch

/** 书籍详情 / 播放页里的「加入书单」底部弹层：勾选即加入，再点一次移出。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionPickerSheet(
    graph: AppGraph,
    bookId: Int,
    onDismiss: () -> Unit,
    onChanged: () -> Unit = {},
) {
    val c = ShelfTheme.colors
    val scope = rememberCoroutineScope()
    var collections by remember { mutableStateOf<List<CollectionOut>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<Int?>(null) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(bookId, refresh) {
        loading = true
        runCatching { graph.collections(bookId) }
            .onSuccess { collections = it }
            .onFailure { error = it.message ?: "书单加载失败" }
        loading = false
    }

    fun toggle(collection: CollectionOut) {
        if (busyId != null || creating) return
        busyId = collection.id
        error = null
        scope.launch {
            runCatching {
                if (collection.containsBook) {
                    graph.removeBookFromCollection(collection.id, bookId)
                } else {
                    graph.addBookToCollection(collection.id, bookId)
                }
            }.onSuccess {
                refresh += 1
                onChanged()
            }.onFailure {
                error = it.message ?: "操作失败，请稍后重试"
            }
            busyId = null
        }
    }

    fun createAndAdd() {
        val name = newName.trim()
        if (name.isBlank() || creating) return
        creating = true
        error = null
        scope.launch {
            runCatching {
                val created = graph.createCollection(name)
                graph.addBookToCollection(created.id, bookId)
            }.onSuccess {
                newName = ""
                refresh += 1
                onChanged()
            }.onFailure {
                error = it.message ?: "创建书单失败"
            }
            creating = false
        }
    }

    val sheetBg = if (c.dark) Color(0xFF161A20) else Color.White
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        contentColor = c.textPrimary,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp),
        ) {
            Text(
                "加入书单",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "勾选后立即生效",
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(10.dp))

            when {
                loading && collections.isEmpty() -> Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = c.brand.c500, strokeWidth = 2.dp)
                }
                collections.isEmpty() -> Text(
                    "还没有书单，在下面创建一个吧。",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(collections, key = { it.id }) { collection ->
                        val busy = busyId == collection.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = busyId == null && !creating) { toggle(collection) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(
                                        if (collection.containsBook) c.brand.c500 else Color.Transparent,
                                    )
                                    .then(
                                        if (collection.containsBook) Modifier
                                        else Modifier.background(c.chipBg),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (collection.containsBook) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = c.onBrand,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                collection.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (busy) "处理中…" else "${collection.bookCount} 本",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { if (it.length <= 64) newName = it },
                    placeholder = {
                        Text(
                            "新建书单名称",
                            color = c.textTertiary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = ShelfTextFieldColors(),
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (newName.isNotBlank() && !creating) c.brand.c500
                            else c.brand.c500.copy(alpha = 0.35f),
                        )
                        .clickable(enabled = newName.isNotBlank() && !creating) { createAndAdd() }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (creating) "创建中" else "创建并加入",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.onBrand,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (error != null) {
                Text(
                    error!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.warning,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** 书单列表页：新建书单、展示书单封面与书籍数量。 */
@Composable
fun CollectionsScreen(
    graph: AppGraph,
    onOpenCollection: (Int) -> Unit,
) {
    val c = ShelfTheme.colors
    val scope = rememberCoroutineScope()
    var collections by remember { mutableStateOf<List<CollectionOut>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        runCatching { graph.collections() }
            .onSuccess { collections = it }
            .onFailure { error = it.message ?: "书单加载失败，请稍后重试" }
        loading = false
    }

    fun create() {
        val trimmed = name.trim()
        if (trimmed.isBlank() || submitting) return
        submitting = true
        formError = null
        scope.launch {
            runCatching { graph.createCollection(trimmed) }
                .onSuccess {
                    name = ""
                    creating = false
                    reload += 1
                }
                .onFailure { formError = it.message ?: "创建书单失败" }
            submitting = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("书单", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    Text(
                        "把想听的按主题收在一起；书单只有自己可见，播放进度仍按书籍同步。",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.brandGradient)
                        .clickable {
                            creating = !creating
                            formError = null
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (creating) "取消" else "新建书单",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.onBrand,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (creating) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                if (it.length <= 64) {
                                    name = it
                                    formError = null
                                }
                            },
                            placeholder = {
                                Text(
                                    "书单名称，例如：睡前推理",
                                    color = c.textTertiary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = ShelfTextFieldColors(),
                            textStyle = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (name.isNotBlank() && !submitting) c.brand.c500
                                        else c.brand.c500.copy(alpha = 0.35f),
                                    )
                                    .clickable(enabled = name.isNotBlank() && !submitting) { create() }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (submitting) "创建中…" else "创建",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.onBrand,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !submitting) {
                                        creating = false
                                        name = ""
                                        formError = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "取消",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.textSecondary,
                                )
                            }
                        }
                        if (formError != null) {
                            Text(
                                formError!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.warning,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        if (error != null) {
            item {
                Text(
                    error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.warning,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                )
            }
        }

        when {
            loading -> item {
                Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.brand.c500, strokeWidth = 2.dp)
                }
            }
            collections.isEmpty() && error == null -> item {
                DashedBox(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("还没有书单", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text(
                            "新建一个书单，然后在书籍详情页或播放页点「加入书单」。",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(c.brandGradient)
                                .clickable {
                                    creating = true
                                    formError = null
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                "创建第一个书单",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.onBrand,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            else -> items(collections, key = { it.id }) { collection ->
                CollectionCard(
                    collection = collection,
                    coverUrl = graph.auth.absoluteUrl(collection.coverUrl),
                    onClick = { onOpenCollection(collection.id) },
                )
            }
        }
    }
}

@Composable
private fun CollectionCard(
    collection: CollectionOut,
    coverUrl: String?,
    onClick: () -> Unit,
) {
    val c = ShelfTheme.colors
    GlassCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1.35f)) {
                BookCover(
                    title = collection.name,
                    coverUrl = coverUrl,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        "${formatCount(collection.bookCount)} 本",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        collection.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "创建于 ${formatDate(collection.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = c.textTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
