package com.geekrainy.glhub.data

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI

object Parser {

    private fun num(s: String?): String? = s?.trim()?.takeIf { it.isNotEmpty() }

    /** 通用提示页文字（登录失败、收藏成功、板块不存在等） */
    fun notice(doc: Document): String? =
        doc.selectFirst("div.jump_c p.one")?.text()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("div.jump_c")?.text()?.takeIf { it.isNotBlank() }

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
        return Forum(
            fid = fid,
            name = nameEl.text().trim(),
            icon = icon?.let { if (it.startsWith("http")) it else abs(Site.BASE, it) },
            threads = stats.getOrNull(0),
            posts = stats.getOrNull(1),
            lastPost = stats.getOrNull(2),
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

    private fun parseThreadLi(li: Element): ThreadItem? {
        val titleEl = li.selectFirst("h3.bus_wtf_tt") ?: return null
        val anchor = li.selectFirst("a[href*=viewthread]") ?: return null
        val tid = hrefTid(anchor.attr("href")) ?: return null
        val badges = mutableListOf<String>()
        li.selectFirst("span.icon_top")?.text()?.takeIf { it.isNotBlank() }?.let { badges += it }
        li.selectFirst("span.icon_jing")?.text()?.takeIf { it.isNotBlank() }?.let { badges += it }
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

        fun flush() {
            if (buf.isNotEmpty()) {
                val t = buf.toString()
                    .replace('\u00A0', ' ')
                    .replace('\u3000', ' ')
                    .replace(Regex("[ \t]*\n[ \t\n]*"), "\n")
                    .trim()
                if (t.isNotBlank()) segs += Seg.Text(t)
                buf.clear()
            }
        }

        fun walk(el: Element) {
            for (node in el.childNodes()) {
                when {
                    node is org.jsoup.nodes.TextNode -> buf.append(node.text())
                    node is Element -> when {
                        node.tagName() == "br" -> buf.append('\n')
                        node.tagName() == "img" -> {
                            flush()
                            val raw = listOf("zoomfile", "file", "data-src", "src2", "src")
                                .map { node.attr(it) }
                                .firstOrNull { it.isNotBlank() }
                            val url = abs(base, raw)
                            if (url != null && !isIcon(url)) segs += Seg.Image(url)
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
        val m = Regex("discuz_uid = '(\\d+)'").find(doc.outerHtml())
        return m?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    }
}
