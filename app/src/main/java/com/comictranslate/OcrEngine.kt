package com.comictranslate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream

class OcrEngine(private val context: Context) {
    private var tessBaseApi: TessBaseAPI? = null

    fun init() {
        val dataDir = File(context.filesDir, "tesseract")
        val tessDataDir = File(dataDir, "tessdata")
        if (!tessDataDir.exists()) tessDataDir.mkdirs()

        val modelFile = File(tessDataDir, "eng.traineddata")
        if (!modelFile.exists()) {
            try {
                context.assets.open("tessdata/eng.traineddata").use { input ->
                    FileOutputStream(modelFile).use { output -> input.copyTo(output) }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        tessBaseApi = TessBaseAPI()
        tessBaseApi?.init(dataDir.absolutePath, "eng")
    }

    fun recognizeText(bitmap: Bitmap): String {
        val processed = preprocessImage(bitmap)
        tessBaseApi?.setImage(processed)
        val raw = tessBaseApi?.utF8Text ?: ""
        return filterGarbage(raw)
    }

    private fun preprocessImage(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val processed = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val contrast = 2.0f
        val brightness = -30f
        for (x in 0 until w) {
            for (y in 0 until h) {
                val pixel = bitmap.getPixel(x, y)
                var r = Color.red(pixel)
                var g = Color.green(pixel)
                var b = Color.blue(pixel)
                r = ((r - 128) * contrast + 128 + brightness).toInt().coerceIn(0, 255)
                g = ((g - 128) * contrast + 128 + brightness).toInt().coerceIn(0, 255)
                b = ((b - 128) * contrast + 128 + brightness).toInt().coerceIn(0, 255)
                val gray = (r * 0.299 + g * 0.587 + b * 0.114).toInt().coerceIn(0, 255)
                processed.setPixel(x, y, if (gray > 128) Color.WHITE else Color.BLACK)
            }
        }
        return processed
    }

    private fun filterGarbage(text: String): String {
        val ignoreWords = setOf(
            "Sinner", "Sin", "LV", "NO", "HP", "SP", "E.G.O", "EGO",
            "Event", "Notifs", "System", "Notifs", "Abord", "Mephistopheles",
            "WIN", "LOSE", "Close", "Back", "OK", "Cancel", "Next", "Skip",
            "Auto", "On", "Off", "Story", "Drive", "Extract", "Dispense",
            "Window", "Menu", "Setting", "Settings", "Reward", "Login",
            "Present", "Mail", "Refract", "Railway", "Mirror", "Dungeon",
            "Stage", "Level", "EXP", "Battle", "Start", "Continue"
        )

        val out = mutableListOf<String>()
        for (line in text.lines()) {
            val trimmed = line.trim()
            if (trimmed.length < 4) continue

            // Доля букв
            val letters = trimmed.count { it.isLetter() }
            if (letters < trimmed.length * 0.5) continue

            // Убираем строки, состоящие только из служебных слов
            val words = trimmed.split(Regex("\\s+"))
            val meaningful = words.count { it.length >= 4 && it.first().isLetter() }
            if (meaningful == 0) continue

            // Убираем строки, где много служебных слов
            val ignoreCount = words.count { it in ignoreWords }
            if (ignoreCount > words.size / 2) continue

            out.add(trimmed)
        }
        return out.joinToString("\n")
    }

    fun release() {
        tessBaseApi?.recycle()
        tessBaseApi = null
    }
}
