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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.echoshelf.app.AppGraph
import com.echoshelf.app.data.CollectionDetail
import com.echoshelf.app.ui.components.BookCard
import com.echoshelf.app.ui.components.BookCover
import com.echoshelf.app.ui.components.BrandButton
import com.echoshelf.app.ui.components.DashedBox
import com.echoshelf.app.ui.components.GlassCard
import com.echoshelf.app.ui.theme.ShelfTextFieldColors
import com.echoshelf.app.ui.theme.ShelfTheme
import kotlinx.coroutines.launch

@Composable
fun CollectionDetailScreen(
    graph: AppGraph,
    collectionId: Int,
    onBack: () -> Unit,
    onOpenBook: (Int) -> Unit,
) {
    val c = ShelfTheme.colors
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<CollectionDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var actionError by remember { mutableStateOf<String?>(null) }
    var removingId by remember { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(collectionId, reload) {
        loading = detail == null
        error = null
        runCatching { graph.collection(collectionId) }
            .onSuccess { detail = it }
            .onFailure { error = it.message ?: "书单加载失败" }
        loading = false
    }

    fun rename() {
        val name = draftName.trim()
        if (name.isBlank()) return
        scope.launch {
            runCatching { graph.updateCollection(collectionId, name) }
                .onSuccess {
                    editing = false
                    actionError = null
                    reload += 1
                }
                .onFailure { actionError = it.message ?: "重命名失败" }
        }
    }

    fun removeBook(bookId: Int) {
        if (removingId != null) return
        removingId = bookId
        actionError = null
        scope.launch {
            runCatching { graph.removeBookFromCollection(collectionId, bookId) }
                .onSuccess {
                    detail = detail?.let { d ->
                        d.copy(
                            books = d.books.filter { it.id != bookId },
                            bookCount = (d.bookCount - 1).coerceAtLeast(0),
                        )
                    }
                }
                .onFailure { actionError = it.message ?: "移出书单失败" }
            removingId = null
        }
    }

    if (loading && detail == null) {
        Column(Modifier.fillMaxSize()) {
            CollectionBackLink(onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.brand.c500, strokeWidth = 2.dp)
            }
        }
        return
    }

    val collection = detail
    if (collection == null) {
        Column(Modifier.fillMaxSize()) {
            CollectionBackLink(onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                DashedBox(Modifier.padding(horizontal = 24.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("找不到这个书单", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                        Text(
                            error ?: "它可能已被删除",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        Spacer(Modifier.height(14.dp))
                        BrandButton("返回书单", onClick = onBack)
                    }
                }
            }
        }
        return
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = if (c.dark) Color(0xFF161A20) else Color.White,
            title = { Text("删除书单", color = c.textPrimary) },
            text = {
                Text(
                    "确定删除书单「${collection.name}」吗？书籍本身不会被删除。",
                    color = c.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        runCatching { graph.deleteCollection(collectionId) }
                            .onSuccess { onBack() }
                            .onFailure { actionError = it.message ?: "删除书单失败" }
                    }
                }) {
                    Text("删除", color = c.warning)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("取消", color = c.textSecondary)
                }
            },
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                CollectionBackLink(onBack)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BookCover(
                        title = collection.name,
                        coverUrl = graph.auth.absoluteUrl(collection.coverUrl),
                        modifier = Modifier.size(104.dp).shadow(12.dp, RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        if (editing) {
                            OutlinedTextField(
                                value = draftName,
                                onValueChange = { if (it.length <= 64) draftName = it },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = ShelfTextFieldColors(),
                                textStyle = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallPill("保存", primary = true, enabled = draftName.isNotBlank()) { rename() }
                                SmallPill("取消") {
                                    editing = false
                                    actionError = null
                                }
                            }
                        } else {
                            Text(
                                collection.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = c.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "${formatCount(collection.bookCount)} 本书 · 创建于 ${formatDate(collection.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinePill("重命名", Icons.Filled.Edit) {
                                    draftName = collection.name
                                    editing = true
                                    actionError = null
                                }
                                OutlinePill("删除", Icons.Filled.Delete) { confirmDelete = true }
                            }
                        }
                    }
                }
                if (actionError != null) {
                    Text(
                        actionError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.warning,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        if (collection.books.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                DashedBox(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("书单还是空的", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text(
                            "去书库打开一本书，点「加入书单」或者在播放页加入。",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        } else {
            items(collection.books, key = { it.id }) { book ->
                Box(Modifier.fillMaxWidth()) {
                    BookCard(
                        book = book,
                        coverUrl = graph.auth.absoluteUrl(book.coverUrl),
                        onClick = { onOpenBook(book.id) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                            .clickable(enabled = removingId == null) { removeBook(book.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "移出书单",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionBackLink(onBack: () -> Unit) {
    val c = ShelfTheme.colors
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
        Text("返回书单", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
    }
}

@Composable
private fun SmallPill(
    text: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = ShelfTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (primary) {
                    c.brand.c500.copy(alpha = if (enabled) 1f else 0.35f)
                } else {
                    c.chipBg
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (primary) c.onBrand else c.textSecondary,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun OutlinePill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val c = ShelfTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, c.divider, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
    }
}
