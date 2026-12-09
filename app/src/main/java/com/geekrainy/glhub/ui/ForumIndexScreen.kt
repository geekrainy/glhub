package com.geekrainy.glhub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekrainy.glhub.data.Forum
import com.geekrainy.glhub.data.ForumGroup
import com.geekrainy.glhub.vm.ForumIndexVm
import com.geekrainy.glhub.vm.appVm

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumIndexScreen(onOpenForum: (Int) -> Unit) {
    val vm: ForumIndexVm = viewModel(factory = appVm { ForumIndexVm(it) })
    val repo = rememberRepo()
    val subs by repo.subs.collectAsState()
    val ctx = LocalContext.current

    LaunchedEffect(Unit) { vm.ensureLoaded() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("glhub", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "高楼迷论坛 · 摩天大楼 城市建设 商业地产",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { vm.load(true) }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新", modifier = Modifier.size(21.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when {
                vm.groups.isEmpty() && vm.loading -> LoadingBox("正在读取板块列表…")
                vm.groups.isEmpty() && vm.error != null -> ErrorBox(vm.error!!) { vm.load() }
                vm.groups.isEmpty() -> EmptyBox("暂无板块数据", "下拉可刷新")
                else -> PullToRefreshBox(
                    isRefreshing = vm.refreshing,
                    onRefresh = { vm.load(true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 4.dp,
                            bottom = 20.dp + LocalBottomBarSpace.current
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(vm.groups) { group ->
                            GroupCard(
                                group = group,
                                subscribed = { fid -> subs.forums.any { it.fid == fid } },
                                onOpenForum = onOpenForum,
                                onToggleSub = { forum ->
                                    val added = repo.toggleForumSub(forum)
                                    ctx.toast(if (added) "已订阅「${forum.name}」" else "已取消订阅「${forum.name}」")
                                }
                            )
                        }
                        item {
                            Text(
                                "glhub · 内容来自 gaoloumi.cc 手机版页面",
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(
    group: ForumGroup,
    subscribed: (Int) -> Boolean,
    onOpenForum: (Int) -> Unit,
    onToggleSub: (Forum) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    group.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${group.forums.size} 个板块",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            HLine(startIndent = 14.dp)
            group.forums.forEachIndexed { index, forum ->
                ForumRow(
                    forum = forum,
                    isSub = subscribed(forum.fid),
                    onClick = { onOpenForum(forum.fid) },
                    onToggleSub = { onToggleSub(forum) }
                )
                if (index != group.forums.lastIndex) HLine(startIndent = 62.dp)
            }
        }
    }
}

@Composable
private fun ForumRow(forum: Forum, isSub: Boolean, onClick: () -> Unit, onToggleSub: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ForumIcon(forum, 36)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                forum.name,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.size(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("主题 ${forum.threads ?: "-"}", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                Text("  ·  ", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                Text("帖 ${forum.posts ?: "-"}", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                if (!forum.lastPost.isNullOrBlank()) {
                    Text("  ·  ${forum.lastPost}", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline, maxLines = 1)
                }
            }
        }
        IconButton(onClick = onToggleSub) {
            Icon(
                imageVector = if (isSub) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                contentDescription = if (isSub) "取消订阅" else "订阅板块",
                tint = if (isSub) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
