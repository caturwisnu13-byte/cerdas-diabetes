package com.example.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

class GlucoseAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val patientName = intent.getStringExtra(GlucoseAlarmScheduler.EXTRA_PATIENT_NAME)
            ?: "Pasien Cerdas Dabetes"
        val testType = intent.getStringExtra(GlucoseAlarmScheduler.EXTRA_TEST_TYPE)
            ?: "Cek Gula Darah"
        val lastGlucose = intent.getStringExtra(GlucoseAlarmScheduler.EXTRA_LAST_GLUCOSE)
            ?: "Waktunya pemeriksaan berkala"
        val educationHint = intent.getStringExtra(GlucoseAlarmScheduler.EXTRA_EDUCATION_HINT)
            ?: "Segera lakukan pemeriksaan gula darah sesuai pedoman WHO & Kemenkes RI."
        val riskCategory = intent.getStringExtra(GlucoseAlarmScheduler.EXTRA_RISK_CATEGORY)
            ?: "TERKENDALI"

        // Briefly wake screen if sleeping
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            val wakeLock = powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "CerdasDabetes:GlucoseAlarmWakeLock"
            )
            wakeLock.acquire(10_000L)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire wake lock", e)
        }

        ensureNotificationChannel(context)

        val fullScreenIntent = Intent(context, AlarmPopupActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(GlucoseAlarmScheduler.EXTRA_PATIENT_NAME, patientName)
            putExtra(GlucoseAlarmScheduler.EXTRA_TEST_TYPE, testType)
            putExtra(GlucoseAlarmScheduler.EXTRA_LAST_GLUCOSE, lastGlucose)
            putExtra(GlucoseAlarmScheduler.EXTRA_EDUCATION_HINT, educationHint)
            putExtra(GlucoseAlarmScheduler.EXTRA_RISK_CATEGORY, riskCategory)
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.alarm_popup_title))
            .setContentText("$testType • $lastGlucose")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Halo $patientName, waktunya $testType.\n$educationHint")
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOngoing(true)
            .setSound(alarmSound)
            .setVibrate(longArrayOf(0, 500, 300, 500, 300, 700))
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        notification.flags = notification.flags or Notification.FLAG_INSISTENT

        val canPost = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        if (canPost) {
            try {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            } catch (e: SecurityException) {
                Log.w(TAG, "Notification permission denied", e)
            }
        }

        // Attempt direct launch when allowed (e.g. interactive foreground/lockscreen fallback)
        try {
            context.startActivity(fullScreenIntent)
        } catch (e: Exception) {
            Log.d(TAG, "Relying on full-screen intent notification from background: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "GlucoseAlarmReceiver"
        const val CHANNEL_ID = "cerdas_dabetes_glucose_alarm_v1"
        const val NOTIFICATION_ID = 9401

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (manager.getNotificationChannel(CHANNEL_ID) != null) return

                val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.alarm_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.alarm_channel_desc)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 700)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setBypassDnd(true)
                    setSound(alarmSound, audioAttrs)
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun dismissNotification(context: Context) {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }
}

class BootAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        ) {
            val saved = AlarmStorage.loadAlarm(context)
            if (saved.active && saved.triggerAtMillis > System.currentTimeMillis()) {
                GlucoseAlarmScheduler.scheduleAlarm(
                    context = context,
                    triggerAtMillis = saved.triggerAtMillis,
                    patientName = saved.patientName,
                    testTypeLabel = saved.testTypeLabel,
                    lastGlucoseInfo = saved.lastGlucoseInfo,
                    educationHint = saved.educationHint,
                    riskCategory = saved.riskCategory,
                    persistToPrefs = false
                )
            }
        }
    }
}
