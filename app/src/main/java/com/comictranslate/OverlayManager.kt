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
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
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

        private var logView: TextView? = null
        private var logWindow: View? = null
        private val logBuffer = StringBuilder()

        fun log(message: String) {
            android.util.Log.e("ComicTranslate", message)
            logBuffer.append(message).append("\n")
            val lines = logBuffer.lines()
            if (lines.size > 20) {
                val trimmed = lines.takeLast(20).joinToString("\n")
                logBuffer.setLength(0)
                logBuffer.append(trimmed)
            }
            logView?.post { logView?.text = logBuffer.toString() }
        }

        fun updateTranslation(text: String) {
            android.util.Log.e("ComicTranslate", text)
        }

        fun showBlocks(serviceContext: Context, blocks: List<Pair<Rect, String>>) {
            val wm = serviceContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            translationViews.forEach { try { overlayContainer?.removeView(it) } catch (e: Exception) {} }
            translationViews.clear()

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

            val dm = serviceContext.resources.displayMetrics
            val density = dm.density
            val isLandscape = dm.widthPixels > dm.heightPixels

            log("showBlocks: ${dm.widthPixels}x${dm.heightPixels} land=$isLandscape")

            // Список уже занятых областей для collision detection
            val occupiedRects = mutableListOf<Rect>()

            for ((rect, text) in blocks) {
                if (text.isBlank()) continue

                // Определяем координаты и размеры плашки
                var x: Int
                var y: Int
                var w: Int
                var h: Int
                var textSizeSp: Float

                if (isLandscape) {
                    // Портретные координаты → ландшафт
                    x = rect.top
                    y = dm.heightPixels - rect.right
                    w = (rect.height() * 1.5f).toInt().coerceAtLeast(150)
                    h = rect.width()
                    textSizeSp = (rect.height() / density * 0.8f).coerceIn(9f, 14f)
                } else {
                    x = rect.left
                    y = rect.top
                    w = (rect.width() * 1.5f).toInt().coerceAtLeast(150)
                    h = rect.height()
                    textSizeSp = (rect.height() / density * 0.8f).coerceIn(9f, 14f)
                }

                // Collision detection: проверяем, не пересекается ли новая плашка
                var newRect = Rect(x, y, x + w, y + 60) // предполагаемая высота ~60 px
                var attempts = 0
                while (attempts < 10 && occupiedRects.any { Rect.intersects(it, newRect) }) {
                    y += 65 // сдвигаем вниз
                    newRect = Rect(x, y, x + w, y + 60)
                    attempts++
                }
                occupiedRects.add(newRect)

                val lp = FrameLayout.LayoutParams(
                    w,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    leftMargin = x
                    topMargin = y
                }

                val textView = TextView(serviceContext).apply {
                    this.text = text
                    setTextColor(Color.WHITE)
                    textSize = textSizeSp
                    typeface = Typeface.SANS_SERIF
                    setBackgroundColor(0xEE000000.toInt())
                    setPadding(8, 4, 8, 4)
                    maxLines = 5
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

            if (logWindow == null) {
                val container = LinearLayout(serviceContext).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(0xCC000000.toInt())
                    setPadding(12, 8, 12, 8)
                }

                val closeBtn = Button(serviceContext).apply {
                    text = "X"
                    textSize = 10f
                    setBackgroundColor(Color.RED)
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { gravity = Gravity.END }
                    setOnClickListener { logWindow?.visibility = View.GONE }
                }

                logView = TextView(serviceContext).apply {
                    setTextColor(Color.YELLOW)
                    textSize = 10f
                    typeface = Typeface.MONOSPACE
                    text = "Логи..."
                }

                val scroll = ScrollView(serviceContext).apply {
                    addView(logView)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        300
                    )
                }

                container.addView(closeBtn)
                container.addView(scroll)

                val params = WindowManager.LayoutParams(
                    600,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT
                )
                params.gravity = Gravity.TOP or Gravity.END
                params.x = 20
                params.y = 100

                windowManager?.addView(container, params)
                logWindow = container
            }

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
                logWindow?.let { try { wm.removeView(it) } catch (e: Exception) {} }
            }
            floatingButton = null
            clearButton = null
            overlayContainer = null
            logWindow = null
            logView = null
            translationViews.clear()
            logBuffer.setLength(0)
        }
    }
}
