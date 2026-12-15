package com.geekrainy.glhub.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekrainy.glhub.data.PostItem
import com.geekrainy.glhub.data.Seg
import com.geekrainy.glhub.vm.ThreadVm
import com.geekrainy.glhub.vm.appVm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(
    tid: Long,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    /** 正文里的本站帖子链接：[onOpenThread](tid, page)，由导航层压入新的帖子页 */
    onOpenThread: (Long, Int) -> Unit = { _, _ -> },
    /** 从链接进入时指定的起始页；普通入口和返回都是 1 */
    initialPage: Int = 1,
) {
    // key 带上页码：同一帖子从不同页码链接进来是独立的一次浏览，不能复用旧的状态
    val vm: ThreadVm = viewModel(key = "thread-$tid-$initialPage", factory = appVm { ThreadVm(it, tid) })
    val repo = rememberRepo()
    val login by repo.login.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // 滚动位置挂在 ViewModel 上：顺着帖子内链接跳到别的帖子再返回，原帖子仍停在原处
    val listState = vm.listState

    // 回复面板：默认收起，点右下角悬浮按钮才弹出，点面板外或下滑收起
    var replyOpen by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inputFocus = remember { FocusRequester() }

    LaunchedEffect(tid, initialPage) {
        if (initialPage > 1 && vm.posts.isEmpty()) vm.load(initialPage) else vm.ensureLoaded()
    }
    LaunchedEffect(vm.toast) {
        vm.toast?.let {
            ctx.toast(it)
            vm.consumeToast()
        }
    }

    // 未登录 → 已登录：重新拉一次帖子，把游客看不到的图片、附件显示出来
    LaunchedEffect(login) { vm.onLoginChanged(login != null) }

    val detail = vm.detail

    // 顶部吸顶的页码胶囊跟着滚动走：视口里第一条楼层属于第几页就显示第几页
    LaunchedEffect(listState, vm) {
        snapshotFlow { vm.posts.getOrNull(listState.firstVisibleItemIndex)?.page }
            .collect { it?.let(vm::onVisiblePage) }
    }

    // 滚到底部自动加载下一页（正序往后翻、倒序往前翻）
    LaunchedEffect(listState, vm) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            val count = vm.posts.size
            if (count > 0 && last >= 0 && last >= layout.totalItemsCount - 4 &&
                !vm.loading && vm.appendError == null
            ) count else null
        }.collect { if (it != null) vm.loadMore() }
    }

    // 回复倒序：跨帖子记住，最新回复排在最上面
    val desc by repo.threadDesc.collectAsState()
    var jumpOpen by remember { mutableStateOf(false) }
    /** 正在全屏查看的图片地址；null 表示没打开看图 */
    var viewerUrl by remember { mutableStateOf<String?>(null) }
    /** 长按楼层卡片弹出的操作面板：null 表示没打开 */
    var actionPost by remember { mutableStateOf<PostItem?>(null) }
    /** 回帖目标楼层：null 表示普通回帖（回复主帖），非空表示回复这一层 */
    var replyTarget by remember { mutableStateOf<PostItem?>(null) }

    val onLinkClick: (Seg.Link) -> Unit = { link ->
        val target = link.thread
        if (target != null) onOpenThread(target.tid, target.page) else ctx.openUrl(link.url)
    }

    // 翻页：跳到目标页并回到顶部。正序/倒序下「上一页/下一页」都按页码语义（page±1），
    // 因为页码胶囊显示的就是实际页码，按钮方向要和它一致。
    val onStepPage: (Int) -> Unit = { target ->
        if (target in 1..vm.totalPages && target != vm.page) {
            vm.goPage(target)
            scope.launch { runCatching { listState.animateScrollToItem(0) } }
        }
    }

    // 切换排序时把当前页重置到合理的一端：正序→第一页，最新在前→最后一页。
    // 重置由 ViewModel.setDesc 统一处理（同时决定是否重新请求），这里只负责回到顶部。
    val onToggleDesc: (Boolean) -> Unit = { next ->
        vm.setDesc(next)
        scope.launch {
            delay(120)
            runCatching { listState.scrollToItem(0) }
        }
    }

    GlhubScaffold(
        title = "帖子",
        subtitle = detail?.crumbs?.takeIf { it.isNotEmpty() }?.joinToString(" › ") { it.name },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        },
        actions = {
            IconButton(onClick = { vm.toggleSubscribe() }) {
                Icon(
                    if (vm.subscribed) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = "收藏帖子",
                    tint = if (vm.subscribed) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
            IconButton(onClick = {
                // 刷新当前所在页；已加载的后续页会被清掉，重新滚到底再追加
                vm.load(vm.page, true)
                scope.launch { runCatching { listState.scrollToItem(0) } }
            }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "刷新", modifier = Modifier.size(21.dp))
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    replyTarget = null
                    replyOpen = true
                },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Reply,
                    contentDescription = "回帖",
                    modifier = Modifier.size(22.dp)
                )
            }
        },
    ) {
        val top = LocalTopBarSpace.current
        Box(Modifier.fillMaxSize()) {
            when {
                detail == null && (vm.loading || !vm.loaded) ->
                    Column(Modifier.fillMaxSize().padding(top = top)) { LoadingBox("正在读取帖子…") }

                detail == null && vm.error != null ->
                    Column(Modifier.fillMaxSize().padding(top = top)) { ErrorBox(vm.error!!) { vm.load(1) } }

                detail == null ->
                    Column(Modifier.fillMaxSize().padding(top = top)) { EmptyBox("没有内容", "可以刷新试试") }

                else -> Column(Modifier.fillMaxSize().padding(top = top)) {
                    // 吸顶头部：标题、回复/浏览数、页码胶囊、排序胶囊始终固定在顶栏下方，
                    // 楼层在它下面滚动；页码胶囊与列表滚动联动（见上面的 snapshotFlow）
                    ThreadHeader(
                        detail = detail,
                        opAuthor = vm.opAuthor,
                        page = vm.page,
                        totalPages = vm.totalPages,
                        desc = desc,
                        newReplies = vm.newReplies,
                        onJump = { jumpOpen = true },
                        onStepPage = onStepPage,
                        onToggleDesc = onToggleDesc,
                    )

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = GlhubSpace.page,
                            end = GlhubSpace.page,
                            top = GlhubSpace.gap,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(GlhubSpace.gap)
                    ) {
                        itemsIndexed(
                            items = vm.posts,
                            key = { _, e -> e.post.pid },
                            contentType = { _, _ -> "post" },
                        ) { _, entry ->
                            PostCard(
                                entry.post,
                                onImageClick = { viewerUrl = it },
                                onLinkClick = onLinkClick,
                                onLongPress = { actionPost = it },
                            )
                        }

                        item {
                            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                vm.appendError?.let { message ->
                                    AppendError(message, vm::loadMore)
                                }
                                if (vm.loadingMore || vm.loading) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(8.dp),
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    }
                                } else if (!vm.hasMore) {
                                    Text(
                                        "— 已经到底了 —",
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

    if (replyOpen) {
        ReplySheet(
            sheetState = sheetState,
            loggedIn = login != null,
            posting = vm.posting,
            text = vm.replyText,
            focus = inputFocus,
            target = replyTarget,
            onClearTarget = { replyTarget = null },
            onTextChange = { vm.replyText = it },
            onLogin = {
                replyOpen = false
                onLogin()
            },
            onDismiss = { replyOpen = false },
            onSend = {
                vm.reply(vm.replyText, replyTarget?.pid) {
                    replyOpen = false
                    scope.launch {
                        delay(400)
                        if (desc) {
                            // 倒序时新回复在最上面
                            runCatching { listState.scrollToItem(0) }
                        } else {
                            val n = listState.layoutInfo.totalItemsCount
                            if (n > 0) listState.animateScrollToItem(n - 1)
                        }
                    }
                }
            },        )
        // 面板滑上来之后再抢焦点，避免键盘与动画抢时序
        LaunchedEffect(Unit) {
            delay(320)
            runCatching { inputFocus.requestFocus() }
        }
    }

    // 长按楼层卡片弹出的操作面板
    actionPost?.let { post ->
        PostActionSheet(
            post = post,
            loggedIn = login != null,
            onCopy = {
                actionPost = null
                val text = post.plainText()
                if (text.isBlank()) {
                    ctx.toast("这条楼层没有可复制的内容")
                } else {
                    ctx.copyToClipboard("帖子内容", text)
                    ctx.toast("已复制到剪贴板")
                }
            },
            onReply = {
                actionPost = null
                replyTarget = post
                replyOpen = true
            },
            onDismiss = { actionPost = null },
        )
    }

    if (jumpOpen && detail != null) {
        JumpPageDialog(
            current = vm.page,
            total = vm.totalPages,
            onDismiss = { jumpOpen = false },
            onGo = { target ->
                jumpOpen = false
                if (target != vm.page) {
                    vm.goPage(target)
                    scope.launch { listState.animateScrollToItem(0) }
                }
            },
        )
    }

    viewerUrl?.let { url ->
        ImageViewerDialog(url = url, onDismiss = { viewerUrl = null })
    }
}

/**
 * 吸顶的头部：标题、回复/浏览数、页码胶囊（跳页入口）、排序胶囊。
 *
 * 它不参与列表滚动，始终固定在半透明顶栏下方；列表滚动时页码胶囊会跟着当前视口所在的页变化，
 * 点页码胶囊可以输入页码或一键到首页/末页。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ThreadHeader(
    detail: com.geekrainy.glhub.data.ThreadDetail,
    opAuthor: String?,
    page: Int,
    totalPages: Int,
    desc: Boolean,
    newReplies: Int,
    onJump: () -> Unit,
    onStepPage: (Int) -> Unit,
    onToggleDesc: (Boolean) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = GlhubSpace.page)
            .padding(bottom = GlhubSpace.gap)
    ) {
        Text(
            detail.title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 26.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        // 元信息行：和板块列表用的是同一个组件——置顶/精华小角标 → 作者 → 浏览 → 回复 → +N。
        // 作者取 ViewModel 里认定的楼主（倒序时首条不是楼主，不能直接用 posts.first）。
        ThreadMetaLine(
            author = opAuthor,
            views = detail.views,
            replies = detail.replies ?: "0",
            badges = detail.badges,
            newCount = newReplies,
        )
        Spacer(Modifier.height(6.dp))
        // 分页控件作为整体换行，避免大字号下挤掉下一页按钮。
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OrderChip(desc = desc, onToggle = onToggleDesc)
            Row(verticalAlignment = Alignment.CenterVertically) {
                PageStepButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    label = "上一页",
                    enabled = page > 1,
                    onClick = { onStepPage(page - 1) }
                )
                Spacer(Modifier.width(4.dp))
                PageChip(
                    current = page,
                    total = totalPages,
                    onClick = if (totalPages > 1) onJump else null
                )
                Spacer(Modifier.width(4.dp))
                PageStepButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    label = "下一页",
                    enabled = page < totalPages,
                    onClick = { onStepPage(page + 1) }
                )
            }
        }
        if (!detail.notice.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                detail.notice!!,
                fontSize = GlhubText.meta,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

/** 上一页 / 下一页小按钮：到边界时置灰不可点 */
@Composable
private fun PageStepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = if (enabled) 0.10f else 0.04f))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (enabled) accent else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** 页码胶囊：点开就是跳页弹窗 */
@Composable
private fun PageChip(current: Int, total: Int, onClick: (() -> Unit)?) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(accent.copy(alpha = 0.10f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "第 $current / $total 页",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
        if (onClick != null) {
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = "跳转到指定页",
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

/** 回复排序切换：楼层正序 ↔ 最新在前 */
@Composable
private fun OrderChip(desc: Boolean, onToggle: (Boolean) -> Unit) {
    val accent = if (desc) MaterialTheme.colorScheme.secondary
    else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (desc) MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
    else MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable { onToggle(!desc) }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Outlined.SwapVert,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            if (desc) "最新在前" else "楼层正序",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun PostCard(
    post: PostItem,
    onImageClick: (String) -> Unit = {},
    onLinkClick: (Seg.Link) -> Unit = {},
    onLongPress: (PostItem) -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 按住时卡片先缩下去、松手弹回来——长按有操作菜单，需要一个「按住了」的确认反馈
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.972f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "post-press",
    )
    GlhubCard(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = {},
                onLongClick = { onLongPress(post) },
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(post.avatar, post.author, 36)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        post.author,
                        modifier = Modifier.weight(1f, fill = false),
                        fontSize = 14.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (post.isOp) {
                        Spacer(Modifier.width(6.dp))
                        Tag("楼主", MaterialTheme.colorScheme.primary)
                    }
                }
                // 作者名和「楼层 · 时间」贴紧一点：两行加起来要压住 36dp 的头像高度，
                // 否则文字比头像高，行内会显得上下都在漏空。
                Text(
                    listOfNotNull(post.floor, post.date).joinToString("  ·  "),
                    fontSize = GlhubText.meta,
                    lineHeight = 17.sp,
                    color = metaColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (post.segments.isEmpty()) {
            Text("（内容为空或需要登录查看）", fontSize = GlhubText.meta, color = metaColor())
        } else {
            PostBody(post.segments, onImageClick = onImageClick, onLinkClick = onLinkClick)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReplySheet(
    sheetState: SheetState,
    loggedIn: Boolean,
    posting: Boolean,
    text: String,
    focus: FocusRequester,
    target: PostItem?,
    onClearTarget: () -> Unit,
    onTextChange: (String) -> Unit,
    onLogin: () -> Unit,
    onDismiss: () -> Unit,
    onSend: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
            if (!loggedIn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "登录后即可回帖、看图与收藏",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = onLogin, shape = RoundedCornerShape(10.dp)) {
                        Text("登录", fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
            } else {
                if (target != null) {
                    // 回复某一层楼时先说清楚回复的是谁，点 × 可以退回普通回帖
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Reply,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "引用 ${target.floor ?: "该楼层"} · ${target.author}",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearTarget, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "改为普通回帖",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = onTextChange,
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        placeholder = {
                            Text(
                                if (target != null) "回应 ${target.floor ?: "该楼层"}…" else "我也说一句…",
                                fontSize = 13.sp
                            )
                        },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
                        shape = RoundedCornerShape(16.dp),
                        maxLines = 6,
                        minLines = 2,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = onSend,
                        enabled = !posting && text.isNotBlank(),
                        modifier = Modifier.size(46.dp)
                    ) {
                        if (posting) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "发送",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 长按楼层卡片弹出的操作面板：复制内容 / 回帖。
 *
 * 未登录时「回帖」仍可点，点了会进回复面板，由回复面板提示登录——不去拦在菜单这一层。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostActionSheet(
    post: PostItem,
    loggedIn: Boolean,
    onCopy: () -> Unit,
    onReply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 10.dp)
        ) {
            Text(
                listOfNotNull(post.floor, post.author).joinToString("  ·  "),
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 6.dp)
            )
            PostActionRow(
                icon = Icons.Outlined.ContentCopy,
                text = "复制内容",
                onClick = onCopy,
            )
            PostActionRow(
                icon = Icons.AutoMirrored.Filled.Reply,
                text = "引用回帖",
                hint = if (loggedIn) "带上这一层的引用" else "需要先登录",
                onClick = onReply,
            )
        }
    }
}

@Composable
private fun PostActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    hint: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(text, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        if (hint != null) {
            Spacer(Modifier.weight(1f))
            Text(hint, fontSize = 12.sp, color = metaColor())
        }
    }
}

/** 楼层正文转成纯文本：文字、引用原样保留，图片给地址 */
private fun PostItem.plainText(): String = segments.joinToString("\n") { seg ->
    when (seg) {
        is Seg.Text -> seg.text
        is Seg.Quote -> seg.text
        is Seg.Image -> seg.url
        is Seg.Link -> if (seg.text == seg.url) seg.url else "${seg.text} ${seg.url}"
    }
}.trim()

private fun android.content.Context.copyToClipboard(label: String, text: String) {
    val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
}
