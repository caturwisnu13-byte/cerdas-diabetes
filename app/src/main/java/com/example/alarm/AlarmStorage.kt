package com.example.alarm

import android.content.Context

data class ScheduledGlucoseAlarm(
    val active: Boolean,
    val triggerAtMillis: Long,
    val patientName: String,
    val testTypeLabel: String,
    val lastGlucoseInfo: String,
    val educationHint: String,
    val riskCategory: String
)

object AlarmStorage {
    private const val PREFS_NAME = "cerdas_dabetes_alarm_prefs"
    private const val KEY_ACTIVE = "alarm_active"
    private const val KEY_TRIGGER_AT = "alarm_trigger_at"
    private const val KEY_PATIENT_NAME = "alarm_patient_name"
    private const val KEY_TEST_TYPE = "alarm_test_type"
    private const val KEY_LAST_GLUCOSE = "alarm_last_glucose"
    private const val KEY_EDUCATION_HINT = "alarm_education_hint"
    private const val KEY_RISK_CATEGORY = "alarm_risk_category"

    fun saveAlarm(context: Context, alarm: ScheduledGlucoseAlarm) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACTIVE, alarm.active)
            .putLong(KEY_TRIGGER_AT, alarm.triggerAtMillis)
            .putString(KEY_PATIENT_NAME, alarm.patientName)
            .putString(KEY_TEST_TYPE, alarm.testTypeLabel)
            .putString(KEY_LAST_GLUCOSE, alarm.lastGlucoseInfo)
            .putString(KEY_EDUCATION_HINT, alarm.educationHint)
            .putString(KEY_RISK_CATEGORY, alarm.riskCategory)
            .apply()
    }

    fun loadAlarm(context: Context): ScheduledGlucoseAlarm {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ScheduledGlucoseAlarm(
            active = prefs.getBoolean(KEY_ACTIVE, false),
            triggerAtMillis = prefs.getLong(KEY_TRIGGER_AT, 0L),
            patientName = prefs.getString(KEY_PATIENT_NAME, "Pasien Cerdas Dabetes").orEmpty(),
            testTypeLabel = prefs.getString(KEY_TEST_TYPE, "Cek Gula Darah").orEmpty(),
            lastGlucoseInfo = prefs.getString(KEY_LAST_GLUCOSE, "Sesuai jadwal WHO/Kemenkes").orEmpty(),
            educationHint = prefs.getString(
                KEY_EDUCATION_HINT,
                "Segera lakukan pemeriksaan gula darah sesuai jadwal untuk memantau kendali glikemik Anda."
            ).orEmpty(),
            riskCategory = prefs.getString(KEY_RISK_CATEGORY, "TERKENDALI").orEmpty()
        )
    }

    fun clearAlarm(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACTIVE, false)
            .putLong(KEY_TRIGGER_AT, 0L)
            .apply()
    }
}
