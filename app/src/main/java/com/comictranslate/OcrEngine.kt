package com.comictranslate

import android.content.Context
import android.graphics.Bitmap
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
        tessBaseApi?.setImage(bitmap)
        return tessBaseApi?.utF8Text ?: ""
    }

    fun release() {
        // В Tesseract4Android используется recycle() вместо end()
        tessBaseApi?.recycle()
        tessBaseApi = null
    }
}
