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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.echoshelf.app.AppGraph
import com.echoshelf.app.data.Book
import com.echoshelf.app.ui.components.BookRow
import com.echoshelf.app.ui.components.DashedBox
import com.echoshelf.app.ui.theme.ShelfTextFieldColors
import com.echoshelf.app.ui.theme.ShelfTheme
import kotlinx.coroutines.delay

private const val SEARCH_PAGE_SIZE = 50

@Composable
fun SearchScreen(
    graph: AppGraph,
    onOpenBook: (Int) -> Unit,
) {
    val c = ShelfTheme.colors
    var keyword by remember { mutableStateOf("") }
    var term by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Book>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    // 300ms 防抖，与 Web 端 useDebouncedValue 一致。
    LaunchedEffect(keyword) {
        val next = keyword.trim()
        if (next.isEmpty()) {
            term = ""
            items = emptyList()
            total = 0
            loading = false
            error = false
            return@LaunchedEffect
        }
        delay(300)
        term = next
        loading = true
        error = false
        runCatching { graph.searchBooks(next, SEARCH_PAGE_SIZE) }
            .onSuccess {
                items = it.items
                total = it.total
            }
            .onFailure {
                items = emptyList()
                total = 0
                error = true
            }
        loading = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
                Text("搜索", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                Text(
                    "按书名、作者或系列查找，输入即搜。",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        item {
            OutlinedTextField(
                value = keyword,
                onValueChange = { keyword = it },
                placeholder = {
                    Text("书名、作者、系列…", color = c.textTertiary, style = MaterialTheme.typography.bodySmall)
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = ShelfTextFieldColors(),
                textStyle = MaterialTheme.typography.bodyMedium,
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(18.dp))
                },
                trailingIcon = if (keyword.isNotBlank()) {
                    {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { keyword = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "清空", tint = c.textTertiary, modifier = Modifier.size(16.dp))
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }

        when {
            term.isEmpty() && !loading -> item {
                DashedBox(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = c.textTertiary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            "输入关键词开始搜索",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        Text(
                            "支持中文书名、作者名与系列名，例如「间客」「猫腻」",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textTertiary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            loading -> item {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = c.brand.c500, strokeWidth = 2.dp)
                        Text(
                            "搜索中…",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            error -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.error.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                        .border(1.dp, c.error.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                ) {
                    Text("搜索失败，请稍后重试。", style = MaterialTheme.typography.bodySmall, color = c.error)
                }
            }
            term.isNotEmpty() && items.isEmpty() -> item {
                DashedBox(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "没有找到与「$term」相关的书",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                        )
                        Text(
                            "换个关键词，或检查书库是否已扫描",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textTertiary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            else -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "命中 ${formatCount(total)} 本",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.textSecondary,
                        )
                        if (total > SEARCH_PAGE_SIZE) {
                            Text(
                                "仅显示前 $SEARCH_PAGE_SIZE 条，细化关键词可缩小范围",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textTertiary,
                            )
                        }
                    }
                }
                items(items, key = { it.id }) { book ->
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
