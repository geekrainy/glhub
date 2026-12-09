package com.geekrainy.glhub

import com.geekrainy.glhub.data.ReleaseApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 版本号解析与比较（更新检测的核心逻辑，不依赖网络） */
class UpdateTest {

    @Test
    fun stripsTagPrefix() {
        assertEquals("1.3.0", ReleaseApi.normalize("v1.3.0"))
        assertEquals("1.3.0", ReleaseApi.normalize("V1.3.0"))
        assertEquals("1.3.0", ReleaseApi.normalize(" 1.3.0 "))
        assertEquals("", ReleaseApi.normalize("  "))
        // 不是版本号时原样返回，比较时会被当作 0
        assertEquals("latest", ReleaseApi.normalize("latest"))
    }

    @Test
    fun detectsNewerVersion() {
        assertTrue(ReleaseApi.isNewer("1.3.0", "1.2.0"))
        assertTrue(ReleaseApi.isNewer("v1.10.0", "1.9.9"))
        assertTrue(ReleaseApi.isNewer("2.0", "1.99.99"))
        assertTrue(ReleaseApi.isNewer("1.2.1", "1.2.0"))
    }

    @Test
    fun sameVersionIsNotNewer() {
        assertFalse(ReleaseApi.isNewer("1.3.0", "1.3.0"))
        assertFalse(ReleaseApi.isNewer("v1.3.0", "1.3.0"))
        assertEquals(0, ReleaseApi.compare("1.3", "1.3.0"))
    }

    @Test
    fun olderVersionIsNotNewer() {
        assertFalse(ReleaseApi.isNewer("1.2.0", "1.3.0"))
        assertFalse(ReleaseApi.isNewer("1.2.0-beta", "1.2.0"))
    }

    @Test
    fun ignoresSuffixSegments() {
        // 后缀（beta / rc）只比较数字段，不会把预发布当成新版本号异常
        assertEquals(0, ReleaseApi.compare("1.3.0+20260101", "1.3.0"))
        assertEquals(0, ReleaseApi.compare("1.3.0-rc1", "1.3.0"))
    }
}
