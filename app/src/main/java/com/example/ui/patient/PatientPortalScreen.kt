package com.example.ui.patient

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Bloodtype
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.activity.ActivityMetricsCalculator
import com.example.activity.ActivitySessionStorage
import com.example.data.displayPatientIdentifier
import com.example.domain.NutritionCalculatorEngine
import com.example.domain.NutritionInputStorage
import com.example.model.ConsultationTopics
import com.example.ui.components.AppUpdateBanner
import com.example.update.AppUpdateCheckState
import com.example.viewmodel.DiabetesViewModel
import com.example.viewmodel.UiState

private enum class PatientFeatureSubScreen {
    NONE,
    NUTRITION_CALCULATOR,
    PHYSICAL_ACTIVITY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientPortalScreen(
    viewModel: DiabetesViewModel,
    initialTab: Int,
    updateState: AppUpdateCheckState,
    showUpdateBanner: Boolean,
    onCheckForUpdate: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onDismissUpdateBanner: () -> Unit,
    onOpenBackgroundPicker: () -> Unit,
    onSignOut: () -> Unit
) {
    val assignedPatientsState by viewModel.assignedPatientsState.collectAsStateWithLifecycle()
    val readingsState by viewModel.patientReadingsState.collectAsStateWithLifecycle()
    val consultationThreadState by viewModel.consultationThreadState.collectAsStateWithLifecycle()
    val consultationMessagesState by viewModel.consultationMessagesState.collectAsStateWithLifecycle()
    val unreadConsultationCount by viewModel.unreadConsultationCount.collectAsStateWithLifecycle()
    val isSendingMessage by viewModel.isSendingMessage.collectAsStateWithLifecycle()
    val visitsState by viewModel.patientVisitsState.collectAsStateWithLifecycle()
    val educationMaterialsState by viewModel.educationMaterialsState.collectAsStateWithLifecycle()
    val loadingAttachmentKey by viewModel.loadingAttachmentKey.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var activeSubScreen by remember { mutableStateOf(PatientFeatureSubScreen.NONE) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    if (selectedTab != 0 && activeSubScreen == PatientFeatureSubScreen.NONE) {
        BackHandler { selectedTab = 0 }
    }

    val activeProfile = (assignedPatientsState as? UiState.Success)?.data?.firstOrNull()
    val latestVisit = (visitsState as? UiState.Success)?.data?.firstOrNull()
    val displayIdentity = remember(viewModel.currentUserEmail, activeProfile?.fullName) {
        activeProfile?.fullName?.takeIf { it.isNotBlank() }
            ?: displayPatientIdentifier(viewModel.currentUserEmail)
    }

    // Refresh home summary badges whenever returning from Nutrition or Activity sub-screen
    val todaySteps = remember(activeSubScreen) {
        ActivitySessionStorage.loadSessions(context)
            .filter { ActivityMetricsCalculator.isSameDay(it.endedAtMillis) }
            .sumOf { it.steps }
    }
    val savedNutritionKcal = remember(activeSubScreen, activeProfile?.ageYears, activeProfile?.gender) {
        val saved = NutritionInputStorage.load(context)
        if (saved.weightKg != null && saved.heightCm != null) {
            NutritionCalculatorEngine.calculate(
                weightKg = saved.weightKg,
                heightCm = saved.heightCm,
                ageYears = activeProfile?.ageYears?.takeIf { it > 0 } ?: 45,
                gender = activeProfile?.gender ?: "Laki-laki",
                activityLevel = saved.activityLevel
            ).targetCalories
        } else {
            null
        }
    }

    if (activeSubScreen == PatientFeatureSubScreen.NUTRITION_CALCULATOR) {
        NutritionCalculatorScreen(
            patientProfile = activeProfile,
            latestVisit = latestVisit,
            onBack = { activeSubScreen = PatientFeatureSubScreen.NONE }
        )
        return
    }

    if (activeSubScreen == PatientFeatureSubScreen.PHYSICAL_ACTIVITY) {
        PhysicalActivityScreen(
            patientProfile = activeProfile,
            latestVisit = latestVisit,
            isSendingReport = isSendingMessage,
            onSendReportToOfficer = { reportText ->
                val patient = activeProfile
                if (patient != null) {
                    viewModel.sendConsultationMessage(
                        patient = patient,
                        topic = ConsultationTopics.DEFAULT,
                        messageText = reportText
                    ) {
                        viewModel.showMessage("Laporan aktivitas fisik terkirim ke Konsultasi Petugas!")
                        activeSubScreen = PatientFeatureSubScreen.NONE
                        selectedTab = 2
                    }
                }
            },
            onShowMessage = { viewModel.showMessage(it) },
            onBack = { activeSubScreen = PatientFeatureSubScreen.NONE }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Pasien • $displayIdentity",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenBackgroundPicker,
                        modifier = Modifier.testTag("open_background_picker_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = "Ubah warna background layar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("patient_sign_out_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Logout,
                            contentDescription = stringResource(R.string.action_sign_out)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar(
                windowInsets = WindowInsets.navigationBars,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 0) Icons.Filled.Badge else Icons.Outlined.Badge,
                            contentDescription = stringResource(R.string.menu_patient_profile)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.menu_patient_profile),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("nav_patient_profile")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 1) Icons.Filled.Bloodtype else Icons.Outlined.Bloodtype,
                            contentDescription = stringResource(R.string.menu_glucose_check)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.menu_glucose_check),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("nav_glucose_check")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (unreadConsultationCount > 0) {
                                    Badge(modifier = Modifier.testTag("consultation_unread_badge")) {
                                        Text(
                                            text = if (unreadConsultationCount > 99) "99+" else unreadConsultationCount.toString()
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (selectedTab == 2) Icons.Filled.Chat else Icons.Outlined.Chat,
                                contentDescription = stringResource(R.string.menu_consultation)
                            )
                        }
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.menu_consultation),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("nav_consultation")
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 3) Icons.Filled.EventNote else Icons.Outlined.EventNote,
                            contentDescription = stringResource(R.string.menu_visit_history)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.menu_visit_history),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("nav_visit_history")
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 4) Icons.Filled.MenuBook else Icons.Outlined.MenuBook,
                            contentDescription = stringResource(R.string.menu_education_corner)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.menu_education_corner),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("nav_education_corner")
                )
            }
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                val availableUpdate = (updateState as? AppUpdateCheckState.UpdateAvailable)?.info
                AppUpdateBanner(
                    visible = showUpdateBanner && availableUpdate != null,
                    updateInfo = availableUpdate,
                    onOpenDialog = onOpenUpdateDialog,
                    onDismiss = onDismissUpdateBanner
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    when (selectedTab) {
                        0 -> PatientProfileTab(
                            assignedPatientsState = assignedPatientsState,
                            readingsState = readingsState,
                            currentUserEmail = viewModel.currentUserEmail,
                            todaySteps = todaySteps,
                            savedNutritionKcal = savedNutritionKcal,
                            updateState = updateState,
                            onCheckForUpdate = onCheckForUpdate,
                            onOpenUpdateDialog = onOpenUpdateDialog,
                            onCopyEmailFeedback = { viewModel.showMessage(it) },
                            onGoToGlucoseCheck = { selectedTab = 1 },
                            onOpenNutritionCalculator = {
                                activeSubScreen = PatientFeatureSubScreen.NUTRITION_CALCULATOR
                            },
                            onOpenPhysicalActivity = {
                                activeSubScreen = PatientFeatureSubScreen.PHYSICAL_ACTIVITY
                            }
                        )

                    1 -> BloodGlucoseCheckTab(
                        patientProfile = activeProfile,
                        readingsState = readingsState,
                        isSaving = isSaving,
                        onSubmitCheck = { patient, eval, nextMillis, nextLabel, alarmActive, note, measuredAt, onSaved ->
                            viewModel.submitGlucoseCheck(
                                patient = patient,
                                evaluation = eval,
                                scheduledNextCheckMillis = nextMillis,
                                scheduledNextCheckLabel = nextLabel,
                                reminderActive = alarmActive,
                                patientNote = note,
                                measuredAtMillis = measuredAt,
                                onSaved = onSaved
                            )
                        },
                        onCancelAlarmSync = { patientId ->
                            viewModel.syncReminderStatus(
                                patientId = patientId,
                                nextCheckAtMillis = 0L,
                                nextCheckLabel = "Alarm dimatikan",
                                reminderActive = false
                            )
                        },
                        onInfoMessage = { viewModel.showMessage(it) }
                    )

                    2 -> ConsultationTab(
                        patientProfile = activeProfile,
                        threadState = consultationThreadState,
                        messagesState = consultationMessagesState,
                        isSending = isSendingMessage,
                        onMarkRead = { patientId ->
                            viewModel.markConsultationRead(patientId)
                        },
                        onSendMessage = { patient, topic, text, onSent ->
                            viewModel.sendConsultationMessage(
                                patient = patient,
                                topic = topic,
                                messageText = text,
                                onSent = onSent
                            )
                        }
                    )

                    3 -> VisitHistoryTab(
                        patientProfile = activeProfile,
                        visitsState = visitsState
                    )

                    else -> EducationCornerTab(
                        patientProfile = activeProfile,
                        materialsState = educationMaterialsState,
                        loadingAttachmentKey = loadingAttachmentKey,
                        onLoadAttachment = { materialId, attachment, onLoaded ->
                            viewModel.loadEducationAttachment(
                                materialId = materialId,
                                attachment = attachment,
                                onLoaded = onLoaded
                            )
                        },
                        onInfoMessage = { viewModel.showMessage(it) }
                    )
                    }
                }
            }
        }
    }
}
