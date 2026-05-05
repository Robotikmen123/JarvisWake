package com.jarvis.wake

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var statusView: TextView
    private lateinit var macInput: EditText
    private lateinit var bcstInput: EditText

    private val ioPool = Executors.newSingleThreadExecutor()

    private val permsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val ok = granted.values.all { it }
        if (ok) startWakeService()
        else toast("Mikrofon izni gerekli")
    }

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            val text = i?.getStringExtra(WakeService.EXTRA_TEXT) ?: return
            when (i.action) {
                WakeService.ACTION_DETECTED ->
                    statusView.text = "✓ TETIKLENDI:\n\"$text\""
                WakeService.ACTION_LISTENING ->
                    statusView.text = "🎤 Dinleniyor:\n$text"
                WakeService.ACTION_ERROR ->
                    statusView.text = "❌ $text"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())

        val prefs = getSharedPreferences("jarvis_wake", MODE_PRIVATE)
        macInput.setText(prefs.getString("mac", "D8-43-AE-5F-CC-34"))
        bcstInput.setText(prefs.getString("broadcast", "192.168.1.255"))

        // BroadcastReceiver register
        val filter = IntentFilter().apply {
            addAction(WakeService.ACTION_DETECTED)
            addAction(WakeService.ACTION_LISTENING)
            addAction(WakeService.ACTION_ERROR)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(statusReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(statusReceiver, filter)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(statusReceiver) } catch (_: Exception) {}
    }

    private fun buildUi(): View {
        val pad = (resources.displayMetrics.density * 16).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val title = TextView(this).apply {
            text = "JARVIS WAKE"
            textSize = 26f
            gravity = Gravity.CENTER
            setPadding(0, pad, 0, pad / 2)
        }
        root.addView(title)

        val sub = TextView(this).apply {
            text = "Telefonu masastunde birak. \"Jarvis ben geldim\" deyince PC'yi uyandirir."
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, pad)
        }
        root.addView(sub)

        root.addView(label("PC MAC adresi"))
        macInput = EditText(this).apply {
            hint = "AA-BB-CC-DD-EE-FF"
        }
        root.addView(macInput)

        root.addView(label("Yayim (broadcast) IP"))
        bcstInput = EditText(this).apply {
            hint = "192.168.1.255"
        }
        root.addView(bcstInput)

        val saveBtn = Button(this).apply {
            text = "Kaydet"
            setOnClickListener { saveSettings() }
        }
        root.addView(saveBtn)

        val testBtn = Button(this).apply {
            text = "TEST: Hemen WoL gonder"
            setOnClickListener { sendWolNow() }
        }
        root.addView(testBtn)

        val startBtn = Button(this).apply {
            text = "Dinlemeyi BASLAT"
            setOnClickListener { ensurePermsAndStart() }
        }
        root.addView(startBtn)

        val stopBtn = Button(this).apply {
            text = "Dinlemeyi DURDUR"
            setOnClickListener {
                stopService(Intent(this@MainActivity, WakeService::class.java))
                statusView.text = "Durduruldu"
            }
        }
        root.addView(stopBtn)

        statusView = TextView(this).apply {
            text = "Hazir"
            setPadding(0, pad, 0, pad)
            movementMethod = LinkMovementMethod.getInstance()
        }
        root.addView(statusView)

        return root
    }

    private fun label(text: String): TextView {
        val pad = (resources.displayMetrics.density * 8).toInt()
        return TextView(this).apply {
            this.text = text
            setPadding(0, pad, 0, 0)
        }
    }

    private fun saveSettings() {
        val mac  = macInput.text.toString().trim()
        val bcst = bcstInput.text.toString().trim().ifEmpty { "192.168.1.255" }
        getSharedPreferences("jarvis_wake", MODE_PRIVATE).edit()
            .putString("mac", mac)
            .putString("broadcast", bcst)
            .apply()
        toast("Kaydedildi")
    }

    private fun sendWolNow() {
        saveSettings()
        val mac  = macInput.text.toString().trim()
        val bcst = bcstInput.text.toString().trim().ifEmpty { "192.168.1.255" }
        ioPool.execute {
            WolSender.send(mac, bcst)
            runOnUiThread { toast("Magic packet gonderildi") }
        }
    }

    private fun ensurePermsAndStart() {
        saveSettings()
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) startWakeService()
        else permsLauncher.launch(missing.toTypedArray())
    }

    private fun startWakeService() {
        val i = Intent(this, WakeService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        statusView.text = "Servis baslatildi"
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
