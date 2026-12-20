package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DiabetesRepository
import com.example.domain.ClinicalEvaluation
import com.example.model.ConsultationMessage
import com.example.model.ConsultationThread
import com.example.model.EducationAttachment
import com.example.model.EducationMaterial
import com.example.model.GlucoseReading
import com.example.model.PatientProfile
import com.example.model.PatientVisit
import com.example.model.ResolvedAttachmentBytes
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Dedicated Patient ViewModel for Android.
 * Synchronizes patient profile, blood glucose logs, real-time consultation chat (/consultations/{id}),
 * visit history (/patients/{id}/visits), and Pojok Edukasi (/education_materials + media_chunks).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DiabetesViewModel(
    private val repository: DiabetesRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserName: String
) : ViewModel() {

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isSendingMessage = MutableStateFlow(false)
    val isSendingMessage: StateFlow<Boolean> = _isSendingMessage.asStateFlow()

    private val _loadingAttachmentKey = MutableStateFlow<String?>(null)
    val loadingAttachmentKey: StateFlow<String?> = _loadingAttachmentKey.asStateFlow()

    private val attachmentCache = LinkedHashMap<String, ResolvedAttachmentBytes>()

    val assignedPatientsState: StateFlow<UiState<List<PatientProfile>>> = repository
        .observePatientAssignedProfiles(currentUserId, currentUserEmail)
        .map<List<PatientProfile>, UiState<List<PatientProfile>>> { profiles ->
            profiles.firstOrNull { it.patientUid.isBlank() }?.let { unbound ->
                viewModelScope.launch { repository.claimPatientProfileIfUnbound(unbound) }
            }
            UiState.Success(profiles)
        }
        .catch { error ->
            emit(unwrapFirestoreError(error, "Gagal menyinkronkan profil pasien"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val activePatientIdFlow = assignedPatientsState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.firstOrNull()?.id.orEmpty()
                else -> ""
            }
        }
        .distinctUntilChanged()

    val patientReadingsState: StateFlow<UiState<List<GlucoseReading>>> = repository
        .observePatientReadings(currentUserId, currentUserEmail)
        .map<List<GlucoseReading>, UiState<List<GlucoseReading>>> { UiState.Success(it) }
        .catch { error ->
            emit(unwrapFirestoreError(error, "Gagal memuat riwayat gula darah"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val consultationThreadState: StateFlow<UiState<ConsultationThread?>> = activePatientIdFlow
        .flatMapLatest { patientId ->
            if (patientId.isBlank()) {
                flowOf<UiState<ConsultationThread?>>(UiState.Success(null))
            } else {
                repository.observeConsultationThread(patientId)
                    .map<ConsultationThread?, UiState<ConsultationThread?>> { UiState.Success(it) }
                    .catch { error ->
                        emit(unwrapFirestoreError(error, "Gagal memuat status konsultasi"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val consultationMessagesState: StateFlow<UiState<List<ConsultationMessage>>> = activePatientIdFlow
        .flatMapLatest { patientId ->
            if (patientId.isBlank()) {
                flowOf<UiState<List<ConsultationMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeConsultationMessages(patientId)
                    .map<List<ConsultationMessage>, UiState<List<ConsultationMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        emit(unwrapFirestoreError(error, "Gagal memuat pesan konsultasi"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val unreadConsultationCount: StateFlow<Int> = consultationThreadState
        .map { state ->
            ((state as? UiState.Success)?.data?.unreadByPatient ?: 0).coerceAtLeast(0)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    val patientVisitsState: StateFlow<UiState<List<PatientVisit>>> = activePatientIdFlow
        .flatMapLatest { patientId ->
            if (patientId.isBlank()) {
                flowOf<UiState<List<PatientVisit>>>(UiState.Success(emptyList()))
            } else {
                repository.observePatientVisits(patientId)
                    .map<List<PatientVisit>, UiState<List<PatientVisit>>> { UiState.Success(it) }
                    .catch { error ->
                        emit(unwrapFirestoreError(error, "Gagal memuat riwayat kunjungan"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val educationMaterialsState: StateFlow<UiState<List<EducationMaterial>>> = combine(
        assignedPatientsState.map { (it as? UiState.Success)?.data?.firstOrNull()?.dmType },
        repository.observePublishedEducationMaterials()
            .map<List<EducationMaterial>, UiState<List<EducationMaterial>>> { UiState.Success(it) }
            .catch { error ->
                emit(unwrapFirestoreError(error, "Gagal memuat materi Pojok Edukasi"))
            }
    ) { patientDmType, materialsUiState ->
        when (materialsUiState) {
            is UiState.Success -> {
                UiState.Success(
                    materialsUiState.data.filter { it.matchesDmType(patientDmType) }
                )
            }

            else -> materialsUiState
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun showMessage(message: String) {
        _actionMessage.value = message
    }

    fun submitGlucoseCheck(
        patient: PatientProfile,
        evaluation: ClinicalEvaluation,
        scheduledNextCheckMillis: Long,
        scheduledNextCheckLabel: String,
        reminderActive: Boolean,
        patientNote: String,
        measuredAtMillis: Long,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.logGlucoseReadingAndSyncPatient(
                patient = patient,
                evaluation = evaluation,
                scheduledNextCheckMillis = scheduledNextCheckMillis,
                scheduledNextCheckLabel = scheduledNextCheckLabel,
                reminderActive = reminderActive,
                patientNote = patientNote,
                measuredAtMillis = measuredAtMillis
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _actionMessage.value = if (reminderActive) {
                        "Hasil gula darah tersinkron ke Portal Petugas & alarm pop-up aktif!"
                    } else {
                        "Hasil gula darah berhasil dicatat & tersinkron ke Portal Petugas."
                    }
                    onSaved()
                },
                onFailure = { err ->
                    _actionMessage.value = err.message ?: "Gagal menyimpan pemeriksaan gula darah."
                }
            )
        }
    }

    fun syncReminderStatus(
        patientId: String,
        nextCheckAtMillis: Long,
        nextCheckLabel: String,
        reminderActive: Boolean
    ) {
        viewModelScope.launch {
            repository.updateReminderScheduleOnPatient(
                patientId = patientId,
                nextCheckAtMillis = nextCheckAtMillis,
                nextCheckLabel = nextCheckLabel,
                reminderActive = reminderActive
            )
        }
    }

    fun markConsultationRead(patientId: String) {
        if (patientId.isBlank()) return
        viewModelScope.launch {
            repository.markConsultationReadByPatient(patientId)
        }
    }

    fun sendConsultationMessage(
        patient: PatientProfile,
        topic: String,
        messageText: String,
        onSent: () -> Unit
    ) {
        val currentThread = (consultationThreadState.value as? UiState.Success)?.data
        viewModelScope.launch {
            _isSendingMessage.value = true
            val result = repository.sendConsultationMessage(
                patient = patient,
                fallbackSenderName = currentUserName,
                topic = topic,
                messageText = messageText,
                knownThread = currentThread
            )
            _isSendingMessage.value = false
            result.fold(
                onSuccess = {
                    onSent()
                },
                onFailure = { err ->
                    _actionMessage.value = err.message ?: "Gagal mengirim pesan konsultasi."
                }
            )
        }
    }

    fun loadEducationAttachment(
        materialId: String,
        attachment: EducationAttachment,
        onLoaded: (ResolvedAttachmentBytes) -> Unit
    ) {
        val key = "$materialId::${attachment.attachmentId.ifBlank { attachment.fileName }}"
        attachmentCache[key]?.let { cached ->
            onLoaded(cached)
            return
        }

        viewModelScope.launch {
            _loadingAttachmentKey.value = key
            val result = repository.loadEducationAttachmentBytes(materialId, attachment)
            _loadingAttachmentKey.value = null
            result.fold(
                onSuccess = { resolved ->
                    if (attachmentCache.size >= MAX_CACHED_ATTACHMENTS) {
                        val oldestKey = attachmentCache.keys.firstOrNull()
                        if (oldestKey != null) attachmentCache.remove(oldestKey)
                    }
                    attachmentCache[key] = resolved
                    onLoaded(resolved)
                },
                onFailure = { err ->
                    _actionMessage.value = err.message ?: "Gagal memuat lampiran media edukasi."
                }
            )
        }
    }

    private fun unwrapFirestoreError(error: Throwable, fallback: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallback, rootError)
        return UiState.Error(rootError.message ?: fallback)
    }

    private companion object {
        const val TAG = "DiabetesPatientVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val MAX_CACHED_ATTACHMENTS = 8
    }
}
