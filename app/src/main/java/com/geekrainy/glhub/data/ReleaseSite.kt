package com.geekrainy.glhub.data

import com.geekrainy.glhub.BuildConfig

/**
 * 可切换的下载源。
 *
 * 官网在 Cloudflare Pages，国内访问比 GitHub 稳定，所以默认走官网；
 * GitHub Releases 作为兜底，官网临时挂掉或还没更新时仍能拿到版本。
 * 顺序就是尝试顺序，第一个成功的为准。
 *
 * 地址由 build.gradle.kts 注入（RELEASE_SITE_API / RELEASE_SITE_URL / RELEASE_API），
 * fork 后改那里即可。这里刻意不用 `BuildConfig` 常量做 when 分支——它不是编译期常量。
 */
enum class ReleaseSource(val label: String) {

    /** Cloudflare 官网的更新接口（静态 JSON，随每次发布自动更新） */
    SITE("官网"),

    /** GitHub Releases 的 latest 接口，官方兜底 */
    GITHUB("GitHub");

    /** 拉取版本清单的接口地址 */
    val endpoint: String
        get() = if (this == SITE) {
            BuildConfig.SITE_API.ifBlank { FALLBACK_SITE_API }
        } else {
            BuildConfig.RELEASE_API.ifBlank { FALLBACK_RELEASE_API }
        }

    /** 下载页 / 发布说明页，用于「去浏览器下载」 */
    val page: String
        get() = if (this == SITE) {
            BuildConfig.SITE_URL.ifBlank { FALLBACK_SITE_URL }
        } else {
            FALLBACK_RELEASES_PAGE
        }

    companion object {
        /** 自动模式下依次尝试的顺序 */
        val ORDER = listOf(SITE, GITHUB)

        fun of(name: String?): ReleaseSource? =
            name?.let { n -> entries.firstOrNull { it.name == n } }

        private const val FALLBACK_SITE_API = "https://glhub.geekrainy.com/update.json"
        private const val FALLBACK_SITE_URL = "https://glhub.geekrainy.com/"
        private const val FALLBACK_RELEASE_API = "https://api.github.com/repos/geekrainy/glhub/releases/latest"
        private const val FALLBACK_RELEASES_PAGE = "https://github.com/geekrainy/glhub/releases"
    }
}
