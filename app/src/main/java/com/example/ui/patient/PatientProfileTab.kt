package com.example.ui.patient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalInformation
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.DiabetesClinicalEngine
import com.example.model.DmType
import com.example.model.GlucoseReading
import com.example.model.PatientProfile
import com.example.ui.components.AppVersionAndUpdateCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlucoseCurveChartCard
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.WhoLabMetricCard
import com.example.ui.components.copyTextToClipboard
import com.example.ui.theme.ClinicalNumberSmallStyle
import com.example.update.AppUpdateCheckState
import com.example.viewmodel.UiState

@Composable
fun PatientProfileTab(
    assignedPatientsState: UiState<List<PatientProfile>>,
    readingsState: UiState<List<GlucoseReading>>,
    currentUserEmail: String,
    todaySteps: Int,
    savedNutritionKcal: Int?,
    updateState: AppUpdateCheckState,
    onCheckForUpdate: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onCopyEmailFeedback: (String) -> Unit,
    onGoToGlucoseCheck: () -> Unit,
    onOpenNutritionCalculator: () -> Unit,
    onOpenPhysicalActivity: () -> Unit
) {
    val context = LocalContext.current

    when (assignedPatientsState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Menyinkronkan profil data pasien dari petugas...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Filled.MedicalInformation,
                    title = "Gagal Memuat Profil Pasien",
                    description = assignedPatientsState.message
                )
            }
        }

        is UiState.Success -> {
            val profile = assignedPatientsState.data.firstOrNull()
            if (profile == null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Badge,
                            title = "Menunggu Penautan Profil dari Petugas",
                            description = "Profil identitas, diagnosis DM, dan hasil pemeriksaan darah standar WHO akan tampil otomatis begitu akun Anda tertaut di Portal Web Petugas Cerdas Dabetes menggunakan identitas login berikut:",
                            action = {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = currentUserEmail,
                                            style = ClinicalNumberSmallStyle,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            copyTextToClipboard(context, "ID Akun Pasien", currentUserEmail)
                                            onCopyEmailFeedback("ID akun pasien disalin: $currentUserEmail")
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("copy_patient_email_button")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Salin ID Akun untuk Petugas")
                                    }
                                }
                            }
                        )
                    }
                    item {
                        LifestyleQuickFeatureRow(
                            todaySteps = todaySteps,
                            savedNutritionKcal = savedNutritionKcal,
                            onOpenNutritionCalculator = onOpenNutritionCalculator,
                            onOpenPhysicalActivity = onOpenPhysicalActivity
                        )
                    }
                    item {
                        AppVersionAndUpdateCard(
                            updateState = updateState,
                            onCheckForUpdate = onCheckForUpdate,
                            onOpenUpdateDialog = onOpenUpdateDialog
                        )
                    }
                }
            } else {
                PatientProfileContent(
                    profile = profile,
                    readingsState = readingsState,
                    todaySteps = todaySteps,
                    savedNutritionKcal = savedNutritionKcal,
                    updateState = updateState,
                    onCheckForUpdate = onCheckForUpdate,
                    onOpenUpdateDialog = onOpenUpdateDialog,
                    onGoToGlucoseCheck = onGoToGlucoseCheck,
                    onOpenNutritionCalculator = onOpenNutritionCalculator,
                    onOpenPhysicalActivity = onOpenPhysicalActivity
                )
            }
        }
    }
}

@Composable
private fun PatientProfileContent(
    profile: PatientProfile,
    readingsState: UiState<List<GlucoseReading>>,
    todaySteps: Int,
    savedNutritionKcal: Int?,
    updateState: AppUpdateCheckState,
    onCheckForUpdate: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onGoToGlucoseCheck: () -> Unit,
    onOpenNutritionCalculator: () -> Unit,
    onOpenPhysicalActivity: () -> Unit
) {
    val hba1cEval = DiabetesClinicalEngine.evaluateBaselineHba1c(profile.baselineHba1c)
    val fpgEval = DiabetesClinicalEngine.evaluateBaselineFpg(profile.baselineFpg)
    val ppEval = DiabetesClinicalEngine.evaluateBaselinePostPrandial(profile.baselinePostPrandial)
    val rpgEval = DiabetesClinicalEngine.evaluateBaselineRandomGlucose(profile.baselineRandomGlucose)
    val dmType = profile.diagnosisType()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("patient_profile_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Patient Hero Header Card (Read-Only synced from Petugas)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_patient_banner_1796376061399),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xDD064040), Color(0x990B6E6E))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.2f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Otomatis dari Petugas",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            Text(
                                text = profile.patientCode,
                                style = ClinicalNumberSmallStyle,
                                color = Color(0xFFA7F3D0)
                            )
                        }

                        Text(
                            text = profile.fullName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )

                        Text(
                            text = "${profile.ageYears} tahun • ${profile.gender}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }
            }
        }

        // 1b. Grafik Kurva GDS & Gula Darah di Layar Depan Pasien
        item {
            GlucoseCurveChartCard(
                readingsState = readingsState,
                onAddReadingClick = onGoToGlucoseCheck
            )
        }

        // 1c. Quick Feature Cards: Kalkulator Nutrisi WHO & Aktivitas Fisik (Langkah)
        item {
            LifestyleQuickFeatureRow(
                todaySteps = todaySteps,
                savedNutritionKcal = savedNutritionKcal,
                onOpenNutritionCalculator = onOpenNutritionCalculator,
                onOpenPhysicalActivity = onOpenPhysicalActivity
            )
        }

        // Diagnosis Banner Card
        item {
            val isInsulin = dmType == DmType.DM2_INSULIN
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isInsulin) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Medication,
                            contentDescription = null,
                            tint = if (isInsulin) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Diagnosis / Jenis Diabetes Melitus",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = dmType.displayLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Patient Identity Details Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                            text = "Identitas Pasien",
                            style = MaterialTheme.typography.titleMedium
                        )
                        SyncStatusPill(label = "Tersinkron")
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileDetailRow(Icons.Filled.Person, "Nama Lengkap", profile.fullName)
                    ProfileDetailRow(
                        Icons.Filled.Cake,
                        "Tanggal Lahir / Umur",
                        "${DiabetesClinicalEngine.formatBirthDateIndonesian(profile.birthDateIso)} (${profile.ageYears} tahun)"
                    )
                    ProfileDetailRow(Icons.Filled.Wc, "Jenis Kelamin", profile.gender)
                    ProfileDetailRow(Icons.Filled.Home, "Alamat", profile.address)
                    ProfileDetailRow(
                        Icons.Filled.LocalHospital,
                        "Petugas Penanggung Jawab",
                        buildString {
                            append(profile.officerName)
                            if (profile.officerFacility.isNotBlank()) {
                                append(" • ")
                                append(profile.officerFacility)
                            }
                        }
                    )
                    if (profile.officerClinicalNote.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(
                                    text = "Catatan Klinis Awal Petugas",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = profile.officerClinicalNote,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section Header: WHO Initial Blood Exam
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Hasil Pemeriksaan Darah Awal (Standar WHO)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Terminologi & ambang batas diagnostik mengikuti klasifikasi World Health Organization (WHO) & Kemenkes RI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { WhoLabMetricCard(interpretation = hba1cEval) }
        item { WhoLabMetricCard(interpretation = fpgEval) }
        item { WhoLabMetricCard(interpretation = ppEval) }
        item { WhoLabMetricCard(interpretation = rpgEval) }

        item {
            Button(
                onClick = onGoToGlucoseCheck,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("go_to_glucose_check_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Lanjut ke Menu Cek Gula Darah & Alarm")
            }
        }

        item {
            AppVersionAndUpdateCard(
                updateState = updateState,
                onCheckForUpdate = onCheckForUpdate,
                onOpenUpdateDialog = onOpenUpdateDialog
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ProfileDetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun LifestyleQuickFeatureRow(
    todaySteps: Int,
    savedNutritionKcal: Int?,
    onOpenNutritionCalculator: () -> Unit,
    onOpenPhysicalActivity: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LifestyleFeatureCard(
            icon = Icons.Filled.Restaurant,
            title = "Kalkulator Nutrisi",
            subtitle = if (savedNutritionKcal != null) {
                "Target $savedNutritionKcal kkal/hari"
            } else {
                "Porsi centong & tahu WHO"
            },
            badgeText = "WHO • URT",
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
            accentColor = MaterialTheme.colorScheme.secondary,
            onClick = onOpenNutritionCalculator,
            modifier = Modifier
                .weight(1f)
                .testTag("open_nutrition_calculator_card")
        )

        LifestyleFeatureCard(
            icon = Icons.AutoMirrored.Filled.DirectionsRun,
            title = "Aktivitas Fisik",
            subtitle = if (todaySteps > 0) {
                "Hari ini: $todaySteps langkah"
            } else {
                "Jalan, Jogging & Lari"
            },
            badgeText = "Langkah",
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
            accentColor = MaterialTheme.colorScheme.tertiary,
            onClick = onOpenPhysicalActivity,
            modifier = Modifier
                .weight(1f)
                .testTag("open_physical_activity_card")
        )
    }
}

@Composable
private fun LifestyleFeatureCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String,
    containerColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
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
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 2
            )
        }
    }
}
