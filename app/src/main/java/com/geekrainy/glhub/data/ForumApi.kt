package com.geekrainy.glhub.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

class ForumApi(private val http: Http, private val store: Store) {

    // ---------------- 浏览 ----------------

    suspend fun forumIndex(): List<ForumGroup> = withContext(Dispatchers.IO) {
        val page = http.get("forum.php?mobile=2")
        val groups = Parser.forumGroups(page.doc)
        if (groups.isEmpty()) {
            val msg = Parser.notice(page.doc) ?: "板块列表解析失败（HTTP ${page.code}）"
            throw IllegalStateException(msg)
        }
        groups
    }

    suspend fun forumPage(
        fid: Int,
        page: Int = 1,
        typeId: Int? = null,
        sort: SortMode = SortMode.NEW,
    ): ForumPage = withContext(Dispatchers.IO) {
        val p = http.get(forumListUrl(fid, page, typeId, sort))
        Parser.forumPage(p.doc, fid)
    }

    /**
     * 板块列表 URL。分类与精华可以叠加（&filter=typeid&typeid=X&digest=1），
     * 但 &filter 只能有一个值，所以精华在带分类时要走 digest=1 而不是 filter=digest。
     */
    private fun forumListUrl(fid: Int, page: Int, typeId: Int?, sort: SortMode): String {
        val sb = StringBuilder("forum.php?mod=forumdisplay&fid=$fid&mobile=2")
        if (typeId != null) {
            sb.append("&filter=typeid&typeid=$typeId")
            if (sort == SortMode.DIGEST) sb.append("&digest=1")
        } else if (sort == SortMode.DIGEST) {
            sb.append("&filter=digest")
        }
        when (sort) {
            SortMode.HEATS -> sb.append("&orderby=heats")
            SortMode.REPLIES -> sb.append("&orderby=replies")
            else -> {}
        }
        if (page > 1) sb.append("&page=$page")
        return sb.toString()
    }

    suspend fun thread(tid: Long, page: Int = 1): ThreadDetail = withContext(Dispatchers.IO) {
        val url = "forum.php?mod=viewthread&tid=$tid&page=$page&mobile=2"
        val p = http.get(url)
        val d = Parser.threadDetail(p.doc, tid)
        if (d.posts.isEmpty()) {
            throw IllegalStateException(d.notice ?: "帖子内容为空（HTTP ${p.code}）")
        }
        d.formhash?.let { if (Parser.uidOf(p.doc) > 0L) store.formhash = it }
        d
    }

    // ---------------- 登录 ----------------

    suspend fun checkLogin(): LoginState? = withContext(Dispatchers.IO) {
        val page = http.get("forum.php?mobile=2")
        val uid = Parser.uidOf(page.doc)
        if (uid <= 0L) {
            store.login = null
            null
        } else {
            val name = store.login?.username ?: "会员$uid"
            LoginState(uid, name, store.login?.avatar).also { store.login = it }
        }
    }

    suspend fun login(username: String, password: String, questionId: Int = 0, answer: String = ""): ActionResult =
        withContext(Dispatchers.IO) {
            if (username.isBlank() || password.isBlank()) return@withContext ActionResult(false, "用户名和密码不能为空")
            val page = http.get("member.php?mod=logging&action=login&mobile=2")
            val form = page.doc.selectFirst("form#loginform")
                ?: return@withContext ActionResult(false, Parser.notice(page.doc) ?: "未找到登录表单")
            val action = form.attr("action")
            val formhash = form.selectFirst("input[name=formhash]")?.attr("value").orEmpty()
            val referer = form.selectFirst("input[name=referer]")?.attr("value").orEmpty().ifBlank { Site.BASE }

            val res = http.post(
                action,
                listOf(
                    "formhash" to formhash,
                    "referer" to referer,
                    "fastloginfield" to "username",
                    "cookietime" to "2592000",
                    "username" to username,
                    "password" to password,
                    "questionid" to questionId.toString(),
                    "answer" to answer,
                ).toMap(),
                referer = "member.php?mod=logging&action=login&mobile=2",
            )
            val msg = Parser.notice(res.doc)
            val uid = Parser.uidOf(res.doc).takeIf { it > 0 } ?: verifyUid()

            if (uid > 0L) {
                val realName = Regex("欢迎您回来[，,]\\s*([^，,。\\s]+)").find(msg ?: "")
                    ?.groupValues?.get(1)?.trim().orEmpty().ifBlank { username }
                val state = LoginState(uid, realName, "https://gaoloumi.cc/uc_server/avatar.php?uid=$uid&size=middle")
                store.login = state
                store.formhash = formhash
                ActionResult(true, msg ?: "登录成功")
            } else {
                ActionResult(false, msg ?: "登录失败，请检查用户名或密码")
            }
        }

    private fun verifyUid(): Long = runCatching {
        Parser.uidOf(http.get("forum.php?mobile=2").doc)
    }.getOrDefault(0L)

    fun logout() {
        http.cookies.clear()
        store.login = null
        store.formhash = null
    }

    // ---------------- 回帖 ----------------

    /**
     * 回帖。[repPid] 非空表示「回复某一层楼」：Discuz 用 `reppost` 参数指定被回复的楼层，
     * 提交时 URL 与表单里都要带上。
     */
    suspend fun reply(
        fid: Int,
        tid: Long,
        message: String,
        repPid: Long? = null,
    ): ActionResult = withContext(Dispatchers.IO) {
        if (message.isBlank()) return@withContext ActionResult(false, "回复内容不能为空")
        if (store.login == null) return@withContext ActionResult(false, "请先登录后再回帖")
        val fh = ensureFormhash(tid, fid) ?: return@withContext ActionResult(false, "无法获取 formhash，请重新打开帖子")
        val res = http.post(
            "forum.php?mod=post&action=reply&fid=$fid&tid=$tid&replysubmit=yes&mobile=2" +
                (repPid?.let { "&reppost=$it" } ?: ""),
            buildMap {
                put("formhash", fh)
                put("message", message)
                put("posttime", (System.currentTimeMillis() / 1000).toString())
                if (repPid != null) put("reppost", repPid.toString())
            },
            referer = "forum.php?mod=viewthread&tid=$tid&mobile=2",
        )
        if (Parser.uidOf(res.doc) == 0L) return@withContext ActionResult(false, "登录态已失效，请重新登录")
        val msg = Parser.notice(res.doc).orEmpty()
        val ok = msg.isEmpty() || msg.contains("成功")
        ActionResult(ok, msg.ifBlank { if (ok) "回复成功" else "回复失败" })
    }

    // ---------------- 收藏（同步到论坛账号） ----------------

    suspend fun favoriteThread(tid: Long, formhash: String? = null): ActionResult = withContext(Dispatchers.IO) {
        favorite("thread", tid, formhash)
    }

    suspend fun favoriteForum(fid: Int, formhash: String? = null): ActionResult = withContext(Dispatchers.IO) {
        favorite("forum", fid.toLong(), formhash)
    }

    private fun favorite(type: String, id: Long, formhash: String?): ActionResult {
        if (store.login == null) return ActionResult(false, "未登录")
        var fh = formhash?.takeIf { it.isNotBlank() }
        if (fh == null) fh = store.formhash
        if (fh.isNullOrBlank()) fh = runCatching { fetchFormhashFromAnyThread() }.getOrNull()
        if (fh.isNullOrBlank()) return ActionResult(false, "无法获取 formhash")

        val res = http.post(
            "home.php?mod=spacecp&ac=favorite&type=$type&id=$id&mobile=2&handlekey=favbtn&inajax=1",
            mapOf("favoritesubmit" to "true", "formhash" to fh),
            referer = Site.BASE,
        )
        val cdata = Regex("<!\\[CDATA\\[(.*?)]]>", RegexOption.DOT_MATCHES_ALL)
            .find(res.body)?.groupValues?.get(1) ?: res.body
        val text = Jsoup.parse(cdata).text().trim()
        val ok = text.contains("成功") || text.contains("已经收藏") || text.contains("已收藏")
        return ActionResult(ok, text.ifBlank { if (ok) "已收藏" else "论坛收藏未同步" })
    }

    private fun fetchFormhashFromAnyThread(): String? {
        val page = http.get("forum.php?mobile=2")
        return page.doc.selectFirst("input[name=formhash]")?.attr("value")?.takeIf { it.isNotBlank() }
    }

    private fun ensureFormhash(tid: Long, fid: Int): String? {
        store.formhash?.takeIf { it.isNotBlank() }?.let { return it }
        val page = http.get("forum.php?mod=viewthread&tid=$tid&mobile=2")
        val fh = page.doc.selectFirst("input[name=formhash]")?.attr("value")?.takeIf { it.isNotBlank() }
        if (fh != null) store.formhash = fh
        return fh
    }

    // ---------------- 用户中心 ----------------

    suspend fun userStats(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val page = http.get("home.php?mod=space&mobile=2")
        page.doc.select("ul.bus_usermsg li, div.bus_user_info li, ul.user_info li").map {
            val t = it.text().trim()
            if (t.contains(":")) t.substringBefore(":") to t.substringAfter(":").trim()
            else if (t.contains("：")) t.substringBefore("：") to t.substringAfter("：").trim()
            else t to ""
        }.filter { it.first.isNotBlank() }
    }
}
