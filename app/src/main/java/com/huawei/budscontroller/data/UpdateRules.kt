package com.huawei.budscontroller.data

import java.net.URI
import kotlin.math.roundToInt

/** 更新模块的纯规则，便于独立测试。 */
object UpdateRules {
    const val DOWNLOAD_HOST = "ab16d849dd3e1cd50.app.workbuddy.host"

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
