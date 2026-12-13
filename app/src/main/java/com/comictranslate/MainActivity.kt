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
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvProgress: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnDownloadModels: Button
    private lateinit var btnStart: Button
    private var isServiceRunning = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            Toast.makeText(this, "Разрешение получено, запускаем сервис...", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra("resultCode", result.resultCode)
                putExtra("data", result.data)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
                Toast.makeText(this, "Сервис запущен!", Toast.LENGTH_SHORT).show()
                startOverlay()
            } catch (e: Exception) {
                Toast.makeText(this, "Ошибка запуска: ${e.message}", Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(this, "Отменено пользователем", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvProgress = findViewById(R.id.tvProgress)
        progressBar = findViewById(R.id.progressBar)
        btnDownloadModels = findViewById(R.id.btnDownloadModels)
        btnStart = findViewById(R.id.btnStart)
        val btnOverlayPermission = findViewById<Button>(R.id.btnOverlayPermission)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        btnOverlayPermission.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(intent)
            } else {
                Toast.makeText(this, "Разрешение уже есть!", Toast.LENGTH_SHORT).show()
            }
        }

        btnDownloadModels.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Сначала выдайте разрешение поверх окон!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            btnDownloadModels.isEnabled = false
            progressBar.visibility = ProgressBar.VISIBLE
            tvProgress.visibility = TextView.VISIBLE
            
            val downloader = ModelDownloader(this)
            lifecycleScope.launch {
                val success = downloader.downloadIfNeeded { message, progress ->
                    runOnUiThread {
                        progressBar.progress = progress
                        tvProgress.text = "$message ($progress%)"
                    }
                }
                if (success) {
                    btnStart.isEnabled = true
                    btnDownloadModels.text = "Модели скачаны ✅"
                } else {
                    btnDownloadModels.isEnabled = true
                    progressBar.visibility = ProgressBar.GONE
                    tvProgress.visibility = TextView.GONE
                }
            }
        }

        btnStart.setOnClickListener {
            if (!isServiceRunning) {
                Toast.makeText(this, "Запрос разрешения на захват экрана...", Toast.LENGTH_SHORT).show()
                val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
            } else {
                OverlayManager.hide()
                stopService(Intent(this, ScreenCaptureService::class.java))
                isServiceRunning = false
                btnStart.text = "3. Запустить перевод"
                Toast.makeText(this, "Перевод остановлен.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startOverlay() {
        isServiceRunning = true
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
