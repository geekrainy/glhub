package com.geekrainy.glhub

import com.geekrainy.glhub.data.Parser
import com.geekrainy.glhub.data.Seg
import com.geekrainy.glhub.data.ThreadLinkTarget
import com.geekrainy.glhub.data.parseThreadLink
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 用抓下来的真实页面验证选择器，避免上线后解析不到内容 */
class ParserTest {

    private fun doc(name: String): Document {
        val bytes = javaClass.classLoader!!.getResourceAsStream(name)!!.readBytes()
        return Jsoup.parse(bytes.toString(Charsets.UTF_8), "https://gaoloumi.cc/")
    }

    @Test
    fun `板块首页能解析出分组和板块`() {
        val groups = Parser.forumGroups(doc("forum_index.html"))
        println("groups=" + groups.size)
        groups.take(3).forEach { g -> println("  " + g.name + " -> " + g.forums.map { it.name + "(" + it.fid + ")" }) }
        assertTrue("分组数量", groups.size >= 5)
        val all = groups.flatMap { it.forums }
        assertTrue("板块数量", all.size > 40)
        assertTrue("板块名非空", all.all { it.name.isNotBlank() })
        // 南京板块 fid=30 应存在
        assertTrue("应包含南京板块", all.any { it.fid == 30 && it.name.contains("南京") })
        val nanjing = all.first { it.fid == 30 }
        println("南京板块: $nanjing")
        assertNotNull(nanjing.threads)
    }

    @Test
    fun `板块列表能解析出帖子与分页`() {
        val page = Parser.forumPage(doc("forum_page.html"), 30)
        println("name=" + page.name + " page=" + page.page + "/" + page.totalPages + " threads=" + page.threads.size)
        page.threads.take(3).forEach { println("  " + it.badges + " " + it.title + " | " + it.author + " | 看" + it.views + " 回" + it.replies) }
        assertEquals("南京", page.name)
        assertTrue("帖子数量", page.threads.size >= 10)
        assertTrue("标题非空", page.threads.all { it.title.isNotBlank() })
        assertTrue("tid 有效", page.threads.all { it.tid > 1000 })
        assertTrue("总页数", page.totalPages > 10)
        assertTrue("子版块", page.subForums.any { it.name.contains("南京建设纪实") })
        assertTrue("作者", page.threads.any { !it.author.isNullOrBlank() })
    }

    @Test
    fun `帖子页能解析楼层正文与 formhash`() {
        val d = Parser.threadDetail(doc("thread.html"), 1267802)
        println("title=" + d.title + " fid=" + d.fid + " page=" + d.page + "/" + d.totalPages + " posts=" + d.posts.size)
        println("formhash=" + d.formhash + " replies=" + d.replies + " views=" + d.views)
        d.posts.take(2).forEach { p ->
            println("  " + p.floor + " " + p.author + " " + p.date + " op=" + p.isOp + " segs=" + p.segments.size)
            p.segments.take(2).forEach { println("    -> " + it) }
        }
        assertTrue("标题", d.title.contains("明发财富中心"))
        assertEquals(133, d.fid)
        assertTrue("楼层数", d.posts.size >= 5)
        assertEquals("1层", d.posts.first().floor)
        assertTrue("楼主标记", d.posts.first().isOp)
        assertTrue("楼主名", d.posts.first().author.isNotBlank())
        assertNotNull("formhash", d.formhash)
        assertEquals("总页数", 22, d.totalPages)
        assertTrue("正文片段", d.posts.first().segments.any { it is Seg.Text })
        assertTrue("头像/uid", d.posts.first().uid != null)
        assertTrue("面包屑", d.crumbs.size >= 3)
    }

    /**
     * 引用块的结构是 `引用: <a>用户名 发表于 时间</a><br />被引用的内容`。
     * 只去掉「引用」前缀会剩下一个冒号顶在用户名前面，这里确认冒号被一起去掉、换行也保留。
     */
    @Test
    fun `引用块不带前导冒号且保留换行`() {
        val d = Parser.threadDetail(doc("thread.html"), 1267802)
        val quotes = d.posts.flatMap { it.segments }.filterIsInstance<Seg.Quote>()
        println("quotes=" + quotes.size)
        quotes.take(2).forEach { println("  -> " + it.text.replace("\n", " ⏎ ")) }
        assertTrue("应有引用块", quotes.isNotEmpty())
        quotes.forEach { q ->
            assertFalse("不应以冒号开头：${q.text.take(20)}", q.text.trimStart().startsWith(":"))
            assertFalse("不应以全角冒号开头：${q.text.take(20)}", q.text.trimStart().startsWith("："))
            assertFalse("不应残留「引用」前缀：${q.text.take(20)}", q.text.trimStart().startsWith("引用"))
        }
        // 「发表于」后面才是被引用的正文，换行要留住，不能挤成一行
        assertTrue("引用内容应保留换行", quotes.any { it.text.contains('\n') })
    }

    @Test
    fun `板块分类栏能解析出 typeid 与数量`() {
        val page = Parser.forumPage(doc("forum_page.html"), 30)
        println("types=" + page.types)
        assertTrue("分类数量", page.types.size >= 3)
        assertTrue("分类有 typeid", page.types.all { it.typeId > 0 })
        assertTrue("应含江北新区", page.types.any { it.name.contains("江北新区") })
        assertNotNull("数量", page.types.firstOrNull()?.count)
    }

    /**
     * 已按分类筛选时，Discuz 不给当前分类的链接带 typeid，
     * 解析结果里应出现 typeId=-1 的占位项，供上层用当前筛选值补回。
     */
    @Test
    fun `筛选态下当前分类能识别为占位项`() {
        val page = Parser.forumPage(doc("forum_filtered.html"), 30)
        println("types=" + page.types)
        assertTrue("分类数量", page.types.size >= 3)
        val placeholder = page.types.filter { it.typeId < 0 }
        assertEquals("占位项数量", 1, placeholder.size)
        assertTrue("占位项是轨道交通", placeholder.first().name.contains("轨道交通"))
        assertTrue("其余分类有 typeid", page.types.count { it.typeId > 0 } >= 2)
    }

    @Test
    fun `置顶帖标记能识别`() {
        val page = Parser.forumPage(doc("forum_page.html"), 30)
        val sticky = page.threads.count { it.sticky }
        println("置顶条数=$sticky / 共 ${page.threads.size}")
        assertTrue("应有置顶帖", sticky >= 1)
        assertTrue("应同时有普通帖", page.threads.any { !it.sticky })
    }

    @Test
    fun `登录页能取到表单动作与 formhash`() {
        val d = doc("login.html")
        val form = d.selectFirst("form#loginform")
        assertNotNull(form)
        println("action=" + form!!.attr("action"))
        assertTrue(form.attr("action").contains("loginsubmit=yes"))
        assertTrue(form.attr("action").contains("loginhash="))
        val fh = form.selectFirst("input[name=formhash]")!!.attr("value")
        println("formhash=$fh")
        assertEquals(8, fh.length)
        val uid = Parser.uidOf(d)
        assertEquals(0L, uid)
    }

    /**
     * 登录后每层楼末尾会带一个「回复」入口，它不是正文内容。
     * 这里用一份最小 HTML 覆盖两种形态：按钮节点（id=replybtn_xxx / 指向 action=reply 的链接）
     * 要被整块摘掉；摘不干净、只剩文字的「回复」也不能留在正文末尾。
     */
    @Test
    fun `楼层末尾的回复按钮不进正文`() {
        val html = """
            <html><body>
            <div class="bus_replybd plc cl" id="pid1001">
              <div class="display">
                <ul class="authi"><li><b><a href="home.php?mod=space&amp;uid=1">网友A</a></b></li>
                  <li class="grey rela"><em class="bus_fr">2层</em>2026-1-1 10:00</li></ul>
                <div class="message">
                  正文第一段<br />
                  <a href="forum.php?mod=post&amp;action=reply&amp;fid=1&amp;tid=2&amp;reppost=1001"
                     id="replybtn_1001">回复</a>
                </div>
              </div>
            </div>
            <div class="bus_replybd plc cl" id="pid1002">
              <div class="display">
                <ul class="authi"><li><b><a href="home.php?mod=space&amp;uid=2">网友B</a></b></li>
                  <li class="grey rela"><em class="bus_fr">3层</em>2026-1-1 11:00</li></ul>
                <div class="message">
                  欢迎大家多多回复<br />
                  回复
                </div>
              </div>
            </div>
            </body></html>
        """.trimIndent()
        val d = Parser.threadDetail(Jsoup.parse(html, "https://gaoloumi.cc/"), 2)
        assertEquals(2, d.posts.size)
        val texts = d.posts.map { p -> p.segments.filterIsInstance<Seg.Text>().joinToString("\n") { it.text } }
        println("texts=$texts")
        // 1. 按钮节点整块摘掉
        assertEquals("正文第一段", texts[0])
        // 2. 按钮节点摘不干净、只剩文字的「回复」由文字兜底去掉；
        //    正文里本来就有的「回复」两个字（正常句子）不能被误删
        assertEquals("欢迎大家多多回复", texts[1])
    }

    /** 外站链接、本站帖子链接、没套 <a> 的裸链都要能点；中文标点不能混进 URL */
    @Test
    fun `正文链接解析为可点击片段`() {
        val html = """
            <html><body>
            <div class="plc cl" id="pid1001">
              <div class="display">
                <ul class="authi"><li><b><a href="home.php?mod=space&amp;uid=1">网友A</a></b></li></ul>
                <div class="message">
                  外链 <a href="https://example.com/news" target="_blank">新闻</a>，
                  站内 <a href="forum.php?mod=viewthread&amp;tid=123&amp;page=2&amp;mobile=2">另一帖</a>。
                  裸链 https://gaoloumi.cc/thread-456-3-1.html 。
                </div>
              </div>
            </div>
            </body></html>
        """.trimIndent()
        val d = Parser.threadDetail(Jsoup.parse(html, "https://gaoloumi.cc/"), 1)
        val links = d.posts.first().segments.filterIsInstance<Seg.Link>()
        println("links=$links")
        assertEquals(3, links.size)

        val external = links.first { it.text == "新闻" }
        assertEquals("https://example.com/news", external.url)
        assertNull("外站链接不能走内部导航", external.thread)

        val internal = links.first { it.text == "另一帖" }
        assertEquals("https://gaoloumi.cc/forum.php?mod=viewthread&tid=123&page=2&mobile=2", internal.url)
        assertEquals(ThreadLinkTarget(123, 2), internal.thread)

        val bare = links.first { it.url.contains("thread-456") }
        assertEquals("裸链尾随句号不能进 URL", "https://gaoloumi.cc/thread-456-3-1.html", bare.url)
        assertEquals(ThreadLinkTarget(456, 3), bare.thread)
    }

    @Test
    fun `图片被链接包住时仍按图片渲染`() {
        val html = """
            <html><body>
            <div class="plc cl" id="pid2001">
              <div class="display">
                <ul class="authi"><li><b><a href="home.php?mod=space&amp;uid=1">网友B</a></b></li></ul>
                <div class="message">
                  看图前 <a href="https://gaoloumi.cc/forum.php?mod=attachment&amp;aid=abc" target="_blank">
                  <img src="https://gaoloumi.cc/data/attachment/thumb.jpg" zoomfile="https://gaoloumi.cc/data/attachment/big.jpg" /></a>
                  看图后
                </div>
              </div>
            </div>
            </body></html>
        """.trimIndent()
        val d = Parser.threadDetail(Jsoup.parse(html, "https://gaoloumi.cc/"), 1)
        val segs = d.posts.first().segments
        println("segs=$segs")

        val images = segs.filterIsInstance<Seg.Image>()
        assertEquals("图片只出一次", 1, images.size)
        assertEquals("优先用 zoomfile 大图", "https://gaoloumi.cc/data/attachment/big.jpg", images.first().url)
        assertTrue("图片不能被当成链接", segs.filterIsInstance<Seg.Link>().isEmpty())
        assertTrue("图片前后文字保留", segs.filterIsInstance<Seg.Text>().any { it.text.contains("看图前") })
        assertTrue("图片前后文字保留", segs.filterIsInstance<Seg.Text>().any { it.text.contains("看图后") })
    }

    @Test
    fun `提示页文字不带返回上一页这类导航链接`() {
        // Discuz 提示页模板：主提示在 p.one，下面跟着「点击这里返回上一页」
        val fail = Jsoup.parse(
            """
            <html><body><div class="jump_c">
            <p class="one">登录失败，您还可以尝试 3 次</p>
            <br><p><a class="grey" href="javascript:history.back();">[ 点击这里返回上一页 ]</a></p>
            </div></body></html>
            """.trimIndent(),
        )
        assertEquals("登录失败，您还可以尝试 3 次", Parser.notice(fail))

        // 没有 p.one 的版本：仍要剥掉导航文字，不能把「返回上一页」当成提示给用户
        val fallback = Jsoup.parse(
            """
            <html><body><div class="jump_c">
            登录成功，正在返回上一页
            <br><p><a href="javascript:history.back();">[ 点击这里返回上一页 ]</a></p>
            如果您的浏览器没有自动跳转，请点击这里
            </div></body></html>
            """.trimIndent(),
        )
        val text = Parser.notice(fallback).orEmpty()
        println("fallback notice=$text")
        assertFalse("不能把返回链接当提示", text.contains("点击这里返回"))
    }

    @Test
    fun `uid 解析兼容不同模板写法`() {
        assertEquals(171667L, Parser.uidOf(Jsoup.parse("var discuz_uid = '171667';")))
        assertEquals(171667L, Parser.uidOf(Jsoup.parse("var discuz_uid = 171667;")))
        assertEquals(0L, Parser.uidOf(Jsoup.parse("var discuz_uid = '0';")))
        assertEquals(0L, Parser.uidOf(Jsoup.parse("<html></html>")))
    }

    @Test
    fun `只有本站帖子地址才被识别为内部导航`() {
        assertEquals(
            ThreadLinkTarget(123, 2),
            parseThreadLink("https://www.gaoloumi.cc/forum.php?mod=viewthread&tid=123&page=2"),
        )
        assertEquals(ThreadLinkTarget(456, 3), parseThreadLink("https://gaoloumi.cc/thread-456-3-1.html"))
        assertNull(parseThreadLink("https://example.com/forum.php?mod=viewthread&tid=123"))
        assertNull(parseThreadLink("https://gaoloumi.cc/forum.php?mod=forumdisplay&fid=30"))
    }

    @Test
    fun `回复表单能取到提交地址与隐藏字段`() {
        // Discuz 移动版回复页：引用正文与被回复人都放在隐藏字段里，提交阶段只认它们
        val html = """
            <form id="postform" method="post" action="forum.php?mod=post&amp;action=reply&amp;fid=12&amp;tid=99&amp;extra=&amp;replysubmit=yes&amp;mobile=2">
              <input type="hidden" name="formhash" value="a1b2c3" />
              <input type="hidden" name="posttime" value="1700000000" />
              <input type="hidden" name="noticeauthor" value="q%2B171667" />
              <input type="hidden" name="noticetrimstr" value="[quote]原楼层内容[/quote]" />
              <input type="text" name="message" value="不该被当成隐藏字段" />
            </form>
        """.trimIndent()
        val parsed = Parser.replyForm(Jsoup.parse(html, "https://gaoloumi.cc/"))
        assertNotNull(parsed)
        val (action, hidden) = parsed!!
        assertEquals("a1b2c3", hidden["formhash"])
        assertEquals("[quote]原楼层内容[/quote]", hidden["noticetrimstr"])
        assertTrue("提交地址要带 replysubmit", action.contains("replysubmit=yes"))
        assertFalse("普通输入框不该混进隐藏字段", hidden.containsKey("message"))
    }

    @Test
    fun `没有回复表单时返回 null`() {
        assertNull(Parser.replyForm(Jsoup.parse("<html><body><p>请先登录</p></body></html>")))
    }
}
