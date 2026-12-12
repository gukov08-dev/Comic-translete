package com.comictranslate

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import java.io.File
import java.nio.LongBuffer

class TranslationEngine(private val context: Context) {
    private var ortEnv: OrtEnvironment? = null
    private var encoderSession: OrtSession? = null
    private var decoderSession: OrtSession? = null
    private var tokenizer: HuggingFaceTokenizer? = null

    fun init() {
        ortEnv = OrtEnvironment.getEnvironment()
        val modelDir = File(context.filesDir, "models")
        val encoderFile = File(modelDir, "encoder_model_quantized.onnx")
        val decoderFile = File(modelDir, "decoder_model_merged_quantized.onnx")
        val tokenizerFile = File(modelDir, "tokenizer.json")

        if (encoderFile.exists() && decoderFile.exists() && tokenizerFile.exists()) {
            try {
                encoderSession = ortEnv?.createSession(encoderFile.absolutePath)
                decoderSession = ortEnv?.createSession(decoderFile.absolutePath)
                
                // Загружаем токенизатор
                tokenizer = HuggingFaceTokenizer.newInstance(tokenizerFile.toPath())
                
                Log.d("TranslationEngine", "Модели и токенизатор ONNX успешно загружены")
            } catch (e: Exception) {
                Log.e("TranslationEngine", "Ошибка загрузки ONNX", e)
            }
        } else {
            Log.d("TranslationEngine", "Модели не найдены.")
        }
    }

    fun translate(text: String): String {
        if (text.isBlank()) return ""
        val encoder = encoderSession
        val decoder = decoderSession
        val tok = tokenizer

        if (encoder == null || decoder == null || tok == null) {
            return "[Модель еще не загружена] $text"
        }

        try {
            // 1. Разбиваем текст на предложения (чтобы не перегрузить модель)
            val sentences = text.split(".", "!", "?", "\n").filter { it.isNotBlank() }
            val result = StringBuilder()

            for (sentence in sentences) {
                // 2. Токенизация (текст -> числа)
                val encoding = tok.encode(sentence)
                val inputIds = encoding.ids
                val attentionMask = encoding.attentionMask

                // 3. Подготовка тензоров для ONNX
                val shape = longArrayOf(1, inputIds.size.toLong())
                val inputIdsTensor = OnnxTensor.createTensor(ortEnv, LongBuffer.wrap(inputIds), shape)
                val attentionMaskTensor = OnnxTensor.createTensor(ortEnv, LongBuffer.wrap(attentionMask), shape)

                // 4. Прогон через Encoder
                val encoderInputs = mapOf(
                    "input_ids" to inputIdsTensor,
                    "attention_mask" to attentionMaskTensor
                )
                val encoderResult = encoder.run(encoderInputs)
                val encoderHiddenState = encoderResult[0] as OnnxTensor

                // 5. Прогон через Decoder (генерация перевода)
                // Для простоты мы не делаем пошаговую генерацию (beam search), 
                // а используем простой старт с токена начала перевода
                val decoderStartToken = tok.encode("").ids // Заглушка, правильный токен начала зависит от модели
                
                // ВНИМАНИЕ: Это упрощенная версия. Полноценная генерация требует цикла.
                // Пока что мы просто вернем заглушку, чтобы проверить, что тензоры работают без падений.
                
                encoderHiddenState.close()
                inputIdsTensor.close()
                attentionMaskTensor.close()
                
                result.append("[Тест ONNX] ").append(sentence).append("\n")
            }
            return result.toString()
        } catch (e: Exception) {
            Log.e("TranslationEngine", "Ошибка перевода", e)
            return "Ошибка перевода: ${e.message}"
        }
    }

    fun release() {
        encoderSession?.close()
        decoderSession?.close()
        ortEnv?.close()
        tokenizer?.close()
    }
}
