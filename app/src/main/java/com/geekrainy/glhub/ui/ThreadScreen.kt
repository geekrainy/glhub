package com.geekrainy.glhub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.geekrainy.glhub.data.PostItem
import com.geekrainy.glhub.vm.ThreadVm
import com.geekrainy.glhub.vm.appVm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(tid: Long, onBack: () -> Unit, onLogin: () -> Unit) {
    val vm: ThreadVm = viewModel(key = "thread-$tid", factory = appVm { ThreadVm(it, tid) })
    val repo = rememberRepo()
    val login by repo.login.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // 回复面板：默认收起，点右下角悬浮按钮才弹出，点面板外或下滑收起
    var replyOpen by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inputFocus = remember { FocusRequester() }

    LaunchedEffect(tid) { vm.ensureLoaded() }
    LaunchedEffect(vm.toast) {
        vm.toast?.let {
            ctx.toast(it)
            vm.consumeToast()
        }
    }

    // 未登录 → 已登录：重新拉一次帖子，把游客看不到的图片、附件显示出来
    LaunchedEffect(login) { vm.onLoginChanged(login != null) }

    // 页码变化后回到顶部：翻页、跳页、以及「倒序时自动翻到末页」都会走这里
    val detail = vm.detail
    LaunchedEffect(detail?.page) {
        if ((detail?.page ?: 1) != 1) runCatching { listState.scrollToItem(0) }
    }

    // 回复倒序：跨帖子记住，最新回复排在最上面
    val desc by repo.threadDesc.collectAsState()
    // 回帖渲染顺序：倒序时整页反着排，最新回复在最上面
    val shownPosts = detail?.let { if (desc) it.posts.asReversed() else it.posts }.orEmpty()
    var jumpOpen by remember { mutableStateOf(false) }

    // 切到倒序时，若这篇帖子有多页且不在末页，直接跳到末页——倒序的意义就是先看最新
    val onToggleDesc: (Boolean) -> Unit = { next ->
        repo.setThreadDesc(next)
        val d = detail
        if (next && d != null && d.totalPages > 1 && d.page != d.totalPages) {
            vm.goPage(d.totalPages)
            ctx.toast("已切到倒序，并跳到最后一页")
        }
        scope.launch {
            delay(120)
            runCatching { listState.scrollToItem(0) }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            GlhubTopBar(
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
                    IconButton(onClick = { vm.load(detail?.page ?: 1, true) }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新", modifier = Modifier.size(21.dp))
                    }
                }
            )
        },
        bottomBar = {},
        floatingActionButton = {
            FloatingActionButton(
                onClick = { replyOpen = true },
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
        floatingActionButtonPosition = FabPosition.End,
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when {
                detail == null && vm.loading -> LoadingBox("正在读取帖子…")
                detail == null && vm.error != null -> ErrorBox(vm.error!!) { vm.load(1) }
                detail == null -> EmptyBox("没有内容")
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    detail.title,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 25.sp
                                )
                                Spacer(Modifier.height(9.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Tag("${detail.replies ?: "0"} 回复", MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(6.dp))
                                    Tag("${detail.views ?: "0"} 浏览", MaterialTheme.colorScheme.tertiary)
                                }
                                Spacer(Modifier.height(11.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // 页码即跳页入口：点开可以输页码，也能一步到首页/末页
                                    PageChip(
                                        current = detail.page,
                                        total = detail.totalPages,
                                        onClick = if (detail.totalPages > 1) ({ jumpOpen = true }) else null
                                    )
                                    Spacer(Modifier.weight(1f))
                                    OrderChip(desc = desc, onToggle = onToggleDesc)
                                }
                            }
                        }
                    }

                    if (!detail.notice.isNullOrBlank()) {
                        item {
                            Text(
                                detail.notice!!,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    itemsIndexed(shownPosts, key = { _, p -> p.pid }) { index, post ->
                        PostCard(post)
                        if (index != shownPosts.lastIndex) HLine(startIndent = 16.dp)
                    }

                    item {
                        Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            Pager(
                                current = detail.page,
                                total = detail.totalPages,
                                onPrev = {
                                    vm.goPage(detail.page - 1)
                                    scope.launch { listState.animateScrollToItem(0) }
                                },
                                onNext = {
                                    vm.goPage(detail.page + 1)
                                    scope.launch { listState.animateScrollToItem(0) }
                                },
                                onJump = { jumpOpen = true },
                                onLast = {
                                    vm.goPage(detail.totalPages)
                                    scope.launch { listState.animateScrollToItem(0) }
                                },
                            )
                            Spacer(Modifier.height(6.dp))
                            if (vm.loading) {
                                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.Center) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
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
            onTextChange = { vm.replyText = it },
            onLogin = {
                replyOpen = false
                onLogin()
            },
            onDismiss = { replyOpen = false },
            onSend = {
                vm.reply(vm.replyText) {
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
            },
        )
        // 面板滑上来之后再抢焦点，避免键盘与动画抢时序
        LaunchedEffect(Unit) {
            delay(320)
            runCatching { inputFocus.requestFocus() }
        }
    }

    if (jumpOpen && detail != null) {
        JumpPageDialog(
            current = detail.page,
            total = detail.totalPages,
            onDismiss = { jumpOpen = false },
            onGo = { target ->
                jumpOpen = false
                if (target != detail.page) {
                    vm.goPage(target)
                    scope.launch { listState.animateScrollToItem(0) }
                }
            },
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
            color = accent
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
            color = accent
        )
    }
}

@Composable
private fun PostCard(post: PostItem) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(post.avatar, post.author, 32)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        post.author,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    if (post.isOp) {
                        Spacer(Modifier.width(5.dp))
                        Tag("楼主", MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    listOfNotNull(post.floor, post.date).joinToString("  "),
                    fontSize = 10.5.sp,
                    color = metaColor()
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        if (post.segments.isEmpty()) {
            Text("（内容为空或需要登录查看）", fontSize = 12.sp, color = metaColor())
        } else {
            PostBody(post.segments)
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
                Row(verticalAlignment = Alignment.Bottom) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = onTextChange,
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        placeholder = { Text("我也说一句…", fontSize = 13.sp) },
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
