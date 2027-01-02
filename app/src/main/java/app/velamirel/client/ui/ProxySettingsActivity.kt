package app.velamirel.client.ui

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import app.velamirel.client.vpn.CustomProxyConfig
import app.velamirel.client.vpn.CustomProxySettings

class ProxySettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val current = CustomProxyConfig.load(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 128, 48, 64)
            setBackgroundColor(Color.parseColor("#000000"))
        }

        fun label(text: String) = TextView(this).apply {
            this.text = text
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 14f
            setPadding(0, 24, 0, 8)
        }

        fun field(hint: String, value: String, inputType: Int = InputType.TYPE_CLASS_TEXT) =
            EditText(this).apply {
                this.hint = hint
                setText(value)
                this.inputType = inputType
                setTextColor(Color.WHITE)
                setHintTextColor(Color.parseColor("#64748B"))
                setBackgroundColor(Color.parseColor("#141416"))
                setPadding(28, 22, 28, 22)
            }

        root.addView(TextView(this).apply {
            text = "BERA Proxy (Proxy6)"
            setTextColor(Color.WHITE)
            textSize = 22f
            setPadding(0, 0, 0, 16)
        })

        val enabledSwitch = Switch(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            text = "Направлять выбранные приложения через прокси"
            isChecked = current.enabled
            setTextColor(Color.BLACK)
            textSize = 15f
        }
        root.addView(enabledSwitch)

        var selectedProtocol = current.protocol
        root.addView(label("Протокол прокси (Proxy6 / Xray)"))
        val modeGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        val protoButtons = CustomProxyConfig.PROTOCOL_OPTIONS.mapIndexed { idx, (key, title) ->
            RadioButton(this).apply {
                id = 100 + idx
                text = title
                setTextColor(Color.WHITE)
                isChecked = selectedProtocol == key
                setOnCheckedChangeListener { _, checked -> if (checked) selectedProtocol = key }
                modeGroup.addView(this)
            }
        }
        root.addView(modeGroup)

        val proxy6Box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(proxy6Box)
        proxy6Box.addView(label("IP-адрес прокси"))
        val hostEt = field("196.19.121.22", current.host)
        proxy6Box.addView(hostEt)

        proxy6Box.addView(label("Порт"))
        val portEt = field("8000", current.port.toString(), InputType.TYPE_CLASS_NUMBER)
        proxy6Box.addView(portEt)

        proxy6Box.addView(label("Логин"))
        val userEt = field("Логин от Proxy6", current.username)
        proxy6Box.addView(userEt)

        proxy6Box.addView(label("Пароль"))
        val passEt = field(
            "Пароль от Proxy6",
            current.password,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
        )
        proxy6Box.addView(passEt)

        val xrayBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        xrayBox.addView(label("Ссылка Xray (vless://, vmess://, trojan://, ss://, hy2://)"))
        val xrayEt = field("vless://...", current.xrayUri, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        xrayEt.minLines = 3; xrayBox.addView(xrayEt); root.addView(xrayBox)
        fun updateProtoUi() { val x = CustomProxyConfig.isXrayProtocol(selectedProtocol); proxy6Box.visibility = if (x) android.view.View.GONE else android.view.View.VISIBLE; xrayBox.visibility = if (x) android.view.View.VISIBLE else android.view.View.GONE }
        updateProtoUi(); modeGroup.setOnCheckedChangeListener { _, id -> CustomProxyConfig.PROTOCOL_OPTIONS.getOrNull(id - 100)?.let { selectedProtocol = it.first }; updateProtoUi() }
        root.addView(label("Лимит 50 ГБ (мобильный LTE)"))
        val ruDirectSwitch = Switch(this).apply { text = "РФ-сервисы и банки напрямую"; setTextColor(Color.WHITE); isChecked = current.ruDirectOnly }
        val quotaSwitch = Switch(this).apply { text = "Уведомлять при 80% / 95% / 100%"; setTextColor(Color.WHITE); isChecked = current.quotaEnabled }
        val quotaLimitEt = field("50", current.quotaLimitGb.toString(), InputType.TYPE_CLASS_NUMBER)
        val quotaStatusTv = TextView(this).apply { text = CustomProxyConfig.formatQuotaStatus(this@ProxySettingsActivity); setTextColor(Color.LTGRAY); textSize = 13f }
        val resetQuotaBtn = Button(this).apply { text = "Сбросить счётчик за месяц"; setOnClickListener { CustomProxyConfig.resetMobileUsedBytes(this@ProxySettingsActivity); quotaStatusTv.text = CustomProxyConfig.formatQuotaStatus(this@ProxySettingsActivity) } }
        val noteTv = TextView(this).apply { text = "Биллинг оператора не обходит — экономит квоту раздельной маршрутизацией."; setTextColor(Color.GRAY); textSize = 12f }
        listOf(ruDirectSwitch, quotaSwitch, quotaLimitEt, quotaStatusTv, resetQuotaBtn, noteTv).forEach { root.addView(it) }

        root.addView(label("Пакеты через прокси (по одному на строку, YouTube исключён)"))
        val pkgEt = field(
            "com.google.android.gms",
            current.packages.joinToString("\n"),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        )
        pkgEt.minLines = 6
        root.addView(pkgEt)

        val saveBtn = Button(this).apply {
            text = "Сохранить и применить"
            setBackgroundColor(Color.parseColor("#FFFFFF"))
            setTextColor(Color.BLACK)
            setPadding(0, 28, 0, 28)
        }
        val btnParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = 36 }
        root.addView(saveBtn, btnParams)

        enabledSwitch.setTextColor(Color.WHITE)
        saveBtn.setOnClickListener {
            val port = portEt.text.toString().trim().toIntOrNull() ?: 8000
            val pkgs = pkgEt.text.toString()
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
            CustomProxyConfig.save(
                this,
                CustomProxySettings(
                    enabled = enabledSwitch.isChecked,
                    modeHttp = selectedProtocol == "proxy6_http",
                    host = hostEt.text.toString().trim(),
                    port = port.coerceIn(1, 65535),
                    username = userEt.text.toString(),
                    password = passEt.text.toString(),
                    packages = pkgs,
                    protocol = selectedProtocol,
                    xrayUri = xrayEt.text.toString().trim(),
                    quotaEnabled = quotaSwitch.isChecked,
                    quotaLimitGb = quotaLimitEt.text.toString().trim().toIntOrNull()?.coerceIn(1, 999) ?: 50,
                    ruDirectOnly = ruDirectSwitch.isChecked,
                ),
            )
            Toast.makeText(
                this,
                "Сохранено! Перезапусти VPN в Vela Mirel.",
                Toast.LENGTH_LONG,
            ).show()
            finish()
        }

        setContentView(ScrollView(this).apply { addView(root) })
    }
}
