package com.example.tareasensores.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.tareasensores.R
import kotlin.math.min

class BubbleLevelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var pitch: Float = 0f // X-axis tilt (-90 to 90)
    private var roll: Float = 0f  // Y-axis tilt (-90 to 90)

    private val outerCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        color = ContextCompat.getColor(context, android.R.color.darker_gray)
    }

    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = ContextCompat.getColor(context, android.R.color.darker_gray)
    }

    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, android.R.color.holo_blue_dark)
    }

    private val bubbleCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, android.R.color.holo_orange_dark)
    }

    fun setTilt(newPitch: Float, newRoll: Float) {
        pitch = newPitch.coerceIn(-45f, 45f)
        roll = newRoll.coerceIn(-45f, 45f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val width = width.toFloat()
        val height = height.toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(cx, cy) * 0.75f

        // Draw background concentric circles & crosshairs
        canvas.drawCircle(cx, cy, radius, outerCirclePaint)
        canvas.drawCircle(cx, cy, radius * 0.5f, outerCirclePaint)
        canvas.drawCircle(cx, cy, 20f, bubbleCenterPaint)

        canvas.drawLine(cx - radius, cy, cx + radius, cy, crossPaint)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, crossPaint)

        // Calculate bubble position based on roll (X tilt) and pitch (Y tilt)
        // Max tilt 45 degrees maps to edge of radius
        val maxTilt = 45f
        val bx = cx + (roll / maxTilt) * radius
        val by = cy + (pitch / maxTilt) * radius

        val bubbleRadius = 35f
        // Check if level (within 2 degrees)
        if (Math.abs(pitch) < 1.5f && Math.abs(roll) < 1.5f) {
            bubblePaint.color = ContextCompat.getColor(context, android.R.color.holo_green_dark)
        } else {
            bubblePaint.color = ContextCompat.getColor(context, android.R.color.holo_blue_dark)
        }

        canvas.drawCircle(bx, by, bubbleRadius, bubblePaint)
    }
}
