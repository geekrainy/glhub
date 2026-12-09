package com.geekrainy.glhub

import com.geekrainy.glhub.data.Parser
import com.geekrainy.glhub.data.Seg
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
}
