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
    /** 选中的是哪个安装包，比如 glhub-1.3.0-arm64-v8a.apk */
    val apkName: String = "",
    /** 该包适用的架构，universal 包为「通用」 */
    val apkArch: String = "",
    /** 备用下载地址（官网缺文件时回退到 GitHub） */
    val apkMirror: String? = null,
    /** 这一版在 GitHub 上的发布页 */
    val releaseUrl: String = "",
) {
    /** 更新说明可能很长，弹窗里截断，避免撑爆布局 */
    fun shortNotes(limit: Int = 2600): String {
        val t = notes.trim()
        return if (t.length <= limit) t else t.take(limit).trimEnd() + "\n…"
    }
}

/** Release 里的一个附件。[mirror] 是备用下载地址（官网缺文件时用 GitHub） */
data class ReleaseAsset(
    val name: String,
    val url: String,
    val size: Long,
    val mirror: String? = null,
)

sealed interface ReleaseResult {
    data class Ok(val info: ReleaseInfo) : ReleaseResult

    /** 仓库还没有发布任何 Release（接口返回 404） */
    data object NoRelease : ReleaseResult

    data class Failed(val message: String) : ReleaseResult
}

/**
 * 从发布接口取最新版本。
 *
 * 支持两种数据源，解析都能优雅降级：
 *  - 官网（Cloudflare Pages）的 `update.json`：精简结构，下载地址指向官网自己的文件；
 *  - GitHub Releases 的 latest 接口：原样支持，作为官网不可用时的兜底。
 * 两者字段名保持一致（tag_name / name / body / html_url / assets[{{name,url,size}}]），
 * 所以这里只有一份解析逻辑；官网那份额外带了 `apk` 分组，按文件名里的架构挑包。
 */
object ReleaseApi {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * 按 [sources] 顺序依次尝试，第一个拿到结果的为准。
     *
     * 只有「彻底失败」（网络异常、非 200）才回退到下一个源；
     * 已经明确拿到「没有新版本」或「解析成功」就停下来，避免多打请求。
     */
    suspend fun latestAny(
        abis: List<String>,
        sources: List<ReleaseSource> = ReleaseSource.ORDER,
        onSource: (ReleaseSource) -> Unit = {},
    ): ReleaseResult {
        var last: ReleaseResult = ReleaseResult.Failed("网络异常")
        for (source in sources) {
            onSource(source)
            when (val r = latest(source.endpoint, abis)) {
                is ReleaseResult.Ok -> return r
                is ReleaseResult.NoRelease -> return r
                is ReleaseResult.Failed -> last = r
            }
        }
        return last
    }

    suspend fun latest(endpoint: String, abis: List<String>): ReleaseResult = withContext(Dispatchers.IO) {
        val url = endpoint.ifBlank { DEFAULT_ENDPOINT }
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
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
                    else -> parse(resp.body?.string().orEmpty(), abis)
                }
            }
        } catch (e: Exception) {
            ReleaseResult.Failed(e.message ?: "网络异常")
        }
    }

    /**
     * 解析一份版本清单。官网（Cloudflare）与 GitHub 共用：
     * 两边字段名一致，官网的 `assets[].url` 与 `page` 是本项目自己的键。
     */
    internal fun parse(body: String, abis: List<String>): ReleaseResult {
        val json = runCatching { JSONObject(body) }
            .getOrElse { return ReleaseResult.Failed("更新数据格式异常") }
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return ReleaseResult.NoRelease
        // 官网清单里显式标了 published=false（例如撤版）时同样视为无新版
        if (json.has("published") && !json.optBoolean("published", true)) return ReleaseResult.NoRelease

        // GitHub 用 tag_name（v1.5.3），官网清单用 version（1.5.3），两者都认
        val tag = json.optString("tag_name").ifBlank { json.optString("tag") }
        val version = normalize(tag).ifBlank { normalize(json.optString("version")) }
        if (version.isBlank()) return ReleaseResult.Failed("无法识别版本号")

        val assets = mutableListOf<ReleaseAsset>()
        val arr = json.optJSONArray("assets")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                // 官网清单里 url 指向本站（带 mirror 指向 GitHub），优先用它；
                // GitHub 接口只有 browser_download_url
                val siteUrl = a.optString("url").takeIf { it.isNotBlank() }
                val ghUrl = a.optString("browser_download_url").takeIf { it.isNotBlank() }
                assets += ReleaseAsset(
                    name = a.optString("name"),
                    url = siteUrl ?: ghUrl.orEmpty(),
                    size = a.optLong("size"),
                    // 备用地址：官网文件缺失时（如站点还没同步到这一版）可回退
                    mirror = a.optString("mirror").takeIf { it.isNotBlank() } ?: ghUrl,
                )
            }
        }
        val apk = pickApk(assets, abis)

        return ReleaseResult.Ok(
            ReleaseInfo(
                version = version,
                tag = tag,
                title = json.optString("name").ifBlank { tag },
                notes = json.optString("body"),
                // 官网清单里的 page 是下载页地址；GitHub 用它自己的 html_url
                pageUrl = json.optString("page")
                    .ifBlank { json.optString("html_url") }
                    .ifBlank { DEFAULT_PAGE },
                apkUrl = apk?.url,
                apkSize = apk?.size ?: 0L,
                apkName = apk?.name.orEmpty(),
                apkArch = archOf(apk),
                apkMirror = apk?.mirror,
                // 官网清单里另有 release_url 指向这一版 GitHub 发布页
                releaseUrl = json.optString("release_url")
                    .ifBlank { json.optString("html_url") },
            )
        )
    }

    /**
     * 从附件里挑最合适的安装包。Release 会同时挂多个按 ABI 拆分的包和一个
     * universal 包，顺序是：按设备 ABI 顺序找对应拆分包 → universal 包 → 任意 apk。
     */
    fun pickApk(assets: List<ReleaseAsset>, abis: List<String>): ReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) && it.url.isNotBlank() }
        if (apks.isEmpty()) return null
        for (abi in preferArm64(abis)) {
            apks.firstOrNull { matchesAbi(it.name, abi) }?.let { return it }
        }
        apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }?.let { return it }
        return apks.first()
    }

    /**
     * 把 arm64-v8a 提到最前，**但只在设备确实支持它的时候**。
     *
     * 多数 ROM 上报的顺序里 arm64 已经在前面；这里只是纠正个别把 32 位排在前的
     * 情况。设备压根不支持 arm64（老 32 位机器）时保持原样，否则会下到装不上的包。
     */
    fun preferArm64(abis: List<String>): List<String> {
        val supports64 = abis.any { it.equals("arm64-v8a", ignoreCase = true) }
        if (!supports64) return abis
        return listOf("arm64-v8a") + abis.filterNot { it.equals("arm64-v8a", ignoreCase = true) }
    }

    /**
     * 文件名是否对应这个架构。
     *
     * 必须是「-架构.apk」结尾，不能只做子串包含：`x86` 会命中 `x86_64`，
     * `arm64-v8a` 也不该匹配到别的组合包。
     */
    fun matchesAbi(name: String, abi: String): Boolean =
        name.endsWith("-$abi.apk", ignoreCase = true)

    /** 从文件名推断架构标签；x86_64 要排在 x86 前面，否则会被子串先命中 */
    fun archOf(asset: ReleaseAsset?): String {
        val n = asset?.name ?: return ""
        return KNOWN_ABIS.firstOrNull { n.contains(it, ignoreCase = true) }
            ?: if (n.contains("universal", ignoreCase = true)) "通用" else ""
    }

    private val KNOWN_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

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
