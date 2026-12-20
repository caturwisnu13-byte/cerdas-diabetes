package com.example.ui.patient

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.alarm.AlarmStorage
import com.example.alarm.GlucoseAlarmScheduler
import com.example.domain.ClinicalEvaluation
import com.example.domain.DiabetesClinicalEngine
import com.example.model.GlucoseReading
import com.example.model.GlucoseTestType
import com.example.model.PatientProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RiskBadge
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.riskColorsFor
import com.example.ui.theme.ClinicalNumberSmallStyle
import com.example.ui.theme.ClinicalNumberStyle
import com.example.viewmodel.UiState
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BloodGlucoseCheckTab(
    patientProfile: PatientProfile?,
    readingsState: UiState<List<GlucoseReading>>,
    isSaving: Boolean,
    onSubmitCheck: (
        patient: PatientProfile,
        evaluation: ClinicalEvaluation,
        scheduledNextMillis: Long,
        scheduledNextLabel: String,
        reminderActive: Boolean,
        patientNote: String,
        measuredAtMillis: Long,
        onSaved: () -> Unit
    ) -> Unit,
    onCancelAlarmSync: (patientId: String) -> Unit,
    onInfoMessage: (String) -> Unit
) {
    val context = LocalContext.current

    if (patientProfile == null) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            EmptyStateCard(
                icon = Icons.Filled.Bloodtype,
                title = "Profil Pasien Belum Tersedia",
                description = "Algoritma cek gula darah WHO/Kemenkes membutuhkan data awal (jenis DM & HbA1c awal) yang diinput oleh Petugas Kesehatan melalui Aplikasi Web Petugas Cerdas Dabetes. Silakan berikan email Google Anda di tab Profil Data Pasien kepada petugas."
            )
        }
        return
    }

    var selectedTestType by remember { mutableStateOf(GlucoseTestType.GDP) }
    var glucoseText by remember { mutableStateOf("") }
    var patientNote by remember { mutableStateOf("") }
    var enablePopupAlarm by remember { mutableStateOf(true) }

    var savedAlarm by remember { mutableStateOf(AlarmStorage.loadAlarm(context)) }
    val canExactAlarm = remember { GlucoseAlarmScheduler.canScheduleExactAlarms(context) }

    val parsedGlucose = glucoseText.replace(",", ".").toDoubleOrNull()
    val liveEvaluation = remember(parsedGlucose, selectedTestType, patientProfile.dmType, patientProfile.baselineHba1c) {
        if (parsedGlucose != null && parsedGlucose in 20.0..900.0) {
            DiabetesClinicalEngine.evaluateGlucoseCheck(
                glucoseMgDl = parsedGlucose,
                testType = selectedTestType,
                dmType = patientProfile.diagnosisType(),
                baselineHba1c = patientProfile.baselineHba1c
            )
        } else {
            null
        }
    }

    var customScheduleMillis by remember { mutableLongStateOf(0L) }
    var customScheduleNote by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(liveEvaluation?.recommendedNextCheckMillis) {
        if (liveEvaluation != null) {
            customScheduleMillis = liveEvaluation.recommendedNextCheckMillis
            customScheduleNote = null
        }
    }

    fun openDateTimePicker(initialMillis: Long) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = if (initialMillis > System.currentTimeMillis()) initialMillis else System.currentTimeMillis() + 3600_000L
        }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        val picked = Calendar.getInstance().apply {
                            set(year, month, day, hour, minute, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        if (picked.timeInMillis <= System.currentTimeMillis()) {
                            onInfoMessage("Pilih waktu di masa depan untuk pengingat alarm.")
                        } else {
                            customScheduleMillis = picked.timeInMillis
                            customScheduleNote = "Jadwal diatur pasien: ${DiabetesClinicalEngine.formatDateTimeIndonesian(picked.timeInMillis)}"
                        }
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    true
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.minDate = System.currentTimeMillis() - 1000L
        }.show()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("glucose_check_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Active Alarm Status Banner + 5-second Test Pop-Up
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (savedAlarm.active) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(
                    1.dp,
                    if (savedAlarm.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (savedAlarm.active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (savedAlarm.active) Icons.Filled.AlarmOn else Icons.Filled.AlarmOff,
                                contentDescription = null,
                                tint = if (savedAlarm.active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (savedAlarm.active) "Alarm Pop-Up Aktif" else "Alarm Cek Gula Darah Belum Aktif",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (savedAlarm.active) {
                                    "${DiabetesClinicalEngine.formatDateTimeIndonesian(savedAlarm.triggerAtMillis)} • ${savedAlarm.testTypeLabel}"
                                } else {
                                    "Input hasil gula darah di bawah untuk menjadwalkan alarm pop-up otomatis."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val lastInfo = patientProfile.lastGlucoseMgDl?.let {
                                    "Hasil terakhir: ${it.roundToInt()} mg/dL (${patientProfile.lastTestType ?: "GDS"})"
                                } ?: "Simulasi pengingat cek gula darah"
                                GlucoseAlarmScheduler.scheduleQuickTestPopup(
                                    context = context,
                                    patientName = patientProfile.fullName,
                                    lastGlucoseInfo = lastInfo,
                                    educationHint = "Alarm ini tetap muncul pop-up di layar HP walaupun aplikasi ditutup atau layar terkunci.",
                                    riskCategory = patientProfile.lastRiskCategory ?: "TERKENDALI"
                                )
                                onInfoMessage("Uji alarm pop-up dijadwalkan dalam 5 detik! Coba tutup/minimize aplikasi sekarang.")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("test_alarm_popup_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Uji Pop-Up (5 dtk)", maxLines = 1)
                        }

                        if (savedAlarm.active) {
                            TextButton(
                                onClick = {
                                    GlucoseAlarmScheduler.cancelAlarm(context)
                                    savedAlarm = AlarmStorage.loadAlarm(context)
                                    onCancelAlarmSync(patientProfile.id)
                                    onInfoMessage("Alarm pengingat dimatikan.")
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("cancel_alarm_button")
                            ) {
                                Text("Matikan")
                            }
                        }
                    }

                    if (!canExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Izinkan Alarm Tepat Waktu di Pengaturan Android agar pop-up tepat detik",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }

        // 2. Blood Glucose Input Form Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Catat Hasil Cek Gula Darah",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        text = "Jenis Pemeriksaan (Standar WHO)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlucoseTestType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedTestType == type,
                                onClick = { selectedTestType = type },
                                label = { Text(type.shortTitle) },
                                modifier = Modifier.testTag("test_type_chip_${type.wireValue.lowercase()}")
                            )
                        }
                    }

                    Text(
                        text = "${selectedTestType.whoFullName} — ${selectedTestType.indonesianDescription}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedTextField(
                        value = glucoseText,
                        onValueChange = { raw ->
                            if (raw.length <= 6 && raw.all { it.isDigit() || it == '.' || it == ',' }) {
                                glucoseText = raw
                            }
                        },
                        label = { Text("Hasil Gula Darah (mg/dL)") },
                        placeholder = { Text("Contoh: 145") },
                        suffix = {
                            if (parsedGlucose != null && parsedGlucose in 20.0..900.0) {
                                Text(
                                    text = String.format(Locale.US, "%.1f mmol/L", DiabetesClinicalEngine.mgDlToMmolL(parsedGlucose)),
                                    style = ClinicalNumberSmallStyle.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text("mg/dL")
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("glucose_value_input")
                    )

                    OutlinedTextField(
                        value = patientNote,
                        onValueChange = { if (it.length <= 300) patientNote = it },
                        label = { Text("Catatan Kondisi / Makanan / Gejala (Opsional)") },
                        placeholder = { Text("Misal: 2 jam setelah sarapan, sedikit pusing...") },
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("patient_note_input")
                    )
                }
            }
        }

        // 3. Automatic WHO / Kemenkes Algorithm Result + Education + Custom Schedule Picker
        if (liveEvaluation != null) {
            item {
                val colors = riskColorsFor(liveEvaluation.riskCategory)
                val effectiveScheduleMillis = if (customScheduleMillis > System.currentTimeMillis()) {
                    customScheduleMillis
                } else {
                    liveEvaluation.recommendedNextCheckMillis
                }
                val effectiveScheduleLabel = customScheduleNote ?: liveEvaluation.nextCheckScheduleTitle

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, colors.accent)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RiskBadge(riskCategory = liveEvaluation.riskCategory)
                            Text(
                                text = "${liveEvaluation.glucoseMgDl.roundToInt()} mg/dL (${String.format(Locale.US, "%.1f", liveEvaluation.glucoseMmolL)} mmol/L)",
                                style = ClinicalNumberSmallStyle,
                                color = colors.accent
                            )
                        }

                        Text(
                            text = liveEvaluation.whoStatus,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // Clinical Education & Action Box
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.container.copy(alpha = 0.7f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.HealthAndSafety,
                                        contentDescription = null,
                                        tint = colors.content,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = liveEvaluation.educationTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.content
                                    )
                                }
                                Text(
                                    text = liveEvaluation.educationSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.content
                                )
                                liveEvaluation.actionSteps.forEachIndexed { idx, step ->
                                    Text(
                                        text = "${idx + 1}. $step",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.content
                                    )
                                }
                            }
                        }

                        // Warning Signs
                        if (liveEvaluation.warningSigns.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Filled.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Tanda Bahaya (Kapan Harus ke Faskes/IGD):",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        liveEvaluation.warningSigns.forEach { sign ->
                                            Text(
                                                text = "• $sign",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Automatic Recommendation + Patient Custom Time Picker
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Algoritma Jadwal Cek Ulang Otomatis",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Text(
                                text = liveEvaluation.algorithmRationale,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Referensi: ${liveEvaluation.guidelineReference}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = effectiveScheduleLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = DiabetesClinicalEngine.formatDateTimeIndonesian(effectiveScheduleMillis),
                                            style = ClinicalNumberSmallStyle,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { openDateTimePicker(effectiveScheduleMillis) },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("customize_schedule_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Filled.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Atur Jam")
                                    }
                                }
                            }

                            if (customScheduleNote != null) {
                                TextButton(
                                    onClick = {
                                        customScheduleMillis = liveEvaluation.recommendedNextCheckMillis
                                        customScheduleNote = null
                                    }
                                ) {
                                    Text("Kembalikan ke Rekomendasi Otomatis WHO/Kemenkes")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Aktifkan Alarm Pop-Up di Layar HP",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = "Muncul otomatis walau aplikasi tidak aktif / mati",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = enablePopupAlarm,
                                    onCheckedChange = { enablePopupAlarm = it },
                                    modifier = Modifier.testTag("enable_alarm_switch")
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val measuredNow = System.currentTimeMillis()
                                onSubmitCheck(
                                    patientProfile,
                                    liveEvaluation,
                                    effectiveScheduleMillis,
                                    effectiveScheduleLabel,
                                    enablePopupAlarm,
                                    patientNote,
                                    measuredNow
                                ) {
                                    if (enablePopupAlarm) {
                                        GlucoseAlarmScheduler.scheduleAlarm(
                                            context = context,
                                            triggerAtMillis = effectiveScheduleMillis,
                                            patientName = patientProfile.fullName,
                                            testTypeLabel = "Cek ${liveEvaluation.suggestedNextTestType.shortTitle} (${liveEvaluation.suggestedNextTestType.whoFullName})",
                                            lastGlucoseInfo = "Hasil sebelumnya: ${liveEvaluation.glucoseMgDl.roundToInt()} mg/dL (${liveEvaluation.testType.shortTitle})",
                                            educationHint = liveEvaluation.educationSummary,
                                            riskCategory = liveEvaluation.riskCategory.wireValue
                                        )
                                        savedAlarm = AlarmStorage.loadAlarm(context)
                                    } else {
                                        GlucoseAlarmScheduler.cancelAlarm(context)
                                        savedAlarm = AlarmStorage.loadAlarm(context)
                                    }
                                    glucoseText = ""
                                    patientNote = ""
                                }
                            },
                            enabled = !isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("save_glucose_check_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Menyimpan & Menyinkronkan...")
                            } else {
                                Icon(Icons.Filled.Alarm, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Simpan, Sinkronkan & Pasang Alarm")
                            }
                        }
                    }
                }
            }
        }

        // 4. Synced Reading History + Officer Feedback
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Riwayat Cek & Sinkronisasi Medis",
                    style = MaterialTheme.typography.titleMedium
                )
                SyncStatusPill(label = "Real-time")
            }
        }

        when (readingsState) {
            is UiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Text(
                        text = readingsState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            is UiState.Success -> {
                if (readingsState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Bloodtype,
                            title = "Belum Ada Catatan Cek Gula Darah",
                            description = "Masukkan hasil pengukuran gula darah Anda di atas untuk mendapatkan edukasi WHO/Kemenkes, jadwal cek ulang otomatis, dan sinkronisasi ke petugas kesehatan."
                        )
                    }
                } else {
                    items(readingsState.data, key = { it.id }) { reading ->
                        PatientReadingHistoryCard(reading = reading)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun PatientReadingHistoryCard(reading: GlucoseReading) {
    val risk = reading.parsedRiskCategory()
    val colors = riskColorsFor(risk)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${reading.glucoseMgDl.roundToInt()}",
                        style = ClinicalNumberStyle.copy(fontSize = 24.sp),
                        color = colors.accent
                    )
                    Text(
                        text = "mg/dL (${String.format(Locale.US, "%.1f", reading.glucoseMmolL)} mmol/L)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                RiskBadge(riskCategory = risk)
            }

            Text(
                text = "${reading.parsedTestType().shortTitle} • ${DiabetesClinicalEngine.formatDateTimeIndonesian(reading.measuredAtMillis)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = reading.educationSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "Jadwal cek berikutnya: ${DiabetesClinicalEngine.formatDateTimeIndonesian(reading.nextCheckAtMillis)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )

            if (reading.officerFeedback.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Umpan Balik Tenaga Medis",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = reading.officerFeedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}
