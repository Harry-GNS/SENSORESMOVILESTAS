package com.example.tareasensores.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.tareasensores.R
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

class BubbleLevelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var pitch = 0f // inclinación del eje Y (grados)
    private var roll = 0f  // inclinación del eje X (grados)

    private val dp = resources.displayMetrics.density

    private val colorOutline = ContextCompat.getColor(context, R.color.sensor_outline)
    private val colorTrack = ContextCompat.getColor(context, R.color.sensor_track)
    private val colorSecondary = ContextCompat.getColor(context, R.color.sensor_text_secondary)
    private val colorOrange = ContextCompat.getColor(context, R.color.sensor_orange)
    private val colorSuccess = ContextCompat.getColor(context, R.color.sensor_success)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * dp
        color = colorOutline
    }

    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * dp
        strokeCap = Paint.Cap.ROUND
        color = colorOutline
    }

    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * dp
    }

    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x66FFFFFF
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11f * dp
        color = colorSecondary
    }

    fun setTilt(newPitch: Float, newRoll: Float) {
        pitch = newPitch.coerceIn(-MAX_TILT, MAX_TILT)
        roll = newRoll.coerceIn(-MAX_TILT, MAX_TILT)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        val cx = paddingLeft + w / 2f
        val cy = paddingTop + h / 2f
        val radius = min(w, h) / 2f - 4f * dp
        if (radius <= 0f) return

        val isLevel = abs(pitch) < LEVEL_THRESHOLD && abs(roll) < LEVEL_THRESHOLD
        val stateColor = if (isLevel) colorSuccess else colorOrange

        // Fondo del nivel con degradado suave
        fillPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(ColorUtils.setAlphaComponent(colorTrack, 70), colorTrack),
            floatArrayOf(0.4f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.shader = null

        // Anillos y marcas
        canvas.drawCircle(cx, cy, radius, ringPaint)
        canvas.drawCircle(cx, cy, radius * 0.66f, crossPaint)
        canvas.drawCircle(cx, cy, radius * 0.33f, crossPaint)
        canvas.drawLine(cx - radius, cy, cx + radius, cy, crossPaint)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, crossPaint)

        // Zona objetivo en el centro
        val targetRadius = 24f * dp
        fillPaint.color = ColorUtils.setAlphaComponent(stateColor, if (isLevel) 60 else 30)
        canvas.drawCircle(cx, cy, targetRadius, fillPaint)
        targetPaint.color = stateColor
        canvas.drawCircle(cx, cy, targetRadius, targetPaint)

        // Etiquetas de grados en los anillos
        canvas.drawText("${(MAX_TILT / 3).toInt()}°", cx, cy - radius * 0.33f - 4f * dp, textPaint)
        canvas.drawText("${(MAX_TILT * 2 / 3).toInt()}°", cx, cy - radius * 0.66f - 4f * dp, textPaint)

        // Burbuja: sube hacia el lado más alto del teléfono, como un nivel real
        val bubbleRadius = 22f * dp
        var bx = (-roll / MAX_TILT) * radius
        var by = (-pitch / MAX_TILT) * radius
        val maxDist = radius - bubbleRadius
        val dist = hypot(bx, by)
        if (dist > maxDist) {
            val k = maxDist / dist
            bx *= k; by *= k
        }
        val px = cx + bx
        val py = cy + by

        // Sombra
        fillPaint.color = 0x22000000
        canvas.drawCircle(px, py + 3f * dp, bubbleRadius, fillPaint)

        bubblePaint.shader = RadialGradient(
            px - bubbleRadius * 0.3f, py - bubbleRadius * 0.3f, bubbleRadius * 1.3f,
            intArrayOf(ColorUtils.blendARGB(stateColor, 0xFFFFFFFF.toInt(), 0.35f), stateColor),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(px, py, bubbleRadius, bubblePaint)
        bubblePaint.shader = null
        canvas.drawCircle(px - bubbleRadius * 0.35f, py - bubbleRadius * 0.4f, bubbleRadius * 0.22f, highlightPaint)
    }

    companion object {
        const val MAX_TILT = 45f
        const val LEVEL_THRESHOLD = 1.5f
    }
}
