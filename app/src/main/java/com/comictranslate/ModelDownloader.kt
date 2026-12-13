package com.comictranslate

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class ModelDownloader(private val context: Context) {

    // ИЗМЕНЕННЫЕ ССЫЛКИ (без _merged и без _quantized)
    private val modelUrl = "https://huggingface.co/Xenova/opus-mt-en-ru/resolve/main/onnx/encoder_model.onnx"
    private val decoderUrl = "https://huggingface.co/Xenova/opus-mt-en-ru/resolve/main/onnx/decoder_model.onnx"
    private val tokenizerUrl = "https://huggingface.co/Xenova/opus-mt-en-ru/resolve/main/tokenizer.json"

    suspend fun downloadIfNeeded(onProgress: suspend (String, Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val modelDir = File(context.filesDir, "models")
        if (!modelDir.exists()) modelDir.mkdirs()

        val encoderFile = File(modelDir, "encoder_model.onnx")
        val decoderFile = File(modelDir, "decoder_model.onnx")
        val tokenizerFile = File(modelDir, "tokenizer.json")

        // Удаляем старые файлы, если они есть, чтобы не занимать место
        File(modelDir, "encoder_model_quantized.onnx").delete()
        File(modelDir, "decoder_model_merged_quantized.onnx").delete()

        if (encoderFile.exists() && decoderFile.exists() && tokenizerFile.exists()) {
            onProgress("Модели уже скачаны", 100)
            return@withContext true
        }

        try {
            onProgress("Скачивание токенизатора...", 0)
            downloadFile(tokenizerUrl, tokenizerFile) { p -> 
                kotlinx.coroutines.runBlocking { onProgress("Токенизатор: $p%", p / 10) }
            }
            
            onProgress("Скачивание энкодера (80 МБ)...", 10)
            downloadFile(modelUrl, encoderFile) { p -> 
                kotlinx.coroutines.runBlocking { onProgress("Энкодер: $p%", 10 + (p * 40 / 100)) }
            }
            
            onProgress("Скачивание декодера (80 МБ)...", 50)
            downloadFile(decoderUrl, decoderFile) { p -> 
                kotlinx.coroutines.runBlocking { onProgress("Декодер: $p%", 50 + (p * 50 / 100)) }
            }
            
            onProgress("Готово!", 100)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            onProgress("Ошибка: ${e.message}", 0)
            false
        }
    }

    private fun downloadFile(urlString: String, destFile: File, onProgress: (Int) -> Unit) {
        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connect()

        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            throw Exception("Ошибка сервера: ${connection.responseCode}")
        }

        val fileLength = connection.contentLength
        connection.inputStream.use { input ->
            FileOutputStream(destFile).use { output ->
                val data = ByteArray(4096)
                var total: Long = 0
                var count: Int
                while (input.read(data).also { count = it } != -1) {
                    total += count
                    output.write(data, 0, count)
                    if (fileLength > 0) {
                        val progress = (total * 100 / fileLength).toInt()
                        onProgress(progress)
                    }
                }
            }
        }
    }
}
