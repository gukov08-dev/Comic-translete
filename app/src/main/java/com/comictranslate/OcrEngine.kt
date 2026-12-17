package com.comictranslate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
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
        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels

        // Проверяем ориентацию bitmap vs экран
        val bitmapIsLandscape = bitmap.width > bitmap.height
        val screenIsLandscape = screenW > screenH

        // Если ориентации не совпадают — поворачиваем bitmap
        val rotatedBitmap = if (bitmapIsLandscape != screenIsLandscape) {
            if (screenIsLandscape) {
                // экран альбомный, bitmap портретный -> поворачиваем на -90
                rotate(bitmap, -90f)
            } else {
                // экран портретный, bitmap альбомный -> поворачиваем на 90
                rotate(bitmap, 90f)
            }
        } else {
            bitmap
        }

        val scaledBitmap = if (rotatedBitmap.width != screenW || rotatedBitmap.height != screenH) {
            Bitmap.createScaledBitmap(rotatedBitmap, screenW, screenH, false)
        } else {
            rotatedBitmap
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

    private fun rotate(source: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix()
        matrix.postRotate(degrees)
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun release() {
        recognizer.close()
    }
}
