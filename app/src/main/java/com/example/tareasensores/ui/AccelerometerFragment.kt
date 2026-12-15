package com.example.tareasensores.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.tareasensores.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.util.Locale
import kotlin.math.sqrt

class AccelerometerFragment : Fragment(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var stepCounterSensor: Sensor? = null
    private var stepDetectorSensor: Sensor? = null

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
    private lateinit var progressSteps: CircularProgressIndicator
    private lateinit var tvFallStatus: TextView
    private lateinit var btnResetSteps: MaterialButton
    private lateinit var btnAddStep: MaterialButton
    private lateinit var btnToggleSensor: MaterialButton

    private val handler = Handler(Looper.getMainLooper())
    private val resetFallStatus = Runnable { if (isAdded && isSensorRunning) showFallStatus(FallState.OK) }

    /** true = el teléfono entrega pasos reales (STEP_COUNTER / STEP_DETECTOR). */
    private var useHardwareSteps = false
    private var askedPermission = false

    // --- Estimación de pasos con acelerómetro (cuando no hay sensor de pasos o no hay permiso) ---
    private val gravity = FloatArray(3)
    private var gravityReady = false
    private var smoothedLinear = 0f
    private var aboveThreshold = false
    private var lastStepTimeMs = 0L

    // --- Detección de caídas ---
    private var isFreeFall = false
    private var freeFallTimeMs = 0L

    private var lastUiUpdateMs = 0L
    private var isSensorRunning = true

    private enum class FallState { OK, PAUSED, ALERT }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Ya sea concedido o no, volvemos a elegir la mejor fuente de pasos.
            if (isAdded && isSensorRunning) {
                unregisterSensors()
                selectStepSource()
                registerSensors()
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_accelerometer, container, false)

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
        progressSteps = view.findViewById(R.id.progressSteps)
        tvFallStatus = view.findViewById(R.id.tvFallStatus)
        btnResetSteps = view.findViewById(R.id.btnResetSteps)
        btnAddStep = view.findViewById(R.id.btnAddStep)
        btnToggleSensor = view.findViewById(R.id.btnToggleSensor)

        sensorManager = requireActivity().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        stepCounterSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        stepDetectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)

        progressSteps.max = STEP_GOAL
        tvStepGoal.text = getString(R.string.steps_goal_format, STEP_GOAL)

        btnResetSteps.setOnClickListener {
            stepCount = 0
            lastRawTotal = -1f
            updateStepsUi(animate = false)
        }
        btnAddStep.setOnClickListener {
            stepCount++
            updateStepsUi()
        }
        btnToggleSensor.setOnClickListener { toggleMonitoring() }

        updateStepsUi(animate = false)
        showFallStatus(if (isSensorRunning) FallState.OK else FallState.PAUSED)
        btnToggleSensor.setText(if (isSensorRunning) R.string.btn_stop else R.string.btn_resume)
        return view
    }

    override fun onResume() {
        super.onResume()
        if (isSensorRunning) {
            selectStepSource()
            registerSensors()
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterSensors()
    }

    override fun onDestroyView() {
        handler.removeCallbacks(resetFallStatus)
        super.onDestroyView()
    }

    private fun toggleMonitoring() {
        isSensorRunning = !isSensorRunning
        if (isSensorRunning) {
            selectStepSource()
            registerSensors()
            btnToggleSensor.setText(R.string.btn_stop)
            showFallStatus(FallState.OK)
        } else {
            unregisterSensors()
            handler.removeCallbacks(resetFallStatus)
            btnToggleSensor.setText(R.string.btn_resume)
            showFallStatus(FallState.PAUSED)
        }
    }

    // ------------------------------------------------------------------ Pasos

    private fun hasActivityPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED

    /**
     * Causa del bug original: desde Android 10 el STEP_COUNTER necesita el permiso
     * ACTIVITY_RECOGNITION en tiempo de ejecución. Sin él, el sensor "existe" pero nunca
     * entrega eventos, y además el código desactivaba el respaldo con el acelerómetro.
     */
    private fun selectStepSource() {
        val hardwareSensor = stepCounterSensor ?: stepDetectorSensor
        if (hardwareSensor != null && !hasActivityPermission() && !askedPermission) {
            askedPermission = true
            permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        useHardwareSteps = hardwareSensor != null && hasActivityPermission()
        tvStepSource.setText(if (useHardwareSteps) R.string.source_hw else R.string.source_accel)
        gravityReady = false
        aboveThreshold = false
        smoothedLinear = 0f
    }

    private fun registerSensors() {
        val sm = sensorManager ?: return
        // El acelerómetro siempre se usa (ejes + caídas). Se pide a ~50 Hz porque a
        // SENSOR_DELAY_UI (~16 Hz) se escapan los picos de cada paso.
        accelerometer?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        if (useHardwareSteps) {
            val hw = stepCounterSensor ?: stepDetectorSensor
            // maxReportLatency = 0 evita que el sistema agrupe los pasos y los entregue tarde.
            hw?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL, 0) }
        }
    }

    private fun unregisterSensors() {
        sensorManager?.unregisterListener(this)
    }

    private fun updateStepsUi(animate: Boolean = true) {
        tvSteps.text = String.format(Locale.getDefault(), "%d", stepCount)
        progressSteps.setProgressCompat(stepCount.coerceAtMost(STEP_GOAL), animate)
        val meters = stepCount * STEP_LENGTH_M
        tvDistance.text = if (meters >= 1000f) {
            String.format(Locale.getDefault(), "%.2f km", meters / 1000f)
        } else {
            String.format(Locale.getDefault(), "%.0f m", meters)
        }
        tvCalories.text = String.format(Locale.getDefault(), "%.1f kcal", stepCount * KCAL_PER_STEP)
        if (animate) {
            tvSteps.animate().cancel()
            tvSteps.scaleX = 1.08f
            tvSteps.scaleY = 1.08f
            tvSteps.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
        }
    }

    private fun handleHardwareStepCounter(total: Float) {
        // STEP_COUNTER es acumulado desde el último reinicio del teléfono: sumamos solo la diferencia.
        if (lastRawTotal >= 0f && total >= lastRawTotal) {
            stepCount += (total - lastRawTotal).toInt()
        }
        lastRawTotal = total
        updateStepsUi()
    }

    /** Detector de pasos por acelerómetro: quita la gravedad y cuenta picos con histéresis. */
    private fun detectStepFromAccelerometer(x: Float, y: Float, z: Float, timeMs: Long) {
        if (!gravityReady) {
            gravity[0] = x; gravity[1] = y; gravity[2] = z
            gravityReady = true
            return
        }
        gravity[0] = GRAVITY_ALPHA * gravity[0] + (1 - GRAVITY_ALPHA) * x
        gravity[1] = GRAVITY_ALPHA * gravity[1] + (1 - GRAVITY_ALPHA) * y
        gravity[2] = GRAVITY_ALPHA * gravity[2] + (1 - GRAVITY_ALPHA) * z

        val lx = x - gravity[0]
        val ly = y - gravity[1]
        val lz = z - gravity[2]
        val linear = sqrt((lx * lx + ly * ly + lz * lz).toDouble()).toFloat()
        smoothedLinear = 0.6f * smoothedLinear + 0.4f * linear

        if (!aboveThreshold && smoothedLinear > STEP_HIGH) {
            aboveThreshold = true
            if (timeMs - lastStepTimeMs > MIN_STEP_INTERVAL_MS) {
                lastStepTimeMs = timeMs
                stepCount++
                updateStepsUi()
            }
        } else if (aboveThreshold && smoothedLinear < STEP_LOW) {
            aboveThreshold = false
        }
    }

    // --------------------------------------------------------------- Sensores

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !isAdded) return

        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> if (useHardwareSteps) handleHardwareStepCounter(event.values[0])
            Sensor.TYPE_STEP_DETECTOR -> if (useHardwareSteps) {
                stepCount++
                updateStepsUi()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val nowMs = event.timestamp / 1_000_000L

                if (!useHardwareSteps) detectStepFromAccelerometer(x, y, z, nowMs)

                // Los ejes se refrescan ~10 veces por segundo para no saturar la UI.
                if (nowMs - lastUiUpdateMs > 100) {
                    lastUiUpdateMs = nowMs
                    showAxis(tvAxisX, pbAxisX, x)
                    showAxis(tvAxisY, pbAxisY, y)
                    showAxis(tvAxisZ, pbAxisZ, z)
                }

                detectFall(sqrt((x * x + y * y + z * z).toDouble()).toFloat(), nowMs)
            }
        }
    }

    private fun showAxis(label: TextView, bar: LinearProgressIndicator, value: Float) {
        label.text = String.format(Locale.getDefault(), "%+.2f", value)
        bar.progress = ((value + AXIS_RANGE) / (2 * AXIS_RANGE) * 100f).toInt().coerceIn(0, 100)
    }

    private fun detectFall(magnitude: Float, nowMs: Long) {
        if (magnitude < 3.0f) {
            isFreeFall = true
            freeFallTimeMs = nowMs
        }
        if (isFreeFall) {
            if (nowMs - freeFallTimeMs > 1000) {
                isFreeFall = false
            } else if (magnitude > 16.0f) {
                isFreeFall = false
                triggerFallAlert()
            }
        }
    }

    private fun triggerFallAlert() {
        showFallStatus(FallState.ALERT)
        handler.removeCallbacks(resetFallStatus)
        handler.postDelayed(resetFallStatus, 5000)

        val context = context ?: return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 150, 400), -1))
    }

    private fun showFallStatus(state: FallState) {
        val ctx = requireContext()
        val (text, color, bg) = when (state) {
            FallState.OK -> Triple(R.string.fall_ok, R.color.sensor_success, R.color.sensor_success_container)
            FallState.PAUSED -> Triple(R.string.fall_paused, R.color.sensor_text_secondary, R.color.sensor_neutral_container)
            FallState.ALERT -> Triple(R.string.fall_alert, R.color.sensor_danger, R.color.sensor_danger_container)
        }
        tvFallStatus.setText(text)
        tvFallStatus.setTextColor(ContextCompat.getColor(ctx, color))
        tvFallStatus.background.mutate().setTint(ContextCompat.getColor(ctx, bg))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        private const val STEP_GOAL = 1000
        private const val STEP_LENGTH_M = 0.75f
        private const val KCAL_PER_STEP = 0.04f
        private const val AXIS_RANGE = 20f

        private const val GRAVITY_ALPHA = 0.9f
        private const val STEP_HIGH = 1.3f          // m/s² de aceleración lineal para contar un paso
        private const val STEP_LOW = 0.7f           // debe bajar de aquí para armar el siguiente
        private const val MIN_STEP_INTERVAL_MS = 280L

        // El estado vive fuera del fragment para no perder los pasos al cambiar de pestaña.
        private var stepCount = 0
        private var lastRawTotal = -1f
    }
}
