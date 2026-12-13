package com.geekrainy.glhub.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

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
            LoginState(uid, name, store.login?.avatar).also {
                store.login = it
                store.formhash = formhashOf(page.doc) ?: store.formhash
            }
        }
    }

    /**
     * 登录。
     *
     * 关键点：Discuz 登录成功后返回的是「提示跳转页」，那一页是在设置 Cookie 之前渲染的，
     * 里面的 `discuz_uid` 仍是 `0`，所以不能只看这一页判断成败。这里在拿不到 uid 时
     * 主动再请求一次论坛首页确认会话，并顺手取登录态的 formhash——用游客阶段的 formhash
     * 去回帖会被论坛判为无效，表现出来就是「登录了但登录态没生效」。
     */
    suspend fun login(username: String, password: String, questionId: Int = 0, answer: String = ""): ActionResult =
        withContext(Dispatchers.IO) {
            if (username.isBlank() || password.isBlank()) {
                return@withContext ActionResult(false, "用户名和密码不能为空")
            }
            var lastMsg: String? = null
            // 表单串（loginhash / formhash）绑在会话上，过期或被网关挡掉时重取一次表单再提交
            repeat(2) { attempt ->
                val page = runCatching {
                    http.get("member.php?mod=logging&action=login&mobile=2")
                }.getOrNull()
                val form = page?.doc?.selectFirst("form#loginform")
                if (form == null) {
                    return@withContext ActionResult(
                        false,
                        page?.doc?.let { Parser.notice(it) }?.takeIf { it.isNotBlank() }
                            ?: "登录页打不开，请检查网络后重试",
                    )
                }
                val action = form.attr("action")
                val formhash = form.selectFirst("input[name=formhash]")?.attr("value").orEmpty()
                val referer = form.selectFirst("input[name=referer]")?.attr("value").orEmpty()
                    .ifBlank { Site.BASE }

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
                lastMsg = Parser.notice(res.doc)

                val postUid = Parser.uidOf(res.doc)
                if (postUid > 0L) {
                    return@withContext succeed(postUid, lastMsg, username, formhashOf(res.doc) ?: formhash)
                }
                // 密码错误这类明确失败就别再发校验请求了，免得白跑一次网络还多记一次失败
                if (looksWrongPassword(lastMsg)) {
                    return@withContext ActionResult(false, lastMsg!!)
                }
                // 提示页 uid 是 0 不代表登录失败：独立确认一次会话
                val verified = verifySession()
                if (verified.uid > 0L) {
                    return@withContext succeed(verified.uid, lastMsg, username, verified.formhash)
                }
                if (attempt == 0 && looksRetryable(lastMsg)) return@repeat
            }
            ActionResult(false, lastMsg?.takeIf { it.isNotBlank() } ?: "登录失败，请检查用户名或密码")
        }

    private fun succeed(uid: Long, msg: String?, username: String, formhash: String?): ActionResult {
        val realName = Regex("欢迎您回来[，,]\\s*([^，,。\\s]+)").find(msg ?: "")
            ?.groupValues?.get(1)?.trim().orEmpty().ifBlank { username }
        store.login = LoginState(
            uid,
            realName,
            "https://gaoloumi.cc/uc_server/avatar.php?uid=$uid&size=middle",
        )
        // formhash 跟 uid+会话绑定：登录成功必须换成登录后的那枚，游客那枚回帖会被拒
        store.formhash = formhash?.takeIf { it.isNotBlank() }
        return ActionResult(true, msg?.takeIf { it.isNotBlank() } ?: "登录成功")
    }

    private fun formhashOf(doc: Document): String? =
        doc.selectFirst("input[name=formhash]")?.attr("value")?.takeIf { it.isNotBlank() }

    /** 密码/账号本身不对，重试没有意义 */
    private fun looksWrongPassword(msg: String?): Boolean {
        val t = msg ?: return false
        return t.contains("登录失败") || t.contains("密码") || t.contains("尝试")
    }

    /** 提示语像「表单验证串不符 / 请求来路不正确 / 网关挡了」这类技术性问题，值得重取表单再试一次 */
    private fun looksRetryable(msg: String?): Boolean {
        if (msg.isNullOrBlank()) return true
        return listOf("来路", "表单验证", "请求", "返回", "刷新", "重新提交", "稍后")
            .any { msg.contains(it) }
    }

    private data class Session(val uid: Long, val formhash: String?)

    /**
     * 独立确认会话：请求一次论坛首页读 uid 和 formhash。
     * 站点偶尔会抽风（超时/网关 502），重试两轮再下结论。
     */
    private fun verifySession(): Session {
        repeat(2) { round ->
            if (round > 0) runCatching { Thread.sleep(400) }
            val page = runCatching { http.get("forum.php?mobile=2") }.getOrNull() ?: return@repeat
            val uid = Parser.uidOf(page.doc)
            if (uid > 0L) return Session(uid, formhashOf(page.doc))
        }
        return Session(0L, null)
    }

    fun logout() {
        http.cookies.clear()
        store.login = null
        store.formhash = null
    }

    // ---------------- 回帖 ----------------

    /**
     * 回帖。[repPid] 非空表示「回复某一层楼」，会带上那一层的引用。
     *
     * 为什么不能只在 URL 上带 `reppost`：Discuz 只在渲染回复页时读它，真正落库时看的是表单里的
     * `noticetrimstr`（引用正文）和 `noticeauthor`（被回复人，服务端 authcode 加密）。
     * 少了这两个字段，服务端就把这次提交当普通回帖——所以之前「回复楼层」看起来没生效。
     * 现在的做法是：先 GET 该楼层的回复页（`repquote=<pid>`，与网页版「回复」一致，带引用），
     * 把表单的提交地址和隐藏字段原样取下来，再连同正文提交。
     */
    suspend fun reply(
        fid: Int,
        tid: Long,
        message: String,
        repPid: Long? = null,
    ): ActionResult = withContext(Dispatchers.IO) {
        if (message.isBlank()) return@withContext ActionResult(false, "回复内容不能为空")
        if (store.login == null) return@withContext ActionResult(false, "请先登录后再回帖")

        // 抓回复页失败（网络、权限、该层不可引用）时退回普通回帖，至少别把回复丢掉
        val form = repPid?.let { pid -> runCatching { replyForm(fid, tid, pid) }.getOrNull() }
        val action = form?.first
            ?: "forum.php?mod=post&action=reply&fid=$fid&tid=$tid&replysubmit=yes&mobile=2"
        val formhash = form?.second?.get("formhash")?.takeIf { it.isNotBlank() }
            ?: ensureFormhash(tid, fid)
            ?: return@withContext ActionResult(false, "无法获取 formhash，请重新打开帖子")
        val res = http.post(
            action,
            buildMap {
                form?.second?.let { putAll(it) }
                put("formhash", formhash)
                put("message", message)
                put("posttime", (System.currentTimeMillis() / 1000).toString())
                // 没抓到表单时仍按老样子带上 reppost，能生效的站点照样能回复
                if (form == null && repPid != null) put("reppost", repPid.toString())
            },
            referer = "forum.php?mod=viewthread&tid=$tid&mobile=2",
        )
        if (Parser.uidOf(res.doc) == 0L) return@withContext ActionResult(false, "登录态已失效，请重新登录")
        val msg = Parser.notice(res.doc).orEmpty()
        val ok = msg.isEmpty() || msg.contains("成功")
        ActionResult(ok, msg.ifBlank { if (ok) "回复成功" else "回复失败" })
    }

    /**
     * 取「回复某一层楼」的表单。用 `repquote`（引用，和网页版楼层上的「回复」一致），
     * 这样回复里能看出是在回哪一层；拿到的表单里没有引用字段就当作失败。
     */
    private fun replyForm(fid: Int, tid: Long, pid: Long): Pair<String, Map<String, String>>? {
        val page = http.get("forum.php?mod=post&action=reply&fid=$fid&tid=$tid&repquote=$pid&mobile=2")
        val parsed = Parser.replyForm(page.doc) ?: return null
        val hidden = parsed.second
        if (hidden["noticetrimstr"].isNullOrBlank() && hidden["noticeauthor"].isNullOrBlank()) return null
        return parsed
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
