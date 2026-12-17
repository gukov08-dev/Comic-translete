package com.comictranslate

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView

class OverlayManager {

    companion object {
        @Volatile
        var captureRequested = false

        private var windowManager: WindowManager? = null
        private var floatingButton: Button? = null
        private var clearButton: Button? = null
        private var overlayContainer: FrameLayout? = null
        private val translationViews = mutableListOf<View>()

        fun log(message: String) {
            android.util.Log.d("ComicTranslate", message)
        }

        fun updateTranslation(text: String) {
            android.util.Log.d("ComicTranslate", text)
        }

        fun showBlocks(serviceContext: Context, blocks: List<Pair<Rect, String>>) {
            val wm = serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            // Очистить старые
            translationViews.forEach { try { overlayContainer?.removeView(it) } catch (e: Exception) {} }
            translationViews.clear()

            // Создать контейнер (один раз)
            if (overlayContainer == null) {
                val container = FrameLayout(serviceContext)
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT
                )
                container.layoutParams = params
                wm.addView(container, params)
                overlayContainer = container
            }

            val container = overlayContainer ?: return

            // Определяем ориентацию
            val orientation = serviceContext.resources.configuration.orientation
            val dm = serviceContext.resources.displayMetrics
            val screenW = dm.widthPixels
            val screenH = dm.heightPixels
            val isLandscape = orientation == Configuration.ORIENTATION_LANDSCAPE

            // Если ландшафт, но ширина меньше высоты — экран "перевёрнут" относительно физического
            // В этом случае нужно поменять оси местами и инвертировать
            val needRotate = isLandscape && screenW < screenH

            for ((rect, text) in blocks) {
                if (text.isBlank()) continue

                val textView = TextView(serviceContext).apply {
                    this.text = text
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    typeface = Typeface.SANS_SERIF
                    setBackgroundColor(0xEE000000.toInt())
                    setPadding(16, 10, 16, 10)
                    maxLines = 6
                }

                val lp = FrameLayout.LayoutParams(
                    rect.width().coerceAtLeast(300),
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )

                if (needRotate) {
                    // В ландшафте (когда экранная ширина < высоты) координаты нужно повернуть на 90° против часовой
                    // Проверим, как это выглядит — если не угадали направление, инвертируем
                    lp.leftMargin = rect.top
                    lp.topMargin = screenW - rect.right
                    lp.width = rect.height().coerceAtLeast(300)
                } else {
                    lp.leftMargin = rect.left
                    lp.topMargin = rect.top
                }

                container.addView(textView, lp)
                translationViews.add(textView)
            }
        }

        fun clearBlocks(serviceContext: Context) {
            translationViews.forEach { try { overlayContainer?.removeView(it) } catch (e: Exception) {} }
            translationViews.clear()
        }

        @SuppressLint("ClickableViewAccessibility")
        fun show(serviceContext: Context) {
            if (floatingButton != null) return

            windowManager = serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            // PER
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

            // CLEAR
            val clr = Button(serviceContext).apply {
                text = "CLEAR"
                textSize = 12f
                setBackgroundColor(0xFF333333.toInt())
                setTextColor(0xFFFFFFFF.toInt())
            }
            clearButton = clr

            val paramsClr = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            )
            paramsClr.gravity = Gravity.TOP or Gravity.START
            paramsClr.x = 100
            paramsClr.y = 380

            clr.setOnClickListener { clearBlocks(serviceContext) }

            windowManager?.addView(clr, paramsClr)

            button.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                paramsClr.x = paramsBtn.x
                paramsClr.y = paramsBtn.y + button.height + 10
                windowManager?.updateViewLayout(clr, paramsClr)
            }
        }

        fun hide() {
            windowManager?.let { wm ->
                floatingButton?.let { try { wm.removeView(it) } catch (e: Exception) {} }
                clearButton?.let { try { wm.removeView(it) } catch (e: Exception) {} }
                overlayContainer?.let { try { wm.removeView(it) } catch (e: Exception) {} }
            }
            floatingButton = null
            clearButton = null
            overlayContainer = null
            translationViews.clear()
        }
    }
}
