package com.comictranslate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class OcrBlock(
    val text: String,
    val boundingBox: Rect
)

class OcrEngine(private val context: Context) {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    fun init() {}

    suspend fun recognizeBlocks(bitmap: Bitmap): List<OcrBlock> {
        // Пересчитываем координаты: ML Kit вернет px исходного bitmap
        // Нам нужно, чтобы он вернул px экрана
        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels

        val scaledBitmap = if (bitmap.width != screenW || bitmap.height != screenH) {
            Bitmap.createScaledBitmap(bitmap, screenW, screenH, false)
        } else {
            bitmap
        }

        val image = InputImage.fromBitmap(scaledBitmap, 0)

        return suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val blocks = mutableListOf<OcrBlock>()
                    for (block in visionText.textBlocks) {
                        val text = block.text.trim()
                        if (text.length < 4) continue
                        val box = block.boundingBox
                        if (box != null) {
                            blocks.add(OcrBlock(text, box))
                        }
                    }
                    cont.resume(blocks)
                }
                .addOnFailureListener {
                    cont.resume(emptyList())
                }
        }
    }

    fun release() {
        recognizer.close()
    }
}
