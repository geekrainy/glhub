package com.geekrainy.glhub.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 登录信息 + 本地订阅 + 浏览历史，全部落在 SharedPreferences 里 */
class Store(context: Context) {

    private val prefs = context.getSharedPreferences("glhub_app", Context.MODE_PRIVATE)

    var login: LoginState?
        get() {
            val uid = prefs.getLong("uid", 0L)
            val name = prefs.getString("username", null) ?: return null
            if (uid <= 0L) return null
            return LoginState(uid, name, prefs.getString("avatar", null))
        }
        set(v) {
            prefs.edit().apply {
                if (v == null) {
                    remove("uid"); remove("username"); remove("avatar"); remove("formhash")
                } else {
                    putLong("uid", v.uid); putString("username", v.username); putString("avatar", v.avatar)
                }
            }.apply()
        }

    var formhash: String?
        get() = prefs.getString("formhash", null)
        set(v) {
            prefs.edit().apply { if (v == null) remove("formhash") else putString("formhash", v) }.apply()
        }

    // ---- 板块浏览设定（排序 / 分类 / 置顶帖）----

    fun filterOf(fid: Int): ForumFilter = runCatching {
        val raw = prefs.getString("filter_$fid", null) ?: return ForumFilter()
        val o = JSONObject(raw)
        ForumFilter(
            sort = SortMode.entries.firstOrNull { it.name == o.optString("sort") } ?: SortMode.NEW,
            typeId = o.optInt("typeId", 0).takeIf { it > 0 },
            showSticky = o.optBoolean("sticky", true),
        )
    }.getOrDefault(ForumFilter())

    fun saveFilter(fid: Int, f: ForumFilter) {
        prefs.edit().putString(
            "filter_$fid",
            JSONObject().put("sort", f.sort.name).put("typeId", f.typeId ?: 0).put("sticky", f.showSticky).toString()
        ).apply()
    }

    /**
     * 底栏固定的板块。只保留一个，且固定后排在底栏第一位——
     * 底栏位置本来就紧张，多个固定板块会把「论坛/收藏/我的」挤成省略号。
     * 旧版本可能存了多个，这里 take(1) 顺手把历史数据收敛成一个。
     *
     * 板块名跟着固定记录一起存：固定和订阅是两件独立的事，
     * 不能再去订阅列表里反查名字——那样退订之后底栏就找不回这个板块了。
     */
    fun pinned(): List<Forum> = runCatching {
        val raw = prefs.getString(KEY_PINNED, null)
        if (!raw.isNullOrBlank()) {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Forum(
                    fid = o.getInt("fid"),
                    name = o.optString("name"),
                    icon = o.optString("icon").ifBlank { null },
                )
            }.distinctBy { it.fid }.take(MAX_PINNED)
        } else {
            // 旧版本固定的是 fid 逗号串（当时固定前必须先订阅），从订阅里补上名字后升级
            val subs = subs().forums
            (prefs.getString(KEY_PINNED_LEGACY, "") ?: "")
                .split(',').mapNotNull { it.trim().toIntOrNull() }
                .distinct().take(MAX_PINNED)
                .map { fid -> Forum(fid = fid, name = subs.firstOrNull { it.fid == fid }?.name.orEmpty()) }
        }
    }.getOrDefault(emptyList())

    fun savePinned(list: List<Forum>) {
        val arr = JSONArray()
        list.distinctBy { it.fid }.take(MAX_PINNED).forEach {
            arr.put(JSONObject().put("fid", it.fid).put("name", it.name).put("icon", it.icon ?: ""))
        }
        prefs.edit().putString(KEY_PINNED, arr.toString()).remove(KEY_PINNED_LEGACY).apply()
    }

    /** 帖子回复是否倒序展示（最新回复在最上面） */
    var threadDesc: Boolean
        get() = prefs.getBoolean("thread_desc", false)
        set(v) {
            prefs.edit().putBoolean("thread_desc", v).apply()
        }

    companion object {
        const val MAX_PINNED = 1

        /** 固定板块（JSON 数组：fid / name / icon） */
        private const val KEY_PINNED = "pinned_forums"

        /** 旧版本的固定记录（fid 逗号串），只用于读取时迁移 */
        private const val KEY_PINNED_LEGACY = "pinned"

        /** 「最近浏览」最多保留条数 */
        const val MAX_HISTORY = 10

        /** 已访问标记上限：只用于列表的已读判定，与最近浏览分开 */
        const val MAX_VISITED = 500
    }

    // ---- 订阅 / 收藏 ----

    data class Subs(val forums: List<Forum>, val threads: List<ThreadItem>)

    fun subs(): Subs {
        val forums = runCatching {
            val arr = JSONArray(prefs.getString("sub_forums", "[]"))
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Forum(fid = o.getInt("fid"), name = o.getString("name"), icon = o.optString("icon").ifBlank { null })
            }
        }.getOrDefault(emptyList())
        val threads = runCatching {
            val arr = JSONArray(prefs.getString("sub_threads", "[]"))
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ThreadItem(
                    tid = o.getLong("tid"),
                    title = o.getString("title"),
                    author = o.optString("author").ifBlank { null },
                    preview = o.optString("preview").ifBlank { null },
                    replies = o.optString("replies").ifBlank { null },
                )
            }
        }.getOrDefault(emptyList())
        return Subs(forums, threads)
    }

    fun saveSubs(s: Subs) {
        val fa = JSONArray()
        s.forums.forEach { fa.put(JSONObject().put("fid", it.fid).put("name", it.name).put("icon", it.icon ?: "")) }
        val ta = JSONArray()
        s.threads.forEach {
            ta.put(
                JSONObject().put("tid", it.tid).put("title", it.title).put("author", it.author ?: "")
                    .put("preview", it.preview ?: "").put("replies", it.replies ?: "")
            )
        }
        prefs.edit().putString("sub_forums", fa.toString()).putString("sub_threads", ta.toString()).apply()
    }

    fun toggleForumSub(forum: Forum): Boolean {
        val s = subs()
        val exists = s.forums.any { it.fid == forum.fid }
        val list = if (exists) s.forums.filterNot { it.fid == forum.fid } else listOf(forum) + s.forums
        saveSubs(s.copy(forums = list))
        // 只动订阅：固定（底栏入口）是另一个独立设定，取消订阅不连带取消固定
        return !exists
    }

    fun toggleThreadSub(t: ThreadItem): Boolean {
        val s = subs()
        val exists = s.threads.any { it.tid == t.tid }
        val list = if (exists) s.threads.filterNot { it.tid == t.tid } else listOf(t) + s.threads
        saveSubs(s.copy(threads = list))
        return !exists
    }

    fun isForumSub(fid: Int) = subs().forums.any { it.fid == fid }
    fun isThreadSub(tid: Long) = subs().threads.any { it.tid == tid }

    // ---- 浏览历史 ----

    fun history(): List<ThreadItem> = runCatching {
        val arr = JSONArray(prefs.getString("history", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ThreadItem(
                tid = o.getLong("tid"),
                title = o.getString("title"),
                author = o.optString("author").ifBlank { null },
            )
        }
    }.getOrDefault(emptyList())

    fun pushHistory(t: ThreadItem) {
        val list = (listOf(t) + history().filterNot { it.tid == t.tid }).take(MAX_HISTORY)
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("tid", it.tid).put("title", it.title).put("author", it.author ?: "")) }
        prefs.edit().putString("history", arr.toString()).apply()
    }

    fun clearHistory() = prefs.edit().remove("history").apply()

    // ---- 已访问标记 ----

    /**
     * 访问过的帖子：tid -> 访问时的回复数。
     *
     * 只存「看过」这件事不够——之后有人回复了就应该重新变成未读，所以把当时的回复数一起记下来，
     * 列表里拿现在的回复数跟它比：没变多才算已读。
     */
    fun visited(): Map<Long, Int> = runCatching {
        val arr = JSONArray(prefs.getString("visited", "[]"))
        buildMap {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                put(o.getLong("tid"), o.optInt("replies", 0))
            }
        }
    }.getOrDefault(emptyMap())

    /** 记一次访问；最近访问的排在前面，超出上限的旧记录丢弃 */
    fun markVisited(tid: Long, replies: Int) {
        val list = (listOf(tid to replies) + visited().toList().filterNot { it.first == tid })
            .take(MAX_VISITED)
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("tid", it.first).put("replies", it.second)) }
        prefs.edit().putString("visited", arr.toString()).apply()
    }

    fun clearVisited() = prefs.edit().remove("visited").apply()

    // ---- 更新检测 ----

    /** 启动时自动检查更新 */
    var autoUpdateCheck: Boolean
        get() = prefs.getBoolean("auto_update", true)
        set(v) {
            prefs.edit().putBoolean("auto_update", v).apply()
        }

    /** 用户主动忽略的版本号，不再提示 */
    var ignoredVersion: String?
        get() = prefs.getString("ignored_version", null)
        set(v) {
            prefs.edit().apply { if (v.isNullOrBlank()) remove("ignored_version") else putString("ignored_version", v) }
                .apply()
        }

    /** 上次检查更新的时间戳（毫秒），用来做节流 */
    var lastUpdateCheck: Long
        get() = prefs.getLong("last_update_check", 0L)
        set(v) {
            prefs.edit().putLong("last_update_check", v).apply()
        }

    /**
     * 更新检查走的下载源（[ReleaseSource] 的名字）。
     * 空表示自动：先官网、失败再回退 GitHub。给国内网络环境留一个手动切换的出口。
     */
    var updateSource: String?
        get() = prefs.getString("update_source", null)
        set(v) {
            prefs.edit().apply {
                if (v.isNullOrBlank()) remove("update_source") else putString("update_source", v)
            }.apply()
        }
}
