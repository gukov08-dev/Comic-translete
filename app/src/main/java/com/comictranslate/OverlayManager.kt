package com.comictranslate

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView

class OverlayManager {

    companion object {
        @Volatile
        var captureRequested = false

        private var windowManager: WindowManager? = null
        private var floatingButton: Button? = null
        private val translationViews = mutableListOf<View>()
        private var infoTextView: TextView? = null

        fun log(message: String) {
            android.util.Log.d("ComicTranslate", message)
        }

        // Показываем текстовое сообщение (например, "Текст не найден")
        fun updateTranslation(text: String) {
            infoTextView?.post { infoTextView?.text = text }
        }

        // Показываем перевод поверх координат блоков
        fun showBlocks(serviceContext: Context, blocks: List<Pair<Rect, String>>) {
            val wm = serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            translationViews.forEach { try { wm.removeView(it) } catch (e: Exception) {} }
            translationViews.clear()

            for ((rect, text) in blocks) {
                if (text.isBlank()) continue
                val textView = TextView(serviceContext).apply {
                    this.text = text
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    typeface = Typeface.SANS_SERIF
                    setBackgroundColor(0xCC000000.toInt())
                    setPadding(12, 6, 12, 6)
                    maxLines = 4
                }
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT
                )
                params.gravity = Gravity.TOP or Gravity.START
                params.x = rect.left
                params.y = rect.top
                wm.addView(textView, params)
                translationViews.add(textView)
            }
        }

        fun clearBlocks(serviceContext: Context) {
            val wm = serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            translationViews.forEach { try { wm.removeView(it) } catch (e: Exception) {} }
            translationViews.clear()
        }

        @SuppressLint("ClickableViewAccessibility")
        fun show(serviceContext: Context) {
            if (floatingButton != null) return

            windowManager = serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            // Кнопка PER
            val button = Button(serviceContext).apply {
                text = "PER"
                textSize = 14f
                setBackgroundColor(0xFF6200EE.toInt())
                setTextColor(0xFFFFFFFF.toInt())
            }
            floatingButton = button

            val paramsBtn = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            )
            paramsBtn.gravity = Gravity.TOP or Gravity.START
            paramsBtn.x = 100
            paramsBtn.y = 300

            button.setOnTouchListener(object : View.OnTouchListener {
                private var initialX = 0
                private var initialY = 0
                private var initialTouchX = 0f
                private var initialTouchY = 0f
                private var isDrag = false

                override fun onTouch(v: View, event: MotionEvent): Boolean {
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            initialX = paramsBtn.x
                            initialY = paramsBtn.y
                            initialTouchX = event.rawX
                            initialTouchY = event.rawY
                            isDrag = false
                            button.setBackgroundColor(0xFFFF0000.toInt())
                            return true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = (event.rawX - initialTouchX).toInt()
                            val dy = (event.rawY - initialTouchY).toInt()
                            if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                                isDrag = true
                                paramsBtn.x = initialX + dx
                                paramsBtn.y = initialY + dy
                                windowManager?.updateViewLayout(button, paramsBtn)
                            }
                            return true
                        }
                        MotionEvent.ACTION_UP -> {
                            button.setBackgroundColor(0xFF6200EE.toInt())
                            if (!isDrag) {
                                button.text = "WAIT"
                                button.isEnabled = false
                                captureRequested = true
                                button.postDelayed({
                                    button.text = "PER"
                                    button.isEnabled = true
                                }, 1500)
                            }
                            return true
                        }
                    }
                    return false
                }
            })

            windowManager?.addView(button, paramsBtn)

            // Небольшое информационное окно снизу (для статусов)
            infoTextView = TextView(serviceContext).apply {
                setTextColor(Color.WHITE)
                textSize = 13f
                setBackgroundColor(0xAA000000.toInt())
                setPadding(16, 8, 16, 8)
                text = "Нажмите PER для перевода"
            }
            val paramsInfo = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            )
            paramsInfo.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            paramsInfo.y = 60
            windowManager?.addView(infoTextView, paramsInfo)
        }

        fun hide() {
            windowManager?.let { wm ->
                floatingButton?.let { try { wm.removeView(it) } catch (e: Exception) {} }
                infoTextView?.let { try { wm.removeView(it) } catch (e: Exception) {} }
                translationViews.forEach { try { wm.removeView(it) } catch (e: Exception) {} }
            }
            floatingButton = null
            infoTextView = null
            translationViews.clear()
        }
    }
}
