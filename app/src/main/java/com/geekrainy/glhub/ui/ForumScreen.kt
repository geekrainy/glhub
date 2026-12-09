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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekrainy.glhub.data.SortMode
import com.geekrainy.glhub.data.Store
import com.geekrainy.glhub.data.ThreadItem
import com.geekrainy.glhub.vm.ForumVm
import com.geekrainy.glhub.vm.appVm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumScreen(
    fid: Int,
    onBack: () -> Unit,
    onOpenThread: (Long) -> Unit,
    onOpenForum: (Int) -> Unit,
    /** true 表示这是底栏里的固定板块（一级页面，不显示返回箭头） */
    pinned: Boolean = false,
    /** 已知的板块名，用于首屏立刻显示标题 */
    initialName: String = "",
) {
    val vm: ForumVm = viewModel(key = "forum-$fid", factory = appVm { ForumVm(it, fid, initialName) })
    val repo = rememberRepo()
    val subs by repo.subs.collectAsState()
    val pinnedIds by repo.pinned.collectAsState()
    val subscribed = subs.forums.any { it.fid == fid }
    val isPinned = pinnedIds.contains(fid)
    val ctx = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(fid) { vm.ensureLoaded() }

    LaunchedEffect(listState, vm.threads.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last ->
                if (last >= vm.threads.size - 3) vm.loadMore()
            }
    }

    // 切换排序/分类后回到列表顶部（只在筛选条件变化时触发，翻页加载时不打扰）
    LaunchedEffect(vm.filter) {
        if (vm.filtered) runCatching { listState.scrollToItem(0) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            vm.name.ifBlank { "板块" },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (vm.crumbs.size > 1) {
                            Text(
                                vm.crumbs.dropLast(1).joinToString(" › ") { it.name },
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (!pinned) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val cur = repo.pinned.value
                        when {
                            !isPinned && cur.size >= Store.MAX_PINNED ->
                                ctx.toast("底栏最多固定 ${Store.MAX_PINNED} 个板块")
                            !subscribed -> {
                                vm.toggleSubscribe()
                                repo.togglePin(fid)
                                ctx.toast("已订阅并固定到底栏")
                            }
                            else -> ctx.toast(
                                if (repo.togglePin(fid)) "已固定到底栏" else "已从底栏移除"
                            )
                        }
                    }) {
                        Icon(
                            if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = "固定到底栏",
                            tint = if (isPinned) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = {
                        val added = vm.toggleSubscribe()
                        ctx.toast(if (added) "已订阅本板块" else "已取消订阅")
                    }) {
                        Icon(
                            if (subscribed) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = "订阅板块",
                            tint = if (subscribed) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(onClick = { vm.load(vm.page, true) }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新", modifier = Modifier.size(21.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            FilterBar(vm = vm, listState = listState, scope = scope, ctx = ctx)
            Box(Modifier.fillMaxSize()) {
                when {
                    vm.threads.isEmpty() && vm.loading -> LoadingBox("正在读取帖子列表…")
                    vm.threads.isEmpty() && vm.error != null -> ErrorBox(vm.error!!) { vm.load(1) }
                    vm.threads.isEmpty() && vm.filtered ->
                        EmptyBox("没有符合筛选的帖子", "换个排序或分类试试")
                    vm.threads.isEmpty() -> EmptyBox("这个板块还没有帖子", "下拉可刷新")
                    else -> PullToRefreshBox(
                        isRefreshing = vm.refreshing,
                        onRefresh = { vm.load(vm.page, true) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 6.dp,
                                // 底栏是沉浸式浮层，留出它的高度，最后一条才能滚上来
                                bottom = 20.dp + LocalBottomBarSpace.current
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (vm.subForums.isNotEmpty()) {
                                item {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(vm.subForums) { sub ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surface,
                                                shape = RoundedCornerShape(20.dp),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier.clickable { onOpenForum(sub.fid) }
                                            ) {
                                                Text(
                                                    sub.name,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            items(vm.threads, key = { it.tid }) { item ->
                                ThreadCard(item) { onOpenThread(item.tid) }
                            }
                            item {
                                Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                    if (vm.loadingMore) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Pager(
                                        current = vm.page,
                                        total = vm.totalPages,
                                        onPrev = {
                                            vm.load(vm.page - 1)
                                            scope.launch { listState.animateScrollToItem(0) }
                                        },
                                        onNext = {
                                            vm.load(vm.page + 1)
                                            scope.launch { listState.animateScrollToItem(0) }
                                        }
                                    )
                                    if (vm.page > 1) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            "当前第 ${vm.page} 页 · 共 ${vm.totalPages} 页",
                                            modifier = Modifier.fillMaxWidth(),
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
        }
    }
}

/**
 * 板块内的浏览工具栏：
 * 排序下拉（新帖/精华帖/热帖/最多回复）、置顶帖显示开关、分类快捷筛选 chips。
 * 设定按板块记住（存在 Store 里），下次进来还是这套。
 */
@Composable
private fun FilterBar(
    vm: ForumVm,
    listState: LazyListState,
    scope: CoroutineScope,
    ctx: android.content.Context,
) {
    var sortMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                AssistChip(
                    onClick = { sortMenu = true },
                    label = {
                        Text(
                            vm.filter.sort.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Sort,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.ArrowDropDown,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    border = null
                )
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    SortMode.entries.forEach { mode ->
                        val active = vm.filter.sort == mode
                        DropdownMenuItem(
                            text = {
                                Text(
                                    mode.label,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            trailingIcon = {
                                if (active) Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                sortMenu = false
                                vm.setSort(mode)
                                scope.launch { runCatching { listState.scrollToItem(0) } }
                            }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropdownMenuItem(
                        text = {
                            Text(
                                "重置浏览设定",
                                fontSize = 13.sp,
                                color = if (vm.filtered) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.outline
                            )
                        },
                        enabled = vm.filtered,
                        onClick = {
                            sortMenu = false
                            vm.resetFilter()
                            scope.launch { runCatching { listState.scrollToItem(0) } }
                        }
                    )
                }
            }

            FilterChip(
                selected = vm.filter.showSticky,
                onClick = {
                    vm.toggleSticky()
                    if (!vm.filter.showSticky && vm.hiddenStickyCount > 0) {
                        ctx.toast("已隐藏 ${vm.hiddenStickyCount} 条置顶帖")
                    } else if (vm.filter.showSticky) {
                        ctx.toast("已显示置顶帖")
                    }
                },
                label = {
                    Text("置顶帖", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                },
                leadingIcon = {
                    Icon(
                        if (vm.filter.showSticky) Icons.Filled.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                shape = RoundedCornerShape(20.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    containerColor = MaterialTheme.colorScheme.surface,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    iconColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = vm.filter.showSticky,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    selectedBorderColor = MaterialTheme.colorScheme.secondaryContainer
                )
            )

            Spacer(Modifier.weight(1f))

            if (vm.filtered) {
                Text(
                    "已筛选",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        if (vm.types.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    CategoryChip(
                        text = "全部分类",
                        selected = vm.filter.typeId == null,
                        onClick = {
                            vm.setType(null)
                            scope.launch { runCatching { listState.scrollToItem(0) } }
                        }
                    )
                }
                items(vm.types, key = { it.typeId }) { type ->
                    CategoryChip(
                        text = type.name,
                        count = type.count,
                        selected = vm.filter.typeId == type.typeId,
                        onClick = {
                            vm.setType(type.typeId)
                            scope.launch { runCatching { listState.scrollToItem(0) } }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(text: String, selected: Boolean, onClick: () -> Unit, count: String? = null) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text, fontSize = 11.5.sp, maxLines = 1)
                if (!count.isNullOrBlank()) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        count,
                        fontSize = 9.5.sp,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.outline
                    )
                }
            }
        },
        shape = RoundedCornerShape(20.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primaryContainer
        )
    )
}

@Composable
private fun ThreadCard(item: ThreadItem, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(horizontal = 13.dp, vertical = 11.dp)) {
            if (item.badges.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 5.dp)) {
                    item.badges.forEach { b ->
                        Tag(
                            b,
                            if (b.contains("置顶")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
            Text(
                item.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 21.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.preview.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    item.preview,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!item.author.isNullOrBlank()) {
                    Text(
                        item.author,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Text("  ·  ", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                }
                if (!item.views.isNullOrBlank()) {
                    Text("${item.views} 浏览", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                    Text("  ·  ", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                }
                Text("${item.replies ?: "0"} 回复", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
