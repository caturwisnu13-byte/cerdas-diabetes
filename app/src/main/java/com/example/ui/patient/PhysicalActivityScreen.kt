package com.example.ui.patient

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.activity.ActivityMetricsCalculator
import com.example.activity.ActivitySessionRecord
import com.example.activity.ActivitySessionStorage
import com.example.activity.ExerciseMode
import com.example.activity.StepSensorController
import com.example.domain.DiabetesClinicalEngine
import com.example.domain.NutritionInputStorage
import com.example.model.PatientProfile
import com.example.model.PatientVisit
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.ClinicalNumberSmallStyle
import com.example.ui.theme.ClinicalNumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PhysicalActivityScreen(
    patientProfile: PatientProfile?,
    latestVisit: PatientVisit?,
    isSendingReport: Boolean,
    onSendReportToOfficer: (reportText: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val sensorController = remember(context) { StepSensorController(context) }

    fun showFeedback(msg: String) {
        snackbarScope.launch { snackbarHostState.showSnackbar(msg) }
    }

    val savedNutrition = remember(context) { NutritionInputStorage.load(context) }
    val patientWeightKg = savedNutrition.weightKg ?: latestVisit?.weightKg ?: 62.0
    val patientHeightCm = savedNutrition.heightCm ?: latestVisit?.heightCm ?: 160.0

    var hasActivityPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val activityPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasActivityPermission = granted
        if (!granted) {
            permissionDeniedOnce = true
            showFeedback("Izin Aktivitas Fisik ditolak. Menggunakan sensor akselerometer perangkat bila tersedia.")
        }
    }

    var selectedMode by remember { mutableStateOf(ExerciseMode.WALKING) }
    var isTracking by remember { mutableStateOf(false) }
    var sessionSteps by remember { mutableIntStateOf(0) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    var sessionStartMillis by remember { mutableLongStateOf(0L) }

    var sessions by remember { mutableStateOf(ActivitySessionStorage.loadSessions(context)) }

    // Live 1-second stopwatch while tracking
    LaunchedEffect(isTracking) {
        while (isTracking) {
            delay(1_000L)
            elapsedSeconds += 1L
        }
    }

    // Stop sensor cleanly on leave
    DisposableEffect(sensorController) {
        onDispose {
            sensorController.stopListening()
        }
    }

    fun startTrackingSession() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            sensorController.requiresActivityRecognitionPermission &&
            !hasActivityPermission &&
            !permissionDeniedOnce
        ) {
            activityPermLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            return
        }
        val started = sensorController.startListening(
            initialSteps = sessionSteps,
            useHardwareStepSensors = hasActivityPermission
        ) { updatedSteps ->
            sessionSteps = updatedSteps
        }
        if (!started) {
            showFeedback("Sensor langkah tidak tersedia di perangkat ini.")
            return
        }
        if (sessionStartMillis == 0L) {
            sessionStartMillis = System.currentTimeMillis()
        }
        isTracking = true
    }

    fun pauseTrackingSession() {
        sensorController.stopListening()
        isTracking = false
    }

    fun saveAndResetSession() {
        sensorController.stopListening()
        isTracking = false
        if (sessionSteps <= 0 && elapsedSeconds < 5L) {
            showFeedback("Belum ada langkah atau durasi aktivitas yang tercatat untuk disimpan.")
            return
        }
        val now = System.currentTimeMillis()
        val distMeters = ActivityMetricsCalculator.estimateDistanceMeters(
            steps = sessionSteps,
            heightCm = patientHeightCm,
            mode = selectedMode
        )
        val kcal = ActivityMetricsCalculator.estimateCalories(
            steps = sessionSteps,
            durationSeconds = elapsedSeconds,
            weightKg = patientWeightKg,
            mode = selectedMode
        )
        val record = ActivitySessionRecord(
            mode = selectedMode,
            steps = sessionSteps,
            durationSeconds = elapsedSeconds,
            distanceMeters = distMeters,
            caloriesBurned = kcal,
            startedAtMillis = if (sessionStartMillis > 0L) sessionStartMillis else now - elapsedSeconds * 1000L,
            endedAtMillis = now,
            sensorSource = sensorController.activeSensorLabel
        )
        sessions = ActivitySessionStorage.saveSession(context, record)
        sessionSteps = 0
        elapsedSeconds = 0L
        sessionStartMillis = 0L
        showFeedback("Laporan ${record.mode.label} (${record.steps} langkah) berhasil disimpan!")
    }

    val liveDistanceKm = ActivityMetricsCalculator.estimateDistanceMeters(
        steps = sessionSteps,
        heightCm = patientHeightCm,
        mode = selectedMode
    ) / 1000.0
    val liveCalories = ActivityMetricsCalculator.estimateCalories(
        steps = sessionSteps,
        durationSeconds = elapsedSeconds,
        weightKg = patientWeightKg,
        mode = selectedMode
    )

    val todaySteps = remember(sessions, sessionSteps) {
        sessions.filter { ActivityMetricsCalculator.isSameDay(it.endedAtMillis) }
            .sumOf { it.steps } + sessionSteps
    }
    val weeklyActiveMinutes = remember(sessions, elapsedSeconds) {
        val savedSecs = sessions
            .filter { ActivityMetricsCalculator.isWithinLast7Days(it.endedAtMillis) }
            .sumOf { it.durationSeconds }
        ((savedSecs + elapsedSeconds) / 60L).toInt()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Aktivitas Fisik Pasien",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Penghitung Langkah • Jalan, Jogging & Lari",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("activity_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali ke beranda pasien"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("physical_activity_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Permission prompt card if Android 10+ and permission not yet granted
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    sensorController.requiresActivityRecognitionPermission &&
                    !hasActivityPermission
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Izin Sensor Penghitung Langkah",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Berikan izin Aktivitas Fisik agar aplikasi dapat membaca sensor langkah bawaan HP secara akurat dan hemat baterai.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Button(
                                    onClick = {
                                        activityPermLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("grant_activity_permission_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Izinkan Sensor Langkah")
                                }
                            }
                        }
                    }
                }

                // 1. WHO Daily & Weekly Progress Summary
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Target Aktivitas Fisik WHO (DM)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "$todaySteps / ${ActivityMetricsCalculator.DAILY_STEP_GOAL} langkah",
                                    style = ClinicalNumberSmallStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            LinearProgressIndicator(
                                progress = {
                                    (todaySteps.toFloat() / ActivityMetricsCalculator.DAILY_STEP_GOAL).coerceIn(0f, 1f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Durasi aktif 7 hari terakhir: $weeklyActiveMinutes / ${ActivityMetricsCalculator.WEEKLY_ACTIVE_MINUTES_GOAL} menit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                // 2. Live Step Counter & Exercise Mode Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            width = if (isTracking) 1.5.dp else 1.dp,
                            color = if (isTracking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Pilih Jenis Olahraga",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isTracking) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Sensors,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (isTracking) "Sensor Aktif" else "Siap",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExerciseMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = selectedMode == mode,
                                        onClick = { if (!isTracking) selectedMode = mode },
                                        enabled = !isTracking,
                                        leadingIcon = {
                                            Icon(
                                                imageVector = when (mode) {
                                                    ExerciseMode.WALKING -> Icons.AutoMirrored.Filled.DirectionsWalk
                                                    ExerciseMode.JOGGING -> Icons.AutoMirrored.Filled.DirectionsRun
                                                    ExerciseMode.RUNNING -> Icons.Filled.FitnessCenter
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("exercise_mode_${mode.wireValue.lowercase()}")
                                    )
                                }
                            }

                            // Big Live Step Counter Display
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp, horizontal = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "$sessionSteps",
                                        style = ClinicalNumberStyle.copy(fontSize = 44.sp),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.testTag("live_step_count_text")
                                    )
                                    Text(
                                        text = "LANGKAH (${selectedMode.label.uppercase()})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = sensorController.activeSensorLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Spacer(Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        LiveMetricCell(
                                            icon = Icons.Filled.Timer,
                                            label = "Durasi",
                                            value = ActivityMetricsCalculator.formatDuration(elapsedSeconds)
                                        )
                                        LiveMetricCell(
                                            icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                                            label = "Jarak",
                                            value = String.format(Locale.US, "%.2f km", liveDistanceKm)
                                        )
                                        LiveMetricCell(
                                            icon = Icons.Filled.LocalFireDepartment,
                                            label = "Kalori",
                                            value = "$liveCalories kkal"
                                        )
                                    }
                                }
                            }

                            // Control Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (isTracking) pauseTrackingSession() else startTrackingSession()
                                    },
                                    enabled = sensorController.hasAnyStepSensor,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag("activity_start_pause_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isTracking) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = null
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            isTracking -> "Jeda"
                                            elapsedSeconds > 0L -> "Lanjutkan"
                                            else -> "Mulai Hitung"
                                        }
                                    )
                                }

                                if (elapsedSeconds > 0L || sessionSteps > 0) {
                                    OutlinedButton(
                                        onClick = { saveAndResetSession() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .testTag("activity_save_session_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isTracking) Icons.Filled.Stop else Icons.Filled.Save,
                                            contentDescription = null
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Selesai & Simpan")
                                    }
                                }
                            }

                            Text(
                                text = "Tips Klinis: ${selectedMode.clinicalTip}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 3. Report History Header + Send Summary to Officer
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Laporan Aktivitas Fisik",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (sessions.isNotEmpty() && patientProfile != null) {
                            OutlinedButton(
                                onClick = {
                                    val todaySessions = sessions.filter {
                                        ActivityMetricsCalculator.isSameDay(it.endedAtMillis)
                                    }
                                    val reportSessions = todaySessions.ifEmpty { sessions.take(3) }
                                    val totalSteps = reportSessions.sumOf { it.steps }
                                    val totalKm = reportSessions.sumOf { it.distanceMeters } / 1000.0
                                    val totalMin = (reportSessions.sumOf { it.durationSeconds } / 60L).coerceAtLeast(1L)
                                    val totalKcal = reportSessions.sumOf { it.caloriesBurned }
                                    val modesText = reportSessions.map { it.mode.label }.distinct().joinToString(", ")
                                    val summary = "Laporan Aktivitas Fisik ($modesText): $totalSteps langkah, jarak ${
                                        String.format(Locale.US, "%.2f", totalKm)
                                    } km, durasi $totalMin menit, estimasi $totalKcal kkal terbakar. Total aktif 7 hari terakhir: $weeklyActiveMinutes menit."
                                    onSendReportToOfficer(summary)
                                },
                                enabled = !isSendingReport,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("send_activity_report_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Kirim ke Petugas")
                            }
                        }
                    }
                }

                if (sessions.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                            title = "Belum Ada Laporan Aktivitas",
                            description = "Pilih mode Jalan Kaki, Jogging, atau Lari di atas lalu tekan Mulai Hitung sambil membawa HP Anda. Setelah selesai, simpan laporan untuk memantau progres mingguan."
                        )
                    }
                } else {
                    items(sessions, key = { it.id }) { record ->
                        ActivitySessionHistoryCard(
                            record = record,
                            onDelete = {
                                sessions = ActivitySessionStorage.deleteSession(context, record.id)
                            }
                        )
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun LiveMetricCell(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = ClinicalNumberSmallStyle,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ActivitySessionHistoryCard(
    record: ActivitySessionRecord,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (record.mode) {
                        ExerciseMode.WALKING -> Icons.AutoMirrored.Filled.DirectionsWalk
                        ExerciseMode.JOGGING -> Icons.AutoMirrored.Filled.DirectionsRun
                        ExerciseMode.RUNNING -> Icons.Filled.FitnessCenter
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${record.mode.label} • ${record.steps} langkah",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${ActivityMetricsCalculator.formatDuration(record.durationSeconds)} • ${
                        String.format(Locale.US, "%.2f km", record.distanceMeters / 1000.0)
                    } • ${record.caloriesBurned} kkal",
                    style = ClinicalNumberSmallStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = DiabetesClinicalEngine.formatDateTimeIndonesian(record.endedAtMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_activity_${record.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Hapus laporan aktivitas",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
