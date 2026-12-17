package com.comictranslate

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class OverlayManager {

    companion object {
        @Volatile
        var captureRequested = false

        private var translationView: TextView? = null
        private var scrollView: ScrollView? = null
        private var windowManager: WindowManager? = null
        private var textWindowView: View? = null
        private var floatingButton: Button? = null

        // Логи только в системный лог, не на экран
        fun log(message: String) {
            android.util.Log.d("ComicTranslate", message)
        }

        fun updateTranslation(text: String) {
            translationView?.post {
                translationView?.text = text
                textWindowView?.visibility = View.VISIBLE
                scrollView?.post { scrollView?.fullScroll(View.FOCUS_DOWN) }
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        fun show(serviceContext: Context) {
            if (floatingButton != null) return

            windowManager = serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            // --- 1. Кнопка PER ---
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
                                }, 1000)
                            }
                            return true
                        }
                    }
                    return false
                }
            })

            windowManager?.addView(button, paramsBtn)

            // --- 2. Компактное окно перевода ---
            val container = LinearLayout(serviceContext).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(0xDD000000.toInt())
                setPadding(16, 16, 16, 16)
            }

            val closeBtn = Button(serviceContext).apply {
                text = "X"
                textSize = 14f
                setBackgroundColor(Color.RED)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { gravity = Gravity.END }
                setOnClickListener { textWindowView?.visibility = View.GONE }
            }

            translationView = TextView(serviceContext).apply {
                setTextColor(Color.WHITE)
                textSize = 15f
                typeface = Typeface.SANS_SERIF
                text = "Нажмите PER для перевода..."
                setPadding(0, 8, 0, 0)
            }

            scrollView = ScrollView(serviceContext).apply {
                addView(translationView)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    400 // Ограничиваем высоту окна
                )
            }

            container.addView(closeBtn)
            container.addView(scrollView)

            val paramsText = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            )
            paramsText.gravity = Gravity.BOTTOM
            paramsText.y = 80

            textWindowView = container
            textWindowView?.visibility = View.GONE
            windowManager?.addView(textWindowView, paramsText)
        }

        fun hide() {
            windowManager?.let { wm ->
                floatingButton?.let { try { wm.removeView(it) } catch (e: Exception) {} }
                textWindowView?.let { try { wm.removeView(it) } catch (e: Exception) {} }
            }
            floatingButton = null
            textWindowView = null
            translationView = null
            scrollView = null
        }
    }
}
