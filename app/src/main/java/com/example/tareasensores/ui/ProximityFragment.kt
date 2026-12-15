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
import android.widget.FrameLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.tareasensores.R
import com.google.android.material.switchmaterial.SwitchMaterial

class ProximityFragment : Fragment(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var proximitySensor: Sensor? = null

    private lateinit var tvProximityStatus: TextView
    private lateinit var tvProximityDistance: TextView
    private lateinit var switchEnergySaving: SwitchMaterial
    private lateinit var energySavingOverlay: FrameLayout

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_proximity, container, false)

        tvProximityStatus = view.findViewById(R.id.tvProximityStatus)
        tvProximityDistance = view.findViewById(R.id.tvProximityDistance)
        switchEnergySaving = view.findViewById(R.id.switchEnergySaving)
        energySavingOverlay = view.findViewById(R.id.energySavingOverlay)

        sensorManager = requireActivity().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        proximitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)

        return view
    }

    override fun onResume() {
        super.onResume()
        proximitySensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        energySavingOverlay.visibility = View.GONE
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_PROXIMITY) {
            val distance = event.values[0]
            val maxRange = proximitySensor?.maximumRange ?: 5f

            tvProximityDistance.text = String.format("Distancia: %.1f cm", distance)

            val isNear = distance < maxRange

            if (isNear) {
                tvProximityStatus.text = "Estado: Objeto Cerca"
                tvProximityStatus.setTextColor(resources.getColor(android.R.color.holo_orange_dark, null))

                if (switchEnergySaving.isChecked) {
                    energySavingOverlay.visibility = View.VISIBLE
                }
            } else {
                tvProximityStatus.text = "Estado: Alejado"
                tvProximityStatus.setTextColor(resources.getColor(android.R.color.holo_green_dark, null))
                energySavingOverlay.visibility = View.GONE
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
