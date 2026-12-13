package com.geekrainy.glhub.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * 把帖子里的图片存到系统相册。
 *
 * Android 10（API 29）起走 MediaStore 的 `Pictures/GLHub`，不需要任何权限；
 * 更老的系统只能写公共目录，需要 `WRITE_EXTERNAL_STORAGE`（清单里已按 maxSdkVersion=28 声明，
 * 由调用方在点击时申请）。
 *
 * 下载用 Repo 那个 OkHttpClient：它的拦截器会自动带上 UA 与站点 Referer，
 * 论坛图片有防盗链，少了 Referer 会拿回一张「禁止盗链」的图。
 */
object ImageSaver {

    /** 保存成功返回相册里的相对路径（如 `Pictures/GLHub/glhub_1712.jpg`） */
    suspend fun save(ctx: Context, client: OkHttpClient, url: String): String = withContext(Dispatchers.IO) {
        val resp = client.newCall(Request.Builder().url(url).get().build()).execute()
        resp.use { r ->
            if (!r.isSuccessful) throw IOException("图片下载失败（HTTP ${r.code}）")
            val body = r.body ?: throw IOException("图片内容为空")
            val mime = body.contentType()?.toString()?.substringBefore(';')?.trim()
                ?.takeIf { it.startsWith("image/") }
                ?: guessMime(url)
            val name = "glhub_${System.currentTimeMillis()}.${extensionOf(mime)}"
            val bytes = body.bytes()
            if (bytes.isEmpty()) throw IOException("图片内容为空")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveToMediaStore(ctx, name, mime, bytes)
            } else {
                saveToPublicPictures(ctx, name, mime, bytes)
            }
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
