package com.comictranslate

import android.app.*
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.*

class ScreenCaptureService : Service() {
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private lateinit var ocrEngine: OcrEngine
    private lateinit var translationEngine: TranslationEngine
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            super.onStop()
            OverlayManager.log("MediaProjection остановлен")
            virtualDisplay?.release()
            mediaProjection?.unregisterCallback(this)
            stopSelf()
        }
    }

    private val configCallbacks = object : ComponentCallbacks2 {
        override fun onConfigurationChanged(newConfig: Configuration) {
            OverlayManager.log("onConfigChanged: orientation=${newConfig.orientation}")
            recreateVirtualDisplay()
        }
        override fun onLowMemory() {}
        override fun onTrimMemory(level: Int) {}
    }

    override fun onCreate() {
        super.onCreate()
        OverlayManager.show(this)
        OverlayManager.log("Сервис запущен")
        ocrEngine = OcrEngine(this)
        ocrEngine.init()
        translationEngine = TranslationEngine(this)
        application.registerComponentCallbacks(configCallbacks)

        serviceScope.launch(Dispatchers.IO) {
            translationEngine.init()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundService()
        val resultCode = intent?.getIntExtra("resultCode", 0) ?: 0
        val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra("data", Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra("data")
        }

        if (data != null) {
            try {
                val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                mediaProjection = projectionManager.getMediaProjection(resultCode, data)
                mediaProjection?.registerCallback(projectionCallback, null)
                setupVirtualDisplay()
            } catch (e: Exception) {
                OverlayManager.log("Ошибка start: ${e.message}")
                e.printStackTrace()
                stopSelf()
            }
        } else {
            OverlayManager.log("Ошибка: data == null")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun recreateVirtualDisplay() {
        val projection = mediaProjection ?: return
        try {
            val dm = resources.displayMetrics
            val width = dm.widthPixels
            val height = dm.heightPixels
            val density = dm.densityDpi

            OverlayManager.log("recreate: ${width}x${height}")

            val newReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            val newDisplay = projection.createVirtualDisplay(
                "ScreenCapture",
                width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                newReader.surface, null, null
            )

            val oldDisplay = virtualDisplay
            val oldReader = imageReader
            virtualDisplay = newDisplay
            imageReader = newReader
            oldDisplay?.release()
            oldReader?.close()
        } catch (e: Exception) {
            OverlayManager.log("Ошибка recreate: ${e.message}")
        }
    }

    private fun setupVirtualDisplay() {
        try {
            val dm = resources.displayMetrics
            val width = dm.widthPixels
            val height = dm.heightPixels
            val density = dm.densityDpi

            OverlayManager.log("setup: ${width}x${height} density=$density")

            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "ScreenCapture",
                width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface, null, null
            )

            serviceScope.launch {
                while (isActive) {
                    if (OverlayManager.captureRequested) {
                        OverlayManager.captureRequested = false
                        captureAndProcess()
                    }
                    delay(100)
                }
            }
        } catch (e: Exception) {
            OverlayManager.log("Ошибка setup: ${e.message}")
            e.printStackTrace()
        }
    }

    private fun captureAndProcess() {
        val image = imageReader?.acquireLatestImage() ?: run {
            OverlayManager.log("imageReader null")
            return
        }
        try {
            val planes = image.planes
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * image.width

            val bitmap = Bitmap.createBitmap(image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(buffer)
            val finalBitmap = Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)

            serviceScope.launch(Dispatchers.Default) {
                var blocks = ocrEngine.recognizeBlocks(finalBitmap)

                val hasRotatedBlocks = blocks.any { it.boundingBox.height() > it.boundingBox.width() }

                if (hasRotatedBlocks) {
                    OverlayManager.log("Blocks rotated, retry OCR 90°")
                    val rotated = rotateBitmap(finalBitmap, 90f)
                    blocks = ocrEngine.recognizeBlocks(rotated)
                }

                if (blocks.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        OverlayManager.updateTranslation("Текст не найден")
                    }
                    return@launch
                }

                OverlayManager.log("OCR blocks: ${blocks.size}")

                val translatedBlocks = mutableListOf<Pair<Rect, String>>()
                for (block in blocks) {
                    val translated = translationEngine.translateBlock(block.text)
                    if (translated.isNotBlank()) {
                        translatedBlocks.add(Pair(block.boundingBox, translated))
                    }
                }

                withContext(Dispatchers.Main) {
                    OverlayManager.clearBlocks(this@ScreenCaptureService)
                    OverlayManager.showBlocks(this@ScreenCaptureService, translatedBlocks)
                }
            }

        } catch (e: Exception) {
            OverlayManager.log("Ошибка capture: ${e.message}")
            e.printStackTrace()
        } finally {
            image.close()
        }
    }

    private fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix()
        matrix.postRotate(degrees)
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun startForegroundService() {
        val channelId = "screen_capture"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Захват экрана", NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId).setContentTitle("ComicTranslate").setSmallIcon(android.R.drawable.ic_menu_camera).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("ComicTranslate").setSmallIcon(android.R.drawable.ic_menu_camera).build()
        }
        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        application.unregisterComponentCallbacks(configCallbacks)
        serviceScope.cancel()
        if (::ocrEngine.isInitialized) ocrEngine.release()
        if (::translationEngine.isInitialized) translationEngine.release()
        virtualDisplay?.release()
        mediaProjection?.unregisterCallback(projectionCallback)
        mediaProjection?.stop()
        imageReader?.close()
        OverlayManager.clearBlocks(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
