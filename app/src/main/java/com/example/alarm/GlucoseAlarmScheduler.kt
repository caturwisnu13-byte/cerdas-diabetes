package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.MainActivity

object GlucoseAlarmScheduler {
    private const val TAG = "GlucoseAlarmScheduler"
    private const val ALARM_REQUEST_CODE = 7021

    const val EXTRA_PATIENT_NAME = "extra_patient_name"
    const val EXTRA_TEST_TYPE = "extra_test_type"
    const val EXTRA_LAST_GLUCOSE = "extra_last_glucose"
    const val EXTRA_EDUCATION_HINT = "extra_education_hint"
    const val EXTRA_RISK_CATEGORY = "extra_risk_category"
    const val EXTRA_TRIGGER_MILLIS = "extra_trigger_millis"
    const val EXTRA_OPEN_GLUCOSE_TAB = "extra_open_glucose_tab"

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleAlarm(
        context: Context,
        triggerAtMillis: Long,
        patientName: String,
        testTypeLabel: String,
        lastGlucoseInfo: String,
        educationHint: String,
        riskCategory: String,
        persistToPrefs: Boolean = true
    ): Boolean {
        val safeTrigger = maxOf(triggerAtMillis, System.currentTimeMillis() + 3_000L)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val broadcastIntent = Intent(context.applicationContext, GlucoseAlarmReceiver::class.java).apply {
            putExtra(EXTRA_PATIENT_NAME, patientName)
            putExtra(EXTRA_TEST_TYPE, testTypeLabel)
            putExtra(EXTRA_LAST_GLUCOSE, lastGlucoseInfo)
            putExtra(EXTRA_EDUCATION_HINT, educationHint)
            putExtra(EXTRA_RISK_CATEGORY, riskCategory)
            putExtra(EXTRA_TRIGGER_MILLIS, safeTrigger)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context.applicationContext,
            ALARM_REQUEST_CODE,
            broadcastIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context.applicationContext, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_GLUCOSE_TAB, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val showPendingIntent = PendingIntent.getActivity(
            context.applicationContext,
            ALARM_REQUEST_CODE + 1,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val exactScheduled = try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                val alarmClockInfo = AlarmManager.AlarmClockInfo(safeTrigger, showPendingIntent)
                alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
                true
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
                false
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm permission unavailable, using setAndAllowWhileIdle fallback", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
            false
        }

        if (persistToPrefs) {
            AlarmStorage.saveAlarm(
                context = context,
                alarm = ScheduledGlucoseAlarm(
                    active = true,
                    triggerAtMillis = safeTrigger,
                    patientName = patientName,
                    testTypeLabel = testTypeLabel,
                    lastGlucoseInfo = lastGlucoseInfo,
                    educationHint = educationHint,
                    riskCategory = riskCategory
                )
            )
        }
        return exactScheduled
    }

    fun scheduleSnooze15Minutes(
        context: Context,
        patientName: String,
        testTypeLabel: String,
        lastGlucoseInfo: String,
        educationHint: String,
        riskCategory: String
    ) {
        val triggerAt = System.currentTimeMillis() + 15L * 60L * 1000L
        scheduleAlarm(
            context = context,
            triggerAtMillis = triggerAt,
            patientName = patientName,
            testTypeLabel = testTypeLabel,
            lastGlucoseInfo = lastGlucoseInfo,
            educationHint = educationHint,
            riskCategory = riskCategory,
            persistToPrefs = true
        )
    }

    fun scheduleQuickTestPopup(
        context: Context,
        patientName: String,
        lastGlucoseInfo: String,
        educationHint: String,
        riskCategory: String
    ) {
        val triggerAt = System.currentTimeMillis() + 5_000L
        scheduleAlarm(
            context = context,
            triggerAtMillis = triggerAt,
            patientName = patientName,
            testTypeLabel = "Uji Alarm Cek Gula Darah",
            lastGlucoseInfo = lastGlucoseInfo,
            educationHint = educationHint,
            riskCategory = riskCategory,
            persistToPrefs = false
        )
    }

    fun cancelAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context.applicationContext, GlucoseAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context.applicationContext,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
        AlarmStorage.clearAlarm(context)
    }
}
