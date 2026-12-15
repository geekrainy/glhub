package com.geekrainy.glhub.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.geekrainy.glhub.data.Store
import com.geekrainy.glhub.vm.SubsVm

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SubsScreen(onOpenForum: (Int) -> Unit, onOpenThread: (Long) -> Unit) {
    val repo = rememberRepo()
    // 滚动位置与当前标签放在 ViewModel 里：从帖子详情返回时本页会重新创建，remember 的状态都会丢
    val vm: SubsVm = viewModel()
    val listState = vm.listState
    val tab = vm.tab
    val subs by repo.subs.collectAsState()
    val pinned by repo.pinned.collectAsState()
    val ctx = LocalContext.current

    GlhubScaffold(
        title = "我的收藏",
        subtitle = "${subs.forums.size} 个板块 · ${subs.threads.size} 篇帖子"
    ) {
        val top = LocalTopBarSpace.current
        val bottom = LocalBottomBarSpace.current
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = GlhubSpace.page,
                end = GlhubSpace.page,
                top = top,
                bottom = 20.dp + bottom
            ),
            verticalArrangement = Arrangement.spacedBy(GlhubSpace.gap)
        ) {
            // 标签栏吸顶：列表往上滚时它停在顶栏下面，顶栏则把它模糊成一层底色
            stickyHeader {
                TabRow(
                    selectedTabIndex = tab,
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    Tab(
                        selected = tab == 0,
                        onClick = { vm.tab = 0 },
                        text = {
                            Text(
                                "板块订阅",
                                fontSize = GlhubText.secondary,
                                fontWeight = if (tab == 0) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    )
                    Tab(
                        selected = tab == 1,
                        onClick = { vm.tab = 1 },
                        text = {
                            Text(
                                "帖子收藏",
                                fontSize = GlhubText.secondary,
                                fontWeight = if (tab == 1) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    )
                }
            }

            if (tab == 0) {
                if (subs.forums.isEmpty()) {
                    item {
                        EmptyBox("还没有订阅板块", "在论坛首页点击板块右侧的书签图标即可订阅")
                    }
                } else {
                    item {
                        Text(
                            "底栏只留 ${Store.MAX_PINNED} 个固定板块并排在首位：点图钉固定，再点别的板块就会替换掉它。" +
                                "固定和订阅互不影响，取消订阅不会把底栏的固定一起取消",
                            fontSize = GlhubText.tag,
                            lineHeight = 17.sp,
                            color = metaColor(),
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                    items(subs.forums, key = { it.fid }, contentType = { "forum" }) { forum ->
                        val isPinned = pinned.any { it.fid == forum.fid }
                        GlhubCard(
                            onClick = { onOpenForum(forum.fid) },
                            contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ForumIcon(forum, 36)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    forum.name,
                                    fontSize = GlhubText.title,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(onClick = {
                                    if (!isPinned && pinned.size >= Store.MAX_PINNED) {
                                        ctx.toast("底栏最多固定 ${Store.MAX_PINNED} 个板块")
                                    } else {
                                        val now = repo.togglePin(forum)
                                        ctx.toast(if (now) "已固定到底栏首位" else "已从底栏移除")
                                    }
                                }) {
                                    Icon(
                                        if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = if (isPinned) "取消固定" else "固定到底栏",
                                        tint = if (isPinned) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(onClick = {
                                    repo.toggleForumSub(forum)
                                    ctx.toast("已取消订阅")
                                }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "取消订阅",
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                if (subs.threads.isEmpty()) {
                    item {
                        EmptyBox("还没有收藏帖子", "在帖子右上角点击书签图标即可收藏")
                    }
                } else {
                    items(subs.threads, key = { it.tid }, contentType = { "thread" }) { thread ->
                        GlhubCard(
                            onClick = { onOpenThread(thread.tid) },
                            contentPadding = PaddingValues(start = 14.dp, end = 4.dp, top = 11.dp, bottom = 11.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        thread.title,
                                        fontSize = GlhubText.title,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 24.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.size(5.dp))
                                    Text(
                                        listOfNotNull(
                                            thread.author ?: "未知作者",
                                            thread.replies?.let { "$it 回复" }
                                        ).joinToString("  ·  "),
                                        fontSize = GlhubText.meta,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = metaColor()
                                    )
                                }
                                IconButton(onClick = {
                                    repo.toggleThreadSub(thread)
                                    ctx.toast("已取消收藏")
                                }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "取消收藏",
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
