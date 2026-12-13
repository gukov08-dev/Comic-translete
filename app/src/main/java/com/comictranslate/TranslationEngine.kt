package com.comictranslate

import android.content.Context
import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

class TranslationEngine(private val context: Context) {
    private var translator: Translator? = null
    var isLoaded = false
    var errorMessage = "Неизвестная ошибка"

    suspend fun init() {
        try {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.RUSSIAN)
                .build()
            translator = Translation.getClient(options)

            val conditions = DownloadConditions.Builder()
                .build()
            
            Log.d("TranslationEngine", "Начинаем скачивание модели перевода ML Kit...")
            translator?.downloadModelIfNeeded(conditions)?.await()
            Log.d("TranslationEngine", "Модель ML Kit успешно скачана и готова к работе")
            
            isLoaded = true
            errorMessage = ""
        } catch (e: Exception) {
            errorMessage = "Ошибка ML Kit: ${e.message}"
            Log.e("TranslationEngine", "Ошибка загрузки ML Kit", e)
            isLoaded = false
        }
    }

    suspend fun translate(text: String): String {
        if (text.isBlank()) return ""
        if (!isLoaded || translator == null) return "[Ошибка: Модель не загружена]"

        try {
            // Разбиваем текст на предложения для лучшего качества
            val sentences = text.split(".", "!", "?", "\n").filter { it.isNotBlank() }
            val result = StringBuilder()

            for (sentence in sentences) {
                val translated = translator?.translate(sentence)?.await() ?: ""
                result.append(translated).append("\n")
            }
            return result.toString().trim()
        } catch (e: Exception) {
            Log.e("TranslationEngine", "Ошибка перевода", e)
            return "Ошибка перевода: ${e.message}"
        }
    }

    fun release() {
        translator?.close()
    }
}
