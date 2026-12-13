package com.comictranslate

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.nio.LongBuffer

class TranslationEngine(private val context: Context) {
    private var ortEnv: OrtEnvironment? = null
    private var encoderSession: OrtSession? = null
    private var decoderSession: OrtSession? = null
    private var vocab: Map<String, Long> = emptyMap()
    private var reverseVocab: Map<Long, String> = emptyMap()
    
    var isLoaded = false
    var errorMessage = "Неизвестная ошибка"

    fun init() {
        try {
            ortEnv = OrtEnvironment.getEnvironment()
            val modelDir = File(context.filesDir, "models")
            val encoderFile = File(modelDir, "encoder_model_quantized.onnx")
            val decoderFile = File(modelDir, "decoder_model_merged_quantized.onnx")
            val tokenizerFile = File(modelDir, "tokenizer.json")

            if (encoderFile.exists() && decoderFile.exists() && tokenizerFile.exists()) {
                Log.d("TranslationEngine", "Загрузка ONNX сессий...")
                encoderSession = ortEnv?.createSession(encoderFile.absolutePath)
                decoderSession = ortEnv?.createSession(decoderFile.absolutePath)
                
                // Загружаем словарь из tokenizer.json вручную
                loadVocab(tokenizerFile)
                
                isLoaded = true
                errorMessage = ""
                Log.d("TranslationEngine", "Модели и словарь успешно загружены")
            } else {
                errorMessage = "Файлы моделей отсутствуют"
            }
        } catch (e: Exception) {
            errorMessage = "Ошибка ONNX: ${e.message}"
            Log.e("TranslationEngine", "Ошибка загрузки", e)
            isLoaded = false
        }
    }

    private fun loadVocab(file: File) {
        val jsonString = file.readText()
        val jsonObject = JSONObject(jsonString)
        val modelObj = jsonObject.getJSONObject("model")
        val vocabObj = modelObj.getJSONObject("vocab")
        
        val tempVocab = mutableMapOf<String, Long>()
        val tempReverse = mutableMapOf<Long, String>()
        
        val keys = vocabObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val id = vocabObj.getLong(key)
            tempVocab[key] = id
            tempReverse[id] = key
        }
        
        vocab = tempVocab
        reverseVocab = tempReverse
    }

    fun translate(text: String): String {
        if (text.isBlank()) return ""
        if (!isLoaded) return "[Ошибка: Модель не загружена]"
        
        val encoder = encoderSession ?: return "[Ошибка: Энкодер пуст]"
        val decoder = decoderSession ?: return "[Ошибка: Декодер пуст]"

        try {
            val sentences = text.split(".", "!", "?", "\n").filter { it.isNotBlank() }
            val result = StringBuilder()

            for (sentence in sentences) {
                val translatedSentence = translateSentence(sentence, encoder, decoder)
                result.append(translatedSentence).append("\n")
            }
            return result.toString().trim()
        } catch (e: Exception) {
            Log.e("TranslationEngine", "Ошибка перевода", e)
            return "Ошибка: ${e.message}"
        }
    }

    private fun tokenize(text: String): List<Long> {
        val tokens = mutableListOf<Long>()
        // Простая токенизация по словам (для базовой работы)
        // В реальном SentencePiece алгоритм сложнее, но для теста сойдет
        val words = text.toLowerCase().split(" ", ".", ",", "!", "?").filter { it.isNotBlank() }
        for (word in words) {
            // Ищем слово в словаре. Если нет - разбиваем на символы
            val tokenId = vocab[word] ?: vocab["▁$word"] ?: vocab["$word</w>"]
            if (tokenId != null) {
                tokens.add(tokenId)
            } else {
                // Разбиваем на символы, если слово неизвестно
                for (char in word) {
                    val charId = vocab[char.toString()]
                    if (charId != null) tokens.add(charId)
                }
            }
        }
        return tokens
    }

    private fun translateSentence(sentence: String, encoder: OrtSession, decoder: OrtSession): String {
        val env = ortEnv ?: return ""
        
        // 1. Токенизация
        val inputIds = tokenize(sentence).toLongArray()
        if (inputIds.isEmpty()) return ""
        
        val attentionMask = LongArray(inputIds.size) { 1L }
        val shape = longArrayOf(1, inputIds.size.toLong())
        
        // 2. Прогон через Энкодер
        OnnxTensor.createTensor(env, LongBuffer.wrap(inputIds), shape).use { inputIdsTensor ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(attentionMask), shape).use { attentionMaskTensor ->
                val encoderInputs = mapOf(
                    "input_ids" to inputIdsTensor,
                    "attention_mask" to attentionMaskTensor
                )
                encoder.run(encoderInputs).use { encoderResult ->
                    val encoderHiddenState = encoderResult[0] as OnnxTensor

                    // 3. Генерация текста
                    var generatedTokens = mutableListOf(65000L) // pad_token
                    val maxLength = 100

                    for (i in 0 until maxLength) {
                        val currentShape = longArrayOf(1, generatedTokens.size.toLong())
                        val decoderInputIds = generatedTokens.toLongArray()

                        OnnxTensor.createTensor(env, LongBuffer.wrap(decoderInputIds), currentShape).use { decoderInputTensor ->
                            val decoderInputs = mutableMapOf(
                                "input_ids" to decoderInputTensor,
                                "encoder_hidden_states" to encoderHiddenState,
                                "encoder_attention_mask" to attentionMaskTensor
                            )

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
                                if (maxIndex == 0 || maxIndex == 1) break // eos_token
                            }
                        }
                    }

                    // 4. Декодируем обратно
                    val outputText = StringBuilder()
                    for (token in generatedTokens.drop(1)) {
                        val word = reverseVocab[token]
                        if (word != null && word != "<pad>" && word != "</s>") {
                            outputText.append(word.replace("▁", " "))
                        }
                    }
                    return outputText.toString().trim()
                }
            }
        }
    }

    fun release() {
        encoderSession?.close()
        decoderSession?.close()
        ortEnv?.close()
    }
}
