package com.comictranslate

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.LongBuffer

class TranslationEngine(private val context: Context) {
    private var ortEnv: OrtEnvironment? = null
    private var encoderSession: OrtSession? = null
    private var decoderSession: OrtSession? = null

    fun init() {
        ortEnv = OrtEnvironment.getEnvironment()
        val modelDir = File(context.filesDir, "models")
        val encoderFile = File(modelDir, "encoder_model_quantized.onnx")
        val decoderFile = File(modelDir, "decoder_model_merged_quantized.onnx")

        if (encoderFile.exists() && decoderFile.exists()) {
            try {
                encoderSession = ortEnv?.createSession(encoderFile.absolutePath)
                decoderSession = ortEnv?.createSession(decoderFile.absolutePath)
                Log.d("TranslationEngine", "Модели ONNX успешно загружены")
            } catch (e: Exception) {
                Log.e("TranslationEngine", "Ошибка загрузки ONNX", e)
            }
        } else {
            Log.d("TranslationEngine", "Модели не найдены. Ожидаем скачивания.")
        }
    }

    fun translate(text: String): String {
        if (text.isBlank()) return ""
        
        // Пока что мы оставим заглушку [RU], но теперь она будет работать
        // ТОЛЬКО если модели загружены. В следующем шаге мы напишем сам инференс.
        if (encoderSession != null && decoderSession != null) {
            return "[RU - Модель загружена] " + text.take(50) // Заглушка, пока не напишем токенизатор
        } else {
            return "[Модель еще не загружена] $text"
        }
    }

    fun release() {
        encoderSession?.close()
        decoderSession?.close()
        ortEnv?.close()
    }
}
