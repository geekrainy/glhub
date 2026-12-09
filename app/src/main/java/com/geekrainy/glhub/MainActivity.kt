package com.geekrainy.glhub

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.geekrainy.glhub.data.ThemePrefs
import com.geekrainy.glhub.ui.ForumIndexScreen
import com.geekrainy.glhub.ui.ForumScreen
import com.geekrainy.glhub.ui.GlhubTheme
import com.geekrainy.glhub.ui.LoginScreen
import com.geekrainy.glhub.ui.ProfileScreen
import com.geekrainy.glhub.ui.SubsScreen
import com.geekrainy.glhub.ui.ThreadScreen
import com.geekrainy.glhub.ui.rememberRepo

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemePrefs.init(this)
        enableEdgeToEdge()
        setContent {
            val mode by ThemePrefs.mode.collectAsState()
            val config = LocalConfiguration.current
            val systemDark = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            GlhubTheme(dark = ThemePrefs.isDark(mode, systemDark)) {
                Surface(color = MaterialTheme.colorScheme.background) { AppRoot() }
            }
        }
    }
}

/**
 * 底栏标签。固定板块的标签用 [glyph]（板块名首字）代替图标，
 * [fid] 非空表示这一项是「固定到底栏的板块」。
 */
private data class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector? = null,
    val activeIcon: ImageVector? = null,
    val glyph: String? = null,
    val fid: Int? = null,
)

@Composable
private fun AppRoot() {
    val nav = rememberNavController()
    val repo = rememberRepo()
    val subs by repo.subs.collectAsState()
    val pinnedIds by repo.pinned.collectAsState()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val routeFid = entry?.arguments?.getInt("fid")

    // 底栏 = 论坛 + 已固定板块 + 收藏 + 我的
    val pinnedForums = pinnedIds.mapNotNull { id -> subs.forums.firstOrNull { it.fid == id } }
    val tabs = buildList {
        add(Tab("index", "论坛", Icons.Outlined.Forum, Icons.Filled.Forum))
        pinnedForums.forEach { f ->
            add(Tab("pin/${f.fid}", f.name, glyph = f.name.take(1), fid = f.fid))
        }
        add(Tab("subs", "收藏", Icons.Outlined.Bookmarks, Icons.Filled.Bookmarks))
        add(Tab("me", "我的", Icons.Outlined.Person, Icons.Filled.Person))
    }

    // 固定板块走同一个参数化路由，避免固定动作改动导航图导致回退到首页
    val showBar = route != null && (
        route == "index" || route == "subs" || route == "me" || route == "pin/{fid}"
        )

    fun isSelected(tab: Tab): Boolean =
        if (tab.fid != null) route == "pin/{fid}" && routeFid == tab.fid else route == tab.route

    // 启动时校验一次登录态，Cookie 过期就自动变成未登录
    LaunchedEffect(Unit) {
        if (repo.login.value != null) {
            repo.setLogin(runCatching { repo.api.checkLogin() }.getOrNull())
        }
    }

    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                    tabs.forEach { tab ->
                        val selected = isSelected(tab)
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.goTab(tab.route) },
                            icon = {
                                val glyph = tab.glyph
                                val icon = if (selected) tab.activeIcon else tab.icon
                                when {
                                    glyph != null -> Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            glyph,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    icon != null -> Icon(icon, contentDescription = tab.label)
                                }
                            },
                            label = {
                                Text(
                                    tab.label,
                                    fontSize = if (tab.fid != null) 10.sp else 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        }
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = "index",
            modifier = Modifier.padding(inner)
        ) {
            composable("index") {
                ForumIndexScreen(onOpenForum = { fid -> nav.navigate("forum/$fid") })
            }
            composable("subs") {
                SubsScreen(
                    onOpenForum = { fid -> nav.navigate("forum/$fid") },
                    onOpenThread = { tid -> nav.navigate("thread/$tid") },
                )
            }
            composable("me") {
                ProfileScreen(
                    onLogin = { nav.navigate("login") },
                    onOpenThread = { tid -> nav.navigate("thread/$tid") },
                    onOpenPinnedForum = { fid -> nav.goTab("pin/$fid") },
                )
            }
            // 固定到底栏的板块：直接作为一级页面，没有返回箭头
            composable(
                route = "pin/{fid}",
                arguments = listOf(navArgument("fid") { type = NavType.IntType })
            ) { back ->
                val fid = back.arguments?.getInt("fid") ?: 0
                val forums = repo.subs.collectAsState().value.forums
                ForumScreen(
                    fid = fid,
                    pinned = true,
                    initialName = forums.firstOrNull { it.fid == fid }?.name.orEmpty(),
                    onBack = {},
                    onOpenThread = { tid -> nav.navigate("thread/$tid") },
                    onOpenForum = { f -> nav.navigate("forum/$f") },
                )
            }
            composable(
                route = "forum/{fid}",
                arguments = listOf(navArgument("fid") { type = NavType.IntType })
            ) { back ->
                val fid = back.arguments?.getInt("fid") ?: 0
                ForumScreen(
                    fid = fid,
                    onBack = { nav.popBackStack() },
                    onOpenThread = { tid -> nav.navigate("thread/$tid") },
                    onOpenForum = { f -> nav.navigate("forum/$f") },
                )
            }
            composable(
                route = "thread/{tid}",
                arguments = listOf(navArgument("tid") { type = NavType.LongType })
            ) { back ->
                val tid = back.arguments?.getLong("tid") ?: 0L
                ThreadScreen(
                    tid = tid,
                    onBack = { nav.popBackStack() },
                    onLogin = { nav.navigate("login") },
                )
            }
            composable("login") {
                LoginScreen(onBack = { nav.popBackStack() }, onSuccess = { nav.popBackStack() })
            }
        }
    }
}

private fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
