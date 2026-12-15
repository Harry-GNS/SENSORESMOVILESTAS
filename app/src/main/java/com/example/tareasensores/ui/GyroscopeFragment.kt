package com.example.tareasensores.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.tareasensores.R
import kotlin.math.atan2
import kotlin.math.sqrt

class GyroscopeFragment : Fragment(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var gravitySensor: Sensor? = null

    private lateinit var bubbleLevelView: BubbleLevelView
    private lateinit var tvLevelStatus: TextView
    private lateinit var tvPitchRoll: TextView

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_gyroscope, container, false)

        bubbleLevelView = view.findViewById(R.id.bubbleLevelView)
        tvLevelStatus = view.findViewById(R.id.tvLevelStatus)
        tvPitchRoll = view.findViewById(R.id.tvPitchRoll)

        sensorManager = requireActivity().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        return view
    }

    override fun onResume() {
        super.onResume()
        gravitySensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_GRAVITY || event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]

            // Calculate roll and pitch in degrees
            val roll = atan2(-x.toDouble(), sqrt((y * y + z * z).toDouble())).toFloat() * (180f / Math.PI.toFloat())
            val pitch = atan2(y.toDouble(), z.toDouble()).toFloat() * (180f / Math.PI.toFloat())

            bubbleLevelView.setTilt(pitch, roll)

            tvPitchRoll.text = String.format("Inclinación X (Roll): %.1f° | Y (Pitch): %.1f°", roll, pitch)

            if (Math.abs(pitch) < 1.5f && Math.abs(roll) < 1.5f) {
                tvLevelStatus.text = "¡Perfectamente Nivelado!"
                tvLevelStatus.setTextColor(resources.getColor(android.R.color.holo_green_dark, null))
            } else {
                tvLevelStatus.text = "Estado: Inclinado"
                tvLevelStatus.setTextColor(resources.getColor(android.R.color.holo_orange_dark, null))
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
