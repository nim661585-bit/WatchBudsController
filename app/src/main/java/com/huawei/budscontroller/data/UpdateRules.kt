package com.huawei.budscontroller.data

import java.net.URI
import kotlin.math.roundToInt

/** 更新模块的纯规则，便于独立测试。 */
object UpdateRules {
    const val DOWNLOAD_HOST = "nim661585-bit.github.io"
    const val DOWNLOAD_BASE_PATH = "/WatchBudsController"
    const val MANIFEST_URL = "https://" + DOWNLOAD_HOST + DOWNLOAD_BASE_PATH + "/update.json"
    const val OFFICIAL_SITE_URL = "https://" + DOWNLOAD_HOST + DOWNLOAD_BASE_PATH + "/"
    const val GITHUB_REPO_URL = "https://github.com/nim661585-bit/WatchBudsController"

    fun isNewer(remoteVersionCode: Int, currentVersionCode: Int): Boolean =
        remoteVersionCode > currentVersionCode

    fun isValidSha256(value: String): Boolean =
        Regex("^[a-fA-F0-9]{64}$").matches(value)

    fun isTrustedDownloadUrl(value: String): Boolean = try {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) && uri.host == DOWNLOAD_HOST
    } catch (_: Exception) {
        false
    }

    /** 蓝奏云入口只用于打开浏览器，不参与应用内下载，因此按官方域名白名单校验。 */
    fun isTrustedLanzouUrl(value: String): Boolean = try {
        val uri = URI(value)
        val host = uri.host?.lowercase() ?: return false
        val trustedHost = LANZOU_HOSTS.any { suffix -> host == suffix || host.endsWith(".$suffix") }
        val https = uri.scheme.equals("https", ignoreCase = true)
        val legacyCustomDomain = uri.scheme.equals("http", ignoreCase = true) &&
            (host == "iyiy7.com" || host.endsWith(".iyiy7.com"))
        trustedHost && (https || legacyCustomDomain)
    } catch (_: Exception) {
        false
    }

    private val LANZOU_HOSTS = listOf(
        "lanzou.com", "lanzoux.com", "lanpv.com", "lanzoui.com",
        "lanzouj.com", "woozooo.com", "iyiy7.com"
    )

    fun progressPercent(downloadedBytes: Long, totalBytes: Long): Int =
        if (totalBytes <= 0) 0
        else (downloadedBytes * 100.0 / totalBytes).roundToInt().coerceIn(0, 100)
}
