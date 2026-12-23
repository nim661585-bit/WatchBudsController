package com.huawei.budscontroller.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.huawei.budscontroller.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** 更新流程状态。 */
enum class UpdatePhase { Idle, Checking, Available, Downloading, Verifying, Ready, Error }

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val sha256: String,
    val size: Long,
    val releaseNotes: String,
    val lanzouUrl: String = "",
    val lanzouExtractCode: String = ""
)

data class UpdateUiState(
    val phase: UpdatePhase = UpdatePhase.Idle,
    val info: UpdateInfo? = null,
    val progress: Int = 0,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val message: String = ""
)

/**
 * 应用内更新器：读取服务器版本清单，在应用内下载并校验 APK，然后调起系统安装。
 * 所有网络、文件与哈希操作均在 IO 线程执行。
 */
class UpdateRepository(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var operation: Job? = null
    private var downloadedApk: File? = null

    fun checkForUpdate() {
        if (_state.value.phase == UpdatePhase.Checking ||
            _state.value.phase == UpdatePhase.Downloading ||
            _state.value.phase == UpdatePhase.Verifying
        ) return

        operation = scope.launch {
            _state.value = UpdateUiState(phase = UpdatePhase.Checking, message = "正在检查更新…")
            try {
                val info = fetchManifest()
                val currentCode = currentVersionCode()
                if (!UpdateRules.isNewer(info.versionCode, currentCode)) {
                    _state.value = UpdateUiState(
                        phase = UpdatePhase.Idle,
                        info = info,
                        message = "当前已是最新版本"
                    )
                } else {
                    _state.value = UpdateUiState(
                        phase = UpdatePhase.Available,
                        info = info,
                        totalBytes = info.size,
                        message = "发现新版本 ${info.versionName}"
                    )
                }
            } catch (e: Exception) {
                _state.value = UpdateUiState(
                    phase = UpdatePhase.Error,
                    message = "检查失败：${e.message ?: "网络异常"}"
                )
            }
        }
    }

    fun downloadUpdate() {
        val info = _state.value.info ?: return
        if (_state.value.phase == UpdatePhase.Downloading ||
            _state.value.phase == UpdatePhase.Verifying
        ) return

        operation = scope.launch {
            var temp: File? = null
            try {
                val updateDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                temp = File(updateDir, "app-update.part")
                if (temp.exists()) temp.delete()

                _state.value = UpdateUiState(
                    phase = UpdatePhase.Downloading,
                    info = info,
                    totalBytes = info.size,
                    message = "开始下载"
                )
                downloadFile(info, temp) { downloaded ->
                    val percent = UpdateRules.progressPercent(downloaded, info.size)
                    _state.value = _state.value.copy(
                        downloadedBytes = downloaded,
                        progress = percent,
                        message = "正在下载 $percent%"
                    )
                }

                _state.value = _state.value.copy(
                    phase = UpdatePhase.Verifying,
                    progress = 100,
                    message = "正在校验安装包…"
                )
                val actualHash = sha256(temp)
                if (!actualHash.equals(info.sha256, ignoreCase = true)) {
                    throw IOException("安装包校验失败，请重新下载")
                }
                if (info.size > 0 && temp.length() != info.size) {
                    throw IOException("安装包大小不一致，请重新下载")
                }

                val target = File(updateDir, "app-update-${info.versionCode}.apk")
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) throw IOException("无法保存安装包")
                downloadedApk = target
                _state.value = _state.value.copy(
                    phase = UpdatePhase.Ready,
                    downloadedBytes = target.length(),
                    message = "下载完成，可以安装"
                )
                // 匿名上报一次软件内更新完成（不阻塞、失败忽略）
                scope.launch { StatsCounter.reportAppUpdate() }
            } catch (e: CancellationException) {
                temp?.delete()
                throw e
            } catch (e: Exception) {
                temp?.delete()
                _state.value = _state.value.copy(
                    phase = UpdatePhase.Error,
                    message = "下载失败：${e.message ?: "网络异常"}"
                )
            }
        }
    }

    fun cancelDownload() {
        if (_state.value.phase != UpdatePhase.Downloading &&
            _state.value.phase != UpdatePhase.Verifying
        ) return
        operation?.cancel()
        operation = null
        File(appContext.cacheDir, "updates/app-update.part").delete()
        _state.value = _state.value.copy(
            phase = UpdatePhase.Available,
            progress = 0,
            downloadedBytes = 0,
            message = "已取消下载"
        )
    }

    /** 返回 false 表示尚未获得未知来源安装权限，已打开系统设置。 */
    fun installDownloaded(): Boolean {
        val apk = downloadedApk
        if (apk == null || !apk.exists()) {
            _state.value = _state.value.copy(phase = UpdatePhase.Error, message = "请先下载安装包")
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            return false
        }

        return try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apk
            )
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            appContext.startActivity(intent)
            true
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                phase = UpdatePhase.Error,
                message = "无法打开安装器：${e.message ?: "系统不支持"}"
            )
            true
        }
    }

    fun clearMessage() {
        if (_state.value.phase == UpdatePhase.Error || _state.value.message == "当前已是最新版本") {
            _state.value = _state.value.copy(message = "")
        }
    }

    private fun currentVersionCode(): Int = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.packageManager.getPackageInfo(
                appContext.packageName,
                PackageManager.PackageInfoFlags.of(0)
            ).longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionCode
        }
    } catch (_: PackageManager.NameNotFoundException) {
        0
    }

    private fun fetchManifest(): UpdateInfo {
        val connection = openConnection(UpdateRules.MANIFEST_URL)
        return try {
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(text)
            val versionCode = json.getInt("versionCode")
            val versionName = json.getString("versionName")
            val downloadUrl = json.getString("downloadUrl")
            val sha256 = json.getString("sha256")
            val size = json.getLong("size")
            val notes = json.optString("releaseNotes", "")
            val lanzouUrl = json.optString("lanzouUrl", BuildConfig.LANZOU_URL)
            val lanzouExtractCode = json.optString("lanzouExtractCode", BuildConfig.LANZOU_EXTRACT_CODE)
            require(lanzouUrl.isBlank() || UpdateRules.isTrustedLanzouUrl(lanzouUrl)) { "蓝奏云地址不受信任" }

            require(versionCode > 0) { "版本号无效" }
            require(versionName.isNotBlank()) { "版本名无效" }
            require(UpdateRules.isTrustedDownloadUrl(downloadUrl)) { "下载地址不受信任" }
            require(UpdateRules.isValidSha256(sha256)) { "SHA-256 校验值无效" }
            require(size > 0) { "安装包大小无效" }

            UpdateInfo(versionCode, versionName, downloadUrl, sha256, size, notes, lanzouUrl, lanzouExtractCode)
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadFile(info: UpdateInfo, target: File, onProgress: (Long) -> Unit) {
        val connection = openConnection(info.downloadUrl)
        try {
            val total = if (info.size > 0) info.size else connection.contentLengthLong
            target.outputStream().use { output ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var downloaded = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count == -1) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        onProgress(downloaded)
                        if (total > 0 && downloaded > total) {
                            throw IOException("下载内容超过声明大小")
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept", "application/json, application/vnd.android.package-archive, */*")
        connection.setRequestProperty("User-Agent", "HuaweiBudsController-Updater/5.0")
        if (connection.responseCode !in 200..299) {
            connection.disconnect()
            throw IOException("服务器返回 HTTP ${connection.responseCode}")
        }
        if (connection.url.host != UpdateRules.DOWNLOAD_HOST) {
            connection.disconnect()
            throw IOException("下载地址重定向到不受信任的服务器")
        }
        return connection
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
