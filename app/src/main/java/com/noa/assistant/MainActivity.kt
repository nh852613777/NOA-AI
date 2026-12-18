// language: Kotlin, file: MainActivity.kt
package com.noa.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private val PERMISSION_REQUEST_CODE = 100
    private val PREFS_NAME = "noa_prefs"
    private val KEY_API = "gemini_api_key"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        val editKey = EditText(this).apply {
            hint = "Dán Gemini API Key vào đây"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            val saved = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_API, "")
            setText(saved)
        }

        val btnActivate = Button(this).apply {
            text = "LƯU KEY & KÍCH HOẠT NOA"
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

        layout.addView(editKey)
        layout.addView(btnActivate)
        setContentView(layout)
    }

    // Giữ nguyên các hàm checkAndRequestPermissions, checkOverlayPermission, requestBatteryOptimization, startOverlayService như cũ
    // ...
}
