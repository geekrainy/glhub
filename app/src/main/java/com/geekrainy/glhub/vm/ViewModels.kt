package com.geekrainy.glhub.vm

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.geekrainy.glhub.App
import com.geekrainy.glhub.Repo
import com.geekrainy.glhub.data.Crumb
import com.geekrainy.glhub.data.Forum
import com.geekrainy.glhub.data.ForumFilter
import com.geekrainy.glhub.data.ForumGroup
import com.geekrainy.glhub.data.LoginState
import com.geekrainy.glhub.data.PostEntry
import com.geekrainy.glhub.data.PostItem
import com.geekrainy.glhub.data.SortMode
import com.geekrainy.glhub.data.ThreadDetail
import com.geekrainy.glhub.data.ThreadItem
import com.geekrainy.glhub.data.ThreadType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.net.UnknownHostException
import java.net.SocketTimeoutException

inline fun <reified T : ViewModel> appVm(crossinline create: (Repo) -> T): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as App
            create(app.repo)
        }
    }

fun Throwable.friendly(): String = when (this) {
    is UnknownHostException -> "网络连接失败，请检查网络后重试"
    is SocketTimeoutException -> "连接超时，请稍后重试"
    else -> message ?: "出错了，请稍后重试"
}

class ForumIndexVm(private val repo: Repo) : ViewModel() {
    var loading by mutableStateOf(false); private set
    var refreshing by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var groups by mutableStateOf<List<ForumGroup>>(emptyList()); private set
    private var loadJob: Job? = null
    private var loadSeq = 0

    /**
     * 列表滚动状态跟着 ViewModel 走：进入板块详情时本页的 Composable 会被重新创建，
     * `remember` 的滚动位置会丢，返回时就会跳回顶部。
     */
    val listState = LazyListState()

    /** 进入页面时调用：没有数据就拉一遍 */
    fun ensureLoaded() {
        if (groups.isEmpty() && !loading) load()
    }

    /** 新请求会取消旧请求，而不是被 `if (loading) return` 丢掉 */
    fun load(refresh: Boolean = false) {
        val seq = ++loadSeq
        loadJob?.cancel()
        loading = true
        if (refresh) refreshing = true
        error = null
        loadJob = viewModelScope.launch {
            try {
                groups = repo.api.forumIndex()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (seq == loadSeq && groups.isEmpty()) error = e.friendly()
            } finally {
                if (seq == loadSeq) {
                    loading = false
                    refreshing = false
                }
            }
        }
    }
}

class ForumVm(private val repo: Repo, val fid: Int, initialName: String = "") : ViewModel() {
    var name by mutableStateOf(initialName); private set
    var crumbs by mutableStateOf<List<Crumb>>(emptyList()); private set
    var subForums by mutableStateOf<List<Forum>>(emptyList()); private set
    var types by mutableStateOf<List<ThreadType>>(emptyList()); private set
    var filter by mutableStateOf(repo.store.filterOf(fid)); private set
    var threads by mutableStateOf<List<ThreadItem>>(emptyList()); private set
    var page by mutableStateOf(1); private set
    var totalPages by mutableStateOf(1); private set
    var loading by mutableStateOf(false); private set
    var refreshing by mutableStateOf(false); private set
    var loadingMore by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    /** 至少完成过一次请求（成功或失败都算），用来区分「还没开始」和「确实没有内容」 */
    var loaded by mutableStateOf(false); private set
    /** 正在为了「隐藏置顶帖后当前页全空」而续拉后面的页 */
    var filling by mutableStateOf(false); private set

    /** 服务端返回的原始列表（含置顶帖），实际展示时会按设定过滤 */
    private var rawThreads: List<ThreadItem> = emptyList()

    /**
     * 列表的滚动状态放在 ViewModel 里。
     *
     * 帖子详情是压在本页之上的新条目，回到列表时这个 Composable 会被整个重新创建，
     * `rememberLazyListState()` 的位置随之丢失（表现为每次返回都跳回顶部）。
     * ViewModel 的生命周期跟着导航条目走，条目还在栈里，状态就还在。
     */
    val listState = LazyListState()

    /** 上一次已经按哪个筛选条件回到过顶部 */
    private var scrolledFilter: ForumFilter? = null

    /**
     * 筛选条件真的变了才需要回到顶部。
     *
     * 从帖子详情返回时列表会重新组合，`LaunchedEffect(vm.filter)` 会再跑一次；
     * 这时条件没变，若照旧滚到顶部就会把刚恢复的位置顶掉。
     */
    fun shouldScrollTop(): Boolean {
        if (scrolledFilter == filter) return false
        scrolledFilter = filter
        return true
    }

    val subscribed: Boolean get() = repo.isForumSub(fid)
    val filtered: Boolean get() = filter != ForumFilter()
    val hiddenStickyCount: Int get() = rawThreads.count { it.sticky }

    /**
     * 展示列表是空的，但服务端其实返回了帖子——全是被设定隐藏掉的置顶帖。
     * 用来把「这一页全是置顶帖」和「这个板块没有帖子」区分开。
     */
    val allHiddenSticky: Boolean get() = !filter.showSticky && threads.isEmpty() && rawThreads.isNotEmpty()

    /**
     * 进入页面时调用。**没有数据就重新拉一遍**，不用一次性 started 标记——
     * 万一上一次请求被取消或返回空，复用同一个 ViewModel 时会一直停在空白状态。
     *
     * 判断依据是原始列表而不是过滤后的列表：隐藏置顶帖时过滤后可能为空，但那不代表没数据。
     */
    fun ensureLoaded() {
        if (rawThreads.isEmpty() && !loading) load(1)
    }

    private var loadJob: Job? = null
    private var fillJob: Job? = null
    private var loadSeq = 0

    /** 隐藏置顶帖后最多再往后拉几页（防止整版都是置顶帖时无限翻页） */
    private val maxAutoPages = 3

    /**
     * 加载某页。新的请求会取消上一次，而不是被 `if (loading) return` 丢掉——
     * 否则切换排序/分类时刚好有请求在飞，就会清空列表后永远加载不回来。
     */
    fun load(target: Int, refresh: Boolean = false) {
        val seq = ++loadSeq
        loadJob?.cancel()
        fillJob?.cancel()
        filling = false
        loading = true
        if (refresh) refreshing = true
        error = null
        loadJob = viewModelScope.launch {
            try {
                val p = repo.api.forumPage(fid, target, filter.typeId, filter.sort)
                if (p.name.isNotBlank()) {
                    name = p.name
                    // 固定记录里可能还没有名字（旧版本升级来的），拿到就回填
                    repo.noteForumName(fid, p.name)
                }
                crumbs = p.crumbs
                // 子板块只在板块首页的 HTML 里出现：翻到第 2 页之后、或者在第 2 页下拉刷新时，
                // 响应里没有这一块。空结果不能把已经显示的子板块抹掉，只有第 1 页才作数。
                if (p.subForums.isNotEmpty() || p.page <= 1) subForums = p.subForums
                if (p.types.isNotEmpty()) {
                    // 服务端对当前激活分类不给 typeid（解析成 -1），用当前筛选值补回
                    val resolved = p.types.map {
                        if (it.typeId < 0) it.copy(typeId = filter.typeId ?: -1) else it
                    }.filter { it.typeId > 0 }
                    if (resolved.isNotEmpty()) types = resolved
                }
                rawThreads = p.threads
                repo.rememberBadges(p.threads)
                applyStickyFilter()
                page = p.page
                totalPages = p.totalPages
                if (p.threads.isEmpty() && p.notice != null) error = p.notice
                // 隐藏置顶帖时这一页可能全是置顶帖：接着往后拉，别让列表空着
                filling = true
                try {
                    appendUntilVisible()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // 续拉失败不影响已经拿到的这一页
                }
            } catch (e: CancellationException) {
                throw e // 被更新的请求取代，不算失败
            } catch (e: Throwable) {
                if (seq == loadSeq) error = e.friendly()
            } finally {
                if (seq == loadSeq) {
                    loading = false
                    refreshing = false
                    filling = false
                    loaded = true
                }
            }
        }
    }

    /**
     * 隐藏置顶帖时，已加载的页里可能一条可展示的都没有（置顶帖占满整页）。
     * 这里继续往后追加，直到出现可展示的帖子、没有下一页，或达到 [maxAutoPages] 上限。
     */
    private suspend fun appendUntilVisible() {
        var guard = 0
        while (!filter.showSticky &&
            threads.isEmpty() &&
            rawThreads.isNotEmpty() &&
            page < totalPages &&
            guard++ < maxAutoPages
        ) {
            val next = repo.api.forumPage(fid, page + 1, filter.typeId, filter.sort)
            rawThreads = rawThreads + next.threads.filterNot { t -> rawThreads.any { it.tid == t.tid } }
            page = next.page
            totalPages = next.totalPages
            applyStickyFilter()
        }
    }

    /** 在非加载场景（切换置顶帖开关、滚动加载）里触发续拉 */
    private fun startFill() {
        if (loading || fillJob?.isActive == true) return
        if (!allHiddenSticky || page >= totalPages) return
        fillJob = viewModelScope.launch {
            filling = true
            try {
                appendUntilVisible()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // 续拉失败就停在当前状态，由空状态提示引导用户
            } finally {
                filling = false
            }
        }
    }

    /** 滚动到底部时自动加载下一页 */
    fun loadMore() {
        if (loadingMore || loading || page >= totalPages) return
        loadingMore = true
        viewModelScope.launch {
            runCatching { repo.api.forumPage(fid, page + 1, filter.typeId, filter.sort) }
                .onSuccess { p ->
                    rawThreads = rawThreads + p.threads.filterNot { t -> rawThreads.any { it.tid == t.tid } }
                    repo.rememberBadges(p.threads)
                    applyStickyFilter()
                    page = p.page
                    totalPages = p.totalPages
                    startFill()
                }
                .onFailure { error = it.friendly() }
            loadingMore = false
        }
    }

    // ---------------- 排序 / 分类 / 置顶帖 ----------------

    fun setSort(sort: SortMode) {
        if (filter.sort == sort) return
        applyFilter(filter.copy(sort = sort))
    }

    fun setType(typeId: Int?) {
        if (filter.typeId == typeId) return
        applyFilter(filter.copy(typeId = typeId))
    }

    /** 置顶帖显示开关：只在本地过滤，不需要重新请求 */
    fun toggleSticky() {
        filter = filter.copy(showSticky = !filter.showSticky)
        repo.store.saveFilter(fid, filter)
        applyStickyFilter()
        // 隐藏后如果已加载的页里全是置顶帖，自动往后拉，而不是给一个空列表
        if (!filter.showSticky) startFill()
    }

    fun resetFilter() {
        if (filter == ForumFilter()) return
        applyFilter(ForumFilter())
    }

    private fun applyFilter(next: ForumFilter) {
        filter = next
        repo.store.saveFilter(fid, next)
        rawThreads = emptyList()
        threads = emptyList()
        page = 1
        totalPages = 1
        load(1)
    }

    private fun applyStickyFilter() {
        threads = if (filter.showSticky) rawThreads else rawThreads.filterNot { it.sticky }
    }

    fun toggleSubscribe(): Boolean = repo.toggleForumSub(
        Forum(fid = fid, name = name)
    )
}

class ThreadVm(private val repo: Repo, val tid: Long) : ViewModel() {
    /**
     * 滚动位置跟着 ViewModel 走：顺着正文里的本站链接跳到另一帖再返回时，
     * 原帖子页会重新组合，`rememberLazyListState()` 的位置会丢。
     */
    val listState = LazyListState()

    /** 最近一次请求到的页面信息（标题、回复数、面包屑、formhash 等） */
    var detail by mutableStateOf<ThreadDetail?>(null); private set
    /** 当前展示的楼层（可能跨多页，按展示顺序排好） */
    var posts by mutableStateOf<List<PostEntry>>(emptyList()); private set
    /** 当前视口所在页 —— 顶部吸顶的页码胶囊显示它 */
    var page by mutableStateOf(1); private set
    var totalPages by mutableStateOf(1); private set
    var loading by mutableStateOf(false); private set
    var refreshing by mutableStateOf(false); private set
    /** 滚动到底部时正在追加下一页 */
    var loadingMore by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var posting by mutableStateOf(false); private set
    var toast by mutableStateOf<String?>(null); private set
    var subscribed by mutableStateOf(repo.isThreadSub(tid)); private set
    var replyText by mutableStateOf("")
    /** 上一次加载时是游客态（用来判断是否需要因为登录而刷新） */
    var guestLoaded by mutableStateOf(false); private set
    /** 至少完成过一次请求，用来区分「还没开始」和「确实没有内容」 */
    var loaded by mutableStateOf(false); private set
    /** 进入帖子时相对上次访问的新回复数；0 表示没有新回复或首次访问 */
    var newReplies by mutableStateOf(0); private set
    /**
     * 楼主 id。
     *
     * 不能直接取 `detail.posts.firstOrNull()`：倒序模式下首屏是最后一页，第一条是最新回复，
     * 而且首次进入会先按正序拉第 1 页再自动翻到末页，头部作者会从楼主闪成别人。
     * 所以只认带 `isOp` 标记的那层楼；一次认定后不再改，翻页/切换排序都不会回头覆盖。
     */
    var opAuthor by mutableStateOf<String?>(null); private set
    /** 新回复数只在首次加载时算一次，翻页/刷新不重复捕获 */
    private var newRepliesCaptured = false
    private var loadJob: Job? = null
    private var loadSeq = 0
    /** 倒序模式下是否已经自动翻到过末页（只在首次进入时做一次） */
    private var autoLastDone = false

    /** 已加载的页 -> 该页的楼层。跳页/刷新会清空后重新加载，滚动加载则是在后面追加 */
    private val pages = linkedMapOf<Int, List<PostItem>>()
    private var desc = repo.threadDesc.value

    /** 还有没有下一页可加载（正序往后翻、倒序往前翻） */
    val hasMore: Boolean
        get() = if (desc) (pages.keys.minOrNull() ?: 1) > 1 else (pages.keys.maxOrNull() ?: 1) < totalPages

    /** 进入页面时调用：没有内容就拉第一页（复用的 ViewModel 也不会停在空白） */
    fun ensureLoaded() {
        if (posts.isEmpty() && !loading) load(1)
    }

    /**
     * 按展示顺序重排楼层：正序时页升序、页内楼层升序；倒序时整段反过来，最新回复在最上面。
     */
    private fun rebuild() {
        val ordered = pages.keys.sorted()
        val list = mutableListOf<PostEntry>()
        if (desc) {
            for (p in ordered.asReversed()) pages[p]?.asReversed()?.forEach { list += PostEntry(p, it) }
        } else {
            for (p in ordered) pages[p]?.forEach { list += PostEntry(p, it) }
        }
        posts = list.distinctBy { it.post.pid }
    }

    /**
     * 加载指定页并**只保留这一页**（打开帖子、跳页、刷新都走这里）。
     * 之后的页由滚动到底部时的 [loadMore] 追加。
     */
    fun load(target: Int, refresh: Boolean = false) {
        val seq = ++loadSeq
        loadJob?.cancel()
        loading = true
        if (refresh) refreshing = true
        error = null
        loadJob = viewModelScope.launch {
            try {
                val d = repo.api.thread(tid, target)
                // 楼主：只认 isOp 那一层，取不到再退回列表里记下的作者；已认定过就不再改
                d.posts.firstOrNull { it.isOp }?.author?.takeIf { it.isNotBlank() }?.let { opAuthor = it }
                if (opAuthor == null) opAuthor = repo.authorOf(tid)
                // 帖子页解析不到角标时，用列表里记下的那份顶着，头部才和列表长得一样
                detail = if (d.badges.isEmpty()) d.copy(badges = repo.badgesOf(tid)) else d
                totalPages = d.totalPages
                page = d.page
                pages.clear()
                pages[d.page] = d.posts
                rebuild()
                guestLoaded = repo.login.value == null
                subscribed = repo.isThreadSub(tid)
                repo.pushHistory(ThreadItem(tid = tid, title = d.title, author = opAuthor))
                // 进入帖子这一刻，先算出相对上次访问的新回复数，再更新已读记录。
                // 只算一次：翻页/刷新会再走这里，但不能把「本次进入的新回复」覆盖成 0。
                if (!newRepliesCaptured) {
                    newRepliesCaptured = true
                    val now = d.replies?.filter { it.isDigit() }?.toIntOrNull()
                    val seen = repo.visited.value[tid]
                    if (now != null && seen != null) newReplies = (now - seen).coerceAtLeast(0)
                }
                // 记下「看过 + 当时的回复数」，列表据此把帖子标成已读；有新回复后会自动变回未读
                repo.markVisited(tid, d.replies?.filter { it.isDigit() }?.toIntOrNull() ?: -1)
                // 倒序模式下，首次进来应该看最新回复：先在首页拿到总页数，再自动翻到末页。
                // 只做一次，之后用户手动翻页不再干预。
                if (!autoLastDone && target == 1 && d.totalPages > 1 && repo.threadDesc.value) {
                    autoLastDone = true
                    load(d.totalPages)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (seq == loadSeq) error = e.friendly()
            } finally {
                if (seq == loadSeq) {
                    loading = false
                    refreshing = false
                    loaded = true
                }
            }
        }
    }

    /** 滚动到底部时追加下一页：正序往后翻，倒序往前翻；已加载过就不再请求 */
    fun loadMore() {
        if (loadingMore || loading) return
        val next = if (desc) (pages.keys.minOrNull() ?: 1) - 1 else (pages.keys.maxOrNull() ?: 1) + 1
        if (next < 1 || next > totalPages || pages.containsKey(next)) return
        loadingMore = true
        viewModelScope.launch {
            runCatching { repo.api.thread(tid, next) }
                .onSuccess { d ->
                    pages[d.page] = d.posts
                    totalPages = d.totalPages
                    rebuild()
                }
                .onFailure { toast = "加载下一页失败：${it.friendly()}" }
            loadingMore = false
        }
    }

    /** 列表滚动时联动顶部页码：只改显示，不触发请求 */
    fun onVisiblePage(p: Int) {
        if (p != page) page = p
    }

    fun goPage(target: Int) {
        val p = target.coerceIn(1, totalPages)
        if (p == page && pages.containsKey(p)) return
        load(p)
    }

    /**
     * 切换回复排序，并把当前页重置到合理的一端：
     * 楼层正序 → 第一页，最新在前（倒序） → 最后一页。
     * 目标页已加载就直接定位并重排；没加载过才重新请求。
     */
    fun setDesc(next: Boolean) {
        if (desc == next) return
        desc = next
        repo.setThreadDesc(next)
        val target = if (next) totalPages else 1
        if (totalPages > 1 && !pages.containsKey(target)) {
            load(target)
        } else {
            if (totalPages > 1) page = target
            rebuild()
        }
    }

    /** 登录态由游客变为已登录时重新拉一次，把游客看不到的图片/附件显示出来 */
    fun onLoginChanged(loggedIn: Boolean) {
        if (!loggedIn || !guestLoaded) return
        guestLoaded = false
        toast = "已登录，正在刷新帖子内容"
        val target = page
        if (loading) {
            viewModelScope.launch {
                while (loading) kotlinx.coroutines.delay(120)
                load(target, refresh = true)
            }
        } else {
            load(target, refresh = true)
        }
    }

    fun toggleSubscribe(): Boolean {
        val d = detail ?: return false
        val added = repo.toggleThreadSub(
            ThreadItem(
                tid = tid,
                title = d.title,
                author = d.posts.firstOrNull()?.author,
                preview = d.posts.firstOrNull()?.segments?.filterIsInstance<com.geekrainy.glhub.data.Seg.Text>()
                    ?.firstOrNull()?.text?.take(80),
                replies = d.replies,
            )
        )
        subscribed = added
        toast = if (added) "已加入收藏" else "已取消收藏"
        // 登录时顺带同步到论坛账号的收藏夹
        if (added && repo.login.value != null) {
            viewModelScope.launch {
                val r = repo.api.favoriteThread(tid, d.formhash)
                if (!r.ok) toast = "已本地收藏（论坛收藏未同步）"
            }
        }
        return added
    }

    /** [repPid] 非空表示回复某一层楼（长按楼层卡片 → 回帖） */
    fun reply(text: String = replyText, repPid: Long? = null, onDone: () -> Unit = {}) {
        val d = detail ?: return
        if (posting) return
        if (text.isBlank()) {
            toast = "请输入回复内容"
            return
        }
        val fid = d.fid ?: run {
            toast = "无法确定板块 ID"
            return
        }
        posting = true
        viewModelScope.launch {
            val r = repo.api.reply(fid, tid, text.trim(), repPid)
            posting = false
            toast = r.message
            if (r.ok) {
                replyText = ""
                // 新回复在末页：重新拉末页，列表再滚到新回复处
                load(totalPages)
                onDone()
            }
        }
    }

    fun consumeToast() {
        toast = null
    }
}

/**
 * 收藏页没有自己的数据（直接读 Repo 的流），但滚动位置和当前标签需要跨导航保留：
 * 点进帖子详情再返回时本页 Composable 会重新创建，`remember` 的状态都会丢。
 */
class SubsVm : ViewModel() {
    val listState = LazyListState()

    /** 0 = 板块订阅，1 = 帖子收藏 */
    var tab by mutableStateOf(0)
}

class LoginVm(private val repo: Repo) : ViewModel() {
    var username by mutableStateOf("")
    var password by mutableStateOf("")
    var answer by mutableStateOf("")
    var questionId by mutableStateOf(0)
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set

    fun submit(onSuccess: (LoginState) -> Unit) {
        if (loading) return
        loading = true
        error = null
        viewModelScope.launch {
            val r = repo.api.login(username.trim(), password, questionId, answer.trim())
            loading = false
            if (r.ok) {
                val st = repo.store.login
                if (st != null) {
                    repo.setLogin(st)
                    onSuccess(st)
                } else {
                    error = "登录成功但读取账号信息失败"
                }
            } else {
                error = r.message
            }
        }
    }
}

class ProfileVm(private val repo: Repo) : ViewModel() {
    var stats by mutableStateOf<List<Pair<String, String>>>(emptyList()); private set
    var loading by mutableStateOf(false); private set

    fun loadStats() {
        if (loading) return
        loading = true
        viewModelScope.launch {
            stats = runCatching { repo.api.userStats() }.getOrDefault(emptyList())
            loading = false
        }
    }

    fun logout() = repo.logout()
}
