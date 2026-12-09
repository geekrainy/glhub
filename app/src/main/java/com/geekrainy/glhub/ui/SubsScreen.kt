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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geekrainy.glhub.data.Store

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubsScreen(onOpenForum: (Int) -> Unit, onOpenThread: (Long) -> Unit) {
    val repo = rememberRepo()
    val subs by repo.subs.collectAsState()
    val pinnedIds by repo.pinned.collectAsState()
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("我的收藏", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${subs.forums.size} 个板块 · ${subs.threads.size} 篇帖子",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(
                selectedTabIndex = tab,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text("板块订阅", fontSize = 13.sp, fontWeight = if (tab == 0) FontWeight.SemiBold else FontWeight.Normal) }
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text("帖子收藏", fontSize = 13.sp, fontWeight = if (tab == 1) FontWeight.SemiBold else FontWeight.Normal) }
                )
            }

            if (tab == 0) {
                if (subs.forums.isEmpty()) {
                    EmptyBox("还没有订阅板块", "在论坛首页点击板块右侧的书签图标即可订阅")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp + LocalBottomBarSpace.current),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text(
                                "订阅后可点图钉把板块固定到底栏（最多 ${Store.MAX_PINNED} 个），直接从底栏进入该板块",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                            )
                        }
                        items(subs.forums, key = { it.fid }) { forum ->
                            val isPinned = pinnedIds.contains(forum.fid)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isPinned) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenForum(forum.fid) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ForumIcon(forum, 34)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        forum.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(onClick = {
                                        if (!isPinned && pinnedIds.size >= Store.MAX_PINNED) {
                                            ctx.toast("底栏最多固定 ${Store.MAX_PINNED} 个板块")
                                        } else {
                                            val now = repo.togglePin(forum.fid)
                                            ctx.toast(if (now) "已固定到底栏" else "已从底栏移除")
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
                }
            } else {
                if (subs.threads.isEmpty()) {
                    EmptyBox("还没有收藏帖子", "在帖子右上角点击书签图标即可收藏")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp + LocalBottomBarSpace.current),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(subs.threads, key = { it.tid }) { thread ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenThread(thread.tid) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            thread.title,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = 20.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.size(4.dp))
                                        Text(
                                            listOfNotNull(
                                                thread.author ?: "未知作者",
                                                thread.replies?.let { "$it 回复" }
                                            ).joinToString("  ·  "),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.outline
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
}
