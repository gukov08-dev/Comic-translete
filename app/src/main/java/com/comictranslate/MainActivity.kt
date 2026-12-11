package com.comictranslate

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var overlayManager: OverlayManager
    private lateinit var tvStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        overlayManager = OverlayManager(this)
        tvStatus = findViewById(R.id.tvStatus)
        val btnOverlayPermission = findViewById<Button>(R.id.btnOverlayPermission)
        val btnStart = findViewById<Button>(R.id.btnStart)

        // 1. Кнопка запроса разрешения на отрисовку поверх окон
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

        // 2. Кнопка запуска плавающего окна
        btnStart.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                overlayManager.show()
                Toast.makeText(this, "Кнопка PER добавлена на экран. Можете свернуть приложение.", Toast.LENGTH_LONG).show()
                // Сворачиваем приложение, чтобы проверить работу кнопки
                moveTaskToBack(true) 
            } else {
                Toast.makeText(this, "Сначала выдайте разрешение поверх окон!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Обновляем статус при возвращении в приложение
        if (Settings.canDrawOverlays(this)) {
            tvStatus.text = "Статус: Разрешение получено ✅"
        } else {
            tvStatus.text = "Статус: Нужно разрешение ❌"
        }
    }
}
