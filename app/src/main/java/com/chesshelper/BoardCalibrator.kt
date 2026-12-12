package com.chesshelper

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout

class BoardCalibrator(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onBoardSelected: (Rect) -> Unit
) {
    private var overlayView: FrameLayout? = null

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        val metrics = context.resources.displayMetrics
        val defaultSize = (metrics.widthPixels * 0.92f).toInt()

        val root = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.argb(40, 0, 230, 118))
                setStroke(6, Color.parseColor("#00E676"))
            }
        }

        val btnSave = Button(context).apply {
            text = "Taxtani saqlash"
            setBackgroundColor(Color.parseColor("#00E676"))
            setTextColor(Color.BLACK)
        }
        val btnParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        root.addView(btnSave, btnParams)

        val params = WindowManager.LayoutParams(
            defaultSize,
            defaultSize,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (metrics.widthPixels - defaultSize) / 2
            y = (metrics.heightPixels - defaultSize) / 2
        }

        var startY = 0; var touchY = 0f
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startY = params.y; touchY = event.rawY; true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.y = startY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(root, params)
                    true
                }
                else -> false
            }
        }

        btnSave.setOnClickListener {
            val rect = Rect(params.x, params.y, params.x + params.width, params.y + params.height)
            hide()
            onBoardSelected(rect)
        }

        overlayView = root
        windowManager.addView(root, params)
    }

    fun hide() {
        overlayView?.let { windowManager.removeView(it) }
        overlayView = null
    }
}
