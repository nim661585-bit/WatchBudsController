package com.huawei.budscontroller.airpods

import com.huawei.budscontroller.data.AncMode
import com.huawei.budscontroller.data.BatteryInfo

/**
 * Apple AirPods AACP 协议核心（精简版）。
 *
 * 移植自开源项目 LibrePods (github.com/librepods-org/librepods) 的 AACP 协议实现，
 * 该协议经社区真机抓包逆向验证。LibrePods 采用 GPL-3.0，此处仅作协议格式参考。
 *
 * AACP (Apple Accessory Communication Protocol) 跑在经典蓝牙 L2CAP 之上：
 *   - 控制通道 PSM = 0x1001 (4097)
 *   - 所有包头：04 00 04 00 [opcode 2字节LE] [data]
 *   - 连接后必须先握手，再订阅通知，否则耳机不响应
 *
 * 关键 opcode：
 *   - 0x0F 请求通知 / 0x4D 特性开关 / 0x09 控制命令 / 0x04 电量 / 0x06 入耳检测
 * 控制命令 LISTENING_MODE (identifier 0x0D) 值：01=关 02=降噪 03=通透 04=自适应
 */
object AacpProtocol {
    private val HEADER = byteArrayOf(0x04, 0x00, 0x04, 0x00)

    // ---------- 连接握手三连 ----------
    /** 握手包：连接后第一个必须发送的包 */
    fun handshake(): ByteArray = byteArrayOf(
        0x00, 0x00, 0x04, 0x00,
        0x01, 0x00, 0x02, 0x00,
        0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
    )

    /** 特性开关：解锁对话感知 / 自适应通透等（D7 00...） */
    fun setFeatureFlags(): ByteArray =
        HEADER + byteArrayOf(0x4D, 0x00, 0xD7.toByte(), 0, 0, 0, 0, 0, 0, 0)

    /** 请求通知：订阅电量/入耳/降噪状态等主动上报 */
    fun requestNotifications(): ByteArray =
        HEADER + byteArrayOf(0x0F, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())

    /** 请求近场密钥（BLE 加密广播解密用，可选） */
    fun requestProximityKeys(): ByteArray =
        HEADER + byteArrayOf(0x30, 0x00, 0x05, 0x00)

    // ---------- 控制命令 ----------
    /**
     * 降噪模式切换（LISTENING_MODE = 0x0D）
     * @param value 1=关闭 2=降噪(ANC) 3=通透 4=自适应
     */
    fun setAnc(value: Int): ByteArray = controlCommand(0x0D, byteArrayOf(value.toByte()))

    /** 查询/读取某个控制命令状态 */
    fun getControl(identifier: Int): ByteArray = controlCommand(identifier, byteArrayOf(0x00))

    private fun controlCommand(identifier: Int, data: ByteArray): ByteArray {
        val payload = ByteArray(7)
        payload[0] = 0x09        // CONTROL_COMMAND opcode
        payload[1] = 0x00
        payload[2] = identifier.toByte()
        val n = minOf(data.size, 4)
        data.copyInto(payload, destinationOffset = 3, startIndex = 0, endIndex = n)
        return HEADER + payload
    }

    // ---------- 解析 ----------
    fun opcode(packet: ByteArray): Int =
        if (packet.size >= 5) packet[4].toInt() and 0xFF else -1

    fun isAncStatus(packet: ByteArray): Boolean =
        opcode(packet) == 0x09 && packet.size >= 7 && (packet[6].toInt() and 0xFF) == 0x0D

    /** 从 LISTENING_MODE 控制命令响应中解析当前模式 */
    fun ancFrom(packet: ByteArray): AncMode? {
        if (!isAncStatus(packet)) return null
        val v = packet[7].toInt() and 0xFF
        return when (v) {
            2 -> AncMode.NoiseCancellation
            3 -> AncMode.Transparency
            4 -> AncMode.Transparency // 自适应归入通透显示
            else -> AncMode.Off
        }
    }

    /** 解析 22 字节电量包（04 00 04 00 04 00 ...） */
    fun batteryFrom(packet: ByteArray): BatteryInfo? {
        if (packet.size != 22 || opcode(packet) != 0x04) return null
        fun lvl(idx: Int): Int? = packet[idx].toInt().let { if (it in 0..100) it else null }
        fun charging(idx: Int): Boolean = packet[idx].toInt() == 1
        return BatteryInfo(
            left = lvl(9),
            right = lvl(14),
            case = lvl(19),
            charging = charging(10) || charging(15) || charging(20)
        )
    }

    fun isBattery(packet: ByteArray): Boolean = opcode(packet) == 0x04

    fun isInEar(packet: ByteArray): Boolean = opcode(packet) == 0x06

    /** 入耳检测（opcode 0x06） */
    fun inEarFrom(packet: ByteArray): Pair<Boolean, Boolean>? {
        if (opcode(packet) != 0x06 || packet.size < 8) return null
        // 00=在耳 01=离耳 02=入盒
        val primary = (packet[6].toInt() and 0xFF) == 0x00
        val secondary = (packet[7].toInt() and 0xFF) == 0x00
        return primary to secondary
    }

    fun hex(packet: ByteArray): String = packet.joinToString(" ") { "%02X".format(it) }
}
