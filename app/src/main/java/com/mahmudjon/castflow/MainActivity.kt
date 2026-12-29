package com.mahmudjon.castflow

import android.Manifest
import android.media.MediaCodecList
import android.media.MediaFormat
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {
    private lateinit var p2p: WifiP2pManager
    private lateinit var channel: WifiP2pManager.Channel
    private lateinit var status: TextView
    private lateinit var devices: LinearLayout
    private var chosen: WifiP2pDevice? = null
    private var registered = false

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) searchPeers() else showStatus("Для поиска требуется разрешение на устройства поблизости.")
    }
    private val projection = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureTestService::class.java)
                .putExtra(CaptureTestService.RESULT_CODE, result.resultCode)
                .putExtra(CaptureTestService.RESULT_DATA, data)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
            showStatus("Разрешение получено. Проверяется получение кадров с экрана…")
        } else showStatus("Пользователь не разрешил захват экрана.")
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION && hasPermission()) {
                p2p.requestPeers(channel) { list -> displayPeers(list.deviceList.toList()) }
            }
            if (intent.action == WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION) {
                val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED) showStatus("Wi-Fi Direct выключен. Включи Wi-Fi.")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p2p = getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
        channel = p2p.initialize(this, mainLooper, null)
        render()
        showStatus("Готово. H.264: " + h264Status() + ". Запусти поиск устройств.")
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 18)
            setBackgroundColor(0xFFF7F8FA.toInt())
        }
        root.addView(TextView(this).apply {
            text = "CastFlow"; textSize = 28f; setTextColor(0xFF111827.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Проверка беспроводного подключения"; textSize = 14f
            setTextColor(0xFF4B5563.toInt()); setPadding(0, 4, 0, 16)
        })
        status = TextView(this).apply {
            textSize = 15f; setTextColor(0xFF111827.toInt()); setPadding(12, 14, 12, 14)
            setBackgroundColor(0xFFE5E7EB.toInt())
        }
        root.addView(status)
        root.addView(button("Найти телевизор") { requestPermissionsForSearch() })
        root.addView(button("Проверить P2P-подключение") {
            val target = chosen
            if (target == null) toast("Сначала выбери найденное устройство.") else connect(target)
        })
        root.addView(button("Проверить захват экрана") {
            val m = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection.launch(m.createScreenCaptureIntent())
        })
        root.addView(button("Остановить проверку") {
            stopService(Intent(this, CaptureTestService::class.java))
            p2p.removeGroup(channel, actionListener("Проверка остановлена."))
        })
        root.addView(TextView(this).apply {
            text = "Найденные устройства"; textSize = 18f; setTextColor(0xFF111827.toInt())
            setPadding(0, 16, 0, 6)
        })
        devices = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(devices) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "Важно: версия 0.1 проверяет Wi-Fi Direct и локальный захват экрана. Передачи видео на телевизор по Miracast пока нет."
            textSize = 12f; setTextColor(0xFF6B7280.toInt()); setPadding(0, 10, 0, 0)
        })
        setContentView(root)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; setOnClickListener { action() }
    }

    private fun requestPermissionsForSearch() {
        val needed = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        val missing = needed.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) searchPeers() else permissions.launch(missing.toTypedArray())
    }

    private fun hasPermission() = if (Build.VERSION.SDK_INT >= 33)
        checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
    else checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun searchPeers() {
        if (!hasPermission()) { showStatus("Нет разрешения на поиск."); return }
        if (!registered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            }
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            else { registerReceiver(receiver, filter) }
            registered = true
        }
        showStatus("Поиск Wi-Fi Direct устройств запущен…")
        p2p.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                showStatus("Поиск запущен. Ожидаю список устройств…")
                p2p.requestPeers(channel) { peers -> displayPeers(peers.deviceList.toList()) }
            }
            override fun onFailure(reason: Int) { showStatus("Поиск не запущен: " + reasonLabel(reason)) }
        })
    }

    private fun displayPeers(items: List<WifiP2pDevice>) {
        devices.removeAllViews()
        chosen = null
        if (items.isEmpty()) {
            devices.addView(TextView(this).apply {
                text = "Устройства не найдены. Телевизор может не объявляться как Wi-Fi Direct peer."
            })
            return
        }
        items.forEach { peer ->
            devices.addView(button((peer.deviceName.ifBlank { "Устройство" }) + "\n" + peer.deviceAddress) {
                chosen = peer
                showStatus("Выбрано: " + peer.deviceName.ifBlank { peer.deviceAddress })
            })
        }
        showStatus("Найдено устройств: " + items.size + ". Выбери устройство.")
    }

    private fun connect(peer: WifiP2pDevice) {
        val config = WifiP2pConfig().apply { deviceAddress = peer.deviceAddress }
        p2p.connect(channel, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { showStatus("Запрос P2P отправлен. Это не означает, что Miracast работает.") }
            override fun onFailure(reason: Int) { showStatus("P2P-подключение не удалось: " + reasonLabel(reason)) }
        })
    }

    private fun actionListener(message: String) = object : WifiP2pManager.ActionListener {
        override fun onSuccess() { showStatus(message) }
        override fun onFailure(reason: Int) { showStatus(message + " P2P: " + reasonLabel(reason)) }
    }

    private fun h264Status(): String = try {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 1280, 720)
        if (MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format) != null) "кодировщик найден" else "кодировщик не найден"
    } catch (_: Exception) { "проверка недоступна" }

    private fun reasonLabel(reason: Int) = when (reason) {
        WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct не поддерживается"
        WifiP2pManager.BUSY -> "модуль занят"
        WifiP2pManager.ERROR -> "системная ошибка"
        else -> "код " + reason
    }

    private fun showStatus(message: String) { if (::status.isInitialized) status.text = message }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        if (registered) {
            try { unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
        }
        super.onDestroy()
    }
}
