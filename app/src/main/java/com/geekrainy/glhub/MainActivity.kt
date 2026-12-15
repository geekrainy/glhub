package com.geekrainy.glhub

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableSharedFlow
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.geekrainy.glhub.data.ReleaseInfo
import com.geekrainy.glhub.data.Store
import com.geekrainy.glhub.data.ThemePrefs
import com.geekrainy.glhub.ui.ForumIndexScreen
import com.geekrainy.glhub.ui.ForumScreen
import com.geekrainy.glhub.ui.GlhubTheme
import com.geekrainy.glhub.ui.LoginScreen
import com.geekrainy.glhub.ui.ProfileScreen
import com.geekrainy.glhub.ui.SubsScreen
import com.geekrainy.glhub.ui.ThreadScreen
import com.geekrainy.glhub.ui.LocalBottomBarSpace
import com.geekrainy.glhub.ui.openUrl
import com.geekrainy.glhub.ui.rememberRepo
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemePrefs.init(this)
        enableEdgeToEdge()
        setContent {
            val mode by ThemePrefs.mode.collectAsState()
            val accent by ThemePrefs.accent.collectAsState()
            val config = LocalConfiguration.current
            val systemDark = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            GlhubTheme(dark = ThemePrefs.isDark(mode, systemDark), accentArgb = accent) {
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
    // 底栏模糊的捕获源：贴在 NavHost 上，底栏从这个状态里取「背后」的内容做模糊
    val hazeState = rememberHazeState()
    // 固定板块的 ViewModel 挂在 Activity 上：底栏切换会把它的导航条目弹掉重建，
    // 挂在条目上就会连数据一起丢（切回来又重新请求、滚动位置也回顶）。
    val activityOwner = LocalViewModelStoreOwner.current
    val pinnedForums by repo.pinned.collectAsState()
    // 导航图的起点固定为「论坛」：goTab 依赖 popUpTo(startDestinationId) 保留它。
    // 有固定板块时，在启动副作用里跳到 pin/$fid，但把「论坛」留在栈底。
    // 带实参的 "pin/123" 不能作为 startDestination（Navigation 按 "pin/{fid}" 匹配），
    // 所以只能这样跳。只跳一次：运行中取消/新增固定板块不顶走当前页面。
    // 重复点击「论坛 / 固定板块」时触发滚动到顶 + 刷新。用 SharedFlow 发一次性事件：
    // 页面重建后重新 collect 不会收到过去发出的事件，避免切回 Tab 时误刷新。
    val indexRefresh = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val pinRefresh = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val routeFid = entry?.arguments?.getInt("fid")

    val update by repo.update.collectAsState()
    val ctx = LocalContext.current
    var updateDialog by remember { mutableStateOf(false) }
    // 同一个版本在本次运行里只自动弹一次
    var autoShownFor by remember { mutableStateOf<String?>(null) }

    // 底栏 = 已固定板块（最多一个，排首位）+ 论坛 + 收藏 + 我的
    // 固定记录自带板块名，不再依赖订阅列表——取消订阅后底栏这一项仍然在
    val tabs = buildList {
        pinnedForums.take(Store.MAX_PINNED).forEach { f ->
            add(Tab("pin/${f.fid}", f.name.ifBlank { "板块" }, glyph = f.name.take(1).takeIf { it.isNotBlank() }, fid = f.fid))
        }
        add(Tab("index", "论坛", Icons.Outlined.Forum, Icons.Filled.Forum))
        add(Tab("subs", "收藏", Icons.Outlined.Bookmarks, Icons.Filled.Bookmarks))
        add(Tab("me", "我的", Icons.Outlined.Person, Icons.Filled.Person))
    }

    // 固定板块走同一个参数化路由，避免固定动作改动导航图导致回退到首页
    val showBar = route != null && (
        route == "index" || route == "subs" || route == "me" || route == "pin/{fid}"
        )

    fun isSelected(tab: Tab): Boolean =
        if (tab.fid != null) route == "pin/{fid}" && routeFid == tab.fid else route == tab.route

    // 启动时跳到固定板块（有 pin 时），只执行一次。
    // 关键在于**顺带把「论坛」从返回栈里弹掉**（popUpTo 起点页 inclusive）：
    // 固定板块就此成为栈底、也是这个 App 的首页，按返回键自然退出 App。
    // 如果让它压在「论坛」上面（普通 navigate），返回会先把论坛导航露出来，得按两次才退得出去。
    // 之后用户切到别的标签时，goTab 会再把「论坛」补回栈底（见 goTab 注释）。
    LaunchedEffect(Unit) {
        pinnedForums.firstOrNull()?.let { forum ->
            nav.navigate("pin/${forum.fid}") {
                popUpTo(nav.graph.startDestinationId) { inclusive = true }
                launchSingleTop = true
                restoreState = false
            }
        }
    }

    // 启动时校验一次登录态（有 Cookie 就按 Cookie 的实际结果恢复，过期才退回未登录），顺带静默检查更新
    LaunchedEffect(Unit) {
        if (repo.login.value != null || repo.hasSessionCookies()) repo.refreshLogin()
        repo.checkUpdate()
    }

    // 发现新版本就弹窗（自动检查与手动检查共用）
    LaunchedEffect(update) {
        val found = update as? UpdateState.Found ?: return@LaunchedEffect
        if (autoShownFor != found.info.version) {
            autoShownFor = found.info.version
            updateDialog = true
        }
    }

    Scaffold(
        bottomBar = {
            if (showBar) {
                HazeBottomBar(hazeState) {
                    val selectedIndex = tabs.indexOfFirst { isSelected(it) }
                    GlhubNavBar(
                        tabs = tabs,
                        selectedIndex = selectedIndex,
                        onSelect = { index ->
                            val tab = tabs[index]
                            if (index != selectedIndex) {
                                nav.goTab(tab.route)
                            } else if (tab.fid != null) {
                                // 重复点固定板块：当前内容滚到顶并刷新
                                pinRefresh.tryEmit(Unit)
                            } else if (tab.route == "index") {
                                // 重复点论坛：同样滚到顶并刷新
                                indexRefresh.tryEmit(Unit)
                            }
                            // 收藏 / 我的重复点击仍什么都不做
                        },
                    )
                }
            }
        }
    ) { inner ->
        // 顶部一律不让出空间：各页的顶栏是浮在内容之上的半透明模糊层，内容从状态栏下方开始滚，
        // 顶栏高度由各页通过 LocalTopBarSpace 传给列表做留白。
        // 底部：有底栏时内容滚到底栏下面（底栏高度走 LocalBottomBarSpace），没有底栏的页面只让出系统手势条。
        val navModifier = if (showBar) Modifier else Modifier.padding(bottom = inner.calculateBottomPadding())

        CompositionLocalProvider(
            LocalBottomBarSpace provides if (showBar) inner.calculateBottomPadding() else 0.dp
        ) {
            NavHost(
                navController = nav,
                startDestination = "index",
                modifier = navModifier.hazeSource(hazeState),
                // 页面切换统一淡入淡出。sizeTransform 显式关掉：
                // 默认的尺寸动画会把新页面从左上角一点点「长」出来，观感很怪
                enterTransition = { fadeIn(tween(220)) },
                exitTransition = { fadeOut(tween(180)) },
                popEnterTransition = { fadeIn(tween(220)) },
                popExitTransition = { fadeOut(tween(180)) },
                sizeTransform = { null },
            ) {
            composable("index") {
                ForumIndexScreen(
                    onOpenForum = { fid -> nav.navigate("forum/$fid") },
                    refresh = indexRefresh,
                )
            }
            composable("subs") {
                SubsScreen(
                    onOpenForum = { fid -> nav.navigate("forum/$fid") },
                    onOpenThread = { tid -> nav.openThread(tid) },
                )
            }
            composable("me") {
                ProfileScreen(
                    onLogin = { nav.navigate("login") },
                    onOpenThread = { tid -> nav.openThread(tid) },
                    onOpenPinnedForum = { fid -> nav.goTab("pin/$fid") },
                    onCheckUpdate = { repo.checkUpdate(force = true) },
                )
            }
            // 固定到底栏的板块：直接作为一级页面，没有返回箭头
            composable(
                route = "pin/{fid}",
                arguments = listOf(navArgument("fid") { type = NavType.IntType })
            ) { back ->
                val fid = back.arguments?.getInt("fid") ?: 0
                ForumScreen(
                    fid = fid,
                    pinned = true,
                    initialName = pinnedForums.firstOrNull { it.fid == fid }?.name.orEmpty(),
                    vmOwner = activityOwner,
                    refresh = pinRefresh,
                    onBack = { nav.popBackStack() },
                    onOpenThread = { tid -> nav.openThread(tid) },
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
                    onOpenThread = { tid -> nav.openThread(tid) },
                    onOpenForum = { f -> nav.navigate("forum/$f") },
                )
            }
            composable(
                route = "thread/{tid}?page={page}",
                arguments = listOf(
                    navArgument("tid") { type = NavType.LongType },
                    navArgument("page") { type = NavType.IntType; defaultValue = 1 },
                )
            ) { back ->
                val tid = back.arguments?.getLong("tid") ?: 0L
                val page = back.arguments?.getInt("page") ?: 1
                ThreadScreen(
                    tid = tid,
                    initialPage = page,
                    onBack = { nav.popBackStack() },
                    onLogin = { nav.navigate("login") },
                    onOpenThread = { targetTid, targetPage -> nav.openThread(targetTid, targetPage) },
                )
            }
            composable("login") {
                LoginScreen(onBack = { nav.popBackStack() }, onSuccess = { nav.popBackStack() })
            }
            }
        }
    }

    val foundInfo = (update as? UpdateState.Found)?.info
    if (updateDialog && foundInfo != null) {
        UpdateDialog(
            info = foundInfo,
            onDownload = {
                updateDialog = false
                ctx.openUrl(foundInfo.apkUrl ?: foundInfo.pageUrl)
            },
            onLater = { updateDialog = false },
            onIgnore = {
                repo.ignoreUpdate(foundInfo.version)
                updateDialog = false
            },
        )
    }
}

/**
 * 沉浸式底栏：内容从底栏下方穿过，底栏由三层叠起来——
 * 1. 模糊层：把背后的列表内容做高斯模糊（haze，Android 12+ 用 RenderEffect）；
 * 2. 渐变层：从透明渐变到表面色，做出「由虚到实」的过渡并保证图标可读；
 * 3. 图标层：透明底的 [GlhubNavBar]（指示器左右滑动）。
 *
 * 注意：不要用 haze 的 mask 参数做渐变——带 mask 时它会退回不带模糊的降级实现，
 * 所以渐变交给上面独立的渐变层做。
 */
@Composable
private fun HazeBottomBar(
    hazeState: HazeState,
    content: @Composable () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .matchParentSize()
                .hazeEffect(hazeState) {
                    blurEnabled = true
                    style = HazeStyle(
                        backgroundColor = surface.copy(alpha = 0.42f),
                        tints = listOf(HazeTint(surface.copy(alpha = 0.32f))),
                        blurRadius = 26.dp,
                        noiseFactor = 0.02f,
                    )
                }
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to surface.copy(alpha = 0.45f),
                        0.78f to surface.copy(alpha = 0.85f),
                        1f to surface,
                    )
                )
        )
        content()
    }
}

/** 底栏几何与 Material3 的 NavigationBar 保持一致：80dp 高、64×32 的指示器、图标 24dp */
private val NavBarHeight = 80.dp
private val NavIndicatorWidth = 64.dp
private val NavIndicatorHeight = 32.dp
private val NavIndicatorTop = 12.dp
private val NavIndicatorToLabel = 4.dp

/**
 * 底栏标签栏。
 *
 * 高亮指示器只有**一个**，画在所有标签的下面：切换标签时它在两个槽位之间左右滑动，
 * 而不是 Material3 默认的「旧指示器原地淡出、新指示器原地展开」。
 * 图标与文字颜色跟着选中态做颜色过渡。
 */
@Composable
private fun GlhubNavBar(
    tabs: List<Tab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val density = LocalDensity.current
    var barWidth by remember { mutableIntStateOf(0) }
    val indicatorWidthPx = with(density) { NavIndicatorWidth.roundToPx() }
    val indicatorTopPx = with(density) { NavIndicatorTop.roundToPx() }
    val count = tabs.size

    // 每个标签等宽，指示器按「选中项的槽位 + 居中偏移」算 x。
    // 用 spring 而不是 tween：水滴挤压需要切换瞬间起速快、末尾带一点回弹。
    val targetX = if (barWidth > 0 && count > 0) {
        val slot = barWidth.toFloat() / count
        slot * selectedIndex.coerceAtLeast(0) + (slot - indicatorWidthPx) / 2f
    } else 0f
    var lastIndex by remember { mutableIntStateOf(selectedIndex) }
    var direction by remember { mutableIntStateOf(0) } // 1 向右，-1 向左
    if (selectedIndex != lastIndex) {
        direction = if (selectedIndex > lastIndex) 1 else -1
        lastIndex = selectedIndex
    }
    // 挤压量 0..1：切换时瞬间拉满，再用弹性动画衰减回 0。
    // 平移过程中 scaleX>1、scaleY<1，像水滴被拖过去；到终点弹回圆形。
    val squeeze = remember { Animatable(0f) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0 || direction == 0) return@LaunchedEffect
        squeeze.snapTo(0.92f)
        squeeze.animateTo(
            0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow,
            ),
        )
    }
    val squash = squeeze.value
    val stretch = 1f + 0.5f * squash

    Box(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
    ) {
        if (barWidth > 0 && selectedIndex >= 0) {
            val indicatorX by animateFloatAsState(
                targetValue = targetX,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "nav-indicator-x",
            )
            Box(
                Modifier
                    .offset { IntOffset(indicatorX.roundToInt(), indicatorTopPx) }
                    .size(NavIndicatorWidth, NavIndicatorHeight)
                    .graphicsLayer {
                        // 以移动方向为后端拉长：向右走时从左边拉伸（让右边缘先到），反之亦然
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                            if (direction >= 0) 0f else 1f, 0.5f
                        )
                        scaleX = stretch
                        // 垂直方向反向压缩，面积近似守恒
                        scaleY = 1f - 0.30f * squash
                    }
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(NavBarHeight)
                .onSizeChanged { barWidth = it.width }
        ) {
            tabs.forEachIndexed { index, tab ->
                GlhubNavItem(
                    tab = tab,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun GlhubNavItem(
    tab: Tab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "nav-icon",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "nav-label",
    )
    val glyphBg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(200),
        label = "nav-glyph",
    )
    val glyphFg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "nav-glyph-fg",
    )

    Column(
        modifier = modifier.selectable(
            selected = selected,
            onClick = onClick,
            role = Role.Tab,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(NavIndicatorTop))
        // 这一格与指示器同尺寸，图标居中，指示器滑动时正好垫在图标下面
        Box(
            Modifier.size(NavIndicatorWidth, NavIndicatorHeight),
            contentAlignment = Alignment.Center
        ) {
            val glyph = tab.glyph
            val icon = if (selected) tab.activeIcon else tab.icon
            when {
                glyph != null -> Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(glyphBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(glyph, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = glyphFg)
                }
                icon != null -> Icon(
                    icon,
                    contentDescription = tab.label,
                    tint = iconColor,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.height(NavIndicatorToLabel))
        Text(
            tab.label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UpdateDialog(
    info: ReleaseInfo,
    onDownload: () -> Unit,
    onLater: () -> Unit,
    onIgnore: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        icon = { Icon(Icons.Outlined.NewReleases, contentDescription = null) },
        title = {
            Column {
                Text("发现新版本 ${info.version}", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (info.title.isNotBlank() && info.title != info.tag) {
                    Text(
                        info.title,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    if (info.notes.isBlank()) "本次更新包含若干改进与修复。" else info.shortNotes(),
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                if (info.apkSize > 0) {
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "安装包 ${formatSize(info.apkSize)}" +
                            if (info.apkArch.isNotBlank()) " · ${info.apkArch} 版" else "",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    "将打开浏览器下载 APK，下载后覆盖安装即可，登录态与收藏不会丢失。",
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload) { Text("去下载") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onIgnore) { Text("忽略此版本", fontSize = 12.sp) }
                TextButton(onClick = onLater) { Text("稍后", fontSize = 12.sp) }
            }
        },
    )
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

/**
 * 切换底栏标签。
 *
 * 这里**故意不保存也不恢复页面状态**（`saveState` / `restoreState` 都关掉）。
 * 原因：NavController 把 `popUpTo(saveState = true)` 弹出的条目按「popUpTo 的目标 id」存起来，
 * 而 `restoreState` 是按「要跳转到的目标 id」去取——我们的 popUpTo 目标就是起始页「论坛」，
 * 于是点「论坛」时它会把上一次弹出的那条栈整段恢复回来：
 * 表现为点「论坛」没反应（停在固定板块），或者恢复出一个 ViewModel 已被清空的条目，切过去一片空白；
 * 固定板块还会因此带上旧的 fid 参数（点 A 显示 B）。
 *
 * 现在每次切换都是：弹回起始页 + 跳到目标路由。
 * - 起始页「论坛」的条目从来没有被弹出过，ViewModel 和滚动位置都还在，切回去是秒回、不重新请求；
 * - 固定板块 / 收藏 / 我的 每次都是全新条目，参数一定正确，固定板块按设计每次重新加载。
 */
private fun NavHostController.goTab(route: String) {
    // 启动就直接落在固定板块时，「论坛」被弹掉了（这样返回键才直接退出 App），
    // 栈底变成了固定板块。此时任何一次标签切换都先把栈重置成「论坛」在底：
    // 否则点「论坛」只是压在固定板块之上，返回又回到固定板块，越切越深。
    val bottomRoute = currentBackStack.value.firstOrNull()?.destination?.route
    if (bottomRoute != "index") {
        navigate("index") {
            popUpTo(graph.id) { inclusive = true }
            launchSingleTop = true
            restoreState = false
        }
        if (route == "index") return
    }
    navigate(route) {
        popUpTo(graph.startDestinationId)
        launchSingleTop = true
        restoreState = false
    }
}

/**
 * 打开帖子页。页码缺省写进 route，正文里的站内链接才能落到指定页；
 * 从列表/收藏进来的普通入口一律第 1 页，仍是一次普通的 push，返回键自然回到来源页。
 */
private fun NavHostController.openThread(tid: Long, page: Int = 1) {
    navigate("thread/$tid?page=${page.coerceAtLeast(1)}")
}
