package com.comictranslate

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class ModelDownloader(private val context: Context) {

    private val modelUrl = "https://huggingface.co/Xenova/opus-mt-en-ru/resolve/main/onnx/encoder_model_quantized.onnx"
    private val decoderUrl = "https://huggingface.co/Xenova/opus-mt-en-ru/resolve/main/onnx/decoder_model_merged_quantized.onnx"
    private val tokenizerUrl = "https://huggingface.co/Xenova/opus-mt-en-ru/resolve/main/tokenizer.json"

    suspend fun downloadIfNeeded(onProgress: (String, Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val modelDir = File(context.filesDir, "models")
        if (!modelDir.exists()) modelDir.mkdirs()

        val encoderFile = File(modelDir, "encoder_model_quantized.onnx")
        val decoderFile = File(modelDir, "decoder_model_merged_quantized.onnx")
        val tokenizerFile = File(modelDir, "tokenizer.json")

        if (encoderFile.exists() && decoderFile.exists() && tokenizerFile.exists()) {
            withContext(Dispatchers.Main) { onProgress("Модели уже скачаны", 100) }
            return@withContext true
        }

        try {
            withContext(Dispatchers.Main) { onProgress("Скачивание токенизатора...", 0) }
            downloadFile(tokenizerUrl, tokenizerFile) { p -> 
                withContext(Dispatchers.Main) { onProgress("Токенизатор: $p%", p / 10) } // токенизатор маленький, даем 10%
            }
            
            withContext(Dispatchers.Main) { onProgress("Скачивание энкодера...", 10) }
            downloadFile(modelUrl, encoderFile) { p -> 
                withContext(Dispatchers.Main) { onProgress("Энкодер: $p%", 10 + (p * 40 / 100)) } // энкодер 40%
            }
            
            withContext(Dispatchers.Main) { onProgress("Скачивание декодера...", 50) }
            downloadFile(decoderUrl, decoderFile) { p -> 
                withContext(Dispatchers.Main) { onProgress("Декодер: $p%", 50 + (p * 50 / 100)) } // декодер 50%
            }
            
            withContext(Dispatchers.Main) { onProgress("Готово!", 100) }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            withContext(Dispatchers.Main) { onProgress("Ошибка: ${e.message}", 0) }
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
