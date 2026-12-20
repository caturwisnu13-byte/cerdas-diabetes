package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.alarm.GlucoseAlarmReceiver
import com.example.alarm.GlucoseAlarmScheduler
import com.example.data.DiabetesRepository
import com.example.data.authStateFlow
import com.example.data.displayPatientIdentifier
import com.example.data.signOutUser
import com.example.ui.auth.AuthPortalScreen
import com.example.ui.components.BackgroundColorPickerDialog
import com.example.ui.patient.PatientPortalScreen
import com.example.ui.theme.BackgroundThemePreference
import com.example.ui.theme.BackgroundThemeStorage
import com.example.ui.theme.CerdasDabetesTheme
import com.example.viewmodel.DiabetesViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {

    private var openGlucoseTabTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        GlucoseAlarmReceiver.ensureNotificationChannel(this)
        handleIncomingIntent(intent)

        setContent {
            val context = LocalContext.current
            var backgroundPreference by remember {
                mutableStateOf(BackgroundThemeStorage.load(context))
            }
            var showBackgroundPicker by remember { mutableStateOf(false) }

            CerdasDabetesTheme(backgroundPreference = backgroundPreference) {
                CerdasDabetesPatientRoot(
                    openGlucoseTabTrigger = openGlucoseTabTrigger,
                    onOpenBackgroundPicker = { showBackgroundPicker = true }
                )

                if (showBackgroundPicker) {
                    BackgroundColorPickerDialog(
                        currentPreference = backgroundPreference,
                        onSelectPreference = { updated ->
                            backgroundPreference = updated
                            BackgroundThemeStorage.save(context, updated)
                        },
                        onDismiss = { showBackgroundPicker = false }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(GlucoseAlarmScheduler.EXTRA_OPEN_GLUCOSE_TAB, false)) {
            openGlucoseTabTrigger += 1
        }
    }
}

@Composable
private fun CerdasDabetesPatientRoot(
    openGlucoseTabTrigger: Int,
    onOpenBackgroundPicker: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* Handled gracefully in GlucoseAlarmReceiver */ }
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthPortalScreen(
            onAuthSuccess = { /* AuthStateFlow transitions automatically */ },
            onOpenBackgroundPicker = onOpenBackgroundPicker
        )
    } else {
        val uid = user.uid
        val email = user.email?.trim()?.lowercase().orEmpty()
        val displayName = user.displayName?.trim().takeUnless { it.isNullOrBlank() }
            ?: displayPatientIdentifier(email).ifBlank { "Pasien Cerdas Dabetes" }

        key(uid) {
            val viewModel: DiabetesViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        DiabetesViewModel(
                            repository = DiabetesRepository(db),
                            currentUserId = uid,
                            currentUserEmail = email,
                            currentUserName = displayName
                        )
                    }
                }
            )

            PatientPortalScreen(
                viewModel = viewModel,
                initialTab = if (openGlucoseTabTrigger > 0) 1 else 0,
                onOpenBackgroundPicker = onOpenBackgroundPicker,
                onSignOut = {
                    signOutUser(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}
