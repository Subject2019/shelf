package com.echoshelf.app.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.echoshelf.app.AppGraph
import com.echoshelf.app.data.Prefs
import com.echoshelf.app.ui.components.BottomNav
import com.echoshelf.app.ui.components.GlowBackground
import com.echoshelf.app.ui.components.MiniPlayer
import com.echoshelf.app.ui.components.ShelfTopBar
import com.echoshelf.app.ui.components.SideNav
import com.echoshelf.app.ui.theme.ShelfTheme

sealed interface Screen {
    data object Login : Screen
    data object Home : Screen
    data object Library : Screen
    data object Search : Screen
    data object Settings : Screen
    data object Collections : Screen
    data class CollectionDetail(val collectionId: Int) : Screen
    data class Detail(val bookId: Int) : Screen
    data object Player : Screen
}

@Composable
fun AppRoot(graph: AppGraph) {
    val pageStack = remember {
        mutableStateOf<List<Screen>>(
            if (graph.auth.isLoggedIn) listOf(Screen.Home) else listOf(Screen.Login),
        )
    }
    val stack = pageStack.value
    var loggedIn by remember { mutableStateOf(graph.auth.isLoggedIn) }
    val sessionVersion by graph.auth.sessionVersion.collectAsState()
    val activeBookId by graph.player.activeBookId.collectAsState()
    val themeModeState = remember { mutableStateOf(Prefs.themeMode) }
    val brandState = remember { mutableStateOf(Prefs.brandIndex) }
    val themeMode = themeModeState.value
    val brandIndex = brandState.value

    val screen = stack.last()

    fun navigate(target: Screen) {
        if (stack.last() != target) pageStack.value = stack + target
    }

    fun selectTab(target: Screen) {
        pageStack.value = listOf(target)
    }

    fun back() {
        pageStack.value = when {
            stack.size > 1 -> stack.dropLast(1)
            screen != Screen.Home && screen !is Screen.Login -> listOf(Screen.Home)
            else -> stack
        }
    }

    // 登录/退出会递增 sessionVersion；只有登录状态真的翻转时才重置页面栈，
    // 避免 token 刷新导致正在浏览的页面被弹回首页。
    LaunchedEffect(sessionVersion) {
        val now = graph.auth.isLoggedIn
        if (now != loggedIn) {
            loggedIn = now
            pageStack.value = if (now) listOf(Screen.Home) else listOf(Screen.Login)
        }
    }

    // 每次点开 app（或重新登录）都从服务端同步最近播放记录，供播放 tab 显示继续播放。
    LaunchedEffect(loggedIn) {
        if (loggedIn) graph.refreshLastPlayed()
    }

    BackHandler(enabled = screen !is Screen.Login && (stack.size > 1 || screen != Screen.Home)) {
        back()
    }

    ShelfTheme(mode = themeMode, brandIndex = brandIndex) {
        val c = ShelfTheme.colors
        Box(Modifier.fillMaxSize().background(c.canvas)) {
            GlowBackground()

            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                // 用系统屏幕方向而不是 maxWidth > maxHeight：软键盘弹出时可用高度变小，
                // 按宽高比判断会把竖屏误判成横屏并切换布局分支，导致输入框失去焦点、键盘收起。
                val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                val tab = when (screen) {
                    Screen.Home -> "home"
                    Screen.Library -> "library"
                    Screen.Search -> "search"
                    Screen.Settings -> "settings"
                    Screen.Collections -> "collections"
                    else -> null
                }
                val showTopBar = screen !is Screen.Login && screen !is Screen.Player
                val topBar: @Composable () -> Unit = {
                    if (showTopBar) {
                        ShelfTopBar(
                            title = when (screen) {
                                Screen.Home -> "首页"
                                Screen.Library -> "书库"
                                Screen.Search -> "搜索"
                                Screen.Settings -> "设置"
                                Screen.Collections -> "书单"
                                is Screen.CollectionDetail -> "书单"
                                is Screen.Detail -> "书籍详情"
                                else -> ""
                            },
                            dark = c.dark,
                            userLabel = graph.auth.displayName ?: graph.auth.username,
                            onToggleTheme = {
                                val next = if (themeMode == "light") "dark" else "light"
                                Prefs.themeMode = next
                                themeModeState.value = next
                            },
                            onOpenProfile = { selectTab(Screen.Settings) },
                        )
                    }
                }
                val content: @Composable () -> Unit = {
                    when (val s = screen) {
                        is Screen.Login -> LoginScreen(
                            graph = graph,
                            onLoggedIn = {
                                loggedIn = true
                                pageStack.value = listOf(Screen.Home)
                            },
                        )
                        is Screen.Home -> HomeScreen(
                            graph = graph,
                            onOpenBook = { id -> navigate(Screen.Detail(id)) },
                            onOpenLibrary = { selectTab(Screen.Library) },
                        )
                        is Screen.Library -> LibraryScreen(
                            graph = graph,
                            onOpenBook = { id -> navigate(Screen.Detail(id)) },
                        )
                        is Screen.Search -> SearchScreen(
                            graph = graph,
                            onOpenBook = { id -> navigate(Screen.Detail(id)) },
                        )
                        is Screen.Collections -> CollectionsScreen(
                            graph = graph,
                            onOpenCollection = { id -> navigate(Screen.CollectionDetail(id)) },
                        )
                        is Screen.CollectionDetail -> CollectionDetailScreen(
                            graph = graph,
                            collectionId = s.collectionId,
                            onBack = { back() },
                            onOpenBook = { id -> navigate(Screen.Detail(id)) },
                        )
                        is Screen.Detail -> DetailScreen(
                            graph = graph,
                            bookId = s.bookId,
                            onBack = { back() },
                            onOpenPlayer = { navigate(Screen.Player) },
                        )
                        is Screen.Player -> PlayerScreen(
                            graph = graph,
                            onBack = { back() },
                            onBrowseLibrary = { selectTab(Screen.Library) },
                        )
                        is Screen.Settings -> SettingsScreen(
                            graph = graph,
                            themeMode = themeMode,
                            brandIndex = brandIndex,
                            onThemeModeChange = {
                                Prefs.themeMode = it
                                themeModeState.value = it
                            },
                            onBrandIndexChange = {
                                Prefs.brandIndex = it
                                brandState.value = it
                            },
                            onLogout = {
                                loggedIn = false
                                pageStack.value = listOf(Screen.Login)
                            },
                        )
                    }
                }
                val miniPlayer: @Composable () -> Unit = {
                    // 悬浮迷你播放条（全屏播放页不显示）
                    if (activeBookId != null && screen !is Screen.Player && screen !is Screen.Login) {
                        MiniPlayer(graph = graph, onOpenPlayer = { navigate(Screen.Player) })
                    }
                }

                if (landscape) {
                    Row(Modifier.fillMaxSize()) {
                        if (tab != null) {
                            SideNav(
                                current = tab,
                                onHome = { selectTab(Screen.Home) },
                                onLibrary = { selectTab(Screen.Library) },
                                onPlayer = { navigate(Screen.Player) },
                                onSearch = { selectTab(Screen.Search) },
                                onCollections = { selectTab(Screen.Collections) },
                                onSettings = { selectTab(Screen.Settings) },
                            )
                        }
                        Column(Modifier.weight(1f).fillMaxSize()) {
                            topBar()
                            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                            miniPlayer()
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        topBar()
                        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                        miniPlayer()
                        // 底部 6 项导航（仅主界面显示）
                        if (tab != null) {
                            BottomNav(
                                current = tab,
                                onHome = { selectTab(Screen.Home) },
                                onLibrary = { selectTab(Screen.Library) },
                                onPlayer = { navigate(Screen.Player) },
                                onSearch = { selectTab(Screen.Search) },
                                onCollections = { selectTab(Screen.Collections) },
                                onSettings = { selectTab(Screen.Settings) },
                            )
                        }
                    }
                }
            }
        }
    }
}
