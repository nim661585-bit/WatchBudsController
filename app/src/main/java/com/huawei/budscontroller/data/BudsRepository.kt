package com.huawei.budscontroller.data

import android.content.Context
import com.huawei.budscontroller.airpods.AacpProtocol
import com.huawei.budscontroller.airpods.AacpTransport
import com.huawei.budscontroller.protocol.HuaweiCodec
import com.huawei.budscontroller.protocol.HuaweiCommands
import com.huawei.budscontroller.protocol.HuaweiParser
import com.huawei.budscontroller.protocol.MbbCommand
import com.huawei.budscontroller.protocol.MbbFrameAccumulator
import com.huawei.budscontroller.protocol.MbbSerializer
import com.huawei.budscontroller.protocol.RfcommTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 耳机数据仓库：双品牌 × 双协议 × 双模式。
 *  - 品牌：Huawei（FreeBuds/FreeClip，MBB over RFCOMM）/ AirPods（AACP over L2CAP）。
 *  - 模式：演示模式（模拟数据）/ 真实模式（真实蓝牙收发）。
 * 对外暴露的 StateFlow 与操作接口统一，UI 通过 state.brand/capabilities 自适应。
 */
class BudsRepository(context: Context) {

    private val _state = MutableStateFlow(BudsState())
    val state: StateFlow<BudsState> = _state.asStateFlow()

    private val _scanned = MutableStateFlow<List<ScannedDevice>>(emptyList())
    val scanned: StateFlow<List<ScannedDevice>> = _scanned.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    fun consumeToast() { _toast.value = null }
    private fun toast(msg: String) { _toast.value = msg }

    private var realMode = false
    private val appContext = context.applicationContext
    private val huaweiTransport = RfcommTransport(appContext)
    private val airPodsTransport = AacpTransport(appContext)
    private val accumulator = MbbFrameAccumulator { /* 忽略校验失败的帧 */ }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var readerJob: Job? = null
    private var watchdogJob: Job? = null

    init {
        huaweiTransport.onDisconnected = { msg -> onTransportDisconnected(msg) }
        airPodsTransport.onDisconnected = { msg -> onTransportDisconnected(msg) }
    }

    private fun onTransportDisconnected(msg: String) {
        _state.update { it.copy(connection = ConnectionState.Disconnected, ringing = false) }
        stopWatchdog()
        toast(msg)
    }

    private fun isAirPodsMode(): Boolean = _state.value.brand == Brand.AirPods

    // ---------------------------------------------------------------- 扫描 / 连接

    /** 扫描：同时列出已配对的华为耳机与 AirPods */
    suspend fun startScan() {
        _scanning.value = true
        _scanned.value = emptyList()
        realMode = true
        delay(400)

        val result = mutableListOf<ScannedDevice>()
        huaweiTransport.bondedHuaweiDevices().forEachIndexed { i, d ->
            val name = d.name ?: "HUAWEI 耳机"
            result += ScannedDevice(
                name = name, address = d.address ?: "", rssi = -45 - i * 8,
                isHuawei = true, isClip = isClipName(name), brand = Brand.Huawei
            )
        }
        airPodsTransport.bondedAirPods().forEachIndexed { i, d ->
            val name = d.name ?: "AirPods"
            result += ScannedDevice(
                name = name, address = d.address ?: "", rssi = -48 - i * 8,
                isHuawei = false, brand = Brand.AirPods
            )
        }

        _scanned.value = result
        if (result.isEmpty()) toast("未发现已配对的耳机，请先在系统蓝牙中配对华为耳机或 AirPods")
        else toast("发现 ${result.size} 台已配对设备")
        _scanning.value = false
    }

    /** 连接指定设备（按品牌分流） */
    suspend fun connect(device: ScannedDevice) {
        realMode = true
        val ap = device.brand == Brand.AirPods
        _state.update {
            it.copy(
                connection = ConnectionState.Connecting, name = device.name,
                demo = false, brand = device.brand
            )
        }
        toast("正在连接 ${device.name}…")

        val result = if (ap) airPodsTransport.connectAddress(device.address)
        else huaweiTransport.connectAddress(device.address)

        if (result.isFailure) {
            _state.update { it.copy(connection = ConnectionState.Disconnected) }
            val err = result.exceptionOrNull()?.message ?: "未知错误"
            toast(
                if (ap) "AirPods 连接失败：$err"
                else "连接失败：$err"
            )
            return
        }

        if (ap) {
            val caps = airPodsCapabilities()
            _state.update {
                it.copy(
                    connection = ConnectionState.Connected,
                    name = device.name,
                    model = if (device.name.contains("Pro", true)) "AirPods Pro" else "AirPods",
                    firmware = "—",
                    address = device.address,
                    demo = false,
                    brand = Brand.AirPods,
                    capabilities = caps,
                    gestures = defaultGestures(),
                    ancMode = AncMode.Off,
                    eqPreset = EqPreset.Default
                )
            }
            toast("已连接 AirPods，正在读取状态")
        } else {
            val clip = device.isClip || isClipName(device.name)
            val caps = if (clip) clipCapabilities() else earbudsCapabilities()
            val detectedModel = when {
                device.name.contains("FreeClip 2", ignoreCase = true) -> "FreeClip 2"
                clip -> "FreeClip"
                else -> device.name.removePrefix("HUAWEI ").trim()
            }
            _state.update {
                it.copy(
                    connection = ConnectionState.Connected,
                    name = device.name,
                    model = detectedModel,
                    address = device.address,
                    demo = false,
                    brand = Brand.Huawei,
                    capabilities = caps,
                    gestures = if (clip) clipGestures() else defaultGestures(),
                    ancMode = AncMode.Off
                )
            }
            toast(if (clip) "已连接耳夹式耳机，正在读取状态" else "已连接，正在读取状态")
        }
        startReading()
        refreshAll()
        startWatchdog()
    }

    /** 开启华为入耳式演示模式 */
    fun enableDemo() {
        realMode = false
        disconnectTransports()
        stopWatchdog()
        val info = HUAWEI_MODELS[0]
        _state.update {
            it.copy(
                connection = ConnectionState.Connected,
                brand = Brand.Huawei,
                name = info.name,
                model = info.model,
                firmware = info.firmware,
                address = "演示设备",
                battery = BatteryInfo(left = 91, right = 87, case = 72, charging = true),
                ancMode = AncMode.NoiseCancellation,
                ancLevel = AncLevel.Deep,
                eqPreset = EqPreset.Vocal,
                capabilities = earbudsCapabilities(),
                gestures = defaultGestures(),
                demo = true
            )
        }
        toast("已开启演示模式")
    }

    /** 开启耳夹式（FreeClip）演示模式 */
    fun enableClipDemo() {
        realMode = false
        disconnectTransports()
        stopWatchdog()
        val info = CLIP_MODELS[0]
        _state.update {
            it.copy(
                connection = ConnectionState.Connected,
                brand = Brand.Huawei,
                name = info.name,
                model = info.model,
                firmware = info.firmware,
                address = "演示设备",
                battery = BatteryInfo(left = 88, right = 92, case = 65, charging = false),
                ancMode = AncMode.Off,
                eqPreset = EqPreset.Default,
                capabilities = clipCapabilities(),
                gestures = clipGestures(),
                demo = true
            )
        }
        toast("已开启 FreeClip 耳夹演示模式")
    }

    /** 开启 AirPods 演示模式 */
    fun enableAirPodsDemo() {
        realMode = false
        disconnectTransports()
        stopWatchdog()
        _state.update {
            it.copy(
                connection = ConnectionState.Connected,
                brand = Brand.AirPods,
                name = "AirPods Pro",
                model = "AirPods Pro (演示)",
                firmware = "—",
                address = "演示设备",
                battery = BatteryInfo(left = 96, right = 93, case = 78, charging = false),
                ancMode = AncMode.NoiseCancellation,
                eqPreset = EqPreset.Default,
                capabilities = airPodsCapabilities(),
                gestures = defaultGestures(),
                demo = true
            )
        }
        toast("已开启 AirPods 演示模式")
    }

    private fun disconnectTransports() {
        huaweiTransport.disconnect()
        airPodsTransport.disconnect()
    }

    fun disconnect() {
        disconnectTransports()
        stopWatchdog()
        _state.update { it.copy(connection = ConnectionState.Disconnected, ringing = false) }
        toast("已断开")
    }

    // ---------------------------------------------------------------- 协议收发

    private fun startReading() {
        readerJob?.cancel()
        if (isAirPodsMode()) {
            readerJob = scope.launch {
                airPodsTransport.incoming.collect { bytes -> handleAacpPacket(bytes) }
            }
        } else {
            readerJob = scope.launch {
                huaweiTransport.incoming.collect { bytes ->
                    val frames = accumulator.push(bytes)
                    for (cmd in frames) handleFrame(cmd)
                }
            }
        }
    }

    private fun stopWatchdog() { watchdogJob?.cancel(); watchdogJob = null }

    private fun startWatchdog() {
        stopWatchdog()
        val ap = isAirPodsMode()
        val ancSupported = _state.value.capabilities.anc
        watchdogJob = scope.launch {
            while (isActive) {
                delay(10_000)
                if (ap) {
                    sendAacp(AacpProtocol.getControl(0x0D))
                } else {
                    sendAsync(HuaweiCommands.batteryQuery())
                    if (ancSupported) sendAsync(HuaweiCommands.ancStatus())
                }
            }
        }
    }

    private fun refreshAll() {
        if (isAirPodsMode()) {
            sendAacp(AacpProtocol.getControl(0x0D))
            return
        }
        val ancSupported = _state.value.capabilities.anc
        sendAsync(HuaweiCommands.deviceInfoRequest())
        sendAsync(HuaweiCommands.batteryQuery())
        if (ancSupported) sendAsync(HuaweiCommands.ancStatus())
        sendAsync(HuaweiCommands.eqGet())
        sendAsync(HuaweiCommands.lowLatencyGet())
        sendAsync(HuaweiCommands.inEarStatus())
        sendAsync(HuaweiCommands.doubleTapGet())
        sendAsync(HuaweiCommands.holdGet())
        sendAsync(HuaweiCommands.swipeGet())
        sendAsync(HuaweiCommands.tripleTapGet())
        sendAsync(HuaweiCommands.dualConnectGet())
    }

    // ---- 华为 MBB 发送 ----
    private fun sendAsync(cmd: MbbCommand) {
        if (!realMode || isAirPodsMode() || !huaweiTransport.connected) return
        scope.launch {
            val bytes = MbbSerializer.serialize(cmd)
            val r = huaweiTransport.send(bytes)
            if (r.isFailure) toast("发送失败：${r.exceptionOrNull()?.message ?: "连接异常"}")
        }
    }

    // ---- AirPods AACP 发送 ----
    private fun sendAacp(bytes: ByteArray) {
        if (!realMode || !isAirPodsMode() || !airPodsTransport.connected) return
        scope.launch {
            val r = airPodsTransport.send(bytes)
            if (r.isFailure) toast("发送失败：${r.exceptionOrNull()?.message ?: "连接异常"}")
        }
    }

    private fun handleAacpPacket(bytes: ByteArray) {
        when {
            AacpProtocol.isBattery(bytes) -> AacpProtocol.batteryFrom(bytes)?.let { b ->
                _state.update { it.copy(battery = b) }
            }
            AacpProtocol.isAncStatus(bytes) -> AacpProtocol.ancFrom(bytes)?.let { mode ->
                _state.update { it.copy(ancMode = mode) }
            }
            AacpProtocol.isInEar(bytes) -> AacpProtocol.inEarFrom(bytes)?.let { (l, r) ->
                _state.update { it.copy(inEarDetection = l || r) }
            }
        }
    }

    private fun handleFrame(cmd: MbbCommand) {
        when {
            HuaweiParser.isBatteryFrame(cmd) -> HuaweiParser.battery(cmd)?.let { b ->
                _state.update {
                    it.copy(battery = BatteryInfo(
                        left = b.left, right = b.right, case = b.case,
                        charging = b.leftCharging || b.rightCharging || b.caseCharging
                    ))
                }
            }
            HuaweiParser.isDeviceInfoFrame(cmd) -> {
                val patch = HuaweiParser.deviceInfo(cmd)
                _state.update { st ->
                    st.copy(firmware = patch.firmware ?: st.firmware, model = patch.model ?: st.model)
                }
            }
            HuaweiParser.isAncStatus(cmd) -> HuaweiParser.anc(cmd)?.let { a ->
                _state.update { it.copy(ancMode = a.mode, ancLevel = a.level) }
            }
            HuaweiParser.isEq(cmd) -> HuaweiParser.eq(cmd)?.let { eq ->
                _state.update { it.copy(eqPreset = eq) }
            }
            HuaweiParser.isLowLatency(cmd) -> HuaweiParser.lowLatency(cmd)?.let { on ->
                _state.update { it.copy(gameMode = on) }
            }
            HuaweiParser.isInEar(cmd) -> HuaweiParser.inEar(cmd)?.let { (left, right) ->
                _state.update { it.copy(inEarDetection = (left ?: false) || (right ?: false)) }
            }
            HuaweiParser.isDoubleTap(cmd) -> HuaweiParser.gesture(cmd)?.let { (left, right) ->
                updateGesturePair(GestureType.Double, left, right)
            }
            cmd.serviceId == 43 && cmd.commandId == 107 -> HuaweiParser.gesture(cmd)?.let { (left, right) ->
                updateGesturePair(GestureType.Triple, left, right)
            }
            HuaweiParser.isHold(cmd) -> HuaweiParser.gesture(cmd)?.let { (left, _) ->
                _state.update { st ->
                    val g = st.gestures.toMutableMap()
                    val l = (g[EarSide.Left] ?: emptyMap()).toMutableMap()
                    val r = (g[EarSide.Right] ?: emptyMap()).toMutableMap()
                    l[GestureType.Long] = left; r[GestureType.Long] = left
                    g[EarSide.Left] = l; g[EarSide.Right] = r
                    st.copy(gestures = g)
                }
            }
            HuaweiParser.isSwipe(cmd) -> { /* 滑动手势保留 */ }
            HuaweiParser.isDualConnect(cmd) -> {
                cmd.args[1]?.firstOrNull()?.let {
                    _state.update { st -> st.copy(dualConnection = (it.toInt() and 0xFF) == 1) }
                }
            }
        }
    }

    private fun updateGesturePair(type: GestureType, left: GestureAction, right: GestureAction) {
        _state.update { st ->
            val g = st.gestures.toMutableMap()
            val l = (g[EarSide.Left] ?: emptyMap()).toMutableMap()
            val r = (g[EarSide.Right] ?: emptyMap()).toMutableMap()
            l[type] = left; r[type] = right
            g[EarSide.Left] = l; g[EarSide.Right] = r
            st.copy(gestures = g)
        }
    }

    // ---------------------------------------------------------------- 控制操作

    fun setAncMode(mode: AncMode) {
        if (!_state.value.connected) { toast("请先连接耳机"); return }
        if (!_state.value.capabilities.anc) { toast("耳夹式耳机不支持主动降噪"); return }
        if (realMode) {
            if (isAirPodsMode()) {
                val wire = when (mode) {
                    AncMode.Off -> 1
                    AncMode.NoiseCancellation -> 2
                    AncMode.Transparency -> 3
                    AncMode.Adaptive -> 4
                }
                sendAacp(AacpProtocol.setAnc(wire))
            } else {
                sendAsync(HuaweiCommands.ancSet(HuaweiCodec.modeToWire(mode), HuaweiCodec.levelToWire(_state.value.ancLevel)))
            }
        }
        _state.update { it.copy(ancMode = mode) }
        toast("已切换为${mode.label}")
    }

    fun setAncLevel(level: AncLevel) {
        if (!_state.value.connected) { toast("请先连接耳机"); return }
        if (!_state.value.capabilities.anc) { toast("耳夹式耳机不支持主动降噪"); return }
        if (isAirPodsMode()) {
            toast("AirPods 无独立降噪等级，请在系统或自适应中调节")
            return
        }
        if (realMode) {
            sendAsync(HuaweiCommands.ancSet(HuaweiCodec.modeToWire(_state.value.ancMode), HuaweiCodec.levelToWire(level)))
        }
        _state.update { it.copy(ancLevel = level) }
        toast("降噪等级：${level.label}")
    }

    fun setEq(preset: EqPreset) {
        if (!_state.value.connected) { toast("请先连接耳机"); return }
        if (preset !in _state.value.capabilities.supportedEq) {
            toast("该音效不适用于当前耳机")
            return
        }
        if (realMode && !isAirPodsMode()) sendAsync(HuaweiCommands.eqSet(HuaweiCodec.eqToWire(preset)))
        _state.update { it.copy(eqPreset = preset) }
        toast("音效：${preset.label}")
    }

    fun setGameMode(enabled: Boolean) {
        if (realMode && !isAirPodsMode()) sendAsync(HuaweiCommands.lowLatencySet(enabled))
        _state.update { it.copy(gameMode = enabled) }
        toast(if (enabled) "游戏模式已开启" else "游戏模式已关闭")
    }

    fun setDualConnection(enabled: Boolean) {
        if (realMode && !isAirPodsMode()) sendAsync(HuaweiCommands.dualConnectSet(enabled))
        _state.update { it.copy(dualConnection = enabled) }
        toast(if (enabled) "已开启双设备连接" else "已关闭双设备连接")
    }

    fun setInEarDetection(enabled: Boolean) {
        _state.update { it.copy(inEarDetection = enabled) }
        toast(if (enabled) "已开启${if (isAirPodsMode()) "佩戴" else "入耳"}检测" else "已关闭检测")
    }

    fun setGesture(side: EarSide, type: GestureType, action: GestureAction) {
        if (isAirPodsMode()) {
            toast("AirPods 手势请在系统蓝牙设置中配置")
            return
        }
        if (realMode) {
            when (type) {
                GestureType.Double -> {
                    val newCode = HuaweiCodec.actionToWire(action)
                    val left = HuaweiCodec.actionToWire(_state.value.gesture(EarSide.Left, GestureType.Double)) ?: 255
                    val right = HuaweiCodec.actionToWire(_state.value.gesture(EarSide.Right, GestureType.Double)) ?: 255
                    if (newCode != null) {
                        val (l, r) = if (side == EarSide.Left) newCode to right else left to newCode
                        sendAsync(HuaweiCommands.doubleTapSet(l, r))
                    }
                }
                GestureType.Long -> {
                    HuaweiCodec.actionToWire(action)?.let { sendAsync(HuaweiCommands.holdSet(it)) }
                }
                GestureType.Triple -> {
                    val newCode = HuaweiCodec.actionToWire(action, triple = true)
                    val left = HuaweiCodec.actionToWire(_state.value.gesture(EarSide.Left, GestureType.Triple), triple = true) ?: 255
                    val right = HuaweiCodec.actionToWire(_state.value.gesture(EarSide.Right, GestureType.Triple), triple = true) ?: 255
                    if (newCode != null) {
                        val (l, r) = if (side == EarSide.Left) newCode to right else left to newCode
                        sendAsync(HuaweiCommands.tripleTapSet(l, r))
                    }
                }
            }
        }
        _state.update { st ->
            val g = st.gestures.toMutableMap()
            val sideMap = (g[side] ?: emptyMap()).toMutableMap()
            sideMap[type] = action
            g[side] = sideMap
            st.copy(gestures = g)
        }
        toast("已保存：${side.label}${type.label} → ${action.label}")
    }

    fun toggleFindBuds() {
        if (!_state.value.connected) { toast("请先连接耳机"); return }
        val ringing = !_state.value.ringing
        _state.update { it.copy(ringing = ringing) }
        toast(if (ringing) "演示：耳机应播放提示音（协议无标准响铃命令）" else "已停止响铃")
    }

    fun factoryReset() {
        _state.update { st ->
            st.copy(
                ancMode = AncMode.Off,
                ancLevel = AncLevel.Light,
                eqPreset = EqPreset.Default,
                gestures = if (st.isClip) clipGestures() else defaultGestures(),
                gameMode = false
            )
        }
        toast("已恢复默认设置（界面状态）")
    }
}
