package com.geekrainy.glhub

import android.content.Context
import android.os.Build
import com.geekrainy.glhub.data.CookieStore
import com.geekrainy.glhub.data.Forum
import com.geekrainy.glhub.data.ForumApi
import com.geekrainy.glhub.data.Http
import com.geekrainy.glhub.data.LoginState
import com.geekrainy.glhub.data.ReleaseApi
import com.geekrainy.glhub.data.ReleaseInfo
import com.geekrainy.glhub.data.ReleaseResult
import com.geekrainy.glhub.data.ReleaseSource
import com.geekrainy.glhub.data.Store
import com.geekrainy.glhub.data.ThreadItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 更新检测的界面状态 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object Latest : UpdateState

    /** 仓库还没有发布任何 Release */
    data object NoRelease : UpdateState

    /** 这个版本用户已经主动忽略 */
    data object Ignored : UpdateState
    data class Found(val info: ReleaseInfo) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** 全局数据中心：网络、账号态、收藏与历史 */
class Repo(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val store = Store(context)
    val http = Http(CookieStore(context))
    val api = ForumApi(http, store)

    /**
     * 列表里看到的「置顶 / 精华」角标和帖子作者，按 tid 记一份。
     *
     * 帖子详情页的 HTML 并不带这些标记（这个站把「精华」直接写进了标题文字里），
     * 倒序浏览时首屏又是最后一页、拿不到楼主那一层——两处都靠列表上顺手记的这份兜底。
     * 只放内存，列表刷新时覆盖，退出应用就没了——本来也只是个显示用的提示。
     */
    private class ThreadHint(val badges: List<String>, val author: String?)
    private val threadHints = java.util.concurrent.ConcurrentHashMap<Long, ThreadHint>()

    fun rememberBadges(items: List<ThreadItem>) {
        items.forEach { threadHints[it.tid] = ThreadHint(it.badges, it.author) }
    }

    fun badgesOf(tid: Long): List<String> = threadHints[tid]?.badges.orEmpty()

    /** 列表里看到的作者（就是楼主）；详情页拿不到时用它顶上，避免头部空着或显示错人 */
    fun authorOf(tid: Long): String? = threadHints[tid]?.author?.takeIf { it.isNotBlank() }

    private val _login = MutableStateFlow(store.login)
    val login: StateFlow<LoginState?> = _login.asStateFlow()

    private val _subs = MutableStateFlow(store.subs())
    val subs: StateFlow<Store.Subs> = _subs.asStateFlow()

    /** 底栏固定的板块。最多一个，作为底栏的第一项；与订阅/收藏相互独立 */
    private val _pinned = MutableStateFlow(hydratePinned(store.pinned()))
    val pinned: StateFlow<List<Forum>> = _pinned.asStateFlow()

    /** 帖子回复倒序（最新回复排在最前） */
    private val _threadDesc = MutableStateFlow(store.threadDesc)
    val threadDesc: StateFlow<Boolean> = _threadDesc.asStateFlow()

    /**
     * 重新读一遍固定记录，并用订阅里的名字补齐空名字。
     * 旧版本的固定记录只存了 fid，升级后要等这块板块被打开/订阅才拿得到名字。
     */
    fun syncPinned() {
        _pinned.value = hydratePinned(store.pinned())
    }

    /** 固定记录里名字为空的，从本地订阅里补一下（固定本身并不要求订阅） */
    private fun hydratePinned(list: List<Forum>): List<Forum> {
        if (list.all { it.name.isNotBlank() }) return list
        val subsNow = store.subs().forums
        return list.map { p ->
            if (p.name.isNotBlank()) p
            else subsNow.firstOrNull { it.fid == p.fid }
                ?.let { p.copy(name = it.name, icon = p.icon ?: it.icon) } ?: p
        }
    }

    fun setThreadDesc(on: Boolean) {
        store.threadDesc = on
        _threadDesc.value = on
    }

    fun setLogin(state: LoginState?) {
        store.login = state
        _login.value = state
    }

    /**
     * 主动校验一次登录态并同步给界面。
     *
     * 登录成功后 Cookie 可能已经生效、而 App 里的状态还是未登录（跳转页读不到 uid、
     * 校验请求恰好超时），所以启动时和登录后都跑一遍，按 Cookie 的实际结果说话。
     * 网络失败时保持原状，不能因为一次抖动把用户登出。
     */
    suspend fun refreshLogin() {
        runCatching { api.checkLogin() }.onSuccess { _login.value = it }
    }

    /** 本地还留着论坛 Cookie 吗？用来决定启动时要不要校验登录态（游客不必多打一次请求） */
    fun hasSessionCookies(): Boolean = !http.cookies.isEmpty()

    /**
     * 固定/取消固定板块到底栏，返回当前是否已固定。
     * 只允许固定一个：固定新板块会替换掉原来那个，而不是叠加。
     *
     * 和订阅（收藏）完全独立：固定不会顺带订阅，取消订阅也不会取消固定。
     */
    fun togglePin(forum: Forum): Boolean {
        val cur = _pinned.value
        val next = if (cur.any { it.fid == forum.fid }) emptyList() else listOf(forum)
        store.savePinned(next)
        _pinned.value = next
        return next.any { it.fid == forum.fid }
    }

    /**
     * 记下某个板块的真实名字，用于回填固定记录里空着的名字
     * （旧版本升级上来的固定记录、或者固定时页面还没加载出标题）。
     */
    fun noteForumName(fid: Int, name: String) {
        if (name.isBlank()) return
        val cur = _pinned.value
        if (cur.none { it.fid == fid && it.name.isBlank() }) return
        val next = cur.map { if (it.fid == fid && it.name.isBlank()) it.copy(name = name) else it }
        store.savePinned(next)
        _pinned.value = next
    }

    /** 本地订阅板块，返回是否新增 */
    fun toggleForumSub(forum: Forum): Boolean {
        val added = store.toggleForumSub(forum)
        _subs.value = store.subs()
        syncPinned()
        return added
    }

    /** 本地收藏帖子，返回是否新增 */
    fun toggleThreadSub(t: ThreadItem): Boolean {
        val added = store.toggleThreadSub(t)
        _subs.value = store.subs()
        return added
    }

    fun isForumSub(fid: Int) = _subs.value.forums.any { it.fid == fid }
    fun isThreadSub(tid: Long) = _subs.value.threads.any { it.tid == tid }

    fun pushHistory(t: ThreadItem) = store.pushHistory(t)
    fun history(): List<ThreadItem> = store.history()
    fun clearHistory() = store.clearHistory()

    // ---------------- 已访问标记 ----------------

    /** tid -> 访问时的回复数。列表据此判断「已读且没有新回复」 */
    private val _visited = MutableStateFlow(store.visited())
    val visited: StateFlow<Map<Long, Int>> = _visited.asStateFlow()

    /** 打开帖子详情、拿到回复数后调用。[replies] 取不到就传负数，本次不记录 */
    fun markVisited(tid: Long, replies: Int) {
        if (replies < 0) return
        if (_visited.value[tid] == replies) return
        store.markVisited(tid, replies)
        _visited.value = store.visited()
    }

    fun clearVisited() {
        store.clearVisited()
        _visited.value = emptyMap()
    }

    fun logout() {
        api.logout()
        _login.value = null
    }

    // ---------------- 更新检测 ----------------

    private val _update = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val update: StateFlow<UpdateState> = _update.asStateFlow()

    /** 当前安装版本，取不到就退化成 0 */
    val versionName: String by lazy {
        runCatching {
            @Suppress("DEPRECATION")
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { BuildConfig.VERSION_NAME }
    }

    /**
     * 检查更新。[force] = false 时受「自动检查」开关和 6 小时节流限制，
     * 用于启动时的静默检测；「我的」页手动点按走 [force] = true。
     */
    fun checkUpdate(force: Boolean = false) {
        if (_update.value is UpdateState.Checking) return
        if (!force) {
            if (!store.autoUpdateCheck) return
            val elapsed = System.currentTimeMillis() - store.lastUpdateCheck
            if (elapsed in 0 until CHECK_INTERVAL_MS) return
        }
        _update.value = UpdateState.Checking
        scope.launch {
            // 默认先走 Cloudflare 官网（国内更稳），失败再回退 GitHub Releases
            val preferred = ReleaseSource.of(store.updateSource)?.let { listOf(it) }
                ?: ReleaseSource.ORDER
            val result = ReleaseApi.latestAny(deviceAbis(), preferred)
            store.lastUpdateCheck = System.currentTimeMillis()
            _update.value = when (result) {
                is ReleaseResult.NoRelease -> UpdateState.NoRelease
                is ReleaseResult.Failed -> UpdateState.Failed(result.message)
                is ReleaseResult.Ok -> {
                    val info = result.info
                    when {
                        !ReleaseApi.isNewer(info.version, versionName) -> UpdateState.Latest
                        store.ignoredVersion == info.version -> UpdateState.Ignored
                        else -> UpdateState.Found(info)
                    }
                }
            }
        }
    }

    /** 忽略某个版本：本机不再提示，直到出现更新的版本 */
    fun ignoreUpdate(version: String) {
        store.ignoredVersion = version
        val cur = _update.value
        if (cur is UpdateState.Found && cur.info.version == version) _update.value = UpdateState.Ignored
    }

    fun setAutoUpdateCheck(on: Boolean) {
        store.autoUpdateCheck = on
        if (on) checkUpdate(force = true) else if (_update.value is UpdateState.Checking) {
            _update.value = UpdateState.Idle
        }
    }

    /**
     * 设备支持的 ABI，按优先级排列，用于挑选对应架构的安装包。
     *
     * arm64-v8a 始终排第一：绝大多数在用手机都是 64 位 ARM，64 位包体积更小、
     * 运行也更稳；真机上报的顺序理论上已包含它，但个别 ROM/模拟器会把它排在后面，
     * 这里显式前置，避免装了 32 位包。
     */
    private fun deviceAbis(): List<String> {
        val reported = runCatching { Build.SUPPORTED_ABIS.toList() }.getOrDefault(emptyList())
        return ReleaseApi.preferArm64(reported)
    }

    private companion object {
        const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    }
}
