package com.geekrainy.glhub

import android.content.Context
import com.geekrainy.glhub.data.CookieStore
import com.geekrainy.glhub.data.Forum
import com.geekrainy.glhub.data.ForumApi
import com.geekrainy.glhub.data.Http
import com.geekrainy.glhub.data.LoginState
import com.geekrainy.glhub.data.Store
import com.geekrainy.glhub.data.ThreadItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 全局数据中心：网络、账号态、收藏与历史 */
class Repo(context: Context) {

    val store = Store(context)
    val http = Http(CookieStore(context))
    val api = ForumApi(http, store)

    private val _login = MutableStateFlow(store.login)
    val login: StateFlow<LoginState?> = _login.asStateFlow()

    private val _subs = MutableStateFlow(store.subs())
    val subs: StateFlow<Store.Subs> = _subs.asStateFlow()

    /** 底栏固定的板块 id，顺序即底栏顺序 */
    private val _pinned = MutableStateFlow(store.pinned())
    val pinned: StateFlow<List<Int>> = _pinned.asStateFlow()

    fun syncPinned() {
        _pinned.value = store.pinned()
    }

    fun setLogin(state: LoginState?) {
        store.login = state
        _login.value = state
    }

    /** 固定/取消固定板块到底栏，返回当前是否已固定 */
    fun togglePin(fid: Int): Boolean {
        val cur = _pinned.value
        val next = if (cur.contains(fid)) cur - fid else (cur + fid).take(Store.MAX_PINNED)
        store.savePinned(next)
        _pinned.value = next
        return next.contains(fid)
    }

    /** 本地订阅板块，返回是否新增 */
    fun toggleForumSub(forum: Forum): Boolean {
        val added = store.toggleForumSub(forum)
        _subs.value = store.subs()
        _pinned.value = store.pinned()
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

    fun logout() {
        api.logout()
        _login.value = null
    }
}
