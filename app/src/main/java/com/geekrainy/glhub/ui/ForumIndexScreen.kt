package com.geekrainy.glhub.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import kotlinx.coroutines.flow.Flow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.material3.Text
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
fun ForumIndexScreen(
    onOpenForum: (Int) -> Unit,
    /** 重复点击「论坛」Tab 时收到的一次性事件：滚到顶并刷新 */
    refresh: Flow<Unit> = kotlinx.coroutines.flow.emptyFlow(),
) {
    val vm: ForumIndexVm = viewModel(factory = appVm { ForumIndexVm(it) })
    val repo = rememberRepo()
    val subs by repo.subs.collectAsState()
    val ctx = LocalContext.current

    LaunchedEffect(Unit) { vm.ensureLoaded() }
    LaunchedEffect(refresh) {
        refresh.collect {
            runCatching { vm.listState.animateScrollToItem(0) }
            vm.load(true)
        }
    }

    GlhubScaffold(
        title = "GLHub",
        subtitle = "高楼迷论坛 · 摩天大楼 城市建设 商业地产",
        actions = {
            IconButton(onClick = { vm.load(true) }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "刷新", modifier = Modifier.size(21.dp))
            }
        }
    ) {
        val top = LocalTopBarSpace.current
        val bottom = LocalBottomBarSpace.current
        Box(Modifier.fillMaxSize()) {
            when {
                vm.groups.isEmpty() && vm.loading ->
                    Column(Modifier.fillMaxSize().padding(top = top)) { LoadingBox("正在读取板块列表…") }

                vm.groups.isEmpty() && vm.error != null ->
                    Column(Modifier.fillMaxSize().padding(top = top)) { ErrorBox(vm.error!!) { vm.load() } }

                vm.groups.isEmpty() ->
                    Column(Modifier.fillMaxSize().padding(top = top)) {
                        EmptyBox("暂无板块数据", "可以刷新试试")
                    }

                else -> GlhubPullToRefresh(
                    isRefreshing = vm.refreshing,
                    onRefresh = { vm.load(true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        state = vm.listState,
                        contentPadding = PaddingValues(
                            start = GlhubSpace.page,
                            end = GlhubSpace.page,
                            top = top,
                            bottom = 20.dp + bottom
                        ),
                        verticalArrangement = Arrangement.spacedBy(GlhubSpace.gap)
                    ) {
                        items(vm.groups, key = { it.name }, contentType = { "group" }) { group ->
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
                                "GLHub · 内容来自 gaoloumi.cc 手机版页面",
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                fontSize = GlhubText.tag,
                                color = metaColor(),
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
    GlhubCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.56f),
                    MaterialTheme.colorScheme.surface
                )))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                group.name,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = GlhubText.title,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "${group.forums.size} 个板块",
                fontSize = GlhubText.tag,
                color = metaColor()
            )
        }
        group.forums.forEachIndexed { index, forum ->
            ForumRow(
                forum = forum,
                isSub = subscribed(forum.fid),
                onClick = { onOpenForum(forum.fid) },
                onToggleSub = { onToggleSub(forum) }
            )
            if (index != group.forums.lastIndex) HLine(startIndent = 66.dp)
        }
    }
}

@Composable
private fun ForumRow(forum: Forum, isSub: Boolean, onClick: () -> Unit, onToggleSub: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 4.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ForumIcon(forum, 40)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    forum.name,
                    fontSize = GlhubText.title,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!forum.newCount.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Tag("新 ${forum.newCount}", MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.size(3.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val topics = forum.threads ?: "-"
                val posts = forum.posts ?: "-"
                val stats = "主题 $topics · 帖 $posts"
                val measurer = rememberTextMeasurer()
                val style = LocalTextStyle.current.copy(fontSize = GlhubText.meta, lineHeight = 17.sp)
                fun fits(text: String) = measurer.measure(text, style, softWrap = false).size.width <= constraints.maxWidth
                val label = when {
                    !fits(stats) -> "主题$topics·帖$posts"
                    forum.lastPost.isNullOrBlank() || !fits("$stats · 00:00") -> stats
                    else -> "$stats · ${forum.lastPost}"
                }
                Text(
                    label,
                    style = style,
                    color = metaColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onToggleSub) {
            Icon(
                imageVector = if (isSub) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                contentDescription = if (isSub) "取消订阅" else "订阅板块",
                tint = if (isSub) MaterialTheme.colorScheme.secondary else metaColor(),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
