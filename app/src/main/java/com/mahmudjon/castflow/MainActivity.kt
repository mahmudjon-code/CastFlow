package com.mahmudjon.castflow

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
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
    private lateinit var statusTitle: TextView
    private lateinit var statusDetail: TextView
    private lateinit var devices: LinearLayout
    private lateinit var connectButton: Button
    private lateinit var searchButton: Button
    private var chosen: WifiP2pDevice? = null
    private var registered = false

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) searchPeers()
        else setStatus("Нужно разрешение", "Разреши доступ к устройствам поблизости, чтобы искать совместимые приёмники.")
    }

    private val projection = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureTestService::class.java)
                .putExtra(CaptureTestService.RESULT_CODE, result.resultCode)
                .putExtra(CaptureTestService.RESULT_DATA, data)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
            setStatus("Проверка запущена", "Проверяем, может ли телефон захватывать изображение экрана.")
        } else setStatus("Проверка отменена", "Разрешение на захват экрана не было предоставлено.")
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> if (hasPermission()) {
                    p2p.requestPeers(channel) { list -> displayPeers(list.deviceList.toList()) }
                }
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED)
                        setStatus("Wi-Fi Direct выключен", "Включи Wi-Fi в настройках телефона и повтори поиск.")
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p2p = getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
        channel = p2p.initialize(this, mainLooper, null)
        render()
        setStatus("Готово к поиску", "Включи Wi-Fi и нажми «Найти устройства».")
    }

    private fun render() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(246, 248, 251))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(24))
        }

        content.addView(TextView(this).apply {
            text = "CASTFLOW"
            textSize = 12f
            letterSpacing = 0.18f
            setTextColor(Color.rgb(55, 105, 190))
            setTypeface(null, Typeface.BOLD)
        })
        content.addView(TextView(this).apply {
            text = "Трансляция экрана"
            textSize = 27f
            setTextColor(Color.rgb(20, 29, 43))
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(7), 0, dp(4))
        })
        content.addView(TextView(this).apply {
            text = "Найди совместимый экран поблизости"
            textSize = 14f
            setTextColor(Color.rgb(105, 116, 132))
            setPadding(0, 0, 0, dp(20))
        })

        val statusCard = card().apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
        }
        statusTitle = TextView(this).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.rgb(27, 39, 56))
        }
        statusDetail = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(101, 113, 130))
            setPadding(0, dp(5), 0, 0)
        }
        statusCard.addView(statusTitle)
        statusCard.addView(statusDetail)
        content.addView(statusCard, marginParams(bottom = 18))

        searchButton = primaryButton("Найти устройства")
        searchButton.setOnClickListener { requestPermissionsForSearch() }
        content.addView(searchButton, marginParams(bottom = 10))

        connectButton = secondaryButton("Подключиться")
        connectButton.isEnabled = false
        connectButton.alpha = 0.45f
        connectButton.setOnClickListener {
            val target = chosen
            if (target == null) toast("Сначала выбери устройство из списка.")
            else connect(target)
        }
        content.addView(connectButton, marginParams(bottom = 24))

        content.addView(sectionTitle("Устройства поблизости"), marginParams(bottom = 8))
        devices = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        devices.addView(TextView(this).apply {
            text = "Пока ничего не найдено. Нажми «Найти устройства»."
            textSize = 13f
            setTextColor(Color.rgb(120, 130, 145))
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(22), dp(18), dp(22))
            background = rounded(Color.WHITE, 16, Color.rgb(230, 234, 240))
        })
        content.addView(devices, marginParams(bottom = 22))

        content.addView(sectionTitle("Дополнительно"), marginParams(bottom = 8))
        val captureButton = secondaryButton("Проверить захват экрана")
        captureButton.setOnClickListener {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection.launch(manager.createScreenCaptureIntent())
        }
        content.addView(captureButton, marginParams(bottom = 16))

        content.addView(TextView(this).apply {
            text = "Текущая версия проверяет поиск Wi-Fi Direct и захват экрана. Передача видео на телевизор ещё разрабатывается."
            textSize = 12f
            setTextColor(Color.rgb(133, 143, 157))
            setPadding(dp(2), dp(4), dp(2), 0)
        })

        scroll.addView(content)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(page)
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 17f
        setTextColor(Color.rgb(35, 46, 62))
        setTypeface(null, Typeface.BOLD)
    }

    private fun card() = LinearLayout(this).apply {
        background = rounded(Color.WHITE, 16, Color.rgb(231, 235, 241))
    }

    private fun primaryButton(label: String) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 15f
        setTextColor(Color.WHITE)
        setTypeface(null, Typeface.BOLD)
        background = rounded(Color.rgb(42, 105, 210), 14)
        minHeight = dp(52)
        stateListAnimator = null
    }

    private fun secondaryButton(label: String) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setTextColor(Color.rgb(45, 88, 150))
        background = rounded(Color.WHITE, 14, Color.rgb(220, 227, 237))
        minHeight = dp(50)
        stateListAnimator = null
    }

    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun marginParams(bottom: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply {
        bottomMargin = dp(bottom)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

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
        if (!hasPermission()) {
            setStatus("Нет разрешения", "Разреши доступ к устройствам поблизости.")
            return
        }
        if (!registered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            }
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            else registerReceiver(receiver, filter)
            registered = true
        }
        chosen = null
        updateConnectButton()
        devices.removeAllViews()
        devices.addView(TextView(this).apply {
            text = "Ищем устройства…"
            textSize = 13f
            setTextColor(Color.rgb(115, 126, 143))
            setPadding(dp(14), dp(16), dp(14), dp(16))
        })
        setStatus("Идёт поиск", "Проверяем доступные устройства Wi-Fi Direct.")
        searchButton.isEnabled = false
        searchButton.text = "Поиск…"
        p2p.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                setStatus("Поиск выполняется", "Ожидаем список доступных устройств.")
                searchButton.isEnabled = true
                searchButton.text = "Обновить поиск"
                p2p.requestPeers(channel) { peers -> displayPeers(peers.deviceList.toList()) }
            }
            override fun onFailure(reason: Int) {
                setStatus("Не удалось начать поиск", reasonLabel(reason))
                searchButton.isEnabled = true
                searchButton.text = "Повторить поиск"
            }
        })
    }

    private fun displayPeers(items: List<WifiP2pDevice>) {
        devices.removeAllViews()
        chosen = null
        updateConnectButton()
        if (items.isEmpty()) {
            devices.addView(TextView(this).apply {
                text = "Устройства не найдены. Некоторые телевизоры не отображаются в списке Wi-Fi Direct."
                textSize = 13f
                setTextColor(Color.rgb(120, 130, 145))
                setPadding(dp(14), dp(16), dp(14), dp(16))
                background = rounded(Color.WHITE, 14, Color.rgb(231, 235, 241))
            })
            setStatus("Ничего не найдено", "Попробуй обновить поиск. Телевизор должен поддерживать обнаружение Wi-Fi Direct.")
            return
        }
        items.forEach { peer ->
            val name = peer.deviceName.ifBlank { "Устройство без имени" }
            val item = TextView(this).apply {
                text = "$name\\n\${peer.deviceAddress}"
                textSize = 14f
                setTextColor(Color.rgb(43, 55, 73))
                setPadding(dp(14), dp(14), dp(14), dp(14))
                background = rounded(Color.WHITE, 14, Color.rgb(225, 231, 239))
                setOnClickListener {
                    chosen = peer
                    updateConnectButton()
                    setStatus("Устройство выбрано", "$name. Теперь нажми «Подключиться».")
                    refreshDeviceSelection()
                }
            }
            item.tag = peer.deviceAddress
            devices.addView(item, marginParams(bottom = 8))
        }
        setStatus("Найдено устройств: \${items.size}", "Выбери нужное устройство в списке.")
    }

    private fun refreshDeviceSelection() {
        for (i in 0 until devices.childCount) {
            val view = devices.getChildAt(i) as? TextView ?: continue
            val selected = view.tag == chosen?.deviceAddress
            view.background = rounded(
                if (selected) Color.rgb(235, 243, 255) else Color.WHITE,
                14,
                if (selected) Color.rgb(75, 133, 220) else Color.rgb(225, 231, 239)
            )
        }
    }

    private fun updateConnectButton() {
        if (!::connectButton.isInitialized) return
        val enabled = chosen != null
        connectButton.isEnabled = enabled
        connectButton.alpha = if (enabled) 1f else 0.45f
    }

    private fun connect(peer: WifiP2pDevice) {
        setStatus("Отправляем запрос", "Пробуем установить соединение с \${peer.deviceName.ifBlank { "устройством" }}.")
        val config = WifiP2pConfig().apply { deviceAddress = peer.deviceAddress }
        p2p.connect(channel, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                setStatus("Запрос отправлен", "Wi-Fi Direct начал подключение. Это ещё не означает, что передача экрана поддерживается.")
            }
            override fun onFailure(reason: Int) {
                setStatus("Подключение не удалось", reasonLabel(reason))
            }
        })
    }

    private fun setStatus(title: String, detail: String) {
        if (::statusTitle.isInitialized) {
            statusTitle.text = title
            statusDetail.text = detail
        }
    }

    private fun reasonLabel(reason: Int) = when (reason) {
        WifiP2pManager.P2P_UNSUPPORTED -> "Этот телефон или режим не поддерживает Wi-Fi Direct."
        WifiP2pManager.BUSY -> "Модуль занят. Подожди и попробуй снова."
        WifiP2pManager.ERROR -> "Системная ошибка. Проверь Wi-Fi и повтори попытку."
        else -> "Системный код ошибки: $reason."
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        if (registered) {
            try { unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
        }
        super.onDestroy()
    }
}
