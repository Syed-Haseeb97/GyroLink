package com.gyrolink.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.gyrolink.app.data.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Full-screen translucent activity. User drags to define the look-region rectangle.
 * Saves fractions of screen size into [SettingsRepository].
 */
class RegionPickerActivity : ComponentActivity() {

    private var startX = 0f
    private var startY = 0f
    private var endX = 0f
    private var endY = 0f
    private var drawing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val root = FrameLayout(this)

        val canvasView = object : View(this) {
            private val fillPaint = Paint().apply {
                color = 0x552E7D32
                style = Paint.Style.FILL
            }
            private val strokePaint = Paint().apply {
                color = Color.GREEN
                style = Paint.Style.STROKE
                strokeWidth = 4f * resources.displayMetrics.density
                isAntiAlias = true
            }
            private val textPaint = Paint().apply {
                color = Color.WHITE
                textSize = 14f * resources.displayMetrics.density
                isAntiAlias = true
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                canvas.drawColor(0x99000000.toInt())

                if (drawing || (endX != startX && endY != startY)) {
                    val rect = RectF(
                        minOf(startX, endX),
                        minOf(startY, endY),
                        maxOf(startX, endX),
                        maxOf(startY, endY)
                    )
                    canvas.drawRect(rect, fillPaint)
                    canvas.drawRect(rect, strokePaint)
                }

                canvas.drawText(
                    "Drag to set the look region, then tap Save",
                    24f,
                    80f,
                    textPaint
                )
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.x
                        startY = event.y
                        endX = event.x
                        endY = event.y
                        drawing = true
                        invalidate()
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        endX = event.x
                        endY = event.y
                        invalidate()
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        endX = event.x
                        endY = event.y
                        drawing = false
                        invalidate()
                        return true
                    }
                }
                return super.onTouchEvent(event)
            }
        }

        // Pre-load current region so user sees existing box
        lifecycleScope.launch {
            val settings = (application as GyroLinkApp).settingsRepository.settingsFlow.first()
            val w = resources.displayMetrics.widthPixels.toFloat()
            val h = resources.displayMetrics.heightPixels.toFloat()
            startX = settings.lookRegionLeft * w
            startY = settings.lookRegionTop * h
            endX = settings.lookRegionRight * w
            endY = settings.lookRegionBottom * h
            canvasView.invalidate()
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(24, 24, 24, 48)
            setBackgroundColor(0xCC000000.toInt())
        }

        val saveBtn = Button(this).apply {
            text = "Save region"
            setOnClickListener { saveAndFinish(canvasView.width, canvasView.height) }
        }
        val cancelBtn = Button(this).apply {
            text = "Cancel"
            setOnClickListener { finish() }
        }
        val hint = TextView(this).apply {
            text = "  "
            setTextColor(Color.WHITE)
        }

        controls.addView(saveBtn)
        controls.addView(hint)
        controls.addView(cancelBtn)

        root.addView(
            canvasView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        root.addView(
            controls,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.BOTTOM
            )
        )

        setContentView(root)
    }

    private fun saveAndFinish(viewW: Int, viewH: Int) {
        if (viewW <= 0 || viewH <= 0) {
            finish()
            return
        }
        val left = minOf(startX, endX) / viewW
        val top = minOf(startY, endY) / viewH
        val right = maxOf(startX, endX) / viewW
        val bottom = maxOf(startY, endY) / viewH

        // Require a minimum size so an accidental tap doesn't save a zero-size region
        if (right - left < 0.08f || bottom - top < 0.08f) {
            finish()
            return
        }

        lifecycleScope.launch {
            (application as GyroLinkApp).settingsRepository.setLookRegion(left, top, right, bottom)
            finish()
        }
    }
}
