package com.geekrainy.glhub.data

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI

object Parser {

    /** 没套 <a> 的裸链接也要能点：Discuz 有时会把地址当纯文本吐出来 */
    private val bareUrl = Regex("""https?://[^\s<>"'）】]+""")

    private fun num(s: String?): String? = s?.trim()?.takeIf { it.isNotEmpty() }

    /** 链接显示文字压成一行，避免锚文本里的换行把正文撑出莫名的空行 */
    private fun linkLabel(s: String): String = s
        .replace('\u00A0', ' ')
        .replace('\u3000', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()

    /** 中文标点紧跟 URL 时属于正文，不能算进地址里 */
    private fun trimUrlTail(url: String): String = url.trimEnd(
        '。', '，', '；', '：', '！', '？', '、', '.', ',', ';', ':', '!', '?',
        ')', '（', '(', ']', '[', '}', '{', '"', '\'', '”', '“', '》', '《'
    )

    /**
     * 通用提示页文字（登录失败、收藏成功、板块不存在等）。
     *
     * 提示页的结构不止一种：常见的是 `div.jump_c p.one`，但也有只放 `<h3>` / `<p>` 的版本。
     * 取不到 `p.one` 时直接拿整个 `div.jump_c` 会把「[ 点击这里返回上一页 ]」这类导航文字
     * 一起塞给用户，看起来就像「只提示返回上一页」，所以这里按优先级逐层降级并清掉提示语。
     */
    fun notice(doc: Document): String? {
        val node = sequenceOf(
            "div.jump_c p.one",
            "div.jump_c h3",
            "div.alert_error",
            "div.alert_info",
            "div.alert_right",
            "div.jump_c p",
            "div.jump_c",
        ).mapNotNull { doc.selectFirst(it)?.takeIf { el -> el.text().isNotBlank() } }
            .firstOrNull() ?: return null
        return cleanNotice(node.text()).takeIf { it.isNotBlank() }
    }

    /**
     * 回复表单：提交地址 + 全部隐藏字段。
     *
     * Discuz 只有在**渲染回复页**那一步才认 `reppost` / `repquote`，真正提交时看的是表单里的
     * `noticetrimstr` / `noticeauthor`（引用的正文、要通知谁）。`noticeauthor` 是服务端
     * authcode 加密过的，客户端算不出来，所以「回复某一层楼」必须先把这个表单抓下来再原样提交。
     */
    fun replyForm(doc: Document): Pair<String, Map<String, String>>? {
        val form = doc.selectFirst("form#postform")
            ?: doc.selectFirst("form[action*=action=reply]")
            ?: return null
        val action = form.attr("action").trim()
        if (action.isEmpty()) return null
        val hidden = form.select("input[type=hidden]").mapNotNull { el ->
            val name = el.attr("name").trim()
            if (name.isEmpty()) null else name to el.attr("value")
        }.toMap()
        if (hidden["formhash"].isNullOrBlank()) return null
        return action to hidden
    }

    /** 提示页里夹带的「点击这里返回上一页」「浏览器没有自动跳转」不是正文 */
    private fun cleanNotice(raw: String): String = raw
        .replace('\u00A0', ' ')
        .replace('\u3000', ' ')
        .replace(Regex("\\[[^\\]]*返回[^\\]]*]"), " ")
        .replace(Regex("如果您的浏览器没有自动跳转[^。]*。?"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun hrefFid(href: String?): Int? =
        Regex("fid=(\\d+)").find(href ?: "")?.groupValues?.get(1)?.toIntOrNull()

    private fun hrefTid(href: String?): Long? =
        Regex("tid=(\\d+)").find(href ?: "")?.groupValues?.get(1)?.toLongOrNull()

    private fun hrefUid(href: String?): Long? =
        Regex("uid=(\\d+)").find(href ?: "")?.groupValues?.get(1)?.toLongOrNull()

    private fun abs(base: String, url: String?): String? {
        val u = url?.trim().takeIf { !it.isNullOrEmpty() } ?: return null
        if (u.startsWith("http")) return u
        if (u.startsWith("//")) return "https:$u"
        return runCatching { URI(base).resolve(u).toString() }.getOrNull()
    }

    // ---------------- 板块首页 ----------------

    fun forumGroups(doc: Document): List<ForumGroup> {
        val out = mutableListOf<ForumGroup>()
        val blocks = doc.select("div.bus_forumbd")
        for (block in blocks) {
            val name = block.selectFirst("div.subforumshow h2")?.text()?.trim()
                ?: block.selectFirst("h2")?.text()?.trim()
                ?: "论坛"
            val forums = block.select("li").mapNotNull { parseForumLi(it) }
            if (forums.isNotEmpty()) out += ForumGroup(name, forums)
        }
        if (out.isEmpty()) {
            // 兜底：某些页面直接平铺板块
            val forums = doc.select("li").mapNotNull { parseForumLi(it) }
            if (forums.isNotEmpty()) out += ForumGroup("全部板块", forums.distinctBy { it.fid })
        }
        return out
    }

    private fun parseForumLi(li: Element): Forum? {
        val nameEl = li.selectFirst("div.bus_name") ?: return null
        val anchor = li.selectFirst("div.bus_forum_txt a[href]") ?: return null
        val href = anchor.attr("href")
        val fid = hrefFid(href) ?: return null
        val iconEl = li.selectFirst("div.bus_forum_pic img")
        val icon = num(iconEl?.attr("src2"))?.takeIf { it.isNotBlank() }
            ?: num(iconEl?.attr("src"))?.takeIf { it.isNotBlank() && it != "null" }
        val stats = li.select("em").map { em ->
            em.selectFirst("span[title]")?.attr("title") ?: em.text()
        }.filter { it.isNotBlank() && it != "/" }
        // span.num 是 Discuz 给当前用户标的新帖数，没有就留空
        val newCount = li.selectFirst("span.num")?.text()?.trim()?.takeIf { it.isNotBlank() && it != "0" }
        return Forum(
            fid = fid,
            name = nameEl.text().trim(),
            icon = icon?.let { if (it.startsWith("http")) it else abs(Site.BASE, it) },
            threads = stats.getOrNull(0),
            posts = stats.getOrNull(1),
            lastPost = stats.getOrNull(2),
            newCount = newCount,
        )
    }

    // ---------------- 板块帖子列表 ----------------

    fun forumPage(doc: Document, fid: Int): ForumPage {
        val notice = notice(doc)
        val title = doc.select("nav.bus_path a[href*=forumdisplay]").lastOrNull()?.text()?.trim()
            ?: doc.title().substringAfter("-").substringBefore("-").trim()
        val crumbs = doc.select("nav.bus_path a[href]").map {
            Crumb(it.text().trim(), abs(Site.BASE, it.attr("href")))
        }
        val subForums = doc.select("div.bus_forum li").mapNotNull { parseForumLi(it) }
        val types = threadTypes(doc)
        val threads = doc.select("ul#waterfall > li").ifEmpty { doc.select("div.mobanbus_list li") }
            .mapNotNull { parseThreadLi(it) }
        val (page, total) = pagination(doc)
        return ForumPage(
            fid = fid,
            name = title.ifBlank { crumbs.lastOrNull()?.name ?: "板块" },
            crumbs = crumbs,
            subForums = subForums,
            types = types,
            threads = threads,
            page = page,
            totalPages = total,
            notice = notice,
        )
    }

    /**
     * 板块内的主题分类栏：ul#thread_types 里的「全部分类 + 各分类(数量)」。
     * 注意 Discuz 在已按分类筛选时，当前分类那个链接不带 typeid（href 退回「全部」），
     * 这里用 typeId = -1 标记它，由上层用当前筛选值补回。
     */
    private fun threadTypes(doc: Document): List<ThreadType> =
        doc.select("ul#thread_types li").mapNotNull { li ->
            if (li.id() == "ttp_all") return@mapNotNull null
            val a = li.selectFirst("a[href]") ?: return@mapNotNull null
            val name = a.clone().apply { select("span").remove() }.text().trim()
            if (name.isBlank()) return@mapNotNull null
            val typeId = Regex("typeid=(\\d+)").find(a.attr("href"))
                ?.groupValues?.get(1)?.toIntOrNull() ?: -1
            ThreadType(
                typeId = typeId,
                name = name,
                count = a.selectFirst("span.num")?.text()?.trim()?.trim('(', ')'),
            )
        }.distinctBy { it.name }

    /**
     * 「置顶 / 精华」这类角标：Discuz 用 `span.icon_top`、`span.icon_jing` 承载，
     * 列表页和帖子页共用同一套识别规则，两处显示才不会对不上。
     */
    private fun badgesOf(root: Element): List<String> = buildList {
        root.select("span.icon_top, em.icon_top, span.icon_jing, em.icon_jing").forEach { el ->
            val text = el.text().trim()
            if (text.isNotEmpty() && !contains(text)) add(text)
        }
    }

    private fun parseThreadLi(li: Element): ThreadItem? {
        val titleEl = li.selectFirst("h3.bus_wtf_tt") ?: return null
        val anchor = li.selectFirst("a[href*=viewthread]") ?: return null
        val tid = hrefTid(anchor.attr("href")) ?: return null
        val badges = badgesOf(li)
        val auth = li.selectFirst("div.auth")
        var views: String? = null
        var replies: String? = null
        if (auth != null) {
            val cite = auth.selectFirst("cite")
            val nums = Regex("\\d+").findAll(cite?.text() ?: "").map { it.value }.toList()
            views = nums.getOrNull(0)
            replies = cite?.select("a")?.text()?.takeIf { it.isNotBlank() } ?: nums.getOrNull(1)
        }
        val author = auth?.select("a[href*=uid]")?.lastOrNull()?.text()?.trim()
        return ThreadItem(
            tid = tid,
            title = titleEl.text().trim(),
            preview = li.selectFirst("div.bus_pre")?.text()?.trim()?.takeIf { it.isNotBlank() },
            author = author,
            views = views,
            replies = replies,
            badges = badges,
        )
    }

    private fun pagination(doc: Document): Pair<Int, Int> {
        val pg = doc.selectFirst("div.pg")
        val pgText = pg?.text() ?: ""
        val titleAttr = pg?.selectFirst("span[title*=页]")?.attr("title").orEmpty()
        val total = Regex("共\\s*(\\d+)\\s*页").find(titleAttr)?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("共\\s*(\\d+)\\s*页").find(pgText)?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("/\\s*(\\d+)\\s*页").find(pgText)?.groupValues?.get(1)?.toIntOrNull()
            ?: pg?.selectFirst("a.last")?.text()?.filter { it.isDigit() }?.toIntOrNull()
            ?: 1
        val current = pg?.selectFirst("strong")?.text()?.trim()?.toIntOrNull()
            ?: Regex("value=\"(\\d+)\"").find(pg?.selectFirst("input[name=custompage]")?.outerHtml() ?: "")
                ?.groupValues?.get(1)?.toIntOrNull()
            ?: 1
        return current to maxOf(total, current)
    }

    // ---------------- 帖子详情 ----------------

    fun threadDetail(doc: Document, tid: Long): ThreadDetail {
        val notice = notice(doc)
        val title = doc.selectFirst("div.bus_viewtt h2")?.text()?.trim()
            ?: doc.title().substringAfter(" - ").substringBefore(" - ").trim()
        val hf = doc.select("div.bus_hf span").map { it.text() }
        var replies: String? = null
        var views: String? = null
        for (s in hf) {
            if (s.contains("回复")) replies = s.filter { it.isDigit() }
            if (s.contains("查看")) views = s.filter { it.isDigit() }
        }
        val formAction = doc.selectFirst("form#fastpostform")?.attr("action")
        val fid = hrefFid(formAction)
        // 帖子页顶部偶尔也带「置顶 / 精华」标记（Discuz 的 icon_top / icon_jing 小图标），
        // 有就带到头部，和板块列表保持一致的视觉语言；没有就空着（调用方会拿列表里记的那份补上）。
        val badges = badgesOf(doc.selectFirst("div.bus_viewtt") ?: doc).ifEmpty { badgesOf(doc) }
        val formhash = doc.selectFirst("input[name=formhash]")?.attr("value")?.takeIf { it.isNotBlank() }
        val posts = doc.select("div.plc").mapNotNull { el ->
            val msg = el.selectFirst("div.message") ?: return@mapNotNull null
            val authi = el.selectFirst("ul.authi")
            val author = authi?.selectFirst("b a")?.text()?.trim()
                ?: el.selectFirst("a.bus_colora")?.text()?.trim()
                ?: "匿名"
            val pid = el.id().removePrefix("pid").toLongOrNull() ?: 0L
            val floor = authi?.selectFirst("em.bus_fr")?.text()?.trim()
            val dateEl = authi?.selectFirst("li.grey.rela")
            val date = dateEl?.ownText()?.trim()?.takeIf { it.isNotBlank() }
            PostItem(
                pid = pid,
                floor = floor,
                author = author,
                uid = hrefUid(authi?.selectFirst("b a")?.attr("href")),
                avatar = el.selectFirst("div.avatar img")?.let { abs(Site.BASE, it.attr("src")) },
                date = date,
                segments = messageSegments(msg, doc.baseUri()),
                isOp = el.hasClass("bus_viewbd"),
            )
        }
        val (page, total) = pagination(doc)
        return ThreadDetail(
            tid = tid,
            title = title,
            fid = fid,
            replies = replies,
            views = views,
            badges = badges,
            posts = posts,
            page = page,
            totalPages = total,
            formhash = formhash,
            crumbs = doc.select("nav.bus_path a[href]").map {
                Crumb(it.text().trim(), abs(Site.BASE, it.attr("href")))
            },
            notice = notice,
        )
    }

    /** 把帖子正文 HTML 转成便于 Compose 渲染的片段 */
    private fun messageSegments(msg: Element, base: String): List<Seg> {
        val root = msg.clone()
        root.select("i.pstatus, script, style, div.bus_box").remove()
        root.select("div.attach_nopermission, div.attach_nopermission_bottom").remove()
        // 登录后每层楼末尾会带一个「回复」入口（跳到该层的回帖页），它不是正文内容：
        // 按钮本身（id=replybtn_xxx / 指向 action=reply 的链接 / 内嵌的快速回帖表单）先整块摘掉，
        // 剩下没摘干净的再由 stripTrailingReplyButton() 按文字兜底。
        root.select(
            "[id^=replybtn], a[href*=action=reply], form, .fastpost, .bus_replybtn, .replybtn, .bus_reply"
        ).remove()
        val segs = mutableListOf<Seg>()
        val buf = StringBuilder()

        fun appendText(t: String) {
            if (t.isBlank()) return
            var cursor = 0
            for (m in bareUrl.findAll(t)) {
                if (m.range.first > cursor) segs += Seg.Text(t.substring(cursor, m.range.first))
                val url = trimUrlTail(m.value)
                segs += Seg.Link(url, url, parseThreadLink(url))
                cursor = m.range.last + 1
            }
            if (cursor < t.length) segs += Seg.Text(t.substring(cursor))
        }

        fun flush() {
            if (buf.isNotEmpty()) {
                val t = buf.toString()
                    .replace('\u00A0', ' ')
                    .replace('\u3000', ' ')
                    .replace(Regex("[ \t]*\n[ \t\n]*"), "\n")
                    .trim()
                appendText(t)
                buf.clear()
            }
        }

        // 正文图片：Discuz 会给每张图包一层 <a href="大图">，所以图片可能出现在 a 里面，
        // 抽成一个函数，walk 和 anchor 两条路径共用同一套取址 + 图标过滤规则。
        fun emitImage(el: Element) {
            flush()
            val raw = listOf("zoomfile", "file", "data-src", "src2", "src")
                .map { el.attr(it) }
                .firstOrNull { it.isNotBlank() }
            val url = abs(base, raw)
            if (url != null && !isIcon(url)) segs += Seg.Image(url)
        }

        fun walk(el: Element) {
            for (node in el.childNodes()) {
                when {
                    node is org.jsoup.nodes.TextNode -> buf.append(node.text())
                    node is Element -> when {
                        node.tagName() == "br" -> buf.append('\n')
                        node.tagName() == "img" -> emitImage(node)
                        node.tagName() == "a" -> {
                            val raw = node.attr("href").trim()
                            val openable = raw.isNotBlank() &&
                                !raw.startsWith("#") &&
                                !raw.startsWith("javascript:", ignoreCase = true) &&
                                !raw.startsWith("mailto:", ignoreCase = true) &&
                                !raw.startsWith("tel:", ignoreCase = true)
                            val href = if (openable) abs(base, raw) else null
                            val link = href?.takeIf { it.startsWith("http", ignoreCase = true) }
                            if (node.selectFirst("img") != null) {
                                // 链接里带图：图必须继续按图片渲染（骨架屏、点开缩放、失败重试都靠这个），
                                // 不能因为 a 的存在就变成一条「以地址为文字」的链接。
                                // 链接里如果还有文字，文字仍单独出一个可点片段。
                                flush()
                                val pending = StringBuilder()
                                fun flushPending() {
                                    val label = linkLabel(pending.toString())
                                    pending.clear()
                                    if (label.isBlank()) return
                                    if (link != null) segs += Seg.Link(label, link, parseThreadLink(link))
                                    else { buf.append(label); flush() }
                                }
                                for (child in node.childNodes()) {
                                    when {
                                        child is org.jsoup.nodes.TextNode -> pending.append(child.text())
                                        child is Element && child.tagName() == "img" -> {
                                            flushPending()
                                            emitImage(child)
                                        }
                                        child is Element && child.tagName() == "br" -> pending.append('\n')
                                        child is Element -> {
                                            flushPending()
                                            walk(child)
                                        }
                                    }
                                }
                                flushPending()
                            } else if (link != null) {
                                flush()
                                val label = linkLabel(node.text())
                                    .ifBlank { node.attr("title").trim() }
                                    .ifBlank { link }
                                segs += Seg.Link(label, link, parseThreadLink(link))
                            } else {
                                // 锚点、js 伪协议之类的就当普通文字，别丢内容
                                walk(node)
                            }
                        }
                        node.hasClass("quote") -> {
                            flush()
                            val q = quoteText(node)
                            // 游客的「附件需登录」提示不是引用内容，直接忽略
                            if (q.isNotBlank() && !q.contains("需要登录才可以下载或查看附件")) {
                                segs += Seg.Quote(q.take(600))
                            }
                        }
                        node.tagName() == "div" && (node.hasClass("blockcode") || node.hasClass("quote")) -> {
                            flush()
                            buf.append(node.text())
                            buf.append('\n')
                        }
                        else -> walk(node)
                    }
                }
            }
        }
        walk(root)
        flush()
        return stripTrailingReplyButton(segs)
    }

    /**
     * 兜底：正文最后一个文本片段如果以单独成行的「回复」结尾，说明回帖按钮的文字被解析进来了，去掉。
     *
     * 要求「回复」前面必须是空白、换行或整段就只有这两个字——「欢迎回复」这种正常句子不受影响。
     */
    private fun stripTrailingReplyButton(segs: MutableList<Seg>): List<Seg> {
        val idx = segs.indexOfLast { it is Seg.Text }
        if (idx < 0) return segs
        val t = (segs[idx] as Seg.Text).text
        val stripped = t.replace(Regex("(?:^|\\s)回复$"), "").trimEnd()
        if (stripped == t) return segs
        if (stripped.isBlank()) segs.removeAt(idx) else segs[idx] = Seg.Text(stripped)
        return segs
    }

    /**
     * 引用块的文字。
     *
     * Discuz 的结构是 `<div class="grey quote"><blockquote>引用: <a>用户名 发表于 时间</a><br />被引用的内容</blockquote></div>`。
     * 直接 `text()` 有两个问题：一是 `<br>` 被吃成空格，引用内容和「发表于」挤成一行；
     * 二是只 `removePrefix("引用")` 会剩下一个冒号顶在用户名前面（"：rexlee 发表于 …"）。
     * 这里自己遍历节点保留换行，并把「引用」连同后面紧跟的冒号一起去掉。
     */
    private fun quoteText(node: Element): String {
        val sb = StringBuilder()

        fun walk(el: Element) {
            for (child in el.childNodes()) {
                when {
                    child is org.jsoup.nodes.TextNode -> sb.append(child.text())
                    child is Element && child.tagName() == "br" -> sb.append('\n')
                    child is Element -> walk(child)
                }
            }
        }
        walk(node)
        return sb.toString()
            .replace('\u00A0', ' ')
            .replace('\u3000', ' ')
            .replace(Regex("[ \t]{2,}"), " ")
            .replace(Regex("[ \t]*\n[ \t\n]*"), "\n")
            .trim()
            .replace(Regex("^引用\\s*[:：]?\\s*"), "")
            .trim()
    }

    private fun isIcon(url: String): Boolean {
        val u = url.lowercase()
        return u.contains("/smiley/") || u.contains("static/image/common/") ||
            u.endsWith("none.gif") || u.contains("icon_") || u.contains("static/image/mobile")
    }

    // ---------------- 登录态 ----------------

    fun uidOf(doc: Document): Long {
        // 站点模板一般是 discuz_uid = '123'，也见过不带引号或等号两边空格的写法，都兼容
        val m = Regex("discuz_uid\\s*=\\s*'?(\\d+)'?").find(doc.outerHtml())
        return m?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    }
}
