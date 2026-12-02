package com.lewear.companion

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private val lewearServiceUuid = UUID.fromString("0000fee7-0000-1000-8000-00805f9b34fb")
    private val lewearWriteUuid = UUID.fromString("0000fff1-0000-1000-8000-00805f9b34fb")

    private var activeGatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 64, 40, 40)
        }

        val title = TextView(this).apply {
            text = "Lewear Android Companion"
            textSize = 20f
        }
        statusText = TextView(this).apply {
            text = "Ready to scan Lewear / MagBadge peripherals"
            setPadding(0, 12, 0, 24)
        }
        val scanBtn = Button(this).apply {
            text = "Scan & Connect BLE Device"
            setOnClickListener { startBleScan() }
        }
        val listLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 24, 0, 0)
        }

        root.addView(title)
        root.addView(statusText)
        root.addView(scanBtn)
        root.addView(ScrollView(this).apply { addView(listLayout) })
        setContentView(root)

        loadBundledApplets(listLayout)
    }

    private fun loadBundledApplets(container: LinearLayout) {
        val raw = assets.open("applets.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val name = item.getString("name")
            val btn = Button(this).apply {
                text = "Send: $name"
                setOnClickListener { sendApplet(item) }
            }
            container.addView(btn)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startBleScan() {
        val perms = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (perms.any { ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
            ActivityCompat.requestPermissions(this, perms, 1001)
            return
        }

        val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        val scanner = manager.adapter?.bluetoothLeScanner ?: return
        statusText.text = "Scanning BLE devices..."

        scanner.startScan(object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val devName = result.device.name ?: return
                if (devName.contains("Watch", true) || devName.contains("Lewear", true) || devName.contains("MagBadge", true)) {
                    scanner.stopScan(this)
                    connectDevice(result.device)
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    private fun connectDevice(device: BluetoothDevice) {
        statusText.text = "Connecting to ${device.name}..."
        activeGatt = device.connectGatt(this, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    gatt.discoverServices()
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val svc = gatt.getService(lewearServiceUuid)
                writeChar = svc?.getCharacteristic(lewearWriteUuid)
                runOnUiThread {
                    statusText.text = if (writeChar != null) {
                        "Connected to ${device.name} (0xFEE7/0xFFF1 ready)"
                    } else {
                        "Connected to ${device.name} (service 0xFEE7 not found)"
                    }
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    private fun sendApplet(applet: JSONObject) {
        val gatt = activeGatt
        val ch = writeChar
        if (gatt == null || ch == null) {
            statusText.text = "Connect a Lewear device first."
            return
        }

        val bytes = applet.toString().toByteArray(Charsets.UTF_8)
        val chunkSize = 240
        val total = maxOf(1, (bytes.size + chunkSize - 1) / chunkSize)

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                for (i in 0 until total) {
                    val start = i * chunkSize
                    val end = minOf(bytes.size, start + chunkSize)
                    val slice = bytes.copyOfRange(start, end)
                    val frame = ByteArray(slice.size + 4)
                    frame[0] = 0xA5.toByte()
                    frame[1] = 0x61.toByte()
                    frame[2] = (i and 0xFF).toByte()
                    frame[3] = (slice.size and 0xFF).toByte()
                    System.arraycopy(slice, 0, frame, 4, slice.size)

                    ch.value = frame
                    gatt.writeCharacteristic(ch)
                    delay(45)
                }
            }
            statusText.text = "Flashed ${applet.getString("name")} (${bytes.size} bytes)"
        }
    }
}
