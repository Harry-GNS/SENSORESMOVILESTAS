package com.example.tareasensores.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.tareasensores.R
import java.util.Locale
import kotlin.math.sqrt

class AccelerometerFragment : Fragment(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var stepCounterSensor: Sensor? = null

    private lateinit var tvAxisX: TextView
    private lateinit var tvAxisY: TextView
    private lateinit var tvAxisZ: TextView
    private lateinit var tvDebugAccel: TextView
    private lateinit var tvSteps: TextView
    private lateinit var tvFallStatus: TextView
    private lateinit var btnResetSteps: Button
    private lateinit var btnToggleSensor: Button

    private var stepCount = 0
    private var initialStepCount = -1
    private var lastMagnitude = 0f
    private var gravity = 9.8f
    private var lastLinearAccel = 0f
    private var isSensorRunning = true

    private var lastStepTime = 0L

    // Fall detection variables
    private var isFreeFall = false
    private var freeFallTime = 0L

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_accelerometer, container, false)

        tvAxisX = view.findViewById(R.id.tvAxisX)
        tvAxisY = view.findViewById(R.id.tvAxisY)
        tvAxisZ = view.findViewById(R.id.tvAxisZ)
        tvDebugAccel = view.findViewById(R.id.tvDebugAccel)
        tvSteps = view.findViewById(R.id.tvSteps)
        tvFallStatus = view.findViewById(R.id.tvFallStatus)
        btnResetSteps = view.findViewById(R.id.btnResetSteps)
        btnToggleSensor = view.findViewById(R.id.btnToggleSensor)

        sensorManager = requireActivity().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        stepCounterSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

        btnResetSteps.setOnClickListener {
            stepCount = 0
            initialStepCount = -1
            tvSteps.text = "0"
        }

        btnToggleSensor.setOnClickListener {
            isSensorRunning = !isSensorRunning
            if (isSensorRunning) {
                registerSensors()
                btnToggleSensor.text = "Detener Monitoreo"
                tvFallStatus.text = "Estado: Normal / Monitoreando"
                tvFallStatus.setTextColor(resources.getColor(android.R.color.holo_green_dark, null))
            } else {
                unregisterSensors()
                btnToggleSensor.text = "Reanudar Monitoreo"
                tvFallStatus.text = "Estado: Pausado"
                tvFallStatus.setTextColor(resources.getColor(android.R.color.darker_gray, null))
            }
        }

        return view
    }

    override fun onResume() {
        super.onResume()
        if (isSensorRunning) {
            registerSensors()
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterSensors()
    }

    private fun registerSensors() {
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        stepCounterSensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun unregisterSensors() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                val totalSteps = event.values[0].toInt()
                if (initialStepCount == -1) {
                    initialStepCount = totalSteps
                }
                stepCount = totalSteps - initialStepCount
                tvSteps.text = stepCount.toString()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]

                tvAxisX.text = String.format(Locale.getDefault(), "Eje X: %.2f m/s²", x)
                tvAxisY.text = String.format(Locale.getDefault(), "Eje Y: %.2f m/s²", y)
                tvAxisZ.text = String.format(Locale.getDefault(), "Eje Z: %.2f m/s²", z)

                val magnitude = sqrt((x * x + y * y + z * z).toDouble()).toFloat()

                if (stepCounterSensor == null) {
                    gravity = 0.9f * gravity + 0.1f * magnitude
                    val linearAcceleration = magnitude - gravity

                    tvDebugAccel.text = String.format(Locale.getDefault(), "Movimiento lineal: %.2f m/s²", linearAcceleration)

                    val currentTime = System.currentTimeMillis()
                    // Highly sensitive threshold (0.4f) to capture steps/walking easily
                    if (linearAcceleration > 0.4f && lastLinearAccel <= 0.4f && (currentTime - lastStepTime > 200)) {
                        stepCount++
                        tvSteps.text = stepCount.toString()
                        lastStepTime = currentTime
                    }
                    lastLinearAccel = linearAcceleration
                }

                // Fall Detection Algorithm
                val currentTime = System.currentTimeMillis()
                if (magnitude < 3.0f) {
                    isFreeFall = true
                    freeFallTime = currentTime
                }

                if (isFreeFall && (currentTime - freeFallTime < 1000)) {
                    if (magnitude > 16.0f) {
                        triggerFallAlert()
                        isFreeFall = false
                    }
                } else if (currentTime - freeFallTime > 1000) {
                    isFreeFall = false
                }

                lastMagnitude = magnitude
            }
        }
    }

    private fun triggerFallAlert() {
        tvFallStatus.text = "⚠️ ¡ALERTA: Caída Detectada!"
        tvFallStatus.setTextColor(resources.getColor(android.R.color.holo_red_dark, null))

        val context = context ?: return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 150, 400), -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(longArrayOf(0, 400, 150, 400), -1)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
