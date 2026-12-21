package com.huawei.budscontroller.protocol

import com.huawei.budscontroller.data.AncLevel
import com.huawei.budscontroller.data.AncMode
import com.huawei.budscontroller.data.EqPreset
import com.huawei.budscontroller.data.GestureAction

/**
 * 华为 FreeBuds MBB 协议核心
 *
 * 移植自开源项目 OpenBuds (github.com/ket0x4/openbuds) 的 MBB 协议实现，
 * 该协议经社区真机抓包验证；OpenBuds 采用 GPL-3.0，此处仅作协议格式参考。
 *
 * MBB 帧格式（经典蓝牙 RFCOMM/SPP 承载）：
 *   5A 00 [length] 00 [service] [command] [tag, len, value ...] [CRC16-XMODEM 高][低]
 * length = payloadLen + 3（其中 payloadLen 为 tag/len/value 段总长）
 */

// ---------- CRC16/XMODEM ----------
object Crc16Xmodem {
    fun calculate(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): Int {
        var crc = 0x0000
        val end = offset + length
        for (i in offset until end) {
            val byte = bytes[i].toInt() and 0xFF
            crc = crc xor (byte shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) (crc shl 1) xor 0x1021 else crc shl 1
                crc = crc and 0xFFFF
            }
        }
        return crc and 0xFFFF
    }

    fun verify(bytes: ByteArray): Boolean {
        if (bytes.size < 2) return false
        val dataLen = bytes.size - 2
        val expected = calculate(bytes, 0, dataLen)
        val actual = ((bytes[dataLen].toInt() and 0xFF) shl 8) or (bytes[dataLen + 1].toInt() and 0xFF)
        return expected == actual
    }
}

// ---------- 命令模型 ----------
data class MbbCommand(
    val serviceId: Int,
    val commandId: Int,
    val args: Map<Int, ByteArray> = emptyMap()
) {
    fun hex(): String = buildString {
        append("svc=").append(serviceId).append(" cmd=").append(commandId)
        args.entries.sortedBy { it.key }.forEach { (k, v) ->
            append(" [").append(k).append("]=")
            append(v.joinToString("") { "%02X".format(it) })
        }
    }
}

// ---------- 序列化 ----------
object MbbSerializer {
    fun serialize(cmd: MbbCommand): ByteArray {
        var dataSize = 0
        for ((_, value) in cmd.args) dataSize += 2 + value.size

        val dataBytes = ByteArray(dataSize)
        var offset = 0
        for ((tag, value) in cmd.args) {
            dataBytes[offset++] = tag.toByte()
            dataBytes[offset++] = value.size.toByte()
            value.copyInto(dataBytes, destinationOffset = offset)
            offset += value.size
        }

        val lengthByte = dataSize + 3 // dataSize + 2(CRC) + 1
        require(lengthByte <= 255) { "Payload too large for MBB protocol" }

        val headerSize = 6
        val totalWithoutCrc = headerSize + dataSize
        val packet = ByteArray(totalWithoutCrc + 2)
        packet[0] = 0x5A.toByte()
        packet[1] = 0x00.toByte()
        packet[2] = lengthByte.toByte()
        packet[3] = 0x00.toByte()
        packet[4] = cmd.serviceId.toByte()
        packet[5] = cmd.commandId.toByte()
        dataBytes.copyInto(packet, destinationOffset = headerSize)

        val crc = Crc16Xmodem.calculate(packet, 0, totalWithoutCrc)
        packet[totalWithoutCrc] = ((crc shr 8) and 0xFF).toByte()
        packet[totalWithoutCrc + 1] = (crc and 0xFF).toByte()
        return packet
    }
}

// ---------- 解析 ----------
object MbbParser {
    fun parse(packet: ByteArray): MbbCommand {
        require(packet.size >= 8) { "Packet too short: size=${packet.size}" }
        require(packet[0] == 0x5A.toByte() && packet[1] == 0x00.toByte()) { "Invalid magic bytes" }
        val lengthByte = packet[2].toInt() and 0xFF
        val expectedTotal = lengthByte + 5
        require(packet.size == expectedTotal) { "Length mismatch: got ${packet.size}, expected $expectedTotal" }
        require(Crc16Xmodem.verify(packet)) { "CRC16 checksum failed" }

        val serviceId = packet[4].toInt() and 0xFF
        val commandId = packet[5].toInt() and 0xFF
        val dataEnd = packet.size - 2
        var offset = 6
        val args = mutableMapOf<Int, ByteArray>()
        while (offset + 1 < dataEnd) {
            val tag = packet[offset].toInt() and 0xFF
            val len = packet[offset + 1].toInt() and 0xFF
            offset += 2
            if (offset + len <= dataEnd) {
                args[tag] = packet.copyOfRange(offset, offset + len)
                offset += len
            } else break
        }
        return MbbCommand(serviceId, commandId, args)
    }
}

// ---------- 帧累积器（从任意字节流还原帧） ----------
class MbbFrameAccumulator(private val onInvalid: ((Throwable) -> Unit)? = null) {
    private val buffer = ByteArray(4096)
    private var bufferSize = 0

    fun push(incoming: ByteArray): List<MbbCommand> {
        val commands = mutableListOf<MbbCommand>()
        if (incoming.size >= buffer.size) {
            incoming.copyInto(buffer, destinationOffset = 0, startIndex = incoming.size - buffer.size)
            bufferSize = buffer.size
        } else {
            if (bufferSize + incoming.size > buffer.size) bufferSize = 0
            incoming.copyInto(buffer, destinationOffset = bufferSize)
            bufferSize += incoming.size
        }
        while (bufferSize >= 8) {
            var start = -1
            for (i in 0 until bufferSize - 1) {
                if (buffer[i] == 0x5A.toByte() && buffer[i + 1] == 0x00.toByte()) { start = i; break }
            }
            if (start == -1) { bufferSize = 0; break }
            if (start > 0) {
                buffer.copyInto(buffer, destinationOffset = 0, startIndex = start, endIndex = bufferSize)
                bufferSize -= start
            }
            if (bufferSize < 8) break
            val lengthByte = buffer[2].toInt() and 0xFF
            val packetLen = lengthByte + 5
            if (bufferSize < packetLen) break
            val packetBytes = buffer.copyOfRange(0, packetLen)
            buffer.copyInto(buffer, destinationOffset = 0, startIndex = packetLen, endIndex = bufferSize)
            bufferSize -= packetLen
            try { commands.add(MbbParser.parse(packetBytes)) } catch (e: Exception) { onInvalid?.invoke(e) }
        }
        return commands
    }

    fun clear() { bufferSize = 0 }
}

// ---------- 华为命令常量 ----------
private object H {
    const val SERVICE_BATTERY = 1
    const val CMD_BATTERY_QUERY = 8
    const val CMD_BATTERY_EVENT = 39
    const val SERVICE_DEVICE_INFO = 1
    const val CMD_DEVICE_INFO = 1
    const val CMD_DEVICE_INFO_EXT = 7
    const val SERVICE_SETTINGS = 43 // 0x2b
    const val CMD_IN_EAR = 3
    const val CMD_ANC_SET = 4
    const val CMD_ANC_STATUS = 42
    const val CMD_AUTO_PAUSE_SET = 16
    const val CMD_AUTO_PAUSE_GET = 17
    const val CMD_HOLD_SET = 28
    const val CMD_HOLD_GET = 29
    const val CMD_DOUBLE_TAP_SET = 26
    const val CMD_DOUBLE_TAP_GET = 27
    const val CMD_SWIPE_SET = 30
    const val CMD_SWIPE_GET = 31
    const val CMD_EQ_SET = 73
    const val CMD_EQ_GET = 74
    const val CMD_TRIPLE_TAP_SET = 106
    const val CMD_TRIPLE_TAP_GET = 107
    const val CMD_LOW_LATENCY = 108
    const val CMD_DUAL_CONNECT_ENABLED_SET = 46
    const val CMD_DUAL_CONNECT_ENABLED_GET = 47
    const val CMD_DUAL_CONNECT_ENUMERATE = 49
}

// ---------- 命令构造 ----------
object HuaweiCommands {
    private fun s(cmd: Int, args: Map<Int, ByteArray> = emptyMap()) = MbbCommand(H.SERVICE_SETTINGS, cmd, args)
    private fun flag(on: Boolean) = byteArrayOf(if (on) 1 else 0)

    fun batteryQuery() = MbbCommand(H.SERVICE_BATTERY, H.CMD_BATTERY_QUERY)
    fun deviceInfoRequest() = MbbCommand(
        H.SERVICE_DEVICE_INFO, H.CMD_DEVICE_INFO_EXT, (1..24).associateWith { byteArrayOf() }
    )
    fun ancStatus() = s(H.CMD_ANC_STATUS)
    fun inEarStatus() = s(H.CMD_IN_EAR)
    fun eqGet() = s(H.CMD_EQ_GET)
    fun lowLatencyGet() = s(H.CMD_LOW_LATENCY, mapOf(2 to byteArrayOf()))
    fun doubleTapGet() = s(H.CMD_DOUBLE_TAP_GET)
    fun holdGet() = s(H.CMD_HOLD_GET)
    fun swipeGet() = s(H.CMD_SWIPE_GET)
    fun tripleTapGet() = s(H.CMD_TRIPLE_TAP_GET)
    fun dualConnectGet() = s(H.CMD_DUAL_CONNECT_ENABLED_GET, mapOf(1 to byteArrayOf()))

    /** mode: 0关/1降噪/2通透；level: 0轻度/1中等/2深度/3智能 */
    fun ancSet(mode: Int, level: Int, legacy: Boolean = false): MbbCommand =
        if (legacy) MbbCommand(H.SERVICE_SETTINGS, H.CMD_ANC_SET, mapOf(1 to byteArrayOf(mode.toByte(), level.toByte())))
        else s(H.CMD_ANC_SET, mapOf(1 to byteArrayOf(mode.toByte(), level.toByte())))

    fun eqSet(code: Int) = s(H.CMD_EQ_SET, mapOf(1 to byteArrayOf(code.toByte())))
    fun lowLatencySet(on: Boolean) = s(H.CMD_LOW_LATENCY, mapOf(1 to flag(on)))
    fun autoPauseSet(on: Boolean) = s(H.CMD_AUTO_PAUSE_SET, mapOf(1 to flag(on)))
    fun doubleTapSet(left: Int, right: Int) = s(H.CMD_DOUBLE_TAP_SET, mapOf(1 to byteArrayOf(left.toByte()), 2 to byteArrayOf(right.toByte())))
    fun tripleTapSet(left: Int, right: Int) = s(H.CMD_TRIPLE_TAP_SET, mapOf(1 to byteArrayOf(left.toByte()), 2 to byteArrayOf(right.toByte())))
    fun holdSet(code: Int) = s(H.CMD_HOLD_SET, mapOf(1 to byteArrayOf(code.toByte())))
    fun swipeSet(code: Int) = s(H.CMD_SWIPE_SET, mapOf(1 to byteArrayOf(code.toByte())))
    fun dualConnectSet(on: Boolean) = s(H.CMD_DUAL_CONNECT_ENABLED_SET, mapOf(1 to flag(on)))
}

// ---------- 编解码：与本项目枚举互转 ----------
object HuaweiCodec {
    fun modeToWire(m: AncMode) = when (m) {
        AncMode.Off -> 0
        AncMode.NoiseCancellation -> 1
        AncMode.Transparency -> 2
        AncMode.Adaptive -> 1 // 华为无自适应档，回退到降噪
    }
    fun modeFromWire(c: Int) = when (c) {
        1 -> AncMode.NoiseCancellation
        2 -> AncMode.Transparency
        else -> AncMode.Off
    }

    fun levelToWire(l: AncLevel) = when (l) {
        AncLevel.Light -> 0
        AncLevel.Medium -> 1
        AncLevel.Deep -> 2
        AncLevel.Smart -> 3
    }
    fun levelFromWire(c: Int) = when (c) {
        1 -> AncLevel.Medium
        2 -> AncLevel.Deep
        3 -> AncLevel.Smart
        else -> AncLevel.Light
    }

    fun eqToWire(p: EqPreset) = when (p) {
        EqPreset.Default -> 1
        EqPreset.Bass -> 2
        EqPreset.Treble -> 3
        EqPreset.Vocal -> 9
        else -> 1 // Pop/Rock/Jazz/Classical：该协议未提供，回退默认
    }
    fun eqFromWire(c: Int) = when (c) {
        2 -> EqPreset.Bass
        3 -> EqPreset.Treble
        9 -> EqPreset.Vocal
        else -> EqPreset.Default
    }

    // 手势动作线码（与手势类型相关，部分组合固件无法表达）
    private const val NONE = 255
    private const val VOICE = 0
    private const val PLAY_PAUSE = 1
    private const val NEXT = 2
    private const val PREV = 7
    private const val CYCLE_ANC = 10

    fun actionToWire(action: GestureAction, triple: Boolean = false): Int? = when (action) {
        GestureAction.PlayPause -> if (triple) null else PLAY_PAUSE
        GestureAction.Next -> NEXT
        GestureAction.Prev -> PREV
        GestureAction.Assistant -> if (triple) null else VOICE
        GestureAction.ToggleAnc -> if (triple) null else CYCLE_ANC
        GestureAction.None -> NONE
        GestureAction.VolumeUp, GestureAction.VolumeDown -> null
    }
    fun actionFromWire(code: Int): GestureAction = when (code) {
        PLAY_PAUSE -> GestureAction.PlayPause
        NEXT -> GestureAction.Next
        PREV -> GestureAction.Prev
        CYCLE_ANC -> GestureAction.ToggleAnc
        VOICE -> GestureAction.Assistant
        else -> GestureAction.None
    }
}

// ---------- 响应解析 ----------
object HuaweiParser {
    data class Battery(val left: Int?, val right: Int?, val case: Int?,
                       val leftCharging: Boolean, val rightCharging: Boolean, val caseCharging: Boolean)
    data class Anc(val mode: AncMode, val level: AncLevel)
    data class DevicePatch(val firmware: String?, val model: String?, val serial: String?)

    fun battery(cmd: MbbCommand): Battery? {
        val levels = cmd.args[2] ?: return null
        val statuses = cmd.args[3] ?: return null
        if (levels.size < 3 || statuses.size < 3) return null
        fun pct(i: Int) = (levels[i].toInt() and 0xFF).let { if (it == 0) null else it }
        return Battery(
            pct(0), pct(1), pct(2),
            statuses[0].toInt() == 1, statuses[1].toInt() == 1, statuses[2].toInt() == 1
        )
    }

    fun anc(cmd: MbbCommand): Anc? {
        val arg = cmd.args[1] ?: return null
        if (arg.size < 2) return null
        val level = arg[0].toInt() and 0xFF
        val mode = arg[1].toInt() and 0xFF
        return Anc(HuaweiCodec.modeFromWire(mode), HuaweiCodec.levelFromWire(level))
    }

    fun deviceInfo(cmd: MbbCommand): DevicePatch {
        fun text(tag: Int) = cmd.args[tag]?.decodeToString()?.trimEnd('\u0000')?.takeIf { it.isNotBlank() }
        return DevicePatch(firmware = text(7), model = text(15) ?: text(10), serial = text(9))
    }

    fun eq(cmd: MbbCommand): EqPreset? =
        (cmd.args[2] ?: cmd.args[1])?.firstOrNull()?.let { HuaweiCodec.eqFromWire(it.toInt() and 0xFF) }

    fun lowLatency(cmd: MbbCommand): Boolean? =
        cmd.args[2]?.firstOrNull()?.let { (it.toInt() and 0xFF) == 1 }

    fun inEar(cmd: MbbCommand): Pair<Boolean?, Boolean?>? {
        if (cmd.args[8] == null && cmd.args[9] == null) return null
        return Pair(
            cmd.args[8]?.firstOrNull()?.let { (it.toInt() and 0xFF) == 1 },
            cmd.args[9]?.firstOrNull()?.let { (it.toInt() and 0xFF) == 1 }
        )
    }

    fun gesture(cmd: MbbCommand, triple: Boolean = false): Pair<GestureAction, GestureAction>? {
        val l = cmd.args[1]?.firstOrNull()?.toInt()?.and(0xFF) ?: return null
        val r = cmd.args[2]?.firstOrNull()?.toInt()?.and(0xFF) ?: return null
        return Pair(HuaweiCodec.actionFromWire(l), HuaweiCodec.actionFromWire(r))
    }

    fun isBatteryFrame(cmd: MbbCommand) =
        cmd.serviceId == H.SERVICE_BATTERY && (cmd.commandId == H.CMD_BATTERY_EVENT || cmd.commandId == H.CMD_BATTERY_QUERY)
    fun isDeviceInfoFrame(cmd: MbbCommand) =
        cmd.serviceId == H.SERVICE_DEVICE_INFO && (cmd.commandId == H.CMD_DEVICE_INFO_EXT || cmd.commandId == H.CMD_DEVICE_INFO)

    fun isAncStatus(cmd: MbbCommand) = cmd.serviceId == H.SERVICE_SETTINGS && cmd.commandId == H.CMD_ANC_STATUS
    fun isEq(cmd: MbbCommand) = cmd.serviceId == H.SERVICE_SETTINGS && cmd.commandId == H.CMD_EQ_GET
    fun isLowLatency(cmd: MbbCommand) = cmd.serviceId == H.SERVICE_SETTINGS && cmd.commandId == H.CMD_LOW_LATENCY
    fun isInEar(cmd: MbbCommand) = cmd.serviceId == H.SERVICE_SETTINGS && cmd.commandId == H.CMD_IN_EAR
    fun isDoubleTap(cmd: MbbCommand) = cmd.serviceId == H.SERVICE_SETTINGS && cmd.commandId == H.CMD_DOUBLE_TAP_GET
    fun isHold(cmd: MbbCommand) = cmd.serviceId == H.SERVICE_SETTINGS && cmd.commandId == H.CMD_HOLD_GET
    fun isSwipe(cmd: MbbCommand) = cmd.serviceId == H.SERVICE_SETTINGS && cmd.commandId == H.CMD_SWIPE_GET
    fun isDualConnect(cmd: MbbCommand) = cmd.serviceId == H.SERVICE_SETTINGS && cmd.commandId == H.CMD_DUAL_CONNECT_ENABLED_GET
}
