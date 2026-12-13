@file:OptIn(ExperimentalCoilApi::class)

package com.geekrainy.glhub.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.FileSystem
import okio.buffer
import java.io.File
import java.io.IOException

/**
 * 把帖子里的图片存到系统相册。
 *
 * Android 10（API 29）起走 MediaStore 的 `Pictures/GLHub`，不需要任何权限；
 * 更老的系统只能写公共目录，需要 `WRITE_EXTERNAL_STORAGE`（清单里已按 maxSdkVersion=28 声明，
 * 由调用方在点击时申请）。
 *
 * 保存不重新下载：能点开看图，说明这张原图已经躺在 Coil 的磁盘缓存里了，
 * [save] 直接按 [diskKey] 读那份字节，几十毫秒就能写完相册，不会出现转圈等下载的情况。
 * 只有缓存条目已被 LRU 淘汰（或图片还没加载出来）时，才退回走网络。
 *
 * 兜底下载用 Repo 那个 OkHttpClient：它的拦截器会自动带上 UA 与站点 Referer，
 * 论坛图片有防盗链，少了 Referer 会拿回一张「禁止盗链」的图。
 */
object ImageSaver {

    /**
     * @param diskKey Coil 磁盘缓存条目 key，来自 `SuccessResult.diskCacheKey`。
     *   非空且条目还在时走本地缓存，秒存；为空或读失败才重新下载。
     * @return 相册里的相对路径（如 `Pictures/GLHub/glhub_1712.jpg`）
     */
    suspend fun save(
        ctx: Context,
        client: OkHttpClient,
        url: String,
        diskKey: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val payload = readCache(ctx, diskKey) ?: download(client, url)
        val bytes = payload.bytes
        if (bytes.isEmpty()) throw IOException("图片内容为空")
        val mime = payload.mime ?: guessMime(url)
        val name = "glhub_${System.currentTimeMillis()}.${extensionOf(mime)}"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToMediaStore(ctx, name, mime, bytes)
        } else {
            saveToPublicPictures(ctx, name, mime, bytes)
        }
    }

    private class Payload(val bytes: ByteArray, val mime: String?)

    /** 读 Coil 磁盘缓存里的原图字节；没有缓存、条目被淘汰、读失败都返回 null 交给下载兜底 */
    private fun readCache(ctx: Context, diskKey: String?): Payload? {
        if (diskKey == null) return null
        val cache = runCatching { ctx.imageLoader.diskCache }.getOrNull() ?: return null
        val snapshot = runCatching { cache.openSnapshot(diskKey) }.getOrNull() ?: return null
        snapshot.use { snap ->
            val bytes = runCatching {
                FileSystem.SYSTEM.source(snap.data).use { it.buffer().readByteArray() }
            }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) return Payload(bytes, sniffMime(bytes))
        }
        return null
    }

    private fun download(client: OkHttpClient, url: String): Payload {
        val resp = client.newCall(Request.Builder().url(url).get().build()).execute()
        resp.use { r ->
            if (!r.isSuccessful) throw IOException("图片下载失败（HTTP ${r.code}）")
            val body = r.body ?: throw IOException("图片内容为空")
            val mime = body.contentType()?.toString()?.substringBefore(';')?.trim()
                ?.takeIf { it.startsWith("image/") }
            val bytes = body.bytes()
            return Payload(bytes, mime ?: sniffMime(bytes))
        }
    }

    /**
     * 按文件头判断格式。Discuz 的附件地址常不带后缀（或带 `?` 参数），
     * 缓存里也没有 Content-Type，只能看字节；认不出时由调用方按 URL 猜、再不行当 jpg。
     */
    internal fun sniffMime(b: ByteArray): String? {
        fun at(i: Int): Int = if (i < b.size) b[i].toInt() and 0xFF else -1
        return when {
            at(0) == 0xFF && at(1) == 0xD8 -> "image/jpeg"
            at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47 -> "image/png"
            at(0) == 0x47 && at(1) == 0x49 && at(2) == 0x46 -> "image/gif"
            at(0) == 0x52 && at(1) == 0x49 && at(2) == 0x46 && at(3) == 0x46 &&
                at(8) == 0x57 && at(9) == 0x45 && at(10) == 0x42 && at(11) == 0x50 -> "image/webp"
            else -> null
        }
    }

    private fun saveToMediaStore(ctx: Context, name: String, mime: String, bytes: ByteArray): String {
        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/GLHub")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("无法写入相册")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IOException("无法写入相册")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            // 写失败要把占位行删掉，否则相册里留一条打不开的空记录
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        return "Pictures/GLHub/$name"
    }

    @Suppress("DEPRECATION")
    private fun saveToPublicPictures(ctx: Context, name: String, mime: String, bytes: ByteArray): String {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "GLHub")
        if (!dir.exists() && !dir.mkdirs()) throw IOException("无法创建相册目录")
        val file = File(dir, name)
        file.writeBytes(bytes)
        // 老系统写公共目录不会自动进相册索引，得手动 scan 一次
        MediaScannerConnection.scanFile(ctx, arrayOf(file.absolutePath), arrayOf(mime), null)
        return "Pictures/GLHub/$name"
    }

    private fun guessMime(url: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".png") -> "image/png"
            path.endsWith(".gif") -> "image/gif"
            path.endsWith(".webp") -> "image/webp"
            else -> "image/jpeg"
        }
    }

    private fun extensionOf(mime: String): String = when {
        mime.endsWith("png") -> "png"
        mime.endsWith("gif") -> "gif"
        mime.endsWith("webp") -> "webp"
        else -> "jpg"
    }
}
