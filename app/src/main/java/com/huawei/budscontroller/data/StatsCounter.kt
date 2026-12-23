package com.huawei.budscontroller.data

import java.net.HttpURLConnection
import java.net.URL

/**
 * 匿名计数上报（不包含任何设备标识或个人信息）。
 * 官网访问量、官网下载量由发布页直接计数；
 * 软件内更新量在更新包下载并校验成功后由应用上报一次。
 */
object StatsCounter {
    const val BASE_URL = "https://abacus.jasoncameron.dev"
    const val NAMESPACE = "nim661585-bit-watchbuds"
    const val KEY_SITE_VISITS = "site_visits"
    const val KEY_SITE_DOWNLOADS = "site_downloads"
    const val KEY_APP_UPDATES = "app_updates"

    fun hitUrl(key: String): String = "$BASE_URL/hit/$NAMESPACE/$key"
    fun getUrl(key: String): String = "$BASE_URL/get/$NAMESPACE/$key"

    /** 后台线程调用：上报一次软件内更新完成，失败静默忽略，不影响更新流程。 */
    fun reportAppUpdate() {
        try {
            val connection = URL(hitUrl(KEY_APP_UPDATES)).openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "WatchBudsController-Stats/1.0")
            connection.responseCode
            connection.disconnect()
        } catch (_: Exception) {
            // 统计失败不影响应用内更新
        }
    }
}
