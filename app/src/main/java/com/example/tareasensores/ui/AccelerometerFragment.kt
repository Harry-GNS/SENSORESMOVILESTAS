package com.example.tareasensores.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.tareasensores.R
import com.example.tareasensores.sensors.FallState
import com.example.tareasensores.sensors.MotionMonitor
import com.example.tareasensores.sensors.StepSource
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Solo dibuja: los sensores y la lógica viven en [MotionMonitor]. */
class AccelerometerFragment : Fragment() {

    private lateinit var monitor: MotionMonitor

    private lateinit var tvAxisX: TextView
    private lateinit var tvAxisY: TextView
    private lateinit var tvAxisZ: TextView
    private lateinit var pbAxisX: LinearProgressIndicator
    private lateinit var pbAxisY: LinearProgressIndicator
    private lateinit var pbAxisZ: LinearProgressIndicator
    private lateinit var tvSteps: TextView
    private lateinit var tvStepGoal: TextView
    private lateinit var tvStepSource: TextView
    private lateinit var tvDistance: TextView
    private lateinit var tvCalories: TextView
    private lateinit var tvCadence: TextView
    private lateinit var progressSteps: CircularProgressIndicator
    private lateinit var tvFallStatus: TextView
    private lateinit var tvFallHint: TextView
    private lateinit var tvGForce: TextView
    private lateinit var tvLastFall: TextView
    private lateinit var btnResetSteps: MaterialButton
    private lateinit var btnDismissAlert: MaterialButton
    private lateinit var btnToggleSensor: MaterialButton

    private val handler = Handler(Looper.getMainLooper())
    private var lastUiUpdateMs = 0L
    private var shownSteps = -1

    // La cadencia baja a 0 al detenerse, así que se refresca aunque no lleguen pasos.
    private val ticker = object : Runnable {
        override fun run() {
            tvCadence.text = monitor.cadence().toString()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_accelerometer, container, false)
        monitor = MotionMonitor.get(requireContext())

        tvAxisX = view.findViewById(R.id.tvAxisX)
        tvAxisY = view.findViewById(R.id.tvAxisY)
        tvAxisZ = view.findViewById(R.id.tvAxisZ)
        pbAxisX = view.findViewById(R.id.pbAxisX)
        pbAxisY = view.findViewById(R.id.pbAxisY)
        pbAxisZ = view.findViewById(R.id.pbAxisZ)
        tvSteps = view.findViewById(R.id.tvSteps)
        tvStepGoal = view.findViewById(R.id.tvStepGoal)
        tvStepSource = view.findViewById(R.id.tvStepSource)
        tvDistance = view.findViewById(R.id.tvDistance)
        tvCalories = view.findViewById(R.id.tvCalories)
        tvCadence = view.findViewById(R.id.tvCadence)
        progressSteps = view.findViewById(R.id.progressSteps)
        tvFallStatus = view.findViewById(R.id.tvFallStatus)
        tvFallHint = view.findViewById(R.id.tvFallHint)
        tvGForce = view.findViewById(R.id.tvGForce)
        tvLastFall = view.findViewById(R.id.tvLastFall)
        btnResetSteps = view.findViewById(R.id.btnResetSteps)
        btnDismissAlert = view.findViewById(R.id.btnDismissAlert)
        btnToggleSensor = view.findViewById(R.id.btnToggleSensor)

        progressSteps.max = STEP_GOAL
        tvStepGoal.text = getString(R.string.steps_goal_format, STEP_GOAL)

        btnResetSteps.setOnClickListener { monitor.resetSteps() }
        btnDismissAlert.setOnClickListener { monitor.dismissAlert() }
        btnToggleSensor.setOnClickListener {
            monitor.setFallMonitoring(!monitor.isFallMonitoringEnabled())
        }
        return view
    }

    override fun onResume() {
        super.onResume()
        monitor.onSteps = { renderSteps(animate = true) }
        monitor.onFall = { renderFall() }
        monitor.onAccel = { x, y, z -> renderAxes(x, y, z) }
        renderSteps(animate = false)
        renderFall()
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
        monitor.onSteps = null
        monitor.onFall = null
        monitor.onAccel = null
    }

    // ---------------------------------------------------------------- Pasos

    private fun renderSteps(animate: Boolean) {
        val steps = monitor.stepCount
        tvSteps.text = String.format(Locale.getDefault(), "%d", steps)
        progressSteps.setProgressCompat(steps.coerceAtMost(STEP_GOAL), animate)

        val meters = steps * STEP_LENGTH_M
        tvDistance.text = if (meters >= 1000f) {
            String.format(Locale.getDefault(), "%.2f km", meters / 1000f)
        } else {
            String.format(Locale.getDefault(), "%.0f m", meters)
        }
        tvCalories.text = String.format(Locale.getDefault(), "%.1f kcal", steps * KCAL_PER_STEP)
        tvCadence.text = monitor.cadence().toString()
        tvStepSource.setText(
            if (monitor.stepSource == StepSource.HARDWARE) R.string.source_hw else R.string.source_accel
        )

        if (animate && steps != shownSteps) {
            tvSteps.animate().cancel()
            tvSteps.scaleX = 1.08f
            tvSteps.scaleY = 1.08f
            tvSteps.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
        }
        shownSteps = steps
    }

    // ----------------------------------------------------------------- Ejes

    private fun renderAxes(x: Float, y: Float, z: Float) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUiUpdateMs < 100) return // ~10 actualizaciones por segundo
        lastUiUpdateMs = now
        showAxis(tvAxisX, pbAxisX, x)
        showAxis(tvAxisY, pbAxisY, y)
        showAxis(tvAxisZ, pbAxisZ, z)
        tvGForce.text = String.format(Locale.getDefault(), "%.2f g", monitor.gForce)
    }

    private fun showAxis(label: TextView, bar: LinearProgressIndicator, value: Float) {
        label.text = String.format(Locale.getDefault(), "%+.2f", value)
        bar.progress = ((value + AXIS_RANGE) / (2 * AXIS_RANGE) * 100f).toInt().coerceIn(0, 100)
    }

    // --------------------------------------------------------------- Caídas

    private fun renderFall() {
        val ctx = requireContext()
        val state = monitor.fallState

        val text: Int; val hint: Int; val color: Int; val bg: Int
        when (state) {
            FallState.OFF -> {
                text = R.string.fall_paused; hint = R.string.fall_hint_paused
                color = R.color.sensor_text_secondary; bg = R.color.sensor_neutral_container
            }
            FallState.MONITORING -> {
                text = R.string.fall_ok; hint = R.string.fall_hint_ok
                color = R.color.sensor_success; bg = R.color.sensor_success_container
            }
            FallState.FALLING -> {
                text = R.string.fall_possible; hint = R.string.fall_hint_possible
                color = R.color.sensor_warning; bg = R.color.sensor_warning_container
            }
            FallState.VERIFYING -> {
                text = R.string.fall_verifying; hint = R.string.fall_hint_verifying
                color = R.color.sensor_warning; bg = R.color.sensor_warning_container
            }
            FallState.ALERT -> {
                text = R.string.fall_alert; hint = R.string.fall_hint_alert
                color = R.color.sensor_danger; bg = R.color.sensor_danger_container
            }
        }
        tvFallStatus.setText(text)
        tvFallStatus.setTextColor(ContextCompat.getColor(ctx, color))
        tvFallStatus.background.mutate().setTint(ContextCompat.getColor(ctx, bg))
        tvFallHint.setText(hint)

        val alert = state == FallState.ALERT
        btnDismissAlert.visibility = if (alert) View.VISIBLE else View.GONE
        btnToggleSensor.visibility = if (alert) View.GONE else View.VISIBLE
        btnToggleSensor.setText(if (state == FallState.OFF) R.string.btn_resume else R.string.btn_stop)

        tvLastFall.text = if (monitor.lastFallAtMs > 0) {
            SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(monitor.lastFallAtMs))
        } else {
            getString(R.string.fall_last_none)
        }
    }

    private companion object {
        const val STEP_GOAL = 1000
        const val STEP_LENGTH_M = 0.75f
        const val KCAL_PER_STEP = 0.04f
        const val AXIS_RANGE = 20f
    }
}
