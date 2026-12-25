package com.example.usbinspector

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvBatteryInfo: TextView
    private lateinit var tvUsbInfo: TextView
    private lateinit var usbManager: UsbManager
    private lateinit var batteryManager: BatteryManager

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> updateBatteryInfo(intent)
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> updateUsbDevices()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvBatteryInfo = findViewById(R.id.tvBatteryInfo)
        tvUsbInfo = findViewById(R.id.tvUsbInfo)
        val btnRefresh = findViewById<Button>(R.id.btnRefresh)

        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        batteryManager = getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        btnRefresh.setOnClickListener {
            refreshAll()
        }

        refreshAll()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(systemReceiver, filter)
        }
        refreshAll()
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(systemReceiver)
    }

    private fun refreshAll() {
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (batteryIntent != null) {
            updateBatteryInfo(batteryIntent)
        }
        updateUsbDevices()
    }

    private fun updateBatteryInfo(intent: Intent) {
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val statusText = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Sedang Mengisi Daya"
            BatteryManager.BATTERY_STATUS_FULL -> "Penuh"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Tidak Dicas"
            else -> "Tidak Diketahui"
        }

        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        val pluggedText = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Charger Dinding (AC)"
            BatteryManager.BATTERY_PLUGGED_USB -> "Port USB (PC/Lainnya)"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Charger"
            else -> "Tidak Terhubung"
        }

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) / 10.0
        val currentUa = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = currentUa / 1000

        tvBatteryInfo.text = buildString {
            appendLine("• Status: $statusText")
            appendLine("• Sumber: $pluggedText")
            appendLine("• Level: $level%")
            appendLine("• Arus: $currentMa mA")
            appendLine("• Tegangan: ${voltageMv / 1000.0} V ($voltageMv mV)")
            append("• Suhu: $tempC °C")
        }
    }

    private fun updateUsbDevices() {
        val hasOtgSupport = packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        val deviceList = usbManager.deviceList

        if (deviceList.isEmpty()) {
            tvUsbInfo.text = buildString {
                appendLine("Dukungan OTG Hardware: ${if (hasOtgSupport) "Ya" else "Tidak"}")
                append("\nBelum ada perangkat USB/OTG yang terdeteksi.\nColokkan mouse, keyboard, flashdisk, atau HP lain lalu tekan Muat Ulang.")
            }
            return
        }

        val builder = StringBuilder()
        builder.appendLine("Ditemukan ${deviceList.size} perangkat:\n")

        for (device in deviceList.values) {
            val product = device.productName ?: "Tidak Diketahui"
            val manufacturer = device.manufacturerName ?: "Tidak Diketahui"
            val vid = String.format("0x%04X", device.vendorId)
            val pid = String.format("0x%04X", device.productId)
            val deviceType = getDeviceType(device)

            builder.appendLine("▸ $product")
            builder.appendLine("  Merek: $manufacturer")
            builder.appendLine("  Jenis: $deviceType")
            builder.appendLine("  VID / PID: $vid / $pid")
            builder.appendLine("  Interface: ${device.interfaceCount}")
            builder.appendLine("  Path: ${device.deviceName}\n")
        }

        tvUsbInfo.text = builder.toString().trim()
    }

    private fun getDeviceType(device: UsbDevice): String {
        if (device.interfaceCount == 0) return "Tidak Diketahui"
        val usbClass = device.getInterface(0).interfaceClass
        return when (usbClass) {
            UsbConstants.USB_CLASS_HID -> "HID (Mouse / Keyboard / Gamepad)"
            UsbConstants.USB_CLASS_MASS_STORAGE -> "Penyimpanan (Flashdisk / Card Reader)"
            UsbConstants.USB_CLASS_AUDIO -> "Audio (Headset / DAC / Mic)"
            UsbConstants.USB_CLASS_COMM -> "Komunikasi / Modem"
            UsbConstants.USB_CLASS_STILL_IMAGE -> "Kamera / PTP / HP Lain"
            UsbConstants.USB_CLASS_VENDOR_SPEC -> "Vendor Specific / HP (MTP)"
            else -> "Lainnya (Kode Kelas: $usbClass)"
        }
    }
}
