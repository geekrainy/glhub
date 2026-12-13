package com.geekrainy.glhub

import com.geekrainy.glhub.data.ImageSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 保存图片时按文件头认格式（决定写进相册的文件后缀）。
 *
 * 之所以需要嗅探：能秒存是因为直接读 Coil 磁盘缓存的原图字节，而缓存里只有图片数据、
 * 没有 Content-Type；Discuz 的附件地址又常常不带后缀，只能看字节。
 */
class ImageSaverTest {

    @Test
    fun 认出jpg() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x00)
        assertEquals("image/jpeg", ImageSaver.sniffMime(bytes))
    }

    @Test
    fun 认出png() {
        val bytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x00)
        assertEquals("image/png", ImageSaver.sniffMime(bytes))
    }

    @Test
    fun 认出gif() {
        val bytes = byteArrayOf(0x47, 0x49, 0x46, 0x38, 0x39, 0x61)
        assertEquals("image/gif", ImageSaver.sniffMime(bytes))
    }

    @Test
    fun 认出webp() {
        // RIFF....WEBP：前 4 字节 RIFF，第 8 字节起是 WEBP
        val bytes = byteArrayOf(
            0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00,
            0x57, 0x45, 0x42, 0x50, 0x56, 0x50, 0x38, 0x20,
        )
        assertEquals("image/webp", ImageSaver.sniffMime(bytes))
    }

    @Test
    fun 认不出时交给调用方猜测() {
        assertNull(ImageSaver.sniffMime(byteArrayOf(0x00, 0x01, 0x02, 0x03)))
        // 也不能因为字节不够长就越界
        assertNull(ImageSaver.sniffMime(byteArrayOf(0x52, 0x49)))
        assertNull(ImageSaver.sniffMime(ByteArray(0)))
    }
}
