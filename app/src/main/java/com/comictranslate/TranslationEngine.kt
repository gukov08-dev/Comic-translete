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
    var isLoaded = false
    var errorMessage = "Неизвестная ошибка" // Будем хранить текст ошибки здесь

    fun init() {
        try {
            ortEnv = OrtEnvironment.getEnvironment()
            val modelDir = File(context.filesDir, "models")
            val encoderFile = File(modelDir, "encoder_model_quantized.onnx")
            val decoderFile = File(modelDir, "decoder_model_merged_quantized.onnx")
            val tokenizerFile = File(modelDir, "tokenizer.json")

            if (encoderFile.exists() && decoderFile.exists() && tokenizerFile.exists()) {
                Log.d("TranslationEngine", "Начинаем загрузку ONNX сессий...")
                encoderSession = ortEnv?.createSession(encoderFile.absolutePath)
                decoderSession = ortEnv?.createSession(decoderFile.absolutePath)
                tokenizer = HuggingFaceTokenizer.newInstance(tokenizerFile.toPath())
                Log.d("TranslationEngine", "Модели ONNX успешно загружены в память")
                isLoaded = true
                errorMessage = ""
            } else {
                errorMessage = "Файлы моделей отсутствуют на диске"
                Log.e("TranslationEngine", errorMessage)
            }
        } catch (e: Exception) {
            errorMessage = "Ошибка ONNX: ${e.message}"
            Log.e("TranslationEngine", "КРИТИЧЕСКАЯ ОШИБКА загрузки ONNX", e)
            isLoaded = false
        }
    }

    // ... (остальной код translate, translateSentence и release оставляем без изменений) ...

    fun translate(text: String): String {
        if (text.isBlank()) return ""
        if (!isLoaded) return "[Ошибка: Модель не загружена]"
        
        val encoder = encoderSession ?: return "[Ошибка: Энкодер пуст]"
        val decoder = decoderSession ?: return "[Ошибка: Декодер пуст]"
        val tok = tokenizer ?: return "[Ошибка: Токенизатор пуст]"

        try {
            val sentences = text.split(".", "!", "?", "\n").filter { it.isNotBlank() }
            val result = StringBuilder()

            for (sentence in sentences) {
                val translatedSentence = translateSentence(sentence, encoder, decoder, tok)
                result.append(translatedSentence).append("\n")
            }
            return result.toString().trim()
        } catch (e: Exception) {
            Log.e("TranslationEngine", "Ошибка перевода", e)
            return "Ошибка перевода: ${e.message}"
        }
    }

    private fun translateSentence(sentence: String, encoder: OrtSession, decoder: OrtSession, tok: HuggingFaceTokenizer): String {
        val env = ortEnv ?: return ""
        
        val encoding = tok.encode(sentence)
        val inputIds = encoding.ids
        val attentionMask = encoding.attentionMask
        val shape = longArrayOf(1, inputIds.size.toLong())
        
        OnnxTensor.createTensor(env, LongBuffer.wrap(inputIds), shape).use { inputIdsTensor ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(attentionMask), shape).use { attentionMaskTensor ->
                val encoderInputs = mapOf(
                    "input_ids" to inputIdsTensor,
                    "attention_mask" to attentionMaskTensor
                )
                encoder.run(encoderInputs).use { encoderResult ->
                    val encoderHiddenState = encoderResult[0] as OnnxTensor
                    var generatedTokens = mutableListOf(65000L) 
                    val maxLength = 512
                    var isFinished = false

                    for (i in 0 until maxLength) {
                        val currentShape = longArrayOf(1, generatedTokens.size.toLong())
                        val decoderInputIds = generatedTokens.toLongArray()

                        OnnxTensor.createTensor(env, LongBuffer.wrap(decoderInputIds), currentShape).use { decoderInputTensor ->
                            val decoderInputs = mutableMapOf(
                                "input_ids" to decoderInputTensor,
                                "encoder_hidden_states" to encoderHiddenState
                            )
                            decoderInputs["encoder_attention_mask"] = attentionMaskTensor

                            decoder.run(decoderInputs).use { decoderResult ->
                                val logits = decoderResult[0] as OnnxTensor
                                val logitsArray = logits.floatBuffer.array()
                                val vocabSize = logitsArray.size / generatedTokens.size
                                val lastTokenLogitsOffset = (generatedTokens.size - 1) * vocabSize
                                
                                var maxLogit = -Float.MAX_VALUE
                                var maxIndex = 0
                                for (j in 0 until vocabSize) {
                                    val valAtIndex = logitsArray[lastTokenLogitsOffset + j]
                                    if (valAtIndex > maxLogit) {
                                        maxLogit = valAtIndex
                                        maxIndex = j
                                    }
                                }
                                generatedTokens.add(maxIndex.toLong())
                                if (maxIndex == 0 || maxIndex == 1) isFinished = true
                            }
                        }
                        if (isFinished) break
                    }
                    return tok.decode(generatedTokens.toLongArray()) ?: ""
                }
            }
        }
    }

    fun release() {
        encoderSession?.close()
        decoderSession?.close()
        ortEnv?.close()
        tokenizer?.close()
    }
}
