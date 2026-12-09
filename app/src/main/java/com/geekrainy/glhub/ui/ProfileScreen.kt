package com.geekrainy.glhub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekrainy.glhub.UpdateState
import com.geekrainy.glhub.data.Store
import com.geekrainy.glhub.data.ThemePrefs
import com.geekrainy.glhub.vm.ProfileVm
import com.geekrainy.glhub.vm.appVm

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onLogin: () -> Unit,
    onOpenThread: (Long) -> Unit,
    onOpenPinnedForum: (Int) -> Unit = {},
    onCheckUpdate: () -> Unit = {},
) {
    val repo = rememberRepo()
    val vm: ProfileVm = viewModel(factory = appVm { ProfileVm(it) })
    val login by repo.login.collectAsState()
    val subs by repo.subs.collectAsState()
    val pinnedIds by repo.pinned.collectAsState()
    val update by repo.update.collectAsState()
    val ctx = LocalContext.current
    val mode by ThemePrefs.mode.collectAsState()
    var autoUpdate by remember { mutableStateOf(repo.store.autoUpdateCheck) }

    val config = LocalConfiguration.current
    val systemDark = (config.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    var history by remember { mutableStateOf(repo.history()) }
    val versionName = remember(ctx) {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    val pinnedForums = pinnedIds.mapNotNull { id -> subs.forums.firstOrNull { it.fid == id } }

    LaunchedEffect(login) {
        if (login != null) vm.loadStats()
        history = repo.history()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("我的", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "glhub · 高楼迷非官方客户端",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp + LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                AccountCard(
                    loggedIn = login != null,
                    name = login?.username ?: "",
                    uid = login?.uid ?: 0L,
                    avatar = login?.avatar,
                    onLogin = onLogin,
                    onLogout = {
                        vm.logout()
                        ctx.toast("已退出登录")
                    }
                )
            }

            if (login != null && vm.stats.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text("账号信息", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            vm.stats.take(8).forEach { (k, v) ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                    Text(k, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.weight(1f))
                                    Text(v, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("深色模式", fontSize = 14.sp)
                                Text(
                                    when (mode) {
                                        ThemePrefs.Mode.SYSTEM ->
                                            "跟随系统 · ${ThemePrefs.followsSystem(mode, systemDark)}"
                                        ThemePrefs.Mode.LIGHT -> "始终使用浅色界面"
                                        ThemePrefs.Mode.DARK -> "始终使用深色界面"
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePrefs.Mode.entries.forEach { m ->
                                FilterChip(
                                    selected = mode == m,
                                    onClick = { ThemePrefs.set(m) },
                                    label = { Text(m.label, fontSize = 12.sp) },
                                    leadingIcon = if (mode == m) {
                                        {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    } else null,
                                    shape = RoundedCornerShape(20.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = mode == m,
                                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                                        selectedBorderColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (pinnedForums.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("底栏板块", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "最多 ${Store.MAX_PINNED} 个",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            pinnedForums.forEach { forum ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenPinnedForum(forum.fid) }
                                        .padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ForumIcon(forum, 26)
                                    Spacer(Modifier.width(9.dp))
                                    Text(
                                        forum.name,
                                        fontSize = 13.sp,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = {
                                            repo.togglePin(forum.fid)
                                            ctx.toast("已从底栏移除")
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.PushPin,
                                            contentDescription = "从底栏移除",
                                            tint = MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("最近浏览", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            if (history.isNotEmpty()) {
                                TextButton(onClick = {
                                    repo.clearHistory()
                                    history = emptyList()
                                }) { Text("清空", fontSize = 11.sp) }
                            }
                        }
                        if (history.isEmpty()) {
                            Text(
                                "还没有浏览记录",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        } else {
                            history.take(12).forEach { t ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenThread(t.tid) }
                                        .padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        t.title,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "删除",
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("关于", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth().clickable { ctx.openUrl("https://gaoloumi.cc/") }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("访问高楼迷网站", fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Icon(
                                Icons.Outlined.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        AboutLink("免责声明", "https://github.com/geekrainy/glhub/blob/main/DISCLAIMER.md", ctx)
                        AboutLink("开源协议（MIT）", "https://github.com/geekrainy/glhub/blob/main/LICENSE", ctx)
                        AboutLink("项目主页", "https://github.com/geekrainy/glhub", ctx)
                        Spacer(Modifier.height(6.dp))
                        val checking = update is UpdateState.Checking
                        val found = update as? UpdateState.Found
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !checking) { onCheckUpdate() }
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("检查更新", fontSize = 13.sp)
                                Text(
                                    when (val u = update) {
                                        UpdateState.Idle ->
                                            if (versionName.isBlank()) "点击检查" else "当前版本 $versionName"
                                        UpdateState.Checking -> "正在获取最新版本…"
                                        UpdateState.Latest -> "已是最新版本"
                                        UpdateState.NoRelease -> "仓库暂无发布版本"
                                        UpdateState.Ignored -> "已忽略该版本"
                                        is UpdateState.Failed -> "检查失败：${u.message}"
                                        is UpdateState.Found -> "发现新版本 ${u.info.version}"
                                    },
                                    fontSize = 11.sp,
                                    color = if (found != null) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline
                                )
                            }
                            if (checking) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    if (found != null) Icons.Outlined.NewReleases else Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = if (found != null) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("自动检查更新", fontSize = 13.sp)
                                Text(
                                    "启动时静默检查，6 小时内最多一次",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            Switch(
                                checked = autoUpdate,
                                onCheckedChange = {
                                    autoUpdate = it
                                    repo.setAutoUpdateCheck(it)
                                }
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            (if (versionName.isBlank()) "" else "版本 $versionName · ") +
                                "glhub · 非官方客户端\n内容版权归高楼迷论坛及原作者所有，本客户端仅做浏览与互动；使用前请阅读免责声明。",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun AccountCard(
    loggedIn: Boolean,
    name: String,
    uid: Long,
    avatar: String?,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(if (loggedIn) avatar else null, if (loggedIn) name else "游", 46)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (loggedIn) name else "未登录",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (loggedIn) "UID $uid · 已登录" else "登录后可以回帖、看图、收藏同步",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                )
            }
            if (loggedIn) {
                IconButton(onClick = onLogout) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ExitToApp,
                        contentDescription = "退出登录",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Button(onClick = onLogin, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Outlined.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("登录", fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun AboutLink(label: String, url: String, ctx: android.content.Context) {
    Row(
        Modifier.fillMaxWidth().clickable { ctx.openUrl(url) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Icon(
            Icons.Outlined.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(17.dp)
        )
    }
}
