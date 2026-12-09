package com.geekrainy.glhub.data

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.concurrent.TimeUnit

object Site {
    const val BASE = "https://gaoloumi.cc/"
    const val UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/119.0.0.0 Mobile Safari/537.36"
    const val REFERER = BASE
}

/** 每个请求都带上首页 Referer，图片、附件防盗链依赖它 */
private val defaultHeaders = mapOf(
    "User-Agent" to Site.UA,
    "Accept-Language" to "zh-CN,zh;q=0.9",
)

/** 磁盘持久化的 CookieJar，登录态就在这里面 */
class CookieStore(context: Context) : CookieJar {

    private val prefs = context.getSharedPreferences("glhub_cookies", Context.MODE_PRIVATE)
    private val lock = Any()

    private fun loadAll(): List<Cookie> = prefs.all.values.mapNotNull { raw ->
        val p = (raw as? String)?.split('\u0001') ?: return@mapNotNull null
        if (p.size < 6) return@mapNotNull null
        runCatching {
            Cookie.Builder()
                .domain(p[0]).name(p[1]).value(p[2]).path(p[3])
                .apply { if (p[5] == "1") secure() }
                .apply {
                    val exp = p[4].toLongOrNull() ?: 0L
                    if (exp > 0) expiresAt(exp) else hostOnlyDomain(p[0])
                }
                .build()
        }.getOrNull()
    }

    private fun save(list: List<Cookie>) {
        val editor = prefs.edit()
        val now = System.currentTimeMillis()
        // 先清掉同一个 domain+name 的旧值
        for (c in list) editor.remove(c.domain + "|" + c.name)
        for (c in list) {
            if (c.expiresAt < now) continue
            editor.putString(
                c.domain + "|" + c.name,
                listOf(c.domain, c.name, c.value, c.path, c.expiresAt.toString(), if (c.secure) "1" else "0")
                    .joinToString("\u0001")
            )
        }
        editor.apply()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            save(cookies)
            // 顺手清掉过期 Cookie
            val dead = prefs.all.filterValues { raw ->
                val exp = (raw as? String)?.split('\u0001')?.getOrNull(4)?.toLongOrNull() ?: 0L
                exp in 1 until System.currentTimeMillis()
            }.keys
            if (dead.isNotEmpty()) {
                val e = prefs.edit()
                dead.forEach { e.remove(it) }
                e.apply()
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        val now = System.currentTimeMillis()
        loadAll().filter { it.expiresAt > now && it.matches(url) }
    }

    fun clear() = synchronized(lock) { prefs.edit().clear().apply() }

    fun isEmpty(): Boolean = prefs.all.isEmpty()
}

data class Page(val url: String, val code: Int, val body: String, val doc: Document)

class Http(val cookies: CookieStore) {

    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookies)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val b = chain.request().newBuilder()
            defaultHeaders.forEach { (k, v) -> b.header(k, v) }
            if (chain.request().header("Referer") == null) b.header("Referer", Site.REFERER)
            chain.proceed(b.build())
        }
        .build()

    private fun abs(path: String): String =
        if (path.startsWith("http")) path else Site.BASE + path.removePrefix("/")

    private fun decode(bytes: ByteArray, declared: String?): String {
        val candidates = buildList {
            if (!declared.isNullOrBlank()) add(declared)
            add("UTF-8"); add("GBK")
        }
        var best = ""
        for (cs in candidates) {
            val s = runCatching { bytes.toString(charset(cs)) }.getOrNull() ?: continue
            if (!s.contains('\uFFFD')) return s
            if (best.isEmpty()) best = s
        }
        return best.ifEmpty { bytes.toString(Charsets.UTF_8) }
    }

    private fun charset(name: String): java.nio.charset.Charset =
        runCatching { java.nio.charset.Charset.forName(name.trim()) }.getOrDefault(Charsets.UTF_8)

    fun get(path: String, referer: String? = null): Page {
        val url = abs(path)
        val rb = Request.Builder().url(url).get()
        if (referer != null) rb.header("Referer", abs(referer))
        return client.newCall(rb.build()).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            val cs = resp.body?.contentType()?.charset()
            val text = decode(bytes, cs?.name())
            Page(url, resp.code, text, Jsoup.parse(text, url))
        }
    }

    fun post(path: String, form: Map<String, String>, referer: String? = null): Page {
        val url = abs(path)
        val body = form.entries.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
            .toRequestBody("application/x-www-form-urlencoded; charset=UTF-8".toMediaType())
        val rb = Request.Builder().url(url).post(body)
        if (referer != null) rb.header("Referer", abs(referer))
        return client.newCall(rb.build()).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            val cs = resp.body?.contentType()?.charset()
            val text = decode(bytes, cs?.name())
            Page(url, resp.code, text, Jsoup.parse(text, url))
        }
    }

    private fun enc(s: String): String =
        java.net.URLEncoder.encode(s, "UTF-8")
}
