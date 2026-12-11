package com.comictranslate

import android.content.Intent
import android.net.Uri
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
        // Вот здесь мы явно указываем разметку
        setContentView(R.layout.activity_main)

        overlayManager = OverlayManager(this)
        tvStatus = findViewById(R.id.tvStatus)
        val btnOverlayPermission = findViewById<Button>(R.id.btnOverlayPermission)
        val btnStart = findViewById<Button>(R.id.btnStart)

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

        btnStart.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                overlayManager.show()
                Toast.makeText(this, "Кнопка PER добавлена на экран.", Toast.LENGTH_LONG).show()
                moveTaskToBack(true)
            } else {
                Toast.makeText(this, "Сначала выдайте разрешение поверх окон!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (Settings.canDrawOverlays(this)) {
            tvStatus.text = "Статус: Разрешение получено ✅"
        } else {
            tvStatus.text = "Статус: Нужно разрешение ❌"
        }
    }
}
