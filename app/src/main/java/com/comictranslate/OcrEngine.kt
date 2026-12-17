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
                    FileOutputStream(modelFile).use { output ->
                        input.copyTo(output)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        tessBaseApi = TessBaseAPI()
        tessBaseApi?.init(dataDir.absolutePath, "eng")
    }

    fun recognizeText(bitmap: Bitmap): String {
        val processedBitmap = preprocessImage(bitmap)
        tessBaseApi?.setImage(processedBitmap)
        return tessBaseApi?.utF8Text ?: ""
    }

    private fun preprocessImage(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val processed = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        val contrast = 2.0f
        val brightness = -30f

        for (x in 0 until width) {
            for (y in 0 until height) {
                val pixel = bitmap.getPixel(x, y)
                var r = Color.red(pixel)
                var g = Color.green(pixel)
                var b = Color.blue(pixel)

                r = ((r - 128) * contrast + 128 + brightness).toInt().coerceIn(0, 255)
                g = ((g - 128) * contrast + 128 + brightness).toInt().coerceIn(0, 255)
                b = ((b - 128) * contrast + 128 + brightness).toInt().coerceIn(0, 255)

                val gray = (r * 0.299 + g * 0.587 + b * 0.114).toInt().coerceIn(0, 255)
                val finalColor = if (gray > 128) Color.WHITE else Color.BLACK

                processed.setPixel(x, y, finalColor)
            }
        }
        return processed
    }

    fun release() {
        tessBaseApi?.recycle()
        tessBaseApi = null
    }
}
