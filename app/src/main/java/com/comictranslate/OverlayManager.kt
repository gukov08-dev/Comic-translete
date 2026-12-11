package com.comictranslate

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class OverlayManager(private val context: Context) {

    companion object {
        @Volatile
        var captureRequested = false
        
        // Ссылка на окно с переводом (чтобы обновлять из сервиса)
        private var translationView: TextView? = null
        private var windowManager: WindowManager? = null
        private var textWindowView: View? = null

        fun updateTranslation(text: String) {
            translationView?.post {
                translationView?.text = text
                textWindowView?.visibility = View.VISIBLE
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        
        // --- 1. Создаем кнопку PER ---
        val button = Button(context).apply {
            text = "PER"
            textSize = 14f
            setBackgroundColor(0xFF6200EE.toInt())
            setTextColor(0xFFFFFFFF.toInt())
        }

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

        // --- 2. Создаем окно для перевода ---
        val scrollView = ScrollView(context).apply {
            setBackgroundColor(0xDD000000.toInt()) // Полупрозрачный черный
            setPadding(24, 24, 24, 24)
        }
        
        translationView = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            text = "Здесь будет перевод..."
        }
        
        scrollView.addView(translationView)

        val paramsText = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        paramsText.gravity = Gravity.BOTTOM
        paramsText.y = 100 // Отступ снизу
        
        textWindowView = scrollView
        textWindowView?.visibility = View.GONE // Скрыто до первого перевода
        windowManager?.addView(textWindowView, paramsText)
    }

    fun hide() {
        windowManager?.let { wm ->
            try { wm.removeView(textWindowView) } catch (e: Exception) {}
            try { wm.removeView(windowManager?.let { it }) } catch (e: Exception) {} // Remove button (using a trick since button var is local)
        }
        textWindowView = null
        translationView = null
    }
}
