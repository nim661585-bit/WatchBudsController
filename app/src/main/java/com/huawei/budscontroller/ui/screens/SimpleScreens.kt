package com.huawei.budscontroller.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.huawei.budscontroller.BuildConfig
import com.huawei.budscontroller.data.BudsState
import com.huawei.budscontroller.data.ConnectionState
import com.huawei.budscontroller.data.ScannedDevice
import com.huawei.budscontroller.data.UpdatePhase
import com.huawei.budscontroller.data.UpdateRules
import com.huawei.budscontroller.data.UpdateUiState
import com.huawei.budscontroller.ui.components.FastButton
import com.huawei.budscontroller.ui.components.SmoothWearList
import com.huawei.budscontroller.ui.theme.SubtleText

@Composable
private fun screenTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
    )
}

/** 设备信息 */
@Composable
fun InfoScreen(
    state: BudsState,
    onDual: (Boolean) -> Unit,
    onInEar: (Boolean) -> Unit,
    onReset: () -> Unit
) {
    SmoothWearList {
        item {
            screenTitle("设备信息")
        }
        item { InfoRow("品牌", state.brand.label) }
        item { InfoRow("型号", if (state.model.isBlank()) "未连接" else state.model) }
        item { InfoRow("产品形态", state.capabilities.productType.label) }
        item { InfoRow("固件版本", state.firmware.ifBlank { "—" }) }
        item { InfoRow("蓝牙地址", state.address.ifBlank { "—" }) }
        item {
            FastButton(onClick = { onDual(!state.dualConnection) }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("双设备连接：${if (state.dualConnection) "开" else "关"}")
            }
        }
        item {
            FastButton(onClick = { onInEar(!state.inEarDetection) }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("${if (state.isClip) "佩戴检测" else "入耳检测"}：${if (state.inEarDetection) "开" else "关"}")
            }
        }
        item {
            FastButton(onClick = onReset, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("恢复出厂设置")
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = SubtleText)
        Text(value, style = MaterialTheme.typography.labelMedium)
    }
}

/** 扫描设备 */
@Composable
fun ScanScreen(
    devices: List<ScannedDevice>,
    scanning: Boolean,
    onScan: () -> Unit,
    onConnect: (ScannedDevice) -> Unit,
    onDemo: () -> Unit,
    onClipDemo: () -> Unit,
    onAirPodsDemo: () -> Unit
) {
    SmoothWearList {
        item {
            screenTitle("扫描设备")
        }
        item {
            FastButton(onClick = onScan, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(if (scanning) "正在扫描…" else "重新扫描")
            }
        }
        if (devices.isEmpty() && !scanning) {
            item {
                Text("未发现设备", style = MaterialTheme.typography.labelMedium,
                    color = SubtleText,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
        }
        devices.forEach { device ->
            item {
                FastButton(onClick = { onConnect(device) }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    val tag = when {
                        device.brand == com.huawei.budscontroller.data.Brand.AirPods -> " · AirPods"
                        device.isClip -> " · 耳夹式"
                        else -> ""
                    }
                    Text("${device.name}\n${device.rssi} dBm$tag")
                }
            }
        }
        item {
            Text("仅显示已配对设备：FreeBuds / FreeClip / AirPods\nAirPods 真机控制受系统蓝牙栈限制，非 root 通常不可用，可用下方演示模式",
                style = MaterialTheme.typography.labelSmall,
                color = SubtleText,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        item {
            FastButton(onClick = onDemo, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("演示：FreeBuds 入耳")
            }
        }
        item {
            FastButton(onClick = onClipDemo, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("演示：FreeClip 耳夹")
            }
        }
        item {
            FastButton(onClick = onAirPodsDemo, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("演示：AirPods 降噪")
            }
        }
    }
}

/** 查找耳机 */
@Composable
fun FindScreen(ringing: Boolean, onToggle: () -> Unit) {
    SmoothWearList {
        item {
            screenTitle("查找耳机")
        }
        item {
            Text("让耳机播放提示音，便于寻找",
                style = MaterialTheme.typography.labelSmall,
                color = SubtleText,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
        }
        item {
            FastButton(onClick = onToggle, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(if (ringing) "停止响铃" else "播放提示音")
            }
        }
        if (ringing) {
            item {
                Text("正在播放提示音…", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
}

/** 设置 / 关于 */
@Composable
fun AboutScreen(
    state: BudsState,
    updateState: UpdateUiState,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onCancelUpdate: () -> Unit,
    onDemo: () -> Unit,
    onClipDemo: () -> Unit,
    onAirPodsDemo: () -> Unit,
    onDisconnect: () -> Unit
) {
    val ap = state.brand == com.huawei.budscontroller.data.Brand.AirPods
    val context = LocalContext.current
    val lanzouUrl = updateState.info?.lanzouUrl
        ?.takeIf { UpdateRules.isTrustedLanzouUrl(it) }
        ?: BuildConfig.LANZOU_URL.takeIf { UpdateRules.isTrustedLanzouUrl(it) }
        .orEmpty()
    val lanzouExtractCode = updateState.info?.lanzouExtractCode
        ?.takeIf { it.isNotBlank() }
        ?: BuildConfig.LANZOU_EXTRACT_CODE
    SmoothWearList {
        item {
            screenTitle("设置")
        }
        item { InfoRow("应用版本", "${BuildConfig.VERSION_NAME} · 流畅优化") }
        item {
            Text("应用更新", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        item { InfoRow("更新状态", updateState.message.ifBlank { "尚未检查更新" }) }
        if (updateState.info != null && updateState.info.versionName.isNotBlank()) {
            item { InfoRow("服务器版本", updateState.info.versionName) }
        }
        if (updateState.phase == UpdatePhase.Available && !updateState.info?.releaseNotes.isNullOrBlank()) {
            item {
                Text(updateState.info?.releaseNotes ?: "", style = MaterialTheme.typography.labelSmall,
                    color = SubtleText, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            }
        }
        if (updateState.phase == UpdatePhase.Downloading) {
            item { InfoRow("下载进度", "${updateState.progress}% · ${updateState.downloadedBytes / 1024} KB") }
        }
        when {
            updateState.phase == UpdatePhase.Checking -> {
                item {
                    FastButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                        Text("正在检查…")
                    }
                }
            }
            updateState.phase == UpdatePhase.Downloading -> {
                item {
                    FastButton(onClick = onCancelUpdate, modifier = Modifier.fillMaxWidth()) {
                        Text("取消下载")
                    }
                }
            }
            updateState.phase == UpdatePhase.Verifying -> {
                item {
                    FastButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                        Text("正在校验…")
                    }
                }
            }
            updateState.phase == UpdatePhase.Available -> {
                item {
                    FastButton(onClick = onDownloadUpdate, modifier = Modifier.fillMaxWidth()) {
                        Text("下载 ${updateState.info?.versionName ?: "新版"}")
                    }
                }
            }
            updateState.phase == UpdatePhase.Ready -> {
                item {
                    FastButton(onClick = onInstallUpdate, modifier = Modifier.fillMaxWidth()) {
                        Text("安装更新")
                    }
                }
                item {
                    FastButton(onClick = onCheckUpdate, modifier = Modifier.fillMaxWidth()) {
                        Text("重新检查")
                    }
                }
            }
            else -> {
                item {
                    FastButton(onClick = onCheckUpdate, modifier = Modifier.fillMaxWidth()) {
                        Text("检查更新")
                    }
                }
            }
        }
        if (lanzouUrl.isNotBlank()) {
            item {
                FastButton(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(lanzouUrl))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: Exception) {
                            Toast.makeText(context, "无法打开蓝奏云，请复制链接到浏览器", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    Text("蓝奏云备用下载")
                }
            }
            if (lanzouExtractCode.isNotBlank()) {
                item { InfoRow("蓝奏云提取码", lanzouExtractCode) }
            }
        }
        item {
            FastButton(
                onClick = {
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/nim661585-bit/WatchBudsController"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_: Exception) {
                        Toast.makeText(context, "无法打开 GitHub，请访问 github.com/nim661585-bit/WatchBudsController", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
            ) {
                Text("GitHub")
            }
        }
        item { InfoRow("适配设备", "OPPO Watch X2 Mini") }
        item { InfoRow("品牌", state.brand.label) }
        item { InfoRow("控制协议", if (ap) "AACP over L2CAP" else "MBB over RFCOMM") }
        item { InfoRow("产品形态", state.capabilities.productType.label) }
        item { InfoRow("状态", if (state.demo) "演示模式" else if (state.connected) "真机已连接" else "未连接") }
        item {
            FastButton(onClick = onDemo, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("演示：FreeBuds 入耳")
            }
        }
        item {
            FastButton(onClick = onClipDemo, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("演示：FreeClip 耳夹")
            }
        }
        item {
            FastButton(onClick = onAirPodsDemo, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("演示：AirPods 降噪")
            }
        }
        if (state.connection != ConnectionState.Disconnected) {
            item {
                FastButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text("断开连接")
                }
            }
        }
        item {
            Text("非官方项目 · 协议参考 OpenBuds/OpenFreebuds/LibrePods\nOPPO Watch·466×466圆屏适配 · 不上传数据",
                style = MaterialTheme.typography.labelSmall,
                color = SubtleText,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        }
    }
}
