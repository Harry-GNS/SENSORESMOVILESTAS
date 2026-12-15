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
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.tareasensores.R
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

class GyroscopeFragment : Fragment(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var gravitySensor: Sensor? = null

    private lateinit var bubbleLevelView: BubbleLevelView
    private lateinit var tvLevelStatus: TextView
    private lateinit var tvRoll: TextView
    private lateinit var tvPitch: TextView

    // Valores suavizados para que la burbuja no tiemble
    private var smoothRoll = 0f
    private var smoothPitch = 0f
    private var hasReading = false

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_gyroscope, container, false)

        bubbleLevelView = view.findViewById(R.id.bubbleLevelView)
        tvLevelStatus = view.findViewById(R.id.tvLevelStatus)
        tvRoll = view.findViewById(R.id.tvRoll)
        tvPitch = view.findViewById(R.id.tvPitch)

        sensorManager = requireActivity().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        return view
    }

    override fun onResume() {
        super.onResume()
        hasReading = false
        gravitySensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        val type = event.sensor.type
        if (type != Sensor.TYPE_GRAVITY && type != Sensor.TYPE_ACCELEROMETER) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val rad = (180.0 / Math.PI).toFloat()

        val roll = atan2(-x.toDouble(), sqrt((y * y + z * z).toDouble())).toFloat() * rad
        val pitch = atan2(y.toDouble(), z.toDouble()).toFloat() * rad

        if (!hasReading) {
            smoothRoll = roll; smoothPitch = pitch; hasReading = true
        } else {
            smoothRoll += ALPHA * (roll - smoothRoll)
            smoothPitch += ALPHA * (pitch - smoothPitch)
        }

        bubbleLevelView.setTilt(smoothPitch, smoothRoll)
        tvRoll.text = String.format(Locale.getDefault(), "X  %+.1f°", smoothRoll)
        tvPitch.text = String.format(Locale.getDefault(), "Y  %+.1f°", smoothPitch)

        val level = abs(smoothPitch) < BubbleLevelView.LEVEL_THRESHOLD &&
            abs(smoothRoll) < BubbleLevelView.LEVEL_THRESHOLD
        tvLevelStatus.setText(if (level) R.string.level_ok else R.string.level_tilted)
        tvLevelStatus.setTextColor(
            ContextCompat.getColor(requireContext(), if (level) R.color.sensor_success else R.color.sensor_warning)
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private companion object {
        const val ALPHA = 0.25f
    }
}
