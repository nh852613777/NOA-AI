// language: Kotlin, file: MainActivity.kt, target: Android API 26+
package com.noa.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val PERMISSION_REQUEST_CODE = 100
    private val OVERLAY_REQUEST_CODE = 1234
    private val PREFS_NAME = "noa_prefs"
    private val KEY_API = "gemini_api_key"

    private lateinit var tvLog: TextView
    private lateinit var tvChat: TextView
    private lateinit var scrollLog: ScrollView
    private lateinit var scrollChat: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        setupBus()
    }

    private fun buildUi(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#050A12"))
            setPadding(32, 32, 32, 32)
        }

        val title = TextView(this).apply {
            text = "N O A  S Y S T E M"
            setTextColor(Color.parseColor("#00FFFF"))
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }
        root.addView(title)

        val editKey = EditText(this).apply {
            hint = "Dán Gemini API Key vào đây"
            setHintTextColor(Color.parseColor("#557777"))
            setTextColor(Color.parseColor("#E0FFFF"))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setBackgroundColor(Color.parseColor("#0A1520"))
            setPadding(16, 16, 16, 16)
            val saved = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_API, "")
            setText(saved)
        }
        root.addView(editKey)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val btnActivate = Button(this).apply {
            text = "LƯU KEY & KÍCH HOẠT"
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#00FFFF"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val key = editKey.text.toString().trim()
                if (key.isEmpty()) {
                    Toast.makeText(this@MainActivity, "Chưa nhập API key!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(KEY_API, key).apply()
                checkAndRequestPermissions()
            }
        }

        val btnStop = Button(this).apply {
            text = "DỪNG NOA"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#FF4444"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayService::class.java))
                Toast.makeText(this@MainActivity, "Đã dừng Noa", Toast.LENGTH_SHORT).show()
            }
        }

        btnRow.addView(btnActivate)
        btnRow.addView(btnStop)
        root.addView(btnRow)

        root.addView(makeSectionLabel("SYSTEM LOG / ERRORS"))
        scrollLog = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                0.45f
            ).apply { topMargin = 16; bottomMargin = 16 }
            background = makeNeonBox("#0A1520", "#00FFFF")
            setPadding(16, 16, 16, 16)
        }
        tvLog = TextView(this).apply {
            setTextColor(Color.parseColor("#88FFCC"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            text = "Chưa có log.\n"
        }
        scrollLog.addView(tvLog)
        root.addView(scrollLog)

        root.addView(makeSectionLabel("CONVERSATION / NOA"))
        scrollChat = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                0.55f
            ).apply { topMargin = 16 }
            background = makeNeonBox("#0A1520", "#FF00FF")
            setPadding(16, 16, 16, 16)
        }
        tvChat = TextView(this).apply {
            setTextColor(Color.parseColor("#FFFFFF"))
            textSize = 13f
            text = "Chưa có hội thoại.\n"
        }
        scrollChat.addView(tvChat)
        root.addView(scrollChat)

        return root
    }

    private fun makeSectionLabel(text: String): TextView {
        return TextView(this).apply {
            this.text = "▌ $text"
            setTextColor(Color.parseColor("#FF00FF"))
            textSize = 11f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    private fun makeNeonBox(bg: String, border: String): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(bg))
            setStroke(2, Color.parseColor(border))
            cornerRadius = 24f
        }
    }

    private fun setupBus() {
        lifecycleScope.launch {
            NoaBus.logs.collect { msg ->
                tvLog.append("[${System.currentTimeMillis() % 100000}] $msg\n")
                scrollLog.post { scrollLog.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }
        lifecycleScope.launch {
            NoaBus.chat.collect { (user, noa) ->
                tvChat.append("BẠN: $user\nNOA: $noa\n\n")
                scrollChat.post { scrollChat.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missingPermissions = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missingPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                missingPermissions.toTypedArray(),
                PERMISSION_REQUEST_CODE
            )
        } else {
            checkOverlayPermission()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) checkOverlayPermission()
    }

    private fun checkOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivityForResult(intent, OVERLAY_REQUEST_CODE)
        } else {
            requestBatteryOptimization()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == OVERLAY_REQUEST_CODE) requestBatteryOptimization()
    }

    private fun requestBatteryOptimization() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                val intent = Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        } catch (_: Exception) {}
        startOverlayService()
    }

    private fun startOverlayService() {
        val intent = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        Toast.makeText(this, "NOA đã chạy ngầm!", Toast.LENGTH_SHORT).show()
    }
}
