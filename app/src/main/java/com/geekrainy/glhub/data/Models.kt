package com.geekrainy.glhub.data

import androidx.compose.runtime.Immutable
import java.net.URI
import java.net.URLDecoder

/**
 * 帖子正文片段：文本 / 图片 / 引用块 / 链接。
 *
 * 全部模型都标了 [Immutable]：列表是按 key 复用的，只有 Compose 认为参数「稳定」时才会跳过
 * 未变化的 item；不标的话每次 `threads` 列表换一个新实例（翻页、筛选、刷新）都会把屏幕内
 * 所有卡片整体重组一遍。
 */
@Immutable
sealed interface Seg {
    @Immutable
    data class Text(val text: String) : Seg

    @Immutable
    data class Image(val url: String) : Seg

    @Immutable
    data class Quote(val text: String) : Seg

    /**
     * 正文里的超链接。[text] 是页面显示的文字，[url] 是绝对地址。
     *
     * [thread] 非空表示这是本站帖子地址，点击应走应用内导航而不是浏览器；
     * 解析时就把目标 tid / 页码算好，UI 不需要再碰 URL 细节。
     */
    @Immutable
    data class Link(
        val text: String,
        val url: String,
        val thread: ThreadLinkTarget? = null,
    ) : Seg
}

/** 本站帖子链接的落点。页码缺省为第一页。 */
@Immutable
data class ThreadLinkTarget(val tid: Long, val page: Int = 1)

/**
 * 判断一个地址是否是本站帖子（Discuz 动态 / 静态两种形式都支持）。
 * 故意只认 gaoloumi.cc 及其子域，避免把外站的 `?tid=` 链接误当成站内帖子。
 */
fun parseThreadLink(url: String): ThreadLinkTarget? {
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
    if (host != "gaoloumi.cc" && !host.endsWith(".gaoloumi.cc")) return null

    fun queryParam(name: String): String? {
        val raw = uri.rawQuery ?: return null
        val value = Regex("(?:^|&)$name=([^&]+)").find(raw)?.groupValues?.get(1) ?: return null
        return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrNull()
    }

    val path = uri.path.orEmpty()
    if (path.endsWith("forum.php") && queryParam("mod") == "viewthread") {
        val tid = queryParam("tid")?.toLongOrNull() ?: return null
        val page = queryParam("page")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        return ThreadLinkTarget(tid, page)
    }
    // 静态化地址：/thread-123-1-1.html，中间那段是页码
    Regex("""/thread-(\d+)(?:-(\d+))?-\d+\.html""").find(path)?.let { m ->
        val tid = m.groupValues[1].toLongOrNull() ?: return null
        val page = m.groupValues[2].toIntOrNull()?.coerceAtLeast(1) ?: 1
        return ThreadLinkTarget(tid, page)
    }
    return null
}

/**
 * 板块内的排序方式。每个取值对应一组实测可用的 Discuz 参数：
 * NEW 默认（按最后回复/发帖时间）、DIGEST &filter=digest、HEATS &orderby=heats、REPLIES &orderby=replies。
 * 站点未开启「热帖」聚合，filter=hot 会返回空列表，所以这里不做该选项。
 */
enum class SortMode(val label: String) {
    NEW("新帖"),
    DIGEST("精华帖"),
    HEATS("热帖"),
    REPLIES("最多回复"),
}

/** 板块内的主题分类（typeid），用于快捷筛选 */
@Immutable
data class ThreadType(val typeId: Int, val name: String, val count: String? = null)

/** 板块浏览设定：排序 + 分类 + 是否展示置顶帖 */
@Immutable
data class ForumFilter(
    val sort: SortMode = SortMode.NEW,
    val typeId: Int? = null,
    val showSticky: Boolean = true,
)

@Immutable
data class Forum(
    val fid: Int,
    val name: String,
    val icon: String? = null,
    val threads: String? = null,
    val posts: String? = null,
    val lastPost: String? = null,
    /** 板块新帖数（Discuz 的 span.num），null 表示站点没给 */
    val newCount: String? = null,
)

@Immutable
data class ForumGroup(val name: String, val forums: List<Forum>)

@Immutable
data class ThreadItem(
    val tid: Long,
    val title: String,
    val preview: String? = null,
    val author: String? = null,
    val authorUid: Long? = null,
    val views: String? = null,
    val replies: String? = null,
    val badges: List<String> = emptyList(),
) {
    /** 是否为置顶主题（角标里带「置顶」） */
    val sticky: Boolean get() = badges.any { it.contains("置顶") }
}

@Immutable
data class PostItem(
    val pid: Long,
    val floor: String? = null,
    val author: String,
    val uid: Long? = null,
    val avatar: String? = null,
    val date: String? = null,
    val segments: List<Seg> = emptyList(),
    val isOp: Boolean = false,
)

/**
 * 列表里的一条楼层，带上它属于第几页。
 *
 * 帖子详情是「滚动到底自动加载下一页」的模式，一屏里可能同时存在好几页的楼层；
 * 顶部吸顶的页码胶囊要显示「当前看到的是第几页」，就得知道每条楼层来自哪一页。
 */
@Immutable
data class PostEntry(val page: Int, val post: PostItem)

@Immutable
data class Crumb(val name: String, val url: String?)

@Immutable
data class ForumPage(
    val fid: Int,
    val name: String,
    val crumbs: List<Crumb> = emptyList(),
    val subForums: List<Forum> = emptyList(),
    val types: List<ThreadType> = emptyList(),
    val threads: List<ThreadItem> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val notice: String? = null,
)

@Immutable
data class ThreadDetail(
    val tid: Long,
    val title: String,
    val fid: Int? = null,
    val replies: String? = null,
    val views: String? = null,
    /** 置顶 / 精华 一类的标签，和板块列表里用的是同一套文案；帖子页能解析到就带上，解析不到为空 */
    val badges: List<String> = emptyList(),
    val posts: List<PostItem> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val formhash: String? = null,
    val crumbs: List<Crumb> = emptyList(),
    val notice: String? = null,
)

data class LoginState(val uid: Long, val username: String, val avatar: String? = null)

/**
 * 这条帖子是否「已访问且之后没有新回复」。
 *
 * [seen] 是访问时的回复数，列表里的回复数没超过它才算已读；一旦有人新回复，
 * 回复数变大，就重新按未读处理。取不到回复数时一律当未读，避免误标。
 */
fun Map<Long, Int>.seenWithoutNewReplies(tid: Long, replies: String?): Boolean {
    val seen = this[tid] ?: return false
    val now = replies?.filter { it.isDigit() }?.toIntOrNull() ?: return false
    return now <= seen
}

data class ActionResult(val ok: Boolean, val message: String)
