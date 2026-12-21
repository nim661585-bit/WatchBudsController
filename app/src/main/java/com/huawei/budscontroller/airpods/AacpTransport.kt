package com.huawei.budscontroller.airpods

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * AirPods L2CAP 传输层。
 *
 * 苹果 AACP 协议跑在经典蓝牙 L2CAP 私有通道 PSM 0x1001(4097) 上，
 * 标准 Android API 没有公开的 createL2capSocket，因此参照 LibrePods 用反射构造
 * BluetoothSocket。连接成功后需要握手三连（handshake → feature flags → notifications）。
 *
 * 兼容性：Android 15 起优先调用公开的 BluetoothDevice.createL2capSocket()；
 * Android 12–14 使用带文件描述符参数的私有构造函数反射创建。部分机型仍可能受
 * 系统蓝牙栈或配对安全策略限制，失败时会返回具体原因。
 */
class AacpTransport(private val context: Context) {

    companion object {
        private const val L2CAP_PSM = 4097
        private val AACP_UUID: ParcelUuid =
            ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a")

        init {
            try {
                System.loadLibrary("bluetooth_socket")
            } catch (_: UnsatisfiedLinkError) {
                // 原生库不可用时仍尝试反射，结果会如实返回
            }
        }
    }

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    val incoming = _incoming.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: BluetoothSocket? = null
    private var writer: java.io.OutputStream? = null
    private var readerJob: kotlinx.coroutines.Job? = null

    @Volatile
    var connected: Boolean = false
        private set

    var onDisconnected: ((String) -> Unit)? = null

    private fun adapter(): BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: BluetoothAdapter.getDefaultAdapter()

    /** 已配对且名称含 AirPods / Beats 的设备 */
    @SuppressLint("MissingPermission")
    fun bondedAirPods(): List<BluetoothDevice> {
        val bonded = try { adapter()?.bondedDevices } catch (e: SecurityException) { null } ?: return emptyList()
        return bonded.filter {
            val n = it.name ?: ""
            n.contains("AirPods", ignoreCase = true) || n.contains("Beats", ignoreCase = true)
        }
    }

    /** 系统层是否已与耳机建立经典蓝牙连接（A2DP / HFP 任一已连接即视为 ACL 已建立） */
    @SuppressLint("MissingPermission")
    private fun isAclConnected(device: BluetoothDevice): Boolean {
        try {
            val m = BluetoothDevice::class.java.getMethod("isConnected")
            m.isAccessible = true
            if (m.invoke(device) == true) return true
        } catch (_: Exception) { /* 取决于系统版本，非必需 */ }
        val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return false
        return try {
            intArrayOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET).any { profile ->
                mgr.getConnectedDevices(profile).any { it.address == device.address }
            }
        } catch (_: Exception) {
            false
        }
    }

    /** 主动请求系统连接该耳机（A2DP 代理的隐藏 connect 方法，失败则退回 BluetoothDevice.connect） */
    @SuppressLint("MissingPermission")
    private fun requestSystemConnect(device: BluetoothDevice) {
        val adapter = adapter() ?: return
        val latch = java.util.concurrent.CountDownLatch(1)
        val proxyRef = java.util.concurrent.atomic.AtomicReference<BluetoothProfile?>(null)
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
                proxyRef.set(proxy)
                latch.countDown()
            }
            override fun onServiceDisconnected(profile: Int) {
                latch.countDown()
            }
        }
        try {
            // 回调依赖主线程 Looper，因此代理获取放在主线程发起，IO 线程只等待结果
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                try {
                    if (!adapter.getProfileProxy(context, listener, BluetoothProfile.A2DP)) latch.countDown()
                } catch (_: Exception) {
                    latch.countDown()
                }
            }
            latch.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
            val proxy = proxyRef.get()
            if (proxy != null) {
                try {
                    val m = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                    m.isAccessible = true
                    m.invoke(proxy, device)
                    return
                } catch (_: Exception) { /* 继续尝试 BluetoothDevice.connect */ } finally {
                    try { adapter.closeProfileProxy(BluetoothProfile.A2DP, proxy) } catch (_: Exception) {}
                }
            }
            // Android 15+ 需要特权才能调用 connect()，普通机型可能抛出 SecurityException
            try {
                val m = BluetoothDevice::class.java.getMethod("connect")
                m.isAccessible = true
                m.invoke(device)
            } catch (_: Exception) { /* 无法主动连接时交由用户手动在系统蓝牙中连接 */ }
        } catch (_: Exception) {
        }
    }

    /** 等待系统与耳机建立 ACL 连接，必要时主动发起连接请求 */
    @SuppressLint("MissingPermission")
    private suspend fun ensureAclConnected(device: BluetoothDevice, timeoutMs: Long): Boolean {
        if (isAclConnected(device)) return true
        requestSystemConnect(device)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (isAclConnected(device)) return true
            delay(250)
        }
        return isAclConnected(device)
    }

    /** 创建经典蓝牙 L2CAP socket，兼容 Android 12–16 的框架接口差异 */
    @SuppressLint("MissingPermission")
    private fun createL2capSocket(device: BluetoothDevice, secure: Boolean): BluetoothSocket? {
        if (secure && Build.VERSION.SDK_INT >= 35) {
            try {
                val method = BluetoothDevice::class.java.getMethod(
                    "createL2capSocket", Int::class.javaPrimitiveType
                )
                (method.invoke(device, L2CAP_PSM) as? BluetoothSocket)?.let { return it }
            } catch (_: Exception) { /* 厂商实现异常时继续尝试反射签名 */ }
        }
        val btAdapter = adapter() ?: return null
        val signatures = if (secure) listOf(
            // Android 12–14：type, fd, auth, encrypt, device, psm, uuid[, mitm, min16DigitPin]
            arrayOf(3, -1, true, true, device, L2CAP_PSM, AACP_UUID),
            arrayOf(3, -1, true, true, device, L2CAP_PSM, AACP_UUID, false, false),
            // Android 15：type, auth, encrypt, device, psm, uuid, mitm, min16DigitPin
            arrayOf(3, true, true, device, L2CAP_PSM, AACP_UUID, false, false),
            // Android 16 新接口
            arrayOf(btAdapter, device, 3, true, true, L2CAP_PSM, AACP_UUID),
            arrayOf(device, 3, true, true, L2CAP_PSM, AACP_UUID),
            arrayOf(device, 3, 1, true, true, L2CAP_PSM, AACP_UUID),
            arrayOf(3, 1, true, true, device, L2CAP_PSM, AACP_UUID),
            arrayOf(3, true, true, device, L2CAP_PSM, AACP_UUID)
        ) else listOf(
            arrayOf(3, -1, false, false, device, L2CAP_PSM, AACP_UUID),
            arrayOf(3, -1, false, false, device, L2CAP_PSM, AACP_UUID, false, false),
            arrayOf(3, false, false, device, L2CAP_PSM, AACP_UUID, false, false),
            arrayOf(btAdapter, device, 3, false, false, L2CAP_PSM, AACP_UUID),
            arrayOf(device, 3, false, false, L2CAP_PSM, AACP_UUID),
            arrayOf(3, false, false, device, L2CAP_PSM, AACP_UUID)
        )
        for (params in signatures) {
            try {
                val types = params.map { it::class.javaPrimitiveType ?: it::class.java }.toTypedArray()
                val ctor = BluetoothSocket::class.java.getDeclaredConstructor(*types)
                ctor.isAccessible = true
                val created = ctor.newInstance(*params) as? BluetoothSocket
                if (created != null) return created
            } catch (_: Exception) { /* 尝试下一组签名 */ }
        }
        return null
    }

    /** 单次连接尝试：在独立线程等待连接，超时必定返回，避免界面永久停在“连接中” */
    @SuppressLint("MissingPermission")
    private suspend fun attemptConnect(sock: BluetoothSocket, timeoutMs: Long): Result<Unit> {
        val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val watchdog = scope.launch {
            delay(timeoutMs + 1000)
            timedOut.set(true)
            try { sock.close() } catch (_: Exception) {}
        }
        try {
            val future = executor.submit { sock.connect() }
            try {
                future.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
            } catch (_: java.util.concurrent.TimeoutException) {
                timedOut.set(true)
                future.cancel(true)
                try { sock.close() } catch (_: Exception) {}
                throw IOException("连接超时（${timeoutMs / 1000} 秒），耳机未响应")
            } catch (e: java.util.concurrent.ExecutionException) {
                val cause = e.cause
                throw if (cause is IOException) cause else IOException(cause?.message ?: "L2CAP 连接失败")
            }
            if (timedOut.get()) throw IOException("连接超时，耳机未响应")
            writer = sock.outputStream
            // 握手三连（带重试，社区实现表明部分耳机需要重复发送）
            send(AacpProtocol.handshake()).getOrThrow()
            send(AacpProtocol.setFeatureFlags())
            send(AacpProtocol.requestNotifications())
            delay(250)
            send(AacpProtocol.handshake()).getOrThrow()
            send(AacpProtocol.requestNotifications()).getOrThrow()
            if (timedOut.get() || !sock.isConnected) throw IOException("连接超时，耳机未响应")
            socket = sock
            connected = true
            startReader(sock)
            return Result.success(Unit)
        } catch (e: Exception) {
            try { sock.close() } catch (_: Exception) {}
            if (socket === sock) socket = null
            if (socket == null) { writer = null; connected = false }
            val reason = if (timedOut.get()) "连接超时（${timeoutMs / 1000} 秒），耳机未响应" else (e.message ?: "L2CAP 连接失败")
            return Result.failure(IOException(reason))
        } finally {
            watchdog.cancel()
            executor.shutdownNow()
        }
    }

    /** 连接并握手（挂起，IO 线程）：先确保系统蓝牙已连接耳机，再建立加密/非加密 L2CAP */
    @SuppressLint("MissingPermission")
    suspend fun connect(device: BluetoothDevice): Result<Unit> = withContext(Dispatchers.IO) {
        disconnectInternal(silent = true)
        val bondState = try { device.bondState } catch (_: Exception) { BluetoothDevice.BOND_BONDED }
        if (bondState != BluetoothDevice.BOND_BONDED) {
            return@withContext Result.failure(IOException("耳机尚未配对，请先在系统蓝牙中配对 AirPods"))
        }

        // AirPods 只会对已建立蓝牙连接的设备响应私有 L2CAP 通道
        val aclReady = ensureAclConnected(device, 6000)

        var lastError: Throwable? = null
        val attempts = if (aclReady) listOf(true to 8000L, false to 5000L) else listOf(true to 6000L)
        for ((secure, timeoutMs) in attempts) {
            val sock = createL2capSocket(device, secure)
            if (sock == null) {
                if (lastError == null) lastError = IOException("无法创建 L2CAP socket（设备或系统不支持）")
                continue
            }
            val result = attemptConnect(sock, timeoutMs)
            if (result.isSuccess) return@withContext result
            lastError = result.exceptionOrNull()
            delay(250)
        }

        val stillAcl = isAclConnected(device)
        val release = Build.VERSION.RELEASE ?: "系统版本 ${Build.VERSION.SDK_INT}"
        val message = if (!aclReady && !stillAcl) {
            "AirPods 未与手表建立蓝牙连接。请先在系统 设置 → 蓝牙 中连接 AirPods（保持开盖并取出耳机），再回到这里重试"
        } else {
            "系统蓝牙栈与 AirPods 不兼容（Android $release 已知缺陷，非 root 无法建立 L2CAP 通道，详情：Google issue 371713238）"
        }
        Result.failure(IOException(message))
    }

    @SuppressLint("MissingPermission")
    suspend fun connectAddress(address: String): Result<Unit> {
        val device = try { adapter()?.getRemoteDevice(address) } catch (e: Exception) { null }
            ?: return Result.failure(IOException("无效蓝牙地址"))
        return connect(device)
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
            } catch (_: IOException) { /* 断开 */ } finally {
                connected = false
                onDisconnected?.invoke("AirPods 连接已断开")
            }
        }
    }

    suspend fun send(data: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        val w = writer ?: return@withContext Result.failure(IOException("未连接"))
        try {
            w.write(data); w.flush()
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    fun disconnect() = disconnectInternal(silent = false)

    private fun disconnectInternal(silent: Boolean) {
        readerJob?.cancel(); readerJob = null
        writer = null
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        connected = false
        if (!silent) onDisconnected?.invoke("已断开连接")
    }
}
