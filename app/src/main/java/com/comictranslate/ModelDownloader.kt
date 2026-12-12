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

    suspend fun downloadIfNeeded(onProgress: (String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val modelDir = File(context.filesDir, "models")
        if (!modelDir.exists()) modelDir.mkdirs()

        val encoderFile = File(modelDir, "encoder_model_quantized.onnx")
        val decoderFile = File(modelDir, "decoder_model_merged_quantized.onnx")
        val tokenizerFile = File(modelDir, "tokenizer.json")

        if (encoderFile.exists() && decoderFile.exists() && tokenizerFile.exists()) {
            return@withContext true
        }

        try {
            onProgress("Скачивание токенизатора...")
            downloadFile(tokenizerUrl, tokenizerFile)
            
            onProgress("Скачивание энкодера...")
            downloadFile(modelUrl, encoderFile)
            
            onProgress("Скачивание декодера...")
            downloadFile(decoderUrl, decoderFile)
            
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun downloadFile(urlString: String, destFile: File) {
        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connect()

        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            throw Exception("Ошибка скачивания: ${connection.responseCode}")
        }

        connection.inputStream.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        }
    }
}
