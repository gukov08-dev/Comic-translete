package com.comictranslate

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button

class OverlayManager(private val context: Context) {

    companion object {
        @Volatile
        var captureRequested = false
    }

    private var windowManager: WindowManager? = null
    private var floatingView: View? = null
    private var isShowing = false

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (isShowing) return
        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        
        val button = Button(context).apply {
            text = "PER"
            textSize = 14f
            setBackgroundColor(0xFF6200EE.toInt())
            setTextColor(0xFFFFFFFF.toInt())
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )

        params.gravity = Gravity.TOP or Gravity.START
        params.x = 100
        params.y = 300

        button.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isDrag = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isDrag = false
                        
                        // Визуальный отклик при нажатии
                        button.setBackgroundColor(0xFFFF0000.toInt()) // Красный
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            isDrag = true
                            params.x = initialX + dx
                            params.y = initialY + dy
                            windowManager?.updateViewLayout(floatingView, params)
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        button.setBackgroundColor(0xFF6200EE.toInt()) // Возвращаем фиолетовый
                        
                        if (!isDrag) {
                            // Меняем текст на время захвата
                            button.text = "WAIT"
                            button.isEnabled = false
                            
                            captureRequested = true // Отправляем сигнал сервису
                            
                            // Возвращаем кнопку в исходное состояние через 1 секунду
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

        floatingView = button
        windowManager?.addView(floatingView, params)
        isShowing = true
    }

    fun hide() {
        if (!isShowing) return
        windowManager?.removeView(floatingView)
        floatingView = null
        isShowing = false
    }
}
