package com.geekrainy.glhub

import com.geekrainy.glhub.data.seenWithoutNewReplies
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「已读且没有新回复」的判定（列表里已读样式的核心逻辑，不依赖网络）。
 *
 * 规则：访问时记下回复数；列表里的回复数没有超过它才算已读，
 * 一旦有人新回复，回复数变大就重新按未读处理。
 */
class VisitedTest {

    private val seen = mapOf(1001L to 118, 1002L to 7)

    @Test
    fun 未访问过的帖子不算已读() {
        assertFalse(seen.seenWithoutNewReplies(9999L, "12"))
    }

    @Test
    fun 回复数没变算已读() {
        assertTrue(seen.seenWithoutNewReplies(1001L, "118"))
    }

    @Test
    fun 列表回复数比访问时更少也算已读() {
        // 列表可能是打开帖子之前抓的旧数据，只要没变多就不该标成未读
        assertTrue(seen.seenWithoutNewReplies(1001L, "117"))
    }

    @Test
    fun 有新回复就回到未读() {
        assertFalse(seen.seenWithoutNewReplies(1001L, "119"))
        assertFalse(seen.seenWithoutNewReplies(1002L, "8"))
    }

    @Test
    fun 文本里带非数字也能取出回复数() {
        assertTrue(seen.seenWithoutNewReplies(1001L, "118 回复"))
        assertFalse(seen.seenWithoutNewReplies(1001L, "119 回复"))
    }

    @Test
    fun 取不到回复数时一律当未读() {
        assertFalse(seen.seenWithoutNewReplies(1001L, null))
        assertFalse(seen.seenWithoutNewReplies(1001L, ""))
        assertFalse(seen.seenWithoutNewReplies(1001L, "暂无"))
    }
}
