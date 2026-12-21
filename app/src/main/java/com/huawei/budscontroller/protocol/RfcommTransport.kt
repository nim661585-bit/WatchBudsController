package com.huawei.budscontroller.protocol

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/**
 * 经典蓝牙 RFCOMM/SPP 传输层。
 *
 * 华为 FreeBuds 的 MBB 控制协议运行在 RFCOMM 之上，需要耳机先与设备完成系统蓝牙配对。
 * 连接优先用标准 SPP UUID，失败后用反射调用 channel 16（部分固件私有端口）。
 */
class RfcommTransport(private val context: Context) {

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
        private const val RFCOMM_CHANNEL = 16
    }

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    val incoming: Flow<ByteArray> = _incoming.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var socket: BluetoothSocket? = null
    private var writer: java.io.OutputStream? = null
    private var readerJob: kotlinx.coroutines.Job? = null

    @Volatile
    var connected: Boolean = false
        private set

    /** 断线回调（读取线程结束或被关闭时触发） */
    var onDisconnected: ((String) -> Unit)? = null

    private fun adapter(): BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: BluetoothAdapter.getDefaultAdapter()

    /** 已配对的华为耳机设备（入耳式 FreeBuds + 耳夹式 FreeClip），RFCOMM 只能连已配对设备 */
    @SuppressLint("MissingPermission")
    fun bondedHuaweiDevices(): List<BluetoothDevice> {
        val bonded = try { adapter()?.bondedDevices } catch (e: SecurityException) { null } ?: return emptyList()
        return bonded.filter { n ->
            val name = n.name ?: ""
            name.contains("FreeBuds", ignoreCase = true) || name.contains("FreeClip", ignoreCase = true)
        }
    }

    /**
     * 主动发现附近设备（需 BLUETOOTH_SCAN 权限）。回调式 Flow，扫描 5 秒后自动停止。
     */
    @SuppressLint("MissingPermission")
    fun discoverDevices(): Flow<ScopedDevice> = callbackFlow {
        val bt = adapter()
        if (bt == null) { close(); return@callbackFlow }
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: android.content.Intent) {
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                        if (device != null) {
                            trySend(ScopedDevice(device.name ?: "未知设备", device.address ?: "", rssi, device))
                        }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> { close() }
                }
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        context.registerReceiver(receiver, filter)
        try { if (bt.isDiscovering) bt.cancelDiscovery(); bt.startDiscovery() } catch (e: SecurityException) { close() }
        awaitClose {
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
            try { if (bt.isDiscovering) bt.cancelDiscovery() } catch (_: Exception) {}
        }
    }

    data class ScopedDevice(val name: String, val address: String, val rssi: Int, val device: BluetoothDevice)

    /** 按蓝牙地址连接（挂起） */
    @SuppressLint("MissingPermission")
    suspend fun connectAddress(address: String): Result<Unit> {
        val device = try { adapter()?.getRemoteDevice(address) } catch (e: Exception) { null }
            ?: return Result.failure(IOException("无效蓝牙地址"))
        return connect(device)
    }

    /** 连接设备（挂起，在 IO 线程执行） */
    suspend fun connect(device: BluetoothDevice): Result<Unit> = withContext(Dispatchers.IO) {
        disconnectInternal(silent = true)
        val sock = openSocket(device) ?: return@withContext Result.failure(IOException("无法创建 RFCOMM socket"))
        return@withContext try {
            sock.connect()
            socket = sock
            writer = sock.outputStream
            connected = true
            startReader(sock)
            Result.success(Unit)
        } catch (e: IOException) {
            try { sock.close() } catch (_: Exception) {}
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun openSocket(device: BluetoothDevice): BluetoothSocket? {
        runCatching { return device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) }
        runCatching { return device.createRfcommSocketToServiceRecord(SPP_UUID) }
        runCatching {
            val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            return m.invoke(device, RFCOMM_CHANNEL) as? BluetoothSocket
        }
        return null
    }

    private fun startReader(sock: BluetoothSocket) {
        readerJob?.cancel()
        readerJob = scope.launch {
            val buf = ByteArray(4096)
            try {
                val input = sock.inputStream
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    _incoming.tryEmit(buf.copyOf(n))
                }
            } catch (_: IOException) { /* 连接断开 */ } finally {
                connected = false
                onDisconnected?.invoke("耳机连接已断开")
            }
        }
    }

    /** 发送字节（挂起，IO 线程） */
    suspend fun send(data: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        val w = writer ?: return@withContext Result.failure(IOException("未连接"))
        try {
            w.write(data)
            w.flush()
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    fun disconnect() = disconnectInternal(silent = false)

    private fun disconnectInternal(silent: Boolean) {
        readerJob?.cancel()
        readerJob = null
        writer = null
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        connected = false
        if (!silent) onDisconnected?.invoke("已断开连接")
    }
}
