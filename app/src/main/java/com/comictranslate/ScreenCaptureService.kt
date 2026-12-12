package com.comictranslate

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.view.WindowManager
import kotlinx.coroutines.*

class ScreenCaptureService : Service() {
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private lateinit var ocrEngine: OcrEngine
    private lateinit var translationEngine: TranslationEngine
    private lateinit var modelDownloader: ModelDownloader
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            super.onStop()
            virtualDisplay?.release()
            mediaProjection?.unregisterCallback(this)
            stopSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        ocrEngine = OcrEngine(this)
        ocrEngine.init()
        translationEngine = TranslationEngine(this)
        modelDownloader = ModelDownloader(this)
        
        // 1. Скачиваем модели
        serviceScope.launch {
            OverlayManager.updateTranslation("Проверка моделей перевода...")
            val success = modelDownloader.downloadIfNeeded { progress ->
                OverlayManager.updateTranslation(progress)
            }
            
            if (success) {
                OverlayManager.updateTranslation("Загрузка моделей в память (это займет время)...")
                // 2. Даем время (2 секунды) на отрисовку текста, затем грузим в фоне
                delay(500) 
                
                withContext(Dispatchers.Default) {
                    translationEngine.init()
                }
                
                if (translationEngine.isLoaded) {
                    OverlayManager.updateTranslation("Модели готовы! Нажмите PER для перевода.")
                    // Только теперь показываем кнопку PER
                    OverlayManager.show(context = this@ScreenCaptureService)
                } else {
                    OverlayManager.updateTranslation("Ошибка: не хватило памяти для загрузки моделей.")
                }
            } else {
                OverlayManager.updateTranslation("Ошибка скачивания моделей.")
            }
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
                e.printStackTrace()
                stopSelf()
            }
        } else {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun setupVirtualDisplay() {
        val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            android.util.DisplayMetrics().apply {
                widthPixels = bounds.width()
                heightPixels = bounds.height()
                densityDpi = resources.displayMetrics.densityDpi
            }
        } else {
            resources.displayMetrics
        }

        imageReader = ImageReader.newInstance(metrics.widthPixels, metrics.heightPixels, PixelFormat.RGBA_8888, 2)
        
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "ScreenCapture",
            metrics.widthPixels, metrics.heightPixels, metrics.densityDpi,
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
    }

    private fun captureAndProcess() {
        val image = imageReader?.acquireLatestImage() ?: return
        try {
            val planes = image.planes
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * image.width
            
            val bitmap = Bitmap.createBitmap(image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(buffer)

            val finalBitmap = Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)

            val text = ocrEngine.recognizeText(finalBitmap)
            
            // Переводим в фоновом потоке, чтобы не вешать интерфейс
            serviceScope.launch(Dispatchers.Default) {
                val translatedText = translationEngine.translate(text)
                withContext(Dispatchers.Main) {
                    OverlayManager.updateTranslation(translatedText)
                }
            }

        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            image.close()
        }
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
        serviceScope.cancel()
        ocrEngine.release()
        translationEngine.release()
        virtualDisplay?.release()
        mediaProjection?.unregisterCallback(projectionCallback)
        mediaProjection?.stop()
        imageReader?.close()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
