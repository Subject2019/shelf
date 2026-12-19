package com.echoshelf.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.echoshelf.app.data.Book
import com.echoshelf.app.ui.AuthAsyncImage
import com.echoshelf.app.ui.theme.ShelfTheme

@Composable
fun BookCover(
    title: String,
    coverUrl: String?,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(12.dp),
) {
    val c = ShelfTheme.colors
    Box(
        modifier = modifier
            .clip(shape)
            .background(coverBrush(title)),
    ) {
        if (coverUrl != null) {
            AuthAsyncImage(
                url = coverUrl,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = title.take(1),
                color = Color.White.copy(alpha = 0.88f),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        // Web 的卡片在封面底部压一层黑渐变，进度条与角标叠在其上。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to c.canvas.copy(alpha = if (c.dark) 0.72f else 0.30f),
                    ),
                ),
        )
    }
}

@Composable
fun BookCard(
    book: Book,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ShelfTheme.colors
    val percent = book.progress?.percent ?: 0.0
    val finished = book.progress?.isFinished == true
    val progressFraction = if (finished) 1f else (percent / 100.0).toFloat().coerceIn(0f, 1f)

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                BookCover(
                    title = book.title,
                    coverUrl = coverUrl,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                )
                if (finished || percent > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(c.brand.c500.copy(alpha = 0.92f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (finished) "已听完" else "在听",
                            color = c.onBrand,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (progressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(c.trackBg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction)
                                .height(4.dp)
                                .background(c.brandGradient),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = book.title,
                    color = c.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = (book.author ?: "").ifBlank { "未知作者" },
                    color = c.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatShortDuration(book.totalDurationSec),
                        color = c.textTertiary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (book.trackCount > 0) {
                        Text(
                            text = "${book.trackCount} 轨",
                            color = c.textTertiary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BookRow(
    book: Book,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ShelfTheme.colors
    val percent = book.progress?.percent ?: 0.0
    val finished = book.progress?.isFinished == true
    val progressFraction = if (finished) 1f else (percent / 100.0).toFloat().coerceIn(0f, 1f)

    GlassCard(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(
                title = book.title,
                coverUrl = coverUrl,
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(8.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    color = c.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        book.author?.takeIf { it.isNotBlank() },
                        formatShortDuration(book.totalDurationSec),
                    ).joinToString(" · "),
                    color = c.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (progressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(c.trackBg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction)
                                .height(3.dp)
                                .background(c.brandGradient),
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "${book.trackCount} 轨",
                color = c.textTertiary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private fun formatShortDuration(totalSec: Double): String {
    val seconds = totalSec.toLong().coerceAtLeast(0)
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return when {
        h > 0 -> "${h}小时${m}分"
        m > 0 -> "${m}分钟"
        else -> "${seconds}秒"
    }
}
