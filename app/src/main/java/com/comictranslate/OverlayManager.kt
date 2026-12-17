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
        @Volatile
        var clearRequested = false

        private var windowManager: WindowManager? = null
        private var floatingButton: Button? = null
        private var clearButton: Button? = null
        private val translationViews = mutableListOf<View>()
        private var infoTextView: TextView? = null

        fun log(message: String) {
            android.util.Log.d("ComicTranslate", message)
        }

        fun updateTranslation(text: String) {
            infoTextView?.post { infoTextView?.text = text }
        }

        fun showBlocks(serviceContext: Context, blocks: List<Pair<Rect, String>>) {
            val wm = serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            translationViews.forEach { try { wm.removeView(it) } catch (e: Exception) {} }
            translationViews.clear()

            val density = serviceContext.resources.displayMetrics.density
            val screenWidth = serviceContext.resources.displayMetrics.widthPixels

            for ((rect, text) in blocks) {
                if (text.isBlank()) continue

                // ПОВЕРХ ОРИГИНАЛА: rect.left, rect.top
                val xDp = (rect.left / density).toInt()
                val yDp = (rect.top / density).toInt()

                val textView = TextView(serviceContext).apply {
                    this.text = text
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    typeface = Typeface.SANS_SERIF
                    setBackgroundColor(0xEE000000.toInt()) // почти непрозрачный чёрный
                    setPadding(16, 10, 16, 10)
                    maxLines = 6

                    layoutParams = WindowManager.LayoutParams(
                        (rect.width()).coerceAtLeast(300),
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                        PixelFormat.TRANSLUCENT
                    )
                }

                val params = textView.layoutParams as WindowManager.LayoutParams
                params.gravity = Gravity.TOP or Gravity.START
                params.x = xDp
                params.y = yDp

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

            // --- Кнопка PER ---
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

            // --- Кнопка CLEAR (убрать перевод) ---
            val clrBtn = Button(serviceContext).apply {
                text = "CLEAR"
                textSize = 12f
                setBackgroundColor(0xFF333333.toInt())
                setTextColor(0xFFFFFFFF.toInt())
            }
            clearButton = clrBtn

            val paramsClr = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            )
            paramsClr.gravity = Gravity.TOP or Gravity.START
            paramsClr.x = 100
            paramsClr.y = 380 // под PER

            clrBtn.setOnClickListener {
                clearBlocks(serviceContext)
            }

            windowManager?.addView(clrBtn, paramsClr)
        }

        fun hide() {
            windowManager?.let { wm ->
                floatingButton?.let { try { wm.removeView(it) } catch (e: Exception) {} }
                clearButton?.let { try { wm.removeView(it) } catch (e: Exception) {} }
                translationViews.forEach { try { wm.removeView(it) } catch (e: Exception) {} }
            }
            floatingButton = null
            clearButton = null
            translationViews.clear()
        }
    }
}
