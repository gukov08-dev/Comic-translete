package com.comictranslate

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private var isServiceRunning = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val intent = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra("resultCode", result.resultCode)
                putExtra("data", result.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            Toast.makeText(this, "Разрешение на захват получено!", Toast.LENGTH_SHORT).show()
            startOverlay()
        } else {
            Toast.makeText(this, "Без разрешения захвата экрана перевод невозможен", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        val btnOverlayPermission = findViewById<Button>(R.id.btnOverlayPermission)
        val btnStart = findViewById<Button>(R.id.btnStart)
        val btnDownloadModels = findViewById<Button>(R.id.btnDownloadModels)

        // Запрашиваем разрешение на уведомления (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Кнопка 1: Разрешение поверх окон
        btnOverlayPermission.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } else {
                Toast.makeText(this, "Разрешение уже есть!", Toast.LENGTH_SHORT).show()
            }
        }

        // Кнопка 2: Заглушка (так как ML Kit качает сам)
        btnDownloadModels.setOnClickListener {
            Toast.makeText(this, "Модель скачается автоматически при запуске перевода", Toast.LENGTH_LONG).show()
            btnDownloadModels.isEnabled = false
            btnStart.isEnabled = true
        }

        // Кнопка 3: Запуск перевода
        btnStart.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                if (!isServiceRunning) {
                    val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
                } else {
                    OverlayManager.hide()
                    stopService(Intent(this, ScreenCaptureService::class.java))
                    isServiceRunning = false
                    btnStart.text = "3. Запустить перевод"
                    Toast.makeText(this, "Перевод остановлен.", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Сначала выдайте разрешение поверх окон!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startOverlay() {
        isServiceRunning = true
        val btnStart = findViewById<Button>(R.id.btnStart)
        btnStart.text = "Остановить перевод"
    }

    override fun onResume() {
        super.onResume()
        if (Settings.canDrawOverlays(this)) {
            tvStatus.text = "Статус: Разрешение поверх окон ✅"
        } else {
            tvStatus.text = "Статус: Нужно разрешение ❌"
        }
    }
}
