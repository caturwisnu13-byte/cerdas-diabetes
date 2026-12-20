package com.example.activity

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ExerciseMode(
    val wireValue: String,
    val label: String,
    val metValue: Double,
    val strideHeightMultiplier: Double,
    val clinicalTip: String
) {
    WALKING(
        wireValue = "WALKING",
        label = "Jalan Kaki",
        metValue = 3.5,
        strideHeightMultiplier = 0.415,
        clinicalTip = "Jalan cepat 30 menit/hari sangat aman untuk menurunkan gula darah setelah makan pada pasien DM Tipe 2."
    ),
    JOGGING(
        wireValue = "JOGGING",
        label = "Jogging",
        metValue = 7.0,
        strideHeightMultiplier = 0.55,
        clinicalTip = "Jogging intensitas sedang membantu meningkatkan sensitivitas insulin. Pastikan gunakan sepatu nyaman pelindung kaki."
    ),
    RUNNING(
        wireValue = "RUNNING",
        label = "Lari",
        metValue = 9.8,
        strideHeightMultiplier = 0.65,
        clinicalTip = "Lari membakar glukosa cepat. Cek gula darah sebelum & sesudah sesi dan siapkan karbohidrat cepat bila memakai insulin."
    );

    companion object {
        fun fromWire(raw: String?): ExerciseMode =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: WALKING
    }
}

data class ActivitySessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val mode: ExerciseMode,
    val steps: Int,
    val durationSeconds: Long,
    val distanceMeters: Double,
    val caloriesBurned: Int,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val sensorSource: String
)

object ActivityMetricsCalculator {

    const val DAILY_STEP_GOAL = 7_500
    const val WEEKLY_ACTIVE_MINUTES_GOAL = 150

    fun estimateDistanceMeters(steps: Int, heightCm: Double, mode: ExerciseMode): Double {
        if (steps <= 0) return 0.0
        val safeHeightMeters = heightCm.coerceIn(120.0, 210.0) / 100.0
        val strideMeters = safeHeightMeters * mode.strideHeightMultiplier
        return steps * strideMeters
    }

    fun estimateCalories(
        steps: Int,
        durationSeconds: Long,
        weightKg: Double,
        mode: ExerciseMode
    ): Int {
        if (steps <= 0 && durationSeconds <= 0L) return 0
        val safeWeight = weightKg.coerceIn(35.0, 180.0)
        val hours = durationSeconds / 3600.0
        val metCalories = mode.metValue * safeWeight * hours
        val stepCalories = steps * (0.04 * (safeWeight / 65.0)) * when (mode) {
            ExerciseMode.WALKING -> 1.0
            ExerciseMode.JOGGING -> 1.35
            ExerciseMode.RUNNING -> 1.65
        }
        return maxOf(metCalories, stepCalories).roundToInt().coerceAtLeast(if (steps > 0) 1 else 0)
    }

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val hrs = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return if (hrs > 0) {
            "%02d:%02d:%02d".format(hrs, mins, secs)
        } else {
            "%02d:%02d".format(mins, secs)
        }
    }

    fun isSameDay(tsMillis: Long, referenceMillis: Long = System.currentTimeMillis()): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = tsMillis }
        val c2 = Calendar.getInstance().apply { timeInMillis = referenceMillis }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    fun isWithinLast7Days(tsMillis: Long, referenceMillis: Long = System.currentTimeMillis()): Boolean {
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        return tsMillis in (referenceMillis - sevenDaysMs)..(referenceMillis + 60_000L)
    }
}

/**
 * Persists patient physical activity sessions locally using SharedPreferences JSON.
 */
object ActivitySessionStorage {
    private const val PREF_NAME = "cerdas_dabetes_activity_sessions"
    private const val KEY_SESSIONS = "sessions_json"
    private const val MAX_SESSIONS = 60

    fun loadSessions(context: Context): List<ActivitySessionRecord> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SESSIONS, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        ActivitySessionRecord(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            mode = ExerciseMode.fromWire(obj.optString("mode")),
                            steps = obj.optInt("steps", 0).coerceAtLeast(0),
                            durationSeconds = obj.optLong("durationSeconds", 0L).coerceAtLeast(0L),
                            distanceMeters = obj.optDouble("distanceMeters", 0.0).coerceAtLeast(0.0),
                            caloriesBurned = obj.optInt("caloriesBurned", 0).coerceAtLeast(0),
                            startedAtMillis = obj.optLong("startedAtMillis", 0L),
                            endedAtMillis = obj.optLong("endedAtMillis", 0L),
                            sensorSource = obj.optString("sensorSource", "Sensor Langkah HP")
                        )
                    )
                }
            }.sortedByDescending { it.endedAtMillis }
        }.getOrDefault(emptyList())
    }

    fun saveSession(context: Context, session: ActivitySessionRecord): List<ActivitySessionRecord> {
        val updated = (listOf(session) + loadSessions(context))
            .distinctBy { it.id }
            .sortedByDescending { it.endedAtMillis }
            .take(MAX_SESSIONS)
        persistList(context, updated)
        return updated
    }

    fun deleteSession(context: Context, sessionId: String): List<ActivitySessionRecord> {
        val updated = loadSessions(context).filterNot { it.id == sessionId }
        persistList(context, updated)
        return updated
    }

    private fun persistList(context: Context, list: List<ActivitySessionRecord>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("mode", s.mode.wireValue)
                    put("steps", s.steps)
                    put("durationSeconds", s.durationSeconds)
                    put("distanceMeters", s.distanceMeters)
                    put("caloriesBurned", s.caloriesBurned)
                    put("startedAtMillis", s.startedAtMillis)
                    put("endedAtMillis", s.endedAtMillis)
                    put("sensorSource", s.sensorSource)
                }
            )
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_SESSIONS, arr.toString())
            .apply()
    }
}

/**
 * Real Android hardware step sensor controller.
 * Prefers TYPE_STEP_COUNTER, falls back to TYPE_STEP_DETECTOR, and finally real TYPE_ACCELEROMETER
 * peak detection on devices without a dedicated step coprocessor. Never simulates fake steps.
 */
class StepSensorController(context: Context) : SensorEventListener {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val stepCounterSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val stepDetectorSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    private val accelerometerSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var activeSensor: Sensor? = null
    private var stepCounterBaseline: Float? = null
    private var accumulatedSteps: Int = 0
    private var isRegistered: Boolean = false
    private var onStepsChanged: ((Int) -> Unit)? = null

    // Accelerometer real peak detection state (gravity low-pass filter + dynamic peak threshold)
    private var gravityFiltered = SensorManager.GRAVITY_EARTH
    private var lastAccelStepTimestampMs = 0L
    private var aboveThreshold = false

    val hasAnyStepSensor: Boolean
        get() = stepCounterSensor != null || stepDetectorSensor != null || accelerometerSensor != null

    val requiresActivityRecognitionPermission: Boolean
        get() = stepCounterSensor != null || stepDetectorSensor != null

    val activeSensorLabel: String
        get() = when {
            stepCounterSensor != null -> "Sensor Penghitung Langkah HP"
            stepDetectorSensor != null -> "Sensor Detektor Langkah HP"
            accelerometerSensor != null -> "Sensor Akselerometer HP"
            else -> "Sensor gerak tidak tersedia di perangkat ini"
        }

    fun startListening(initialSteps: Int, useHardwareStepSensors: Boolean, onUpdate: (Int) -> Unit): Boolean {
        stopListening()
        accumulatedSteps = initialSteps.coerceAtLeast(0)
        stepCounterBaseline = null
        aboveThreshold = false
        onStepsChanged = onUpdate

        val chosenSensor: Sensor? = if (useHardwareStepSensors) {
            stepCounterSensor ?: stepDetectorSensor ?: accelerometerSensor
        } else {
            accelerometerSensor
        }

        if (chosenSensor == null) return false

        val samplingPeriod = if (chosenSensor.type == Sensor.TYPE_ACCELEROMETER) {
            SensorManager.SENSOR_DELAY_GAME
        } else {
            SensorManager.SENSOR_DELAY_UI
        }

        val registered = sensorManager.registerListener(this, chosenSensor, samplingPeriod)
        if (registered) {
            activeSensor = chosenSensor
            isRegistered = true
        }
        return registered
    }

    fun stopListening() {
        if (isRegistered) {
            sensorManager.unregisterListener(this)
            isRegistered = false
        }
        activeSensor = null
        stepCounterBaseline = null
        onStepsChanged = null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                val totalSinceBoot = event.values.firstOrNull() ?: return
                val baseline = stepCounterBaseline
                if (baseline == null) {
                    stepCounterBaseline = totalSinceBoot
                } else {
                    val delta = (totalSinceBoot - baseline).roundToInt().coerceAtLeast(0)
                    if (delta > 0) {
                        stepCounterBaseline = totalSinceBoot
                        accumulatedSteps += delta
                        onStepsChanged?.invoke(accumulatedSteps)
                    }
                }
            }

            Sensor.TYPE_STEP_DETECTOR -> {
                val stepVal = event.values.firstOrNull() ?: return
                if (stepVal >= 1.0f) {
                    accumulatedSteps += 1
                    onStepsChanged?.invoke(accumulatedSteps)
                }
            }

            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val magnitude = sqrt(x * x + y * y + z * z)
                gravityFiltered = 0.85f * gravityFiltered + 0.15f * magnitude
                val linearAccel = abs(magnitude - gravityFiltered)

                val nowMs = System.currentTimeMillis()
                val stepThreshold = 2.1f
                val resetThreshold = 1.0f
                val minStepIntervalMs = 310L

                if (!aboveThreshold && linearAccel > stepThreshold && (nowMs - lastAccelStepTimestampMs) >= minStepIntervalMs) {
                    aboveThreshold = true
                    lastAccelStepTimestampMs = nowMs
                    accumulatedSteps += 1
                    onStepsChanged?.invoke(accumulatedSteps)
                } else if (aboveThreshold && linearAccel < resetThreshold) {
                    aboveThreshold = false
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No action required
    }
}
