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
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            super.onStop()
            OverlayManager.log("MediaProjection остановлен пользователем")
            virtualDisplay?.release()
            mediaProjection?.unregisterCallback(this)
            stopSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        OverlayManager.show(this)
        OverlayManager.log("Сервис запущен. Инициализация движков...")

        try {
            ocrEngine = OcrEngine(this)
            ocrEngine.init()
            OverlayManager.log("OCR движок (Tesseract) загружен")
            
            translationEngine = TranslationEngine(this)
            
            serviceScope.launch(Dispatchers.IO) {
                OverlayManager.log("Начинаем загрузку модели ML Kit...")
                translationEngine.init()
                
                withContext(Dispatchers.Main) {
                    if (translationEngine.isLoaded) {
                        OverlayManager.log("Модель ML Kit готова. Готов к работе.")
                    } else {
                        OverlayManager.log("ОШИБКА ЗАГРУЗКИ: ${translationEngine.errorMessage}")
                    }
                }
            }
        } catch (e: Exception) {
            OverlayManager.log("КРИТИЧЕСКАЯ ОШИБКА В ONCREATE: ${e.message}")
            e.printStackTrace()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundService()
        OverlayManager.log("onStartCommand: получение разрешений...")
        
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
                OverlayManager.log("Создание VirtualDisplay...")
                setupVirtualDisplay()
                OverlayManager.log("VirtualDisplay создан успешно!")
            } catch (e: Exception) {
                OverlayManager.log("ОШИБКА MEDIA PROJECTION: ${e.message}")
                e.printStackTrace()
                stopSelf()
            }
        } else {
            OverlayManager.log("ОШИБКА: data == null")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun setupVirtualDisplay() {
        try {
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
                        OverlayManager.log("Нажата кнопка PER. Захват кадра...")
                        captureAndProcess()
                    }
                    delay(100)
                }
            }
        } catch (e: Exception) {
            OverlayManager.log("ОШИБКА В SETUP VIRTUAL DISPLAY: ${e.message}")
            e.printStackTrace()
        }
    }

    private fun captureAndProcess() {
        val image = imageReader?.acquireLatestImage() ?: run {
            OverlayManager.log("ОШИБКА: imageReader вернул null")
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
            
            // ОБРЕЗАЕМ ЭКРАН (убираем верхний и нижний интерфейс)
            // Отрезаем по 150 пикселей сверху и снизу
            val cropTop = 150
            val cropBottom = 150
            val croppedHeight = image.height - cropTop - cropBottom
            
            val finalBitmap = Bitmap.createBitmap(bitmap, 0, cropTop, image.width, croppedHeight)

            OverlayManager.log("Кадр захвачен. Распознавание текста (OCR)...")
            val text = ocrEngine.recognizeText(finalBitmap)
            OverlayManager.log("OCR завершен. Найдено символов: ${text.length}")
            
            if (text.isNotBlank()) {
                OverlayManager.log("Перевод в нейросети (займет пару секунд)...")
                serviceScope.launch(Dispatchers.Default) {
                    // Передаем текст ЦЕЛИКОМ
                    val translatedText = translationEngine.translate(text)
                    withContext(Dispatchers.Main) {
                        OverlayManager.updateTranslation(translatedText)
                    }
                }
            } else {
                OverlayManager.log("Текст не найден на экране.")
            }

        } catch (e: Exception) {
            OverlayManager.log("ОШИБКА ОБРАБОТКИ: ${e.message}")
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
        OverlayManager.log("Сервис остановлен.")
        serviceScope.cancel()
        if (::ocrEngine.isInitialized) ocrEngine.release()
        if (::translationEngine.isInitialized) translationEngine.release()
        virtualDisplay?.release()
        mediaProjection?.unregisterCallback(projectionCallback)
        mediaProjection?.stop()
        imageReader?.close()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
