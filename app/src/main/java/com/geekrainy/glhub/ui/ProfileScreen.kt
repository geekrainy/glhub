package com.geekrainy.glhub.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekrainy.glhub.UpdateState
import com.geekrainy.glhub.data.ThemePrefs
import com.geekrainy.glhub.vm.ProfileVm
import com.geekrainy.glhub.vm.appVm

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    val pinnedForums by repo.pinned.collectAsState()
    val update by repo.update.collectAsState()
    val ctx = LocalContext.current
    val mode by ThemePrefs.mode.collectAsState()
    val accent by ThemePrefs.accent.collectAsState()
    var autoUpdate by remember { mutableStateOf(repo.store.autoUpdateCheck) }

    var history by remember { mutableStateOf(repo.history()) }
    val versionName = remember(ctx) {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    LaunchedEffect(login) {
        if (login != null) vm.loadStats()
        history = repo.history()
    }

    GlhubScaffold(
        title = "我的",
        subtitle = "GLHub · 高楼迷非官方客户端"
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = GlhubSpace.page,
                end = GlhubSpace.page,
                top = LocalTopBarSpace.current,
                bottom = 20.dp + LocalBottomBarSpace.current
            ),
            verticalArrangement = Arrangement.spacedBy(GlhubSpace.gap)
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
                    GlhubCard {
                        SectionTitle("账号信息")
                        Spacer(Modifier.height(8.dp))
                        vm.stats.take(8).forEach { (k, v) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(k, fontSize = GlhubText.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.weight(1f))
                                Text(v, fontSize = GlhubText.meta, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }

            item {
                GlhubCard {
                    SectionTitle("外观")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "深浅模式",
                        fontSize = GlhubText.tag,
                        color = metaColor()
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePrefs.Mode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { ThemePrefs.set(m) },
                                label = { Text(m.label, fontSize = GlhubText.meta) },
                                leadingIcon = if (mode == m) {
                                    {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                } else null,
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = null
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "高亮色",
                        fontSize = GlhubText.tag,
                        color = metaColor()
                    )
                    Spacer(Modifier.height(6.dp))
                    // 色板单行：默认 + 几个代表性 App 品牌色。选中项用白色环形标记。
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccentSwatch(
                            color = Color(0xFF12628F),
                            selected = accent == null,
                            label = "默认",
                            onClick = { ThemePrefs.setAccent(null) }
                        )
                        AccentPresets.colors.forEach { c ->
                            AccentSwatch(
                                color = Color(c.argb),
                                selected = accent == c.argb,
                                label = c.name,
                                onClick = { ThemePrefs.setAccent(c.argb) }
                            )
                        }
                    }
                }
            }

            if (pinnedForums.isNotEmpty()) {
                item {
                    GlhubCard {
                        SectionTitle("底栏板块") {
                            Text(
                                "底栏首位 · 仅 1 个",
                                fontSize = GlhubText.tag,
                                color = metaColor()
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
                                ForumIcon(forum, 28)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    forum.name,
                                    fontSize = GlhubText.secondary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = {
                                        repo.togglePin(forum)
                                        ctx.toast("已从底栏移除")
                                    },
                                    modifier = Modifier.size(32.dp)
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

            item {
                GlhubCard {
                    SectionTitle("最近浏览") {
                        if (history.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clickable(role = Role.Button) {
                                        repo.clearHistory()
                                        history = emptyList()
                                    },
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text("清空", fontSize = GlhubText.meta, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (history.isEmpty()) {
                        Text(
                            "还没有浏览记录",
                            fontSize = GlhubText.meta,
                            color = metaColor(),
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    } else {
                        history.take(com.geekrainy.glhub.data.Store.MAX_HISTORY).forEach { t ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenThread(t.tid) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    t.title,
                                    fontSize = GlhubText.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = metaColor(),
                                    modifier = Modifier.padding(start = 8.dp).size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                GlhubCard {
                    SectionTitle("关于")
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().clickable { ctx.openUrl("https://gaoloumi.cc/") }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("访问高楼迷网站", fontSize = GlhubText.secondary, modifier = Modifier.weight(1f))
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
                    Spacer(Modifier.height(4.dp))
                    val checking = update is UpdateState.Checking
                    val found = update as? UpdateState.Found
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !checking) { onCheckUpdate() }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("检查更新", fontSize = GlhubText.secondary)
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
                                fontSize = GlhubText.tag,
                                color = if (found != null) MaterialTheme.colorScheme.primary
                                else metaColor()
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
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("自动检查更新", fontSize = GlhubText.secondary)
                            Text(
                                "启动时静默检查，6 小时内最多一次",
                                fontSize = GlhubText.tag,
                                color = metaColor()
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
                    Spacer(Modifier.height(6.dp))
                    Text(
                        (if (versionName.isBlank()) "" else "版本 $versionName · ") +
                            "glhub · 非官方客户端\n内容版权归高楼迷论坛及原作者所有，本客户端仅做浏览与互动；使用前请阅读免责声明。",
                        fontSize = GlhubText.tag,
                        lineHeight = 17.sp,
                        color = metaColor()
                    )
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

}

/**
 * 单个主题色圆点。选中时用一个白色圆环套在色点外圈（与色点之间留一圈卡片底色），
 * 未选中时只有纯色点。
 */
@Composable
private fun AccentSwatch(
    color: Color,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(44.dp)
            .semantics { contentDescription = label }
    ) {
        Box(
            Modifier
                .size(if (selected) 40.dp else 32.dp)
                .clip(CircleShape)
                // 外描边衬托白色环，否则白环落在白卡片上看不出来
                .then(
                    if (selected) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    else Modifier
                )
                .padding(if (selected) 3.dp else 0.dp)
                .clip(CircleShape)
                .background(if (selected) Color.White else Color.Transparent)
                .padding(if (selected) 2.5.dp else 0.dp)
                .clip(CircleShape)
                .background(color)
        )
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
    // 账号卡片用同色系斜向渐变 + 轻阴影，比一块纯色更立体，也不会压住文字对比度
    val base = MaterialTheme.colorScheme.primaryContainer
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .shadow(3.dp, shape)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(base, lerp(base, MaterialTheme.colorScheme.surface, 0.55f))
                )
            )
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (loggedIn) "UID $uid · 已登录" else "登录后可回帖、同步收藏",
                    fontSize = GlhubText.meta,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                )
            }
            Spacer(Modifier.width(8.dp))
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
                Button(onClick = onLogin, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), shape = RoundedCornerShape(10.dp)) {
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
        Modifier.fillMaxWidth().clickable { ctx.openUrl(url) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = GlhubText.secondary, modifier = Modifier.weight(1f))
        Icon(
            Icons.Outlined.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(17.dp)
        )
    }
}
