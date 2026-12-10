package com.geekrainy.glhub.ui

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
import androidx.compose.material3.Button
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekrainy.glhub.data.SortMode
import com.geekrainy.glhub.data.ThreadItem
import com.geekrainy.glhub.data.seenWithoutNewReplies
import com.geekrainy.glhub.vm.ForumVm
import com.geekrainy.glhub.vm.appVm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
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
    /**
     * ViewModel 挂在哪个 owner 上。
     *
     * 默认挂在导航条目上：条目被弹出时 ViewModel 一起清掉，下次进来重新加载。
     * 固定板块传 Activity 进来——底栏切换会把固定板块的条目弹掉再重建，
     * 挂在 Activity 上才能让列表数据、筛选条件、滚动位置都留着，切回来不重新请求。
     */
    vmOwner: ViewModelStoreOwner? = null,
    /** 重复点击固定板块 Tab 时收到的一次性事件：滚到顶并刷新 */
    refresh: Flow<Unit> = emptyFlow(),
) {
    val owner = vmOwner ?: checkNotNull(LocalViewModelStoreOwner.current)
    val vm: ForumVm = viewModel(
        viewModelStoreOwner = owner,
        key = "forum-$fid",
        factory = appVm { ForumVm(it, fid, initialName) },
    )
    val repo = rememberRepo()
    val subs by repo.subs.collectAsState()
    val pinnedIds by repo.pinned.collectAsState()
    val visited by repo.visited.collectAsState()
    val subscribed = subs.forums.any { it.fid == fid }
    val isPinned = pinnedIds.contains(fid)
    val ctx = LocalContext.current
    // 滚动状态跟着 ViewModel 走，从帖子详情返回时才能停在原来的位置
    val listState = vm.listState
    val scope = rememberCoroutineScope()

    LaunchedEffect(fid) { vm.ensureLoaded() }

    // 重复点底栏当前板块：滚动到顶并重新拉第一页
    LaunchedEffect(refresh) {
        refresh.collect {
            runCatching { listState.animateScrollToItem(0) }
            vm.load(1, refresh = true)
        }
    }

    LaunchedEffect(listState, vm.threads.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last ->
                if (last >= vm.threads.size - 3) vm.loadMore()
            }
    }

    // 切换排序/分类后回到列表顶部（只在筛选条件真的变了时触发；从帖子详情返回不会误触发）
    LaunchedEffect(vm.filter) {
        if (vm.shouldScrollTop()) runCatching { listState.scrollToItem(0) }
    }

    GlhubScaffold(
        title = vm.name.ifBlank { "板块" },
        subtitle = if (vm.crumbs.size > 1) {
            vm.crumbs.dropLast(1).joinToString(" › ") { it.name }
        } else null,
        navigationIcon = if (!pinned) {
            {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            }
        } else null,
        actions = {
            IconButton(onClick = {
                // 底栏只留一个固定板块：固定的新板块会替换掉原来那个
                val replaced = repo.pinned.value.firstOrNull()?.takeIf { it != fid }
                when {
                    isPinned -> {
                        repo.togglePin(fid)
                        ctx.toast("已从底栏移除")
                    }
                    !subscribed -> {
                        vm.toggleSubscribe()
                        repo.togglePin(fid)
                        ctx.toast(
                            if (replaced != null) "已替换底栏固定板块，排在最前"
                            else "已订阅并固定到底栏首位"
                        )
                    }
                    else -> {
                        repo.togglePin(fid)
                        ctx.toast(
                            if (replaced != null) "已替换底栏固定板块，排在最前"
                            else "已固定到底栏首位"
                        )
                    }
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
    ) {
        val top = LocalTopBarSpace.current
        val bottom = LocalBottomBarSpace.current
        when {
            // 首次请求还没回来：只显示筛选条 + 加载态，不会误报「这个板块还没有帖子」
            vm.threads.isEmpty() && (vm.loading || vm.filling || !vm.loaded) ->
                Column(Modifier.fillMaxSize().padding(top = top).padding(horizontal = GlhubSpace.page)) {
                    FilterBar(vm = vm, listState = listState, scope = scope, ctx = ctx)
                    LoadingBox("正在读取帖子列表…")
                }

            vm.threads.isEmpty() && vm.error != null ->
                Column(Modifier.fillMaxSize().padding(top = top).padding(horizontal = GlhubSpace.page)) {
                    FilterBar(vm = vm, listState = listState, scope = scope, ctx = ctx)
                    ErrorBox(vm.error!!) { vm.load(1) }
                }

            // 服务端有帖子、只是全被「隐藏置顶帖」过滤掉了：给一句准确的说明 + 一键恢复
            vm.allHiddenSticky ->
                Column(Modifier.fillMaxSize().padding(top = top).padding(horizontal = GlhubSpace.page)) {
                    FilterBar(vm = vm, listState = listState, scope = scope, ctx = ctx)
                    EmptyBox(
                        text = "这一页全是置顶帖",
                        hint = "已按你的设定隐藏置顶帖（共 ${vm.hiddenStickyCount} 条），后面几页也没有普通帖子",
                        action = {
                            Button(
                                onClick = { vm.toggleSticky() },
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("显示置顶帖") }
                        }
                    )
                }

            vm.threads.isEmpty() && vm.filtered ->
                Column(Modifier.fillMaxSize().padding(top = top).padding(horizontal = GlhubSpace.page)) {
                    FilterBar(vm = vm, listState = listState, scope = scope, ctx = ctx)
                    EmptyBox("没有符合筛选的帖子", "换个排序或分类试试")
                }

            vm.threads.isEmpty() ->
                Column(Modifier.fillMaxSize().padding(top = top).padding(horizontal = GlhubSpace.page)) {
                    FilterBar(vm = vm, listState = listState, scope = scope, ctx = ctx)
                    EmptyBox("这个板块还没有帖子", "可以刷新试试")
                }

            else -> GlhubPullToRefresh(
                isRefreshing = vm.refreshing,
                onRefresh = { vm.load(vm.page, true) },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = GlhubSpace.page,
                        end = GlhubSpace.page,
                        // 顶栏与底栏都是浮层：列表从顶栏下面开始，最后一条能滚到底栏上面
                        top = top,
                        bottom = 20.dp + bottom
                    ),
                    verticalArrangement = Arrangement.spacedBy(GlhubSpace.gap)
                ) {
                    // 筛选条跟着列表一起滚，滚上去之后被顶栏模糊掉，不占固定位置。
                    // 子板块和筛选条放同一个 item：它们之间的间距用 6dp，和帖子详情里
                    // 浏览量行到分页器行的间距一致；不再走列表 item 之间的 10dp。
                    item {
                        Column {
                            FilterBar(vm = vm, listState = listState, scope = scope, ctx = ctx)
                            if (vm.subForums.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(vm.subForums, key = { it.fid }, contentType = { "subforum" }) { sub ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(20.dp),
                                            shadowElevation = 1.dp,
                                            modifier = Modifier.clickable { onOpenForum(sub.fid) }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    sub.name,
                                                    fontSize = GlhubText.meta,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (!sub.newCount.isNullOrBlank()) {
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        "+${sub.newCount}",
                                                        fontSize = GlhubText.tag,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    items(vm.threads, key = { it.tid }, contentType = { "thread" }) { item ->
                        val seen = visited[item.tid]
                        val now = item.replies?.toIntOrNull()
                        ThreadCard(
                            item = item,
                            read = visited.seenWithoutNewReplies(item.tid, item.replies),
                            newCount = if (seen != null && now != null) (now - seen).coerceAtLeast(0) else 0,
                            onClick = { onOpenThread(item.tid) }
                        )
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

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                AssistChip(
                    onClick = { sortMenu = true },
                    label = {
                        Text(
                            vm.filter.sort.label,
                            fontSize = GlhubText.meta,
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
                                    fontSize = GlhubText.secondary,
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
                                fontSize = GlhubText.secondary,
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
                    Text("置顶帖", fontSize = GlhubText.meta, fontWeight = FontWeight.Medium)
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
                    fontSize = GlhubText.tag,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        if (vm.types.isNotEmpty()) {
            // 分类条紧跟排序条，只留 2dp 呼吸；之前 LazyRow 的上下 4dp 内边距
            // 叠上外层 padding 看起来像空了一行。
            Spacer(Modifier.height(2.dp))
            LazyRow(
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
                items(vm.types, key = { it.typeId }, contentType = { "type" }) { type ->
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
                Text(text, fontSize = GlhubText.meta, maxLines = 1)
                if (!count.isNullOrBlank()) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        count,
                        fontSize = GlhubText.tag,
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

/**
 * 帖子列表卡片。
 *
 * [read] 为 true 表示看过且之后没有新回复：整张卡片压一档透明度，不再打「已读」角标——
 * 眼睛扫列表时靠「暗一点」就够分辨，多一个标签反而更吵。
 * 有人新回复后回复数超过记录值，[newCount] > 0，卡片恢复满透明度并在回复数后显示高亮的 `+N`。
 */
@Composable
private fun ThreadCard(item: ThreadItem, read: Boolean, newCount: Int, onClick: () -> Unit) {
    GlhubCard(
        modifier = Modifier.graphicsLayer { alpha = if (read) 0.6f else 1f },
        onClick = onClick,
    ) {
        Text(
            item.title,
            fontSize = GlhubText.title,
            fontWeight = FontWeight.Medium,
            lineHeight = 22.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!item.preview.isNullOrBlank()) {
            Spacer(Modifier.height(5.dp))
            Text(
                item.preview,
                fontSize = GlhubText.secondary,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(8.dp))
        // 元信息行：置顶 / 精华 小角标 → 作者 → 浏览 → 回复（有新人回复时后面跟高亮的 +N）
        ThreadMetaLine(
            author = item.author?.takeIf { it.isNotBlank() },
            views = item.views,
            replies = item.replies ?: "0",
            badges = item.badges,
            newCount = newCount,
        )
    }
}
