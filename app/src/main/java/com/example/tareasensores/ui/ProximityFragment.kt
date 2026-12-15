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
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import com.example.tareasensores.R
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Locale

class ProximityFragment : Fragment(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var proximitySensor: Sensor? = null

    private lateinit var tvProximityStatus: TextView
    private lateinit var tvProximityDistance: TextView
    private lateinit var switchEnergySaving: MaterialSwitch
    private lateinit var energySavingOverlay: FrameLayout
    private lateinit var proximityBadge: FrameLayout
    private lateinit var ivProximity: ImageView

    private var lastNear: Boolean? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_proximity, container, false)

        tvProximityStatus = view.findViewById(R.id.tvProximityStatus)
        tvProximityDistance = view.findViewById(R.id.tvProximityDistance)
        switchEnergySaving = view.findViewById(R.id.switchEnergySaving)
        energySavingOverlay = view.findViewById(R.id.energySavingOverlay)
        proximityBadge = view.findViewById(R.id.proximityBadge)
        ivProximity = view.findViewById(R.id.ivProximity)

        sensorManager = requireActivity().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        proximitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)

        if (proximitySensor == null) {
            tvProximityStatus.setText(R.string.prox_unavailable)
            applyState(near = false, animate = false)
            tvProximityStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.sensor_text_secondary))
        } else {
            applyState(near = false, animate = false)
        }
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
        if (event == null || event.sensor.type != Sensor.TYPE_PROXIMITY) return
        val distance = event.values[0]
        val maxRange = proximitySensor?.maximumRange ?: 5f

        tvProximityDistance.text = String.format(Locale.getDefault(), "Distancia: %.1f cm", distance)

        val isNear = distance < maxRange
        if (isNear != lastNear) applyState(isNear, animate = true)

        energySavingOverlay.visibility =
            if (isNear && switchEnergySaving.isChecked) View.VISIBLE else View.GONE
    }

    private fun applyState(near: Boolean, animate: Boolean) {
        lastNear = near
        val ctx = requireContext()
        val color = ContextCompat.getColor(ctx, if (near) R.color.sensor_warning else R.color.sensor_success)
        val container = ContextCompat.getColor(
            ctx, if (near) R.color.sensor_warning_container else R.color.sensor_success_container
        )

        tvProximityStatus.setText(if (near) R.string.prox_near else R.string.prox_far)
        tvProximityStatus.setTextColor(color)
        proximityBadge.background.mutate().setTint(container)
        ImageViewCompat.setImageTintList(ivProximity, android.content.res.ColorStateList.valueOf(color))

        if (animate) {
            proximityBadge.animate().cancel()
            proximityBadge.scaleX = 1.12f
            proximityBadge.scaleY = 1.12f
            proximityBadge.animate().scaleX(1f).scaleY(1f).setDuration(220).start()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
