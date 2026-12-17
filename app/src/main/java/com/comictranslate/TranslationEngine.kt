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

            val conditions = DownloadConditions.Builder().build()
            translator?.downloadModelIfNeeded(conditions)?.await()

            isLoaded = true
            errorMessage = ""
        } catch (e: Exception) {
            errorMessage = "Ошибка ML Kit: ${e.message}"
            isLoaded = false
        }
    }

    suspend fun translate(text: String): String {
        if (text.isBlank()) return ""
        if (!isLoaded || translator == null) return "[Ошибка: Модель не загружена]"

        try {
            // 1. Предобработка глоссарием
            val pre = Glossary.applyPre(text)
            // 2. Перевод
            val translated = translator?.translate(pre)?.await() ?: ""
            // 3. Постобработка
            return Glossary.applyPost(translated).trim()
        } catch (e: Exception) {
            return "Ошибка перевода: ${e.message}"
        }
    }

    fun release() {
        translator?.close()
    }
}
