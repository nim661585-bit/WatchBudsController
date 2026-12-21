package com.huawei.budscontroller.data

/**
 * 手表耳机控制器 - 数据模型
 * 支持入耳式 FreeBuds 系列与耳夹开放式 FreeClip 系列。
 */

enum class ConnectionState { Disconnected, Connecting, Connected }

/** 耳机品牌：决定使用哪套蓝牙协议栈 */
enum class Brand(val label: String) {
    Huawei("华为"),
    AirPods("Apple AirPods")
}

/** 产品形态：入耳式 / 耳夹开放式 */
enum class ProductType(val label: String) {
    Earbuds("入耳式"),
    Clip("耳夹开放式")
}

enum class AncMode(val label: String) {
    Off("关闭"),
    Transparency("通透"),
    NoiseCancellation("降噪"),
    Adaptive("自适应")
}

enum class AncLevel(val label: String) {
    Light("轻度"),
    Medium("中等"),
    Deep("深度"),
    Smart("智能")
}

enum class EqPreset(val label: String) {
    Default("默认"),
    Pop("流行"),
    Rock("摇滚"),
    Jazz("爵士"),
    Classical("古典"),
    Vocal("人声"),
    Bass("低音增强"),
    Treble("高音增强")
}

enum class EarSide(val label: String) {
    Left("左耳"),
    Right("右耳")
}

enum class GestureType(val label: String) {
    Double("双击"),
    Triple("三击"),
    Long("长按")
}

enum class GestureAction(val label: String) {
    None("无操作"),
    PlayPause("播放/暂停"),
    Next("下一首"),
    Prev("上一首"),
    VolumeUp("音量 +"),
    VolumeDown("音量 −"),
    ToggleAnc("切换降噪"),
    Assistant("语音助手")
}

data class BatteryInfo(
    val left: Int? = null,
    val right: Int? = null,
    val case: Int? = null,
    val charging: Boolean = false
)

/**
 * 设备能力集。耳夹式与入耳式的关键差异都在这里表达，
 * UI 只需读取 capabilities 即可正确显示/隐藏功能。
 */
data class DeviceCapabilities(
    val productType: ProductType = ProductType.Earbuds,
    val anc: Boolean = true,
    val eq: Boolean = true,
    val gestures: Boolean = true,
    val gameMode: Boolean = true,
    val inEarDetection: Boolean = true,
    val dualConnection: Boolean = true,
    val findBuds: Boolean = true,
    val supportedEq: List<EqPreset> = EqPreset.entries.toList()
) {
    val isClip: Boolean get() = productType == ProductType.Clip
}

/** 耳夹开放式（FreeClip）能力：无主动降噪，EQ 仅 4 档 */
fun clipCapabilities() = DeviceCapabilities(
    productType = ProductType.Clip,
    anc = false,
    eq = true,
    gestures = true,
    gameMode = true,
    inEarDetection = true,
    dualConnection = true,
    findBuds = true,
    supportedEq = listOf(EqPreset.Default, EqPreset.Bass, EqPreset.Treble, EqPreset.Vocal)
)

/** 入耳式默认能力 */
fun earbudsCapabilities() = DeviceCapabilities()

/** AirPods 能力：有 ANC（含自适应通透），EQ 走设备端，手势为柄按压 */
fun airPodsCapabilities() = DeviceCapabilities(
    productType = ProductType.Earbuds,
    anc = true,
    eq = false,
    gestures = true,
    gameMode = false,
    inEarDetection = true,
    dualConnection = true,
    findBuds = false,
    supportedEq = emptyList()
)

/** 华为耳机型号资料 */
data class BudsModelInfo(
    val name: String,
    val model: String,
    val firmware: String,
    val productType: ProductType = ProductType.Earbuds
)

val HUAWEI_MODELS = listOf(
    BudsModelInfo("HUAWEI FreeBuds Pro 3", "FreeBuds Pro 3", "4.1.0.216"),
    BudsModelInfo("HUAWEI FreeBuds 5", "FreeBuds 5", "3.2.0.158"),
    BudsModelInfo("HUAWEI FreeBuds 6i", "FreeBuds 6i", "2.1.0.126"),
    BudsModelInfo("HUAWEI FreeBuds 5i", "FreeBuds 5i", "2.0.4.108"),
    BudsModelInfo("HUAWEI FreeBuds 4i", "FreeBuds 4i", "2.1.0.186")
)

val CLIP_MODELS = listOf(
    BudsModelInfo("HUAWEI FreeClip", "FreeClip", "3.0.0.186", ProductType.Clip),
    BudsModelInfo("HUAWEI FreeClip 2", "FreeClip 2", "4.1.0.320", ProductType.Clip)
)

/** 根据设备名判断产品类型 */
fun isClipName(name: String): Boolean = name.contains("FreeClip", ignoreCase = true)

data class BudsState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val brand: Brand = Brand.Huawei,
    val name: String = "",
    val model: String = "",
    val firmware: String = "",
    val address: String = "",
    val battery: BatteryInfo = BatteryInfo(),
    val ancMode: AncMode = AncMode.Off,
    val ancLevel: AncLevel = AncLevel.Smart,
    val eqPreset: EqPreset = EqPreset.Default,
    val gestures: Map<EarSide, Map<GestureType, GestureAction>> = defaultGestures(),
    val gameMode: Boolean = false,
    val dualConnection: Boolean = true,
    val inEarDetection: Boolean = true,
    val capabilities: DeviceCapabilities = DeviceCapabilities(),
    val demo: Boolean = true,
    val ringing: Boolean = false
) {
    val connected: Boolean get() = connection == ConnectionState.Connected
    val isClip: Boolean get() = capabilities.isClip

    fun gesture(side: EarSide, type: GestureType): GestureAction =
        gestures[side]?.get(type) ?: GestureAction.None
}

fun defaultGestures(): Map<EarSide, Map<GestureType, GestureAction>> = mapOf(
    EarSide.Left to mapOf(
        GestureType.Double to GestureAction.PlayPause,
        GestureType.Triple to GestureAction.Prev,
        GestureType.Long to GestureAction.ToggleAnc
    ),
    EarSide.Right to mapOf(
        GestureType.Double to GestureAction.PlayPause,
        GestureType.Triple to GestureAction.Next,
        GestureType.Long to GestureAction.Assistant
    )
)

/** 耳夹式默认手势：无降噪切换，长按改语音助手 */
fun clipGestures(): Map<EarSide, Map<GestureType, GestureAction>> = mapOf(
    EarSide.Left to mapOf(
        GestureType.Double to GestureAction.PlayPause,
        GestureType.Triple to GestureAction.Prev,
        GestureType.Long to GestureAction.Assistant
    ),
    EarSide.Right to mapOf(
        GestureType.Double to GestureAction.PlayPause,
        GestureType.Triple to GestureAction.Next,
        GestureType.Long to GestureAction.Assistant
    )
)

data class ScannedDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val isHuawei: Boolean = true,
    val isClip: Boolean = false,
    val brand: Brand = Brand.Huawei
)
