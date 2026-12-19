package com.echoshelf.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echoshelf.app.AppGraph
import com.echoshelf.app.R
import com.echoshelf.app.ui.AuthAsyncImage
import com.echoshelf.app.ui.theme.ShelfTheme

@Composable
fun ShelfTopBar(
    title: String,
    dark: Boolean,
    userLabel: String?,
    onToggleTheme: () -> Unit,
    onOpenProfile: (() -> Unit)? = null,
) {
    val c = ShelfTheme.colors
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_shelf_logo),
                contentDescription = "shelf",
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(c.textPrimary),
                modifier = Modifier.height(30.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "shelf",
                color = c.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleTheme),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = if (dark) "切换到浅色" else "切换到深色",
                    tint = c.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (!userLabel.isNullOrBlank()) {
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(c.brand.c500.copy(alpha = 0.16f))
                        .border(1.dp, c.brand.c500.copy(alpha = 0.35f), CircleShape)
                        .clickable(enabled = onOpenProfile != null) { onOpenProfile?.invoke() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        userLabel.take(1).uppercase(),
                        color = c.brand.c500,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
    }
}

@Composable
fun MiniPlayer(graph: AppGraph, onOpenPlayer: () -> Unit) {
    val state by graph.player.state.collectAsState()
    val c = ShelfTheme.colors
    val progress = if (state.segmentDurationSec > 0) {
        ((state.positionSec - state.segmentStartSec) / state.segmentDurationSec)
            .toFloat()
            .coerceIn(0f, 1f)
    } else {
        0f
    }
    val displayTitle = state.bookTitle.ifBlank { state.segmentTitle.ifBlank { "未在播放" } }
    val secondary = when {
        state.buffering -> "缓冲中…"
        state.error != null -> state.error!!
        state.segmentTitle.isNotBlank() -> (if (state.playing) "" else "已暂停 · ") + state.segmentTitle
        state.author.isNotBlank() -> state.author
        else -> "继续收听"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bar),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(c.trackBg),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(3.dp)
                    .background(c.brandGradient),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenPlayer)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(coverBrush(displayTitle)),
                contentAlignment = Alignment.Center,
            ) {
                if (state.coverUrl != null) {
                    AuthAsyncImage(
                        url = state.coverUrl,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                    )
                } else {
                    Text(
                        displayTitle.take(1),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    displayTitle,
                    color = c.textPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.error != null) c.warning else c.brand.c500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(c.brandGradient)
                    .clickable { graph.player.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                if (state.playing) {
                    PauseBars(color = c.onBrand, modifier = Modifier.size(16.dp))
                } else {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "播放",
                        tint = c.onBrand,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun BottomNav(
    current: String,
    onHome: () -> Unit,
    onLibrary: () -> Unit,
    onPlayer: () -> Unit,
    onSearch: () -> Unit,
    onCollections: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = ShelfTheme.colors
    Column(modifier = Modifier.fillMaxWidth().background(c.bar)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem("首页", Icons.Filled.Home, current == "home") { onHome() }
            NavItem("书库", Icons.Filled.MenuBook, current == "library") { onLibrary() }
            NavItem("播放", Icons.Filled.PlayArrow, current == "player") { onPlayer() }
            NavItem("搜索", Icons.Filled.Search, current == "search") { onSearch() }
            NavItem("书单", Icons.Filled.Bookmarks, current == "collections") { onCollections() }
            NavItem("设置", Icons.Filled.Settings, current == "settings") { onSettings() }
        }
    }
}

/** 横屏时的左侧导航栏，与竖屏底部 tabs 保持同样的 6 个入口。 */
@Composable
fun SideNav(
    current: String,
    onHome: () -> Unit,
    onLibrary: () -> Unit,
    onPlayer: () -> Unit,
    onSearch: () -> Unit,
    onCollections: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = ShelfTheme.colors
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .width(68.dp)
            .background(c.bar),
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            RailItem("首页", Icons.Filled.Home, current == "home") { onHome() }
            RailItem("书库", Icons.Filled.MenuBook, current == "library") { onLibrary() }
            RailItem("播放", Icons.Filled.PlayArrow, current == "player") { onPlayer() }
            RailItem("搜索", Icons.Filled.Search, current == "search") { onSearch() }
            RailItem("书单", Icons.Filled.Bookmarks, current == "collections") { onCollections() }
            RailItem("设置", Icons.Filled.Settings, current == "settings") { onSettings() }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.divider))
    }
}

@Composable
private fun RailItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = ShelfTheme.colors
    val tint = when {
        !enabled -> c.textTertiary.copy(alpha = 0.35f)
        active -> c.brand.c500
        else -> c.textSecondary
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

@Composable
private fun NavItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = ShelfTheme.colors
    val tint = when {
        !enabled -> c.textTertiary.copy(alpha = 0.35f)
        active -> c.brand.c500
        else -> c.textSecondary
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    val c = ShelfTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun BrandPill(text: String) {
    val c = ShelfTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(c.brand.c500.copy(alpha = 0.12f))
            .border(1.dp, c.brand.c500.copy(alpha = 0.28f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = c.brand.c500, fontWeight = FontWeight.Medium)
    }
}
