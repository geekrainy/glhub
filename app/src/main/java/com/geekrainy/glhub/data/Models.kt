package com.geekrainy.glhub.data

import androidx.compose.runtime.Immutable

/**
 * 帖子正文片段：文本 / 图片 / 引用块。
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
    val posts: List<PostItem> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val formhash: String? = null,
    val crumbs: List<Crumb> = emptyList(),
    val notice: String? = null,
)

data class LoginState(val uid: Long, val username: String, val avatar: String? = null)

data class ActionResult(val ok: Boolean, val message: String)
