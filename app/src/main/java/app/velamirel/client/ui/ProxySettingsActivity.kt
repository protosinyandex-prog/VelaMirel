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
            setTextColor(Color.BLACK)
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

        root.addView(label("Режим прокси"))
        val modeGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val rbHttp = RadioButton(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            id = 1
            text = "HTTP CONNECT"
            setTextColor(Color.BLACK)
            isChecked = current.modeHttp
        }
        val rbSocks = RadioButton(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            id = 2
            text = "SOCKS5"
            setTextColor(Color.BLACK)
            isChecked = !current.modeHttp
        }
        modeGroup.addView(rbHttp)
        modeGroup.addView(rbSocks)
        root.addView(modeGroup)

        root.addView(label("IP-адрес прокси"))
        val hostEt = field("196.19.121.22", current.host)
        root.addView(hostEt)

        root.addView(label("Порт"))
        val portEt = field("8000", current.port.toString(), InputType.TYPE_CLASS_NUMBER)
        root.addView(portEt)

        root.addView(label("Логин"))
        val userEt = field("Логин от Proxy6", current.username)
        root.addView(userEt)

        root.addView(label("Пароль"))
        val passEt = field(
            "Пароль от Proxy6",
            current.password,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
        )
        root.addView(passEt)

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
        rbHttp.setTextColor(Color.WHITE)
        rbSocks.setTextColor(Color.WHITE)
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
                    modeHttp = rbHttp.isChecked,
                    host = hostEt.text.toString().trim(),
                    port = port.coerceIn(1, 65535),
                    username = userEt.text.toString(),
                    password = passEt.text.toString(),
                    packages = pkgs,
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
