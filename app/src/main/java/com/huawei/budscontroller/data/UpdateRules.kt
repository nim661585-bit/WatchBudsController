package com.huawei.budscontroller.data

import java.net.URI
import kotlin.math.roundToInt

/** 更新模块的纯规则，便于独立测试。 */
object UpdateRules {
    const val DOWNLOAD_HOST = "nim661585-bit.github.io"
    const val DOWNLOAD_BASE_PATH = "/WatchBudsController"
    const val MANIFEST_URL = "https://" + DOWNLOAD_HOST + DOWNLOAD_BASE_PATH + "/update.json"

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

    fun progressPercent(downloadedBytes: Long, totalBytes: Long): Int =
        if (totalBytes <= 0) 0
        else (downloadedBytes * 100.0 / totalBytes).roundToInt().coerceIn(0, 100)
}
