package com.geekrainy.glhub.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 一条线上发布版本（来自 GitHub Releases 的 latest 接口） */
data class ReleaseInfo(
    val version: String,
    val tag: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
    val apkSize: Long,
) {
    /** 更新说明可能很长，弹窗里截断，避免撑爆布局 */
    fun shortNotes(limit: Int = 2600): String {
        val t = notes.trim()
        return if (t.length <= limit) t else t.take(limit).trimEnd() + "\n…"
    }
}

sealed interface ReleaseResult {
    data class Ok(val info: ReleaseInfo) : ReleaseResult

    /** 仓库还没有发布任何 Release（接口返回 404） */
    data object NoRelease : ReleaseResult

    data class Failed(val message: String) : ReleaseResult
}

/**
 * 从 Release 接口取最新版本。默认指向本项目的 GitHub Releases，
 * 接口地址由 build.gradle.kts 的 RELEASE_API 注入，fork 后改那里即可。
 * 解析按 GitHub 的 JSON 结构写，字段缺失时都能优雅降级。
 */
object ReleaseApi {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun latest(endpoint: String): ReleaseResult = withContext(Dispatchers.IO) {
        val url = endpoint.ifBlank { DEFAULT_ENDPOINT }
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "glhub-android")
            .build()

        try {
            client.newCall(request).execute().use { resp ->
                when {
                    resp.code == 404 -> ReleaseResult.NoRelease
                    resp.code == 403 && resp.header("x-ratelimit-remaining") == "0" ->
                        ReleaseResult.Failed("请求过于频繁，请稍后再试")
                    resp.code == 401 -> ReleaseResult.Failed("Release 仓库不可访问")
                    !resp.isSuccessful -> ReleaseResult.Failed("更新服务返回 HTTP ${resp.code}")
                    else -> parse(resp.body?.string().orEmpty())
                }
            }
        } catch (e: Exception) {
            ReleaseResult.Failed(e.message ?: "网络异常")
        }
    }

    private fun parse(body: String): ReleaseResult {
        val json = runCatching { JSONObject(body) }
            .getOrElse { return ReleaseResult.Failed("更新数据格式异常") }
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return ReleaseResult.NoRelease

        val tag = json.optString("tag_name")
        val version = normalize(tag)
        if (version.isBlank()) return ReleaseResult.Failed("无法识别版本号")

        var apkUrl: String? = null
        var apkSize = 0L
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                val download = a.optString("browser_download_url")
                if (name.endsWith(".apk", ignoreCase = true) && download.isNotBlank()) {
                    apkUrl = download
                    apkSize = a.optLong("size")
                    break
                }
            }
        }

        return ReleaseResult.Ok(
            ReleaseInfo(
                version = version,
                tag = tag,
                title = json.optString("name").ifBlank { tag },
                notes = json.optString("body"),
                pageUrl = json.optString("html_url").ifBlank { DEFAULT_PAGE },
                apkUrl = apkUrl,
                apkSize = apkSize,
            )
        )
    }

    /** "v1.3.0" / "V1.3.0" / "1.3.0" 统一成 "1.3.0" */
    fun normalize(raw: String): String = raw.trim().removePrefix("v").removePrefix("V").trim()

    /** 逐段比较数字版本号，remote 比 current 新就返回 true */
    fun isNewer(remote: String, current: String): Boolean = compare(remote, current) > 0

    fun compare(a: String, b: String): Int {
        val x = segments(a)
        val y = segments(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val l = x.getOrElse(i) { 0 }
            val r = y.getOrElse(i) { 0 }
            if (l != r) return l.compareTo(r)
        }
        return 0
    }

    private fun segments(v: String): List<Int> =
        normalize(v)
            .substringBefore('-')   // 预发布后缀不参与比较
            .substringBefore('+')   // 构建元数据不参与比较
            .split('.', ' ', '_')
            .map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

    private const val DEFAULT_PAGE = "https://github.com/geekrainy/glhub/releases"
    private const val DEFAULT_ENDPOINT = "https://api.github.com/repos/geekrainy/glhub/releases/latest"
}
