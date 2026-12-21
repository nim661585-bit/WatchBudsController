package com.huawei.budscontroller

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.huawei.budscontroller.ui.BudsApp
import com.huawei.budscontroller.ui.theme.BudsTheme

class MainActivity : ComponentActivity() {

    private val btPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            Toast.makeText(this, "蓝牙权限已授予，可扫描连接耳机", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "需要蓝牙权限才能连接真机", Toast.LENGTH_LONG).show()
        }
    }

    private fun missingPermissions(): Boolean =
        btPermissions.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (missingPermissions()) {
            permissionLauncher.launch(btPermissions)
        } else {
            ensureBluetoothEnabled()
        }

        setContent {
            BudsTheme {
                BudsApp()
            }
        }
    }

    private fun ensureBluetoothEnabled() {
        val adapter = (getSystemService(BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: BluetoothAdapter.getDefaultAdapter()
        if (adapter != null && !adapter.isEnabled) {
            // 不强行开启；提示用户在系统设置中打开蓝牙
            Toast.makeText(this, "请先在系统设置中打开蓝牙", Toast.LENGTH_LONG).show()
        }
    }
}
