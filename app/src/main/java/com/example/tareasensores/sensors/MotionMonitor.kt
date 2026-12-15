package com.example.tareasensores.sensors

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class FallState { OFF, MONITORING, FALLING, VERIFYING, ALERT }
enum class StepSource { HARDWARE, ESTIMATED }

/**
 * Único dueño de los sensores de movimiento. Vive mientras la app está visible, así que
 * los pasos y el detector de caídas siguen funcionando aunque cambies de pestaña.
 */
class MotionMonitor private constructor(context: Context) : SensorEventListener {

    private val app = context.applicationContext
    private val sm = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val stepCounter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val stepDetector = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    private val prefs = app.getSharedPreferences("motion", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())

    // ---- Estado visible para la UI ----
    var stepCount = 0; private set
    var stepSource = StepSource.ESTIMATED; private set
    var fallState = FallState.MONITORING; private set
    var gForce = 1f; private set
    var lastFallAtMs = prefs.getLong(KEY_LAST_FALL, 0L); private set
    val hasHardwareStepSensor: Boolean get() = stepCounter != null || stepDetector != null

    var onSteps: (() -> Unit)? = null
    var onAccel: ((Float, Float, Float) -> Unit)? = null
    var onFall: (() -> Unit)? = null

    private var started = false
    private var useHardware = false
    private var fallEnabled = true

    init {
        loadSteps()
        if (!fallEnabled) fallState = FallState.OFF
    }

    // ------------------------------------------------------------ Ciclo de vida

    fun start() {
        if (started) return
        started = true
        loadSteps()

        useHardware = hasHardwareStepSensor && hasActivityPermission()
        stepSource = if (useHardware) StepSource.HARDWARE else StepSource.ESTIMATED
        resetEstimator()

        // ~50 Hz: a SENSOR_DELAY_UI se pierden los picos de cada paso y el impacto de una caída.
        accelerometer?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        if (useHardware) {
            // El contador acumulado permite recuperar pasos dados con la app cerrada.
            val hw = stepCounter ?: stepDetector
            // maxReportLatency = 0: pedir los pasos al instante, sin agruparlos.
            hw?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL, 0) }
        }
        onSteps?.invoke()
        onFall?.invoke()
    }

    fun stop() {
        if (!started) return
        started = false
        sm.unregisterListener(this)
        saveSteps()
        // Si hay una alerta activa, el usuario debe verla: no se cancela la vibración.
    }

    /** Se llama cuando cambia el permiso de actividad física. */
    fun restart() {
        stop()
        start()
    }

    fun hasActivityPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACTIVITY_RECOGNITION) ==
            PackageManager.PERMISSION_GRANTED

    // ------------------------------------------------------------------ Pasos

    fun resetSteps() {
        stepCount = 0
        recentStepTimes.clear()
        resetEstimator()
        saveSteps()
        onSteps?.invoke()
    }

    /** Pasos por minuto, calculados sobre los últimos 6 segundos. */
    fun cadence(): Int {
        val now = SystemClock.elapsedRealtime()
        recentStepTimes.removeAll { now - it > CADENCE_WINDOW_MS }
        val last = recentStepTimes.lastOrNull() ?: return 0
        if (now - last > 3000) return 0
        return recentStepTimes.size * (60_000 / CADENCE_WINDOW_MS).toInt()
    }

    private val recentStepTimes = mutableListOf<Long>()

    private fun addSteps(n: Int, timeMs: Long) {
        if (n <= 0) return
        rollDay()
        stepCount += n
        if (SystemClock.elapsedRealtime() - timeMs < CADENCE_WINDOW_MS) {
            repeat(min(n, 20)) { recentStepTimes.add(timeMs) }
        }
        saveSteps()
        onSteps?.invoke()
    }

    private fun today() = LocalDate.now().toString()

    private fun rollDay() {
        if (prefs.getString(KEY_DAY, null) != today()) {
            stepCount = 0
            recentStepTimes.clear()
        }
    }

    private fun loadSteps() {
        stepCount = if (prefs.getString(KEY_DAY, null) == today()) prefs.getInt(KEY_STEPS, 0) else 0
        fallEnabled = prefs.getBoolean(KEY_FALL_ENABLED, true)
    }

    private fun saveSteps() {
        prefs.edit().putString(KEY_DAY, today()).putInt(KEY_STEPS, stepCount).apply()
    }

    private fun onHardwareCounter(total: Float, timeMs: Long) {
        // El contador es acumulado desde que se encendió el teléfono: se suma solo la diferencia
        // con la última lectura guardada (incluye pasos dados con la app cerrada).
        val last = prefs.getFloat(KEY_LAST_RAW, -1f)
        if (last >= 0f && total >= last) addSteps((total - last).toInt(), timeMs)
        prefs.edit().putFloat(KEY_LAST_RAW, total).apply()
    }

    // --- Estimador con acelerómetro (si no hay sensor de pasos o no hay permiso) ---
    private val grav = FloatArray(3)
    private var gravReady = false
    private var vSmooth = 0f
    private var prev1 = 0f
    private var prev2 = 0f
    private var prev1T = 0L
    private var peakEnvelope = 0f
    private var lastPeakT = 0L
    private var walking = false
    private val candidates = mutableListOf<Long>()

    private fun resetEstimator() {
        gravReady = false
        vSmooth = 0f; prev1 = 0f; prev2 = 0f; peakEnvelope = 0f
        lastPeakT = 0L; walking = false
        candidates.clear()
    }

    /**
     * 1) Proyecta la aceleración sobre la gravedad (el rebote vertical al caminar).
     * 2) Suaviza y busca picos con umbral adaptativo.
     * 3) Exige 4 picos con ritmo regular antes de contar: así un sacudón suelto no suma pasos.
     */
    private fun estimateSteps(x: Float, y: Float, z: Float, t: Long) {
        if (!gravReady) {
            grav[0] = x; grav[1] = y; grav[2] = z
            gravReady = true
            return
        }
        grav[0] = GRAVITY_ALPHA * grav[0] + (1 - GRAVITY_ALPHA) * x
        grav[1] = GRAVITY_ALPHA * grav[1] + (1 - GRAVITY_ALPHA) * y
        grav[2] = GRAVITY_ALPHA * grav[2] + (1 - GRAVITY_ALPHA) * z
        val gn = sqrt(grav[0] * grav[0] + grav[1] * grav[1] + grav[2] * grav[2])
        if (gn < 1f) return

        val vertical = (x * grav[0] + y * grav[1] + z * grav[2]) / gn - gn
        vSmooth += SMOOTHING * (vertical - vSmooth)
        peakEnvelope = max(vSmooth, peakEnvelope * ENVELOPE_DECAY)
        val threshold = (0.5f * peakEnvelope).coerceIn(MIN_PEAK, MAX_PEAK)

        val isPeak = prev1 > prev2 && prev1 >= vSmooth && prev1 > threshold &&
            prev1T - lastPeakT > MIN_STEP_INTERVAL_MS
        if (isPeak) onPeak(prev1T)

        prev2 = prev1
        prev1 = vSmooth
        prev1T = t
    }

    private fun onPeak(t: Long) {
        lastPeakT = t
        if (candidates.isNotEmpty() && t - candidates.last() > MAX_STEP_INTERVAL_MS) {
            candidates.clear()
            walking = false
        }
        candidates.add(t)
        while (candidates.size > 4) candidates.removeAt(0)

        if (walking) {
            addSteps(1, t)
            return
        }
        if (candidates.size == 4) {
            val intervals = (1 until 4).map { candidates[it] - candidates[it - 1] }
            val mean = intervals.average()
            val regular = (intervals.max() - intervals.min()) < 0.35 * mean
            if (regular) {
                walking = true
                addSteps(4, t) // los 4 pasos de "calentamiento" se cuentan retroactivamente
            }
        }
    }

    // ----------------------------------------------------------------- Caídas

    fun isFallMonitoringEnabled() = fallEnabled

    fun setFallMonitoring(enabled: Boolean) {
        fallEnabled = enabled
        prefs.edit().putBoolean(KEY_FALL_ENABLED, enabled).apply()
        if (enabled) {
            setFall(FallState.MONITORING)
        } else {
            stopAlarm()
            setFall(FallState.OFF)
        }
    }

    fun dismissAlert() {
        stopAlarm()
        resetFallDetector()
        setFall(if (fallEnabled) FallState.MONITORING else FallState.OFF)
    }

    private var freeFallStart = 0L
    private var freeFallLast = 0L
    private var armedUntil = 0L
    private var impactTime = 0L
    private var stillSamples = 0
    private var totalSamples = 0

    private fun resetFallDetector() {
        freeFallStart = 0L; freeFallLast = 0L; armedUntil = 0L
        impactTime = 0L; stillSamples = 0; totalSamples = 0
    }

    private fun setFall(s: FallState) {
        if (fallState == s) return
        fallState = s
        onFall?.invoke()
    }

    /**
     * Tres fases, para evitar falsas alarmas al dejar el teléfono sobre la mesa o al correr:
     *  1) caída libre (aceleración casi nula) durante al menos 50 ms,
     *  2) impacto fuerte justo después,
     *  3) quietud los siguientes segundos. Si te levantas y te mueves, se cancela sola.
     */
    private fun detectFall(mag: Float, t: Long) {
        when (fallState) {
            FallState.OFF, FallState.ALERT -> return

            FallState.MONITORING, FallState.FALLING -> {
                if (mag < FREE_FALL_MS2) {
                    if (freeFallStart == 0L) freeFallStart = t
                    freeFallLast = t
                    if (t - freeFallStart > MAX_FREE_FALL_MS) { // lectura anómala, se ignora
                        freeFallStart = 0L
                    } else if (fallState == FallState.MONITORING && t - freeFallStart >= MIN_FREE_FALL_MS) {
                        setFall(FallState.FALLING)
                    }
                    return
                }

                if (freeFallStart != 0L) {
                    if (freeFallLast - freeFallStart >= MIN_FREE_FALL_MS) armedUntil = t + IMPACT_WINDOW_MS
                    freeFallStart = 0L
                }

                if (mag > IMPACT_MS2 && (t <= armedUntil || mag > HARD_IMPACT_MS2)) {
                    impactTime = t
                    stillSamples = 0
                    totalSamples = 0
                    armedUntil = 0L
                    setFall(FallState.VERIFYING)
                } else if (fallState == FallState.FALLING && t > armedUntil) {
                    setFall(FallState.MONITORING)
                }
            }

            FallState.VERIFYING -> {
                val dt = t - impactTime
                if (dt < SETTLE_MS) return
                totalSamples++
                if (abs(mag - GRAVITY) < STILL_BAND) stillSamples++
                if (dt > VERIFY_MS) {
                    val stillRatio = if (totalSamples > 0) stillSamples.toFloat() / totalSamples else 0f
                    if (stillRatio >= STILL_RATIO) triggerAlert() else {
                        resetFallDetector()
                        setFall(FallState.MONITORING)
                    }
                }
            }
        }
    }

    private fun triggerAlert() {
        resetFallDetector()
        lastFallAtMs = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_FALL, lastFallAtMs).apply()
        startAlarm()
        setFall(FallState.ALERT)
    }

    private fun vibrator(): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    private val stopAlarmRunnable = Runnable { stopAlarm() }

    private fun startAlarm() {
        // Vibra en bucle hasta que el usuario toque «Estoy bien» (máximo 60 s).
        vibrator().vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 300), 0))
        handler.removeCallbacks(stopAlarmRunnable)
        handler.postDelayed(stopAlarmRunnable, 60_000)
    }

    private fun stopAlarm() {
        handler.removeCallbacks(stopAlarmRunnable)
        vibrator().cancel()
    }

    // ---------------------------------------------------------------- Eventos

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        val t = event.timestamp / 1_000_000L // ms, misma base que SystemClock.elapsedRealtime()
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> if (useHardware) onHardwareCounter(event.values[0], t)
            Sensor.TYPE_STEP_DETECTOR -> if (useHardware) addSteps(1, t)
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val mag = sqrt(x * x + y * y + z * z)
                gForce = mag / GRAVITY

                if (!useHardware) estimateSteps(x, y, z, t)
                detectFall(mag, t)
                onAccel?.invoke(x, y, z)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        private const val KEY_DAY = "day"
        private const val KEY_STEPS = "steps"
        private const val KEY_LAST_RAW = "last_raw"
        private const val KEY_LAST_FALL = "last_fall"
        private const val KEY_FALL_ENABLED = "fall_enabled"

        private const val GRAVITY = 9.81f
        private const val CADENCE_WINDOW_MS = 6000L

        // Estimador de pasos
        private const val GRAVITY_ALPHA = 0.92f
        private const val SMOOTHING = 0.3f
        private const val ENVELOPE_DECAY = 0.998f
        private const val MIN_PEAK = 0.8f            // m/s²: por debajo es ruido
        private const val MAX_PEAK = 3.0f
        private const val MIN_STEP_INTERVAL_MS = 250L // máx. 4 pasos/s
        private const val MAX_STEP_INTERVAL_MS = 1100L

        // Detector de caídas
        private const val FREE_FALL_MS2 = 4.5f        // ≈0.45 g
        private const val MIN_FREE_FALL_MS = 50L
        private const val MAX_FREE_FALL_MS = 1500L
        private const val IMPACT_WINDOW_MS = 1200L
        private const val IMPACT_MS2 = 22f            // ≈2.2 g
        private const val HARD_IMPACT_MS2 = 40f       // ≈4 g (caída con el teléfono en el bolsillo)
        private const val SETTLE_MS = 600L
        private const val VERIFY_MS = 3500L
        private const val STILL_BAND = 1.5f
        private const val STILL_RATIO = 0.65f

        @Volatile private var instance: MotionMonitor? = null

        fun get(context: Context): MotionMonitor =
            instance ?: synchronized(this) {
                instance ?: MotionMonitor(context).also { instance = it }
            }
    }
}
