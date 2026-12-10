package com.geekrainy.glhub

import com.geekrainy.glhub.data.ReleaseApi
import com.geekrainy.glhub.data.ReleaseAsset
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

    // ---------------- 按 ABI 拆分包的挑选 ----------------

    private fun assets(vararg names: String): List<ReleaseAsset> =
        names.map { ReleaseAsset(it, "https://example.com/$it", 1024) }

    private val allApks = assets(
        "glhub-1.4.0-arm64-v8a.apk",
        "glhub-1.4.0-armeabi-v7a.apk",
        "glhub-1.4.0-x86.apk",
        "glhub-1.4.0-x86_64.apk",
        "glhub-1.4.0-universal.apk",
        "glhub-1.4.0-universal.apk.sha256",
        "glhub-1.4.0.aab",
    )

    @Test
    fun picksApkMatchingDeviceAbi() {
        // 主流 64 位手机
        assertEquals(
            "glhub-1.4.0-arm64-v8a.apk",
            ReleaseApi.pickApk(allApks, listOf("arm64-v8a", "armeabi-v7a"))?.name
        )
        // 老 32 位设备，不能误命中 arm64
        assertEquals(
            "glhub-1.4.0-armeabi-v7a.apk",
            ReleaseApi.pickApk(allApks, listOf("armeabi-v7a"))?.name
        )
        // 模拟器
        assertEquals(
            "glhub-1.4.0-x86_64.apk",
            ReleaseApi.pickApk(allApks, listOf("x86_64", "x86"))?.name
        )
        assertEquals("glhub-1.4.0-x86.apk", ReleaseApi.pickApk(allApks, listOf("x86"))?.name)
    }

    @Test
    fun fallsBackToUniversalThenAnyApk() {
        // 设备 ABI 一个都不匹配时，退到通用包
        assertEquals(
            "glhub-1.4.0-universal.apk",
            ReleaseApi.pickApk(allApks, listOf("mips"))?.name
        )
        // 没有通用包时，退到第一个 apk，且不会选中 .sha256 / .aab
        val onlyArm = assets("glhub-1.4.0-arm64-v8a.apk", "glhub-1.4.0.aab")
        assertEquals("glhub-1.4.0-arm64-v8a.apk", ReleaseApi.pickApk(onlyArm, emptyList())?.name)
        assertEquals(null, ReleaseApi.pickApk(assets("glhub-1.4.0.aab"), emptyList()))
    }

    @Test
    fun parsesSiteManifest() {
        // 官网（Cloudflare）update.json 的精简结构：assets 用 url 而不是 browser_download_url
        val json = """
            {
              "version": "1.5.3",
              "tag": "v1.5.3",
              "name": "glhub v1.5.3",
              "body": "## 1.5.3 — 2026-12-10\n\n- 修复登录",
              "published_at": "2026-12-10T07:16:46Z",
              "page": "https://glhub.geekrainy.com/",
              "assets": [
                {"name": "glhub-1.5.3-arm64-v8a.apk", "url": "https://glhub.geekrainy.com/releases/glhub-1.5.3-arm64-v8a.apk", "size": 12582912},
                {"name": "glhub-1.5.3-x86.apk", "url": "https://glhub.geekrainy.com/releases/glhub-1.5.3-x86.apk", "size": 12582912},
                {"name": "glhub-1.5.3-x86_64.apk", "url": "https://glhub.geekrainy.com/releases/glhub-1.5.3-x86_64.apk", "size": 12582912},
                {"name": "glhub-1.5.3-universal.apk", "url": "https://glhub.geekrainy.com/releases/glhub-1.5.3-universal.apk", "size": 12582912}
              ]
            }
        """.trimIndent()

        val ok = ReleaseApi.parse(json, listOf("arm64-v8a", "armeabi-v7a"))
        assertTrue(ok is com.geekrainy.glhub.data.ReleaseResult.Ok)
        val info = (ok as com.geekrainy.glhub.data.ReleaseResult.Ok).info
        assertEquals("1.5.3", info.version)
        assertEquals("https://glhub.geekrainy.com/", info.pageUrl)
        assertEquals("arm64 手机应拿到 arm64 包", "glhub-1.5.3-arm64-v8a.apk", info.apkName)
        assertEquals("https://glhub.geekrainy.com/releases/glhub-1.5.3-arm64-v8a.apk", info.apkUrl)
        assertEquals(12582912L, info.apkSize)
        assertTrue("更新说明要带上", info.notes.contains("修复登录"))

        // x86 设备不能因为文件名里含 "x86" 就命中 x86_64
        val x86 = ReleaseApi.parse(json, listOf("x86")) as com.geekrainy.glhub.data.ReleaseResult.Ok
        assertEquals("glhub-1.5.3-x86.apk", x86.info.apkName)
    }

    @Test
    fun prefersSiteDownloadAndKeepsGithubMirror() {
        // 官网清单：url 指向站点，mirror 指向 GitHub，应用应优先用站点地址
        val json = """
            {
              "version": "1.5.6",
              "tag": "v1.5.6",
              "page": "https://glhub.geekrainy.com/",
              "release_url": "https://github.com/geekrainy/glhub/releases/tag/v1.5.6",
              "assets": [
                {"name": "glhub-1.5.6-arm64-v8a.apk",
                 "url": "https://glhub.geekrainy.com/releases/glhub-1.5.6-arm64-v8a.apk",
                 "mirror": "https://github.com/geekrainy/glhub/releases/download/v1.5.6/glhub-1.5.6-arm64-v8a.apk",
                 "size": 12582912}
              ]
            }
        """.trimIndent()

        val ok = ReleaseApi.parse(json, listOf("arm64-v8a")) as com.geekrainy.glhub.data.ReleaseResult.Ok
        assertEquals(
            "主地址必须是站点",
            "https://glhub.geekrainy.com/releases/glhub-1.5.6-arm64-v8a.apk",
            ok.info.apkUrl,
        )
        assertTrue("备用地址应指向 GitHub", ok.info.apkMirror!!.contains("github.com"))
        assertEquals(
            "https://github.com/geekrainy/glhub/releases/tag/v1.5.6",
            ok.info.releaseUrl,
        )
    }

    @Test
    fun siteManifestMarkedUnpublishedIsNoRelease() {
        val json = """{"version":"1.5.3","tag":"v1.5.3","published":false,"assets":[]}"""
        assertTrue(ReleaseApi.parse(json, listOf("arm64-v8a")) is com.geekrainy.glhub.data.ReleaseResult.NoRelease)
    }

    @Test
    fun arm64WinsWhenDeviceReportsItLater() {
        // 个别 ROM/模拟器把 32 位排在前面，仍应优先 arm64
        assertEquals(
            "glhub-1.4.0-arm64-v8a.apk",
            ReleaseApi.pickApk(allApks, ReleaseApi.preferArm64(listOf("armeabi-v7a", "arm64-v8a")))?.name,
        )
        // 常规顺序本来就是 arm64 在前
        assertEquals(
            "glhub-1.4.0-arm64-v8a.apk",
            ReleaseApi.pickApk(allApks, ReleaseApi.preferArm64(listOf("arm64-v8a", "armeabi-v7a")))?.name,
        )
    }

    @Test
    fun keepsDeviceOrderWhenArm64Unsupported() {
        // 老 32 位机器不支持 arm64：不能硬塞 arm64 包，否则装了也起不来
        val abis = listOf("armeabi-v7a")
        assertEquals(listOf("armeabi-v7a"), ReleaseApi.preferArm64(abis))
        assertEquals("glhub-1.4.0-armeabi-v7a.apk", ReleaseApi.pickApk(allApks, abis)?.name)

        // x86 设备同理，不会被 arm64 抢走
        assertEquals("glhub-1.4.0-x86.apk", ReleaseApi.pickApk(allApks, listOf("x86"))?.name)
    }

    @Test
    fun matchesAbiBySuffixOnly() {
        // x86 不能命中 x86_64
        assertTrue(ReleaseApi.matchesAbi("glhub-1.5.6-x86.apk", "x86"))
        assertFalse(ReleaseApi.matchesAbi("glhub-1.5.6-x86_64.apk", "x86"))
        assertTrue(ReleaseApi.matchesAbi("glhub-1.5.6-x86_64.apk", "x86_64"))
        assertTrue(ReleaseApi.matchesAbi("glhub-1.5.6-arm64-v8a.apk", "arm64-v8a"))
    }

    @Test
    fun labelsArchForDisplay() {
        assertEquals("arm64-v8a", ReleaseApi.archOf(allApks[0]))
        assertEquals("armeabi-v7a", ReleaseApi.archOf(allApks[1]))
        // x86_64 不能被 x86 抢先命中
        assertEquals("x86_64", ReleaseApi.archOf(allApks[3]))
        assertEquals("通用", ReleaseApi.archOf(allApks[4]))
        assertEquals("", ReleaseApi.archOf(null))
    }
}
