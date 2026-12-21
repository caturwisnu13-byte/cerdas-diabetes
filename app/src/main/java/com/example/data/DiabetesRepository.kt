package com.example.data

import android.content.Context
import android.util.Base64
import com.example.R
import com.example.domain.ClinicalEvaluation
import com.example.model.AttachmentStorageMode
import com.example.model.ConsultationMessage
import com.example.model.ConsultationThread
import com.example.model.ConsultationTopics
import com.example.model.DmType
import com.example.model.EducationAttachment
import com.example.model.EducationMaterial
import com.example.model.GlucoseReading
import com.example.model.PatientProfile
import com.example.model.PatientVisit
import com.example.model.ResolvedAttachmentBytes
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Patient-only Firestore repository synchronized with the Web Petugas Portal on:
 * Project: gen-lang-client-0846516017
 * Named Firestore DB: ai-studio-android-cerdasda-62fca049-a395-47ed-98b3-f340e9ab7668
 */
class DiabetesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pasien harus masuk terlebih dahulu.")
    }

    private fun requireNormalizedEmail(): String {
        return auth.currentUser?.email?.trim()?.lowercase()
            ?: throw IllegalStateException("Identitas akun pasien tidak tersedia.")
    }

    /**
     * Reads patient profiles from /patients matching EITHER patientUid OR patientEmail.
     * Resilient if one query branch is denied by security rules while the other succeeds.
     */
    fun observePatientAssignedProfiles(
        patientUid: String,
        patientEmail: String
    ): Flow<List<PatientProfile>> = flow {
        val uid = patientUid.ifBlank { requireUserId() }
        val normalizedEmail = patientEmail.trim().lowercase().ifBlank {
            auth.currentUser?.email?.trim()?.lowercase().orEmpty()
        }
        val path = "patients"

        val byUidFlow: Flow<BranchResult<PatientProfile>> = db.collection("patients")
            .whereEqualTo("patientUid", uid)
            .snapshots()
            .map { snapshot ->
                BranchResult.Data(snapshot.documents.mapNotNull { it.toPatientProfileSafe() }) as BranchResult<PatientProfile>
            }
            .catch { error ->
                if (isPureCancellation(error)) throw error
                logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                emit(BranchResult.Error(error))
            }

        val byEmailFlow: Flow<BranchResult<PatientProfile>> = if (normalizedEmail.isNotBlank()) {
            db.collection("patients")
                .whereEqualTo("patientEmail", normalizedEmail)
                .snapshots()
                .map { snapshot ->
                    BranchResult.Data(snapshot.documents.mapNotNull { it.toPatientProfileSafe() }) as BranchResult<PatientProfile>
                }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    emit(BranchResult.Error(error))
                }
        } else {
            flowOf(BranchResult.Data(emptyList()))
        }

        emitAll(
            combine(byUidFlow, byEmailFlow) { uidRes, emailRes ->
                if (uidRes is BranchResult.Error && emailRes is BranchResult.Error) {
                    throw uidRes.error
                }
                val merged = LinkedHashMap<String, PatientProfile>()
                if (uidRes is BranchResult.Data) {
                    uidRes.items.forEach { merged[it.id] = it }
                }
                if (emailRes is BranchResult.Data) {
                    emailRes.items.forEach { merged.putIfAbsent(it.id, it) }
                }
                merged.values.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
        )
    }

    /**
     * Auto-links patientUid to the logged-in Firebase Auth UID on first patient login.
     */
    suspend fun claimPatientProfileIfUnbound(patient: PatientProfile): Result<Unit> {
        val path = "patients/${patient.id}"
        return try {
            val uid = requireUserId()
            if (patient.id.isBlank() || patient.patientUid == uid) {
                return Result.success(Unit)
            }
            if (patient.patientUid.isNotBlank()) {
                return Result.success(Unit)
            }
            db.collection("patients").document(patient.id)
                .update(
                    mapOf(
                        "patientUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Reads glucose check history from /glucose_readings matching EITHER patientUid OR patientEmail.
     */
    fun observePatientReadings(
        patientUid: String,
        patientEmail: String
    ): Flow<List<GlucoseReading>> = flow {
        val uid = patientUid.ifBlank { requireUserId() }
        val normalizedEmail = patientEmail.trim().lowercase().ifBlank {
            auth.currentUser?.email?.trim()?.lowercase().orEmpty()
        }
        val path = "glucose_readings"

        val byUidFlow: Flow<BranchResult<GlucoseReading>> = db.collection("glucose_readings")
            .whereEqualTo("patientUid", uid)
            .snapshots()
            .map { snapshot ->
                BranchResult.Data(
                    snapshot.toObjects(
                        GlucoseReading::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                ) as BranchResult<GlucoseReading>
            }
            .catch { error ->
                if (isPureCancellation(error)) throw error
                logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                emit(BranchResult.Error(error))
            }

        val byEmailFlow: Flow<BranchResult<GlucoseReading>> = if (normalizedEmail.isNotBlank()) {
            db.collection("glucose_readings")
                .whereEqualTo("patientEmail", normalizedEmail)
                .snapshots()
                .map { snapshot ->
                    BranchResult.Data(
                        snapshot.toObjects(
                            GlucoseReading::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    ) as BranchResult<GlucoseReading>
                }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    emit(BranchResult.Error(error))
                }
        } else {
            flowOf(BranchResult.Data(emptyList()))
        }

        emitAll(
            combine(byUidFlow, byEmailFlow) { uidRes, emailRes ->
                if (uidRes is BranchResult.Error && emailRes is BranchResult.Error) {
                    throw uidRes.error
                }
                val merged = LinkedHashMap<String, GlucoseReading>()
                if (uidRes is BranchResult.Data) {
                    uidRes.items.forEach { merged[it.id] = it }
                }
                if (emailRes is BranchResult.Data) {
                    emailRes.items.forEach { merged.putIfAbsent(it.id, it) }
                }
                merged.values.sortedByDescending { it.measuredAtMillis }
            }
        )
    }

    /**
     * Logs a blood glucose check to /glucose_readings and updates summary fields on /patients/{patientId}.
     * Handles Firestore rule variations gracefully (omitting officerFeedback / blank patientNote first,
     * falling back to explicit empty fields and refreshing live patient metadata if PERMISSION_DENIED occurs),
     * and runs the /patients/{patientId} summary update independently so it never rolls back a valid reading.
     */
    suspend fun logGlucoseReadingAndSyncPatient(
        patient: PatientProfile,
        evaluation: ClinicalEvaluation,
        scheduledNextCheckMillis: Long,
        scheduledNextCheckLabel: String,
        reminderActive: Boolean,
        patientNote: String,
        measuredAtMillis: Long
    ): Result<String> {
        var path = "glucose_readings"
        return try {
            val uid = requireUserId()
            require(patient.id.isNotBlank()) { "Profil pasien belum terhubung." }
            require(evaluation.glucoseMgDl in 20.0..900.0) { "Nilai gula darah harus antara 20–900 mg/dL." }

            if (patient.patientUid.isBlank()) {
                claimPatientProfileIfUnbound(patient)
            }

            val authEmail = auth.currentUser?.email?.trim()?.lowercase().orEmpty()
            val safePatientName = patient.fullName.trim().let {
                if (it.length >= 2) it.take(100) else "Pasien"
            }
            val safeNote = patientNote.trim().take(300)
            val safeLabel = scheduledNextCheckLabel.trim()
                .ifBlank { evaluation.nextCheckScheduleTitle }
                .let { if (it.length >= 2) it.take(120) else "Cek Ulang" }
            val safeWhoStatus = evaluation.whoStatus.trim()
                .let { if (it.length >= 2) it.take(100) else "Pemeriksaan Gula Darah" }
            val safeEducation = evaluation.educationSummary.trim()
                .let { if (it.length >= 5) it.take(600) else "Tetap pantau kadar gula darah secara berkala." }
            val resolvedEmail = patient.patientEmail.trim().lowercase().ifBlank { authEmail }

            fun buildReadingPayload(
                officerUidValue: String,
                emailValue: String,
                includeOfficerFeedback: Boolean,
                includeBlankNote: Boolean
            ): Map<String, Any> = buildMap {
                put("patientId", patient.id)
                put("patientName", safePatientName)
                put("officerUid", officerUidValue)
                put("patientUid", uid)
                put("patientEmail", emailValue.ifBlank { "pasien@cerdasdabetes.app" })
                put("glucoseMgDl", evaluation.glucoseMgDl)
                put("glucoseMmolL", evaluation.glucoseMmolL.coerceIn(1.1, 50.0))
                put("testType", evaluation.testType.wireValue)
                put("whoStatus", safeWhoStatus)
                put("riskCategory", evaluation.riskCategory.wireValue)
                put("recommendedIntervalHours", evaluation.recommendedIntervalHours.coerceIn(0.25, 336.0))
                put("nextCheckAtMillis", scheduledNextCheckMillis.coerceAtLeast(0L))
                put("nextCheckLabel", safeLabel)
                put("educationSummary", safeEducation)
                if (safeNote.isNotEmpty() || includeBlankNote) {
                    put("patientNote", safeNote)
                }
                if (includeOfficerFeedback) {
                    put("officerFeedback", "")
                }
                put("reviewedByOfficer", false)
                put("measuredAtMillis", measuredAtMillis.coerceAtLeast(0L))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            suspend fun attemptCreate(payload: Map<String, Any>): String {
                val ref = db.collection("glucose_readings").document()
                path = ref.path
                ref.set(payload).await()
                return ref.id
            }

            // 1. Primary write to /glucose_readings with rule-compatible fallbacks
            var savedReadingId: String? = null
            var lastPermissionError: FirebaseFirestoreException? = null

            val initialCandidates = buildList {
                // Candidate 1: Standard schema without officerFeedback & without blank patientNote
                add(buildReadingPayload(patient.officerUid, resolvedEmail, includeOfficerFeedback = false, includeBlankNote = false))
                // Candidate 2: Standard schema without officerFeedback & with patientNote
                if (safeNote.isEmpty()) {
                    add(buildReadingPayload(patient.officerUid, resolvedEmail, includeOfficerFeedback = false, includeBlankNote = true))
                }
                // Candidate 3: Rules requiring officerFeedback: "" in hasAll
                add(buildReadingPayload(patient.officerUid, resolvedEmail, includeOfficerFeedback = true, includeBlankNote = true))
                // Candidate 4: Auth token email if different from stored patientEmail
                if (authEmail.isNotBlank() && authEmail != resolvedEmail) {
                    add(buildReadingPayload(patient.officerUid, authEmail, includeOfficerFeedback = false, includeBlankNote = false))
                    add(buildReadingPayload(patient.officerUid, authEmail, includeOfficerFeedback = true, includeBlankNote = true))
                }
            }

            for (candidate in initialCandidates) {
                try {
                    savedReadingId = attemptCreate(candidate)
                    break
                } catch (err: FirebaseFirestoreException) {
                    if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        lastPermissionError = err
                    } else {
                        throw err
                    }
                }
            }

            // If still PERMISSION_DENIED, inspect live /patients/{id} document for fresh officerUid/patientUid parity
            if (savedReadingId == null && lastPermissionError != null) {
                val livePatientSnap = runCatching {
                    db.collection("patients").document(patient.id).get().await()
                }.getOrNull()
                val liveOfficerUid = livePatientSnap?.readString("officerUid", "createdBy").orEmpty()
                val livePatientUid = livePatientSnap?.readString("patientUid").orEmpty()
                val livePatientEmail = livePatientSnap?.readString("patientEmail", "email")?.lowercase().orEmpty()

                if (liveOfficerUid.isNotBlank() && liveOfficerUid != patient.officerUid) {
                    val refreshedEmail = livePatientEmail.ifBlank { resolvedEmail }
                    val refreshedCandidates = listOf(
                        buildReadingPayload(liveOfficerUid, refreshedEmail, includeOfficerFeedback = false, includeBlankNote = false),
                        buildReadingPayload(liveOfficerUid, refreshedEmail, includeOfficerFeedback = true, includeBlankNote = true)
                    )
                    for (candidate in refreshedCandidates) {
                        try {
                            savedReadingId = attemptCreate(candidate)
                            break
                        } catch (err: FirebaseFirestoreException) {
                            if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                lastPermissionError = err
                            } else {
                                throw err
                            }
                        }
                    }
                }

                if (savedReadingId == null) {
                    val uidMatch = if (livePatientUid.isBlank()) {
                        "patientUid kosong di profil"
                    } else if (livePatientUid == uid) {
                        "patientUid cocok"
                    } else {
                        "patientUid berbeda"
                    }
                    val officerStatus = if (liveOfficerUid.ifBlank { patient.officerUid }.isNotBlank()) {
                        "officerUid terisi"
                    } else {
                        "officerUid kosong"
                    }
                    handleFirestoreError(lastPermissionError, OperationType.CREATE, path)
                    return Result.failure(
                        IllegalStateException(
                            "Izin Firestore ditolak saat simpan gula darah ($uidMatch, $officerStatus). Periksa aturan Firestore koleksi glucose_readings di Portal Web Petugas."
                        )
                    )
                }
            }

            val finalReadingId = savedReadingId
                ?: throw IllegalStateException("Gagal menyimpan data pemeriksaan gula darah.")

            // 2. Best-effort sync of latest summary & reminder schedule on /patients/{patientId}
            val patientSummaryUpdate = mapOf<String, Any>(
                "lastGlucoseMgDl" to evaluation.glucoseMgDl,
                "lastTestType" to evaluation.testType.wireValue,
                "lastRiskCategory" to evaluation.riskCategory.wireValue,
                "lastCheckedAtMillis" to measuredAtMillis.coerceAtLeast(0L),
                "nextCheckAtMillis" to scheduledNextCheckMillis.coerceAtLeast(0L),
                "nextCheckLabel" to safeLabel,
                "reminderActive" to reminderActive,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                db.collection("patients")
                    .document(patient.id)
                    .update(patientSummaryUpdate)
                    .await()
            } catch (e: CancellationException) {
                throw e
            } catch (summaryErr: Exception) {
                handleFirestoreError(summaryErr, OperationType.UPDATE, "patients/${patient.id}")
            }

            Result.success(finalReadingId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReminderScheduleOnPatient(
        patientId: String,
        nextCheckAtMillis: Long,
        nextCheckLabel: String,
        reminderActive: Boolean
    ): Result<Unit> {
        val path = "patients/$patientId"
        return try {
            requireUserId()
            require(patientId.isNotBlank()) { "ID pasien tidak valid." }
            db.collection("patients").document(patientId)
                .update(
                    mapOf(
                        "nextCheckAtMillis" to nextCheckAtMillis.coerceAtLeast(0L),
                        "nextCheckLabel" to nextCheckLabel.trim().take(120),
                        "reminderActive" to reminderActive,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Reads clinical visit history from /patients/{patientId}/visits.
     */
    fun observePatientVisits(patientId: String): Flow<List<PatientVisit>> = flow {
        val uid = requireUserId()
        if (patientId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "patients/$patientId/visits"
        emitAll(
            db.collection("patients")
                .document(patientId)
                .collection("visits")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toPatientVisitSafe() }
                        .sortedByDescending { it.visitTimestampMillis }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    /**
     * Reads published education materials from /education_materials (published == true).
     * Target DM type filtering is applied in the ViewModel against the active patient profile.
     */
    fun observePublishedEducationMaterials(): Flow<List<EducationMaterial>> = flow {
        val uid = requireUserId()
        val path = "education_materials"
        emitAll(
            db.collection("education_materials")
                .whereEqualTo("published", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toEducationMaterialSafe() }
                        .sortedByDescending { it.updatedAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    /**
     * Resolves binary content for FIRESTORE_INLINE and FIRESTORE_CHUNKS education attachments.
     * For FIRESTORE_CHUNKS, queries /education_materials/{materialId}/media_chunks by attachmentId,
     * sorts strictly by chunkIndex ascending, joins all Base64 chunks, and decodes off the main thread.
     */
    suspend fun loadEducationAttachmentBytes(
        materialId: String,
        attachment: EducationAttachment
    ): Result<ResolvedAttachmentBytes> {
        val path = "education_materials/$materialId/media_chunks"
        return try {
            requireUserId()
            require(materialId.isNotBlank()) { "ID materi edukasi tidak valid." }

            val rawBase64: String = when (attachment.storageMode) {
                AttachmentStorageMode.FIRESTORE_INLINE -> {
                    attachment.inlineBase64
                }

                AttachmentStorageMode.FIRESTORE_CHUNKS -> {
                    require(attachment.attachmentId.isNotBlank()) {
                        "ID lampiran (attachmentId) tidak tersedia untuk memuat media."
                    }
                    val snapshot = db.collection("education_materials")
                        .document(materialId)
                        .collection("media_chunks")
                        .whereEqualTo("attachmentId", attachment.attachmentId)
                        .get()
                        .await()

                    if (snapshot.isEmpty) {
                        throw IllegalStateException("Potongan file media tidak ditemukan di database.")
                    }

                    val orderedChunks = snapshot.documents
                        .map { doc ->
                            val index = doc.readInt("chunkIndex", "index", "order") ?: 0
                            val chunkPayload = doc.readString(
                                "data",
                                "chunkData",
                                "base64",
                                "base64Data",
                                "base64Chunk",
                                "content"
                            )
                            index to chunkPayload
                        }
                        .sortedBy { it.first }

                    buildString {
                        orderedChunks.forEach { (_, part) -> append(part) }
                    }
                }

                AttachmentStorageMode.LINK -> {
                    throw IllegalArgumentException("Lampiran mode LINK dibuka langsung melalui URL eksternal.")
                }
            }

            val bytes = withContext(Dispatchers.Default) {
                decodeBase64Payload(rawBase64)
            }
            if (bytes.isEmpty()) {
                throw IllegalStateException("Isi file lampiran kosong atau tidak dapat didekode.")
            }

            Result.success(
                ResolvedAttachmentBytes(
                    attachmentKey = "$materialId::${attachment.attachmentId.ifBlank { attachment.fileName }}",
                    fileName = attachment.fileName.ifBlank { "lampiran" },
                    mimeType = attachment.mimeType.ifBlank { "application/octet-stream" },
                    bytes = bytes
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    /**
     * Observes the consultation thread document /consultations/{patientId}.
     * Emits null when the thread has not been created yet so the patient can initiate it.
     */
    fun observeConsultationThread(patientId: String): Flow<ConsultationThread?> = flow {
        val uid = requireUserId()
        if (patientId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "consultations/$patientId"
        emitAll(
            db.collection("consultations")
                .document(patientId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) snapshot.toConsultationThreadSafe() else null
                }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        fsError?.code == FirebaseFirestoreException.Code.NOT_FOUND
                    ) {
                        // Missing thread doc can return PERMISSION_DENIED under resource-based rules before creation
                        emit(null)
                    } else {
                        logStreamErrorIfActive(error, OperationType.GET, path, uid)
                        throw error
                    }
                }
        )
    }

    /**
     * Observes real-time messages in /consultations/{patientId}/messages sorted ascending by sentAtMillis.
     */
    fun observeConsultationMessages(patientId: String): Flow<List<ConsultationMessage>> = flow {
        val uid = requireUserId()
        if (patientId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "consultations/$patientId/messages"
        emitAll(
            db.collection("consultations")
                .document(patientId)
                .collection("messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toConsultationMessageSafe(patientId) }
                        .sortedWith(compareBy<ConsultationMessage> { it.sentAtMillis }.thenBy { it.id })
                }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        fsError?.code == FirebaseFirestoreException.Code.NOT_FOUND
                    ) {
                        emit(emptyList())
                    } else {
                        logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                        throw error
                    }
                }
        )
    }

    /**
     * Resets unreadByPatient to 0 on /consultations/{patientId} when the patient opens the consultation screen.
     */
    suspend fun markConsultationReadByPatient(patientId: String): Result<Unit> {
        val path = "consultations/$patientId"
        return try {
            requireUserId()
            if (patientId.isBlank()) return Result.success(Unit)
            db.collection("consultations")
                .document(patientId)
                .update(
                    mapOf(
                        "unreadByPatient" to 0,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Sends a new patient message:
     * 1) Creates or updates /consultations/{patientId} with exact schema fields.
     * 2) Adds the message document under /consultations/{patientId}/messages.
     */
    suspend fun sendConsultationMessage(
        patient: PatientProfile,
        fallbackSenderName: String,
        topic: String,
        messageText: String,
        knownThread: ConsultationThread?
    ): Result<Unit> {
        val patientId = patient.id
        var path = "consultations/$patientId"
        return try {
            val uid = requireUserId()
            require(patientId.isNotBlank()) { "Profil pasien belum terhubung." }
            val trimmedText = messageText.trim()
            require(trimmedText.isNotEmpty() && trimmedText.length <= 1500) {
                "Pesan konsultasi harus 1 hingga 1500 karakter."
            }

            if (patient.patientUid.isBlank()) {
                claimPatientProfileIfUnbound(patient)
            }

            val nowMillis = System.currentTimeMillis()
            val safeTopic = topic.trim().ifBlank { ConsultationTopics.DEFAULT }
            val safeLastMessage = trimmedText.take(500)
            val safeSenderName = patient.fullName.trim()
                .ifBlank { fallbackSenderName.trim() }
                .ifBlank { "Pasien" }
                .take(100)

            val threadRef = db.collection("consultations").document(patientId)
            val existingSnap = try {
                threadRef.get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

            val threadExists = existingSnap?.exists() == true || knownThread != null
            if (!threadExists) {
                val createPayload = mapOf<String, Any>(
                    "patientId" to patientId,
                    "patientUid" to uid,
                    "patientCode" to patient.patientCode.trim(),
                    "patientName" to safeSenderName,
                    "officerUid" to patient.officerUid.trim(),
                    "officerName" to patient.officerName.trim(),
                    "officerFacility" to patient.officerFacility.trim(),
                    "status" to "OPEN",
                    "topic" to safeTopic,
                    "lastMessageText" to safeLastMessage,
                    "lastMessageSenderRole" to "PATIENT",
                    "lastMessageAtMillis" to nowMillis,
                    "unreadByOfficer" to 1,
                    "unreadByPatient" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                threadRef.set(createPayload).await()
            } else {
                val currentUnreadOfficer = existingSnap?.readInt("unreadByOfficer")
                    ?: knownThread?.unreadByOfficer
                    ?: 0
                val nextUnreadOfficer = (currentUnreadOfficer + 1).coerceIn(1, 999)
                val updatePayload = mapOf<String, Any>(
                    "status" to "OPEN",
                    "topic" to safeTopic,
                    "lastMessageText" to safeLastMessage,
                    "lastMessageSenderRole" to "PATIENT",
                    "lastMessageAtMillis" to nowMillis,
                    "unreadByOfficer" to nextUnreadOfficer,
                    "unreadByPatient" to 0,
                    "patientUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                threadRef.update(updatePayload).await()
            }

            val messageRef = threadRef.collection("messages").document()
            path = messageRef.path
            val messagePayload = mapOf<String, Any>(
                "consultationId" to patientId,
                "patientId" to patientId,
                "patientUid" to uid,
                "senderRole" to "PATIENT",
                "senderUid" to uid,
                "senderName" to safeSenderName,
                "text" to trimmedText,
                "sentAtMillis" to nowMillis,
                "createdAt" to FieldValue.serverTimestamp()
            )
            messageRef.set(messagePayload).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun decodeBase64Payload(raw: String): ByteArray {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ByteArray(0)
        // Strip optional data URI prefix e.g. "data:application/pdf;base64,...."
        val cleanPayload = if (trimmed.startsWith("data:", ignoreCase = true) && trimmed.contains(",")) {
            trimmed.substringAfter(",")
        } else {
            trimmed
        }
        val normalized = cleanPayload.replace("\\s".toRegex(), "")
        return Base64.decode(normalized, Base64.DEFAULT)
    }

    private fun isPureCancellation(error: Throwable): Boolean {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return firestoreError == null && error is CancellationException
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    private sealed interface BranchResult<out T> {
        data class Data<T>(val items: List<T>) : BranchResult<T>
        data class Error(val error: Throwable) : BranchResult<Nothing>
    }
}

private fun DocumentSnapshot.toPatientProfileSafe(): PatientProfile? {
    if (!exists()) return null
    return PatientProfile(
        id = id,
        patientCode = readString("patientCode", "code", "mrn"),
        officerUid = readString("officerUid", "createdBy"),
        officerName = readString("officerName", "doctorName"),
        officerFacility = readString("officerFacility", "facilityName"),
        patientUid = readString("patientUid"),
        patientEmail = readString("patientEmail", "email").lowercase(),
        username = readString("username", "patientUsername"),
        fullName = readString("fullName", "name", "patientName"),
        birthDateIso = readString("birthDateIso", "birthDate", "dob"),
        ageYears = readInt("ageYears", "age") ?: 0,
        gender = readString("gender", "sex").ifBlank { "Laki-laki" },
        address = readString("address", "alamat"),
        dmType = readString("dmType", "diagnosisType").ifBlank { DmType.DM2_NON_INSULIN.wireValue },
        baselineHba1c = readDouble("baselineHba1c", "hba1c") ?: 6.5,
        baselineFpg = readDouble("baselineFpg", "fpg", "gdp") ?: 126.0,
        baselinePostPrandial = readDouble("baselinePostPrandial", "postPrandial", "gd2jpp") ?: 200.0,
        baselineRandomGlucose = readDouble("baselineRandomGlucose", "randomGlucose", "gds") ?: 200.0,
        officerClinicalNote = readString("officerClinicalNote", "clinicalNote", "notes"),
        lastGlucoseMgDl = readDouble("lastGlucoseMgDl"),
        lastTestType = readString("lastTestType").ifBlank { null },
        lastRiskCategory = readString("lastRiskCategory").ifBlank { null },
        lastCheckedAtMillis = readLong("lastCheckedAtMillis"),
        nextCheckAtMillis = readLong("nextCheckAtMillis"),
        nextCheckLabel = readString("nextCheckLabel").ifBlank { null },
        reminderActive = getBoolean("reminderActive") ?: false,
        createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    )
}

private fun DocumentSnapshot.toPatientVisitSafe(): PatientVisit? {
    if (!exists()) return null
    val rawDateString = readString("visitDate", "visitDateIso", "date")
    val tsMillis = readLong("visitAtMillis", "visitDateMillis", "visitedAtMillis")
        ?: getTimestamp("visitDate", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
        ?: getTimestamp("visitedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
        ?: parseIsoDateToMillis(rawDateString)
        ?: getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
        ?: 0L

    val formattedDate = rawDateString.ifBlank {
        if (tsMillis > 0L) {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(tsMillis))
        } else {
            ""
        }
    }

    val combinedBp = readString("bloodPressure", "tensi").ifBlank {
        val sys = readInt("systolicBp", "systolic")
        val dia = readInt("diastolicBp", "diastolic")
        if (sys != null && dia != null) "$sys/$dia mmHg" else ""
    }

    return PatientVisit(
        id = id,
        visitDate = formattedDate,
        visitTimestampMillis = tsMillis,
        visitType = readString("visitType", "type", "category").ifBlank { "Kunjungan Kontrol" },
        officerName = readString("officerName", "examinerName", "doctorName", "createdByName"),
        facilityName = readString("facilityName", "officerFacility", "clinicName"),
        chiefComplaint = readString("chiefComplaint", "complaint", "keluhan", "subjective"),
        bloodPressure = combinedBp,
        weightKg = readDouble("weightKg", "weight", "beratBadan"),
        heightCm = readDouble("heightCm", "height", "tinggiBadan"),
        bmi = readDouble("bmi", "imt"),
        hba1c = readDouble("hba1c", "hba1cPercent"),
        fpgMgDl = readDouble("fpgMgDl", "fpg", "gdp", "fastingGlucose"),
        postPrandialMgDl = readDouble("postPrandialMgDl", "postPrandial", "gd2jpp"),
        randomGlucoseMgDl = readDouble("randomGlucoseMgDl", "randomGlucose", "gds"),
        diagnosis = readString("diagnosis", "assessment", "clinicalAssessment"),
        medicationPlan = readString("medicationPlan", "therapy", "medications", "obat", "plan"),
        notes = readString("notes", "clinicalNotes", "officerNote", "followUpNotes", "summary"),
        nextVisitDate = readString("nextVisitDate", "nextControlDate", "followUpDate")
    )
}

private fun DocumentSnapshot.toEducationMaterialSafe(): EducationMaterial? {
    if (!exists()) return null
    val rawTarget = get("targetDmType") ?: get("targetDmTypes")
    val targetList: List<String> = when (rawTarget) {
        is String -> listOf(rawTarget).filter { it.isNotBlank() }
        is List<*> -> rawTarget.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotBlank() } }
        else -> listOf("ALL")
    }.ifEmpty { listOf("ALL") }

    val parsedAttachments = mutableListOf<EducationAttachment>()
    val rawAttachments = get("attachments")
    if (rawAttachments is List<*>) {
        rawAttachments.forEachIndexed { idx, entry ->
            val map = entry as? Map<*, *> ?: return@forEachIndexed
            parsedAttachments += map.toEducationAttachmentSafe(defaultIndex = idx)
        }
    }

    // Fallback for single-attachment flat document shape
    if (parsedAttachments.isEmpty()) {
        val fallbackUrl = readString("attachmentUrl", "mediaUrl", "fileUrl", "url")
        val fallbackBase64 = readString("inlineBase64", "base64Data", "dataBase64", "mediaBase64")
        val fallbackModeRaw = readString("storageMode", "attachmentMode", "mediaStorageMode")
        val fallbackAttachmentId = readString("attachmentId")
        if (fallbackUrl.isNotBlank() || fallbackBase64.isNotBlank() || fallbackModeRaw.equals("FIRESTORE_CHUNKS", true)) {
            val mode = when {
                fallbackModeRaw.isNotBlank() -> AttachmentStorageMode.fromWire(fallbackModeRaw)
                fallbackBase64.isNotBlank() -> AttachmentStorageMode.FIRESTORE_INLINE
                else -> AttachmentStorageMode.LINK
            }
            parsedAttachments += EducationAttachment(
                attachmentId = fallbackAttachmentId.ifBlank { "${id}_att_0" },
                fileName = readString("fileName", "attachmentName").ifBlank {
                    readString("title", "judul").ifBlank { "Lampiran Edukasi" }
                },
                mimeType = readString("mimeType", "contentType").ifBlank { "application/octet-stream" },
                sizeBytes = readLong("sizeBytes", "fileSize"),
                storageMode = mode,
                url = fallbackUrl,
                inlineBase64 = fallbackBase64,
                chunkCount = readInt("chunkCount", "totalChunks")
            )
        }
    }

    val updatedMillis = readLong("updatedAtMillis")
        ?: getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
        ?: getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
        ?: 0L

    return EducationMaterial(
        id = id,
        title = readString("title", "judul").ifBlank { "Materi Edukasi Diabetes" },
        category = readString("category", "kategori", "topic").ifBlank { "Edukasi Umum" },
        summary = readString("summary", "description", "ringkasan"),
        content = readString("content", "body", "materi", "articleContent"),
        targetDmTypes = targetList,
        published = getBoolean("published") ?: true,
        authorName = readString("authorName", "officerName", "createdByName"),
        updatedAtMillis = updatedMillis,
        attachments = parsedAttachments
    )
}

private fun Map<*, *>.toEducationAttachmentSafe(defaultIndex: Int): EducationAttachment {
    fun str(vararg keys: String): String {
        for (k in keys) {
            val v = this[k]
            if (v is String && v.isNotBlank()) return v.trim()
        }
        return ""
    }

    fun numLong(vararg keys: String): Long? {
        for (k in keys) {
            val v = this[k]
            if (v is Number) return v.toLong()
        }
        return null
    }

    fun numInt(vararg keys: String): Int? {
        for (k in keys) {
            val v = this[k]
            if (v is Number) return v.toInt()
        }
        return null
    }

    val url = str("url", "linkUrl", "externalUrl", "href")
    val inlineBase64 = str("inlineBase64", "base64Data", "dataBase64", "contentBase64", "data", "dataUrl", "base64")
    val modeRaw = str("storageMode", "mode", "sourceType", "storageType", "type")
    val chunkCount = numInt("chunkCount", "totalChunks", "chunksCount")

    val resolvedMode = when {
        modeRaw.isNotBlank() -> AttachmentStorageMode.fromWire(modeRaw)
        chunkCount != null && chunkCount > 0 -> AttachmentStorageMode.FIRESTORE_CHUNKS
        inlineBase64.isNotBlank() -> AttachmentStorageMode.FIRESTORE_INLINE
        else -> AttachmentStorageMode.LINK
    }

    val attachmentId = str("attachmentId", "id").ifBlank { "att_$defaultIndex" }
    val fileName = str("fileName", "name", "title", "label").ifBlank {
        when (resolvedMode) {
            AttachmentStorageMode.LINK -> "Tautan Materi ${defaultIndex + 1}"
            else -> "Lampiran ${defaultIndex + 1}"
        }
    }
    val mimeType = str("mimeType", "contentType", "fileType").ifBlank {
        inferMimeTypeFromFileName(fileName)
    }

    return EducationAttachment(
        attachmentId = attachmentId,
        fileName = fileName,
        mimeType = mimeType,
        sizeBytes = numLong("sizeBytes", "size", "fileSize"),
        storageMode = resolvedMode,
        url = url,
        inlineBase64 = inlineBase64,
        chunkCount = chunkCount
    )
}

private fun inferMimeTypeFromFileName(fileName: String): String {
    val lower = fileName.lowercase(Locale.US)
    return when {
        lower.endsWith(".pdf") -> "application/pdf"
        lower.endsWith(".png") -> "image/png"
        lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
        lower.endsWith(".webp") -> "image/webp"
        lower.endsWith(".mp4") -> "video/mp4"
        lower.endsWith(".mp3") -> "audio/mpeg"
        lower.endsWith(".txt") || lower.endsWith(".md") -> "text/plain"
        else -> "application/octet-stream"
    }
}

private fun DocumentSnapshot.readString(vararg keys: String): String {
    for (key in keys) {
        val value = get(key)
        if (value is String && value.isNotBlank()) return value.trim()
    }
    return ""
}

private fun DocumentSnapshot.readDouble(vararg keys: String): Double? {
    for (key in keys) {
        val value = get(key)
        when (value) {
            is Number -> return value.toDouble()
            is String -> value.trim().replace(',', '.').toDoubleOrNull()?.let { return it }
        }
    }
    return null
}

private fun DocumentSnapshot.readInt(vararg keys: String): Int? {
    for (key in keys) {
        val value = get(key)
        when (value) {
            is Number -> return value.toInt()
            is String -> value.trim().toIntOrNull()?.let { return it }
        }
    }
    return null
}

private fun DocumentSnapshot.readLong(vararg keys: String): Long? {
    for (key in keys) {
        val value = get(key)
        when (value) {
            is Number -> return value.toLong()
            is String -> value.trim().toLongOrNull()?.let { return it }
        }
    }
    return null
}

private fun parseIsoDateToMillis(iso: String): Long? {
    if (iso.isBlank()) return null
    val patterns = listOf("yyyy-MM-dd", "yyyy-MM-dd'T'HH:mm:ss", "dd-MM-yyyy", "dd/MM/yyyy")
    for (pattern in patterns) {
        try {
            val sdf = SimpleDateFormat(pattern, Locale.US)
            sdf.isLenient = false
            val date = sdf.parse(iso.take(19))
            if (date != null) return date.time
        } catch (_: Exception) {
            // Try next pattern
        }
    }
    return null
}

private fun DocumentSnapshot.toConsultationThreadSafe(): ConsultationThread? {
    if (!exists()) return null
    val lastAt = readLong("lastMessageAtMillis")
        ?: getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
        ?: 0L
    return ConsultationThread(
        id = id,
        patientId = readString("patientId").ifBlank { id },
        patientUid = readString("patientUid"),
        patientCode = readString("patientCode"),
        patientName = readString("patientName"),
        officerUid = readString("officerUid"),
        officerName = readString("officerName"),
        officerFacility = readString("officerFacility"),
        status = readString("status").ifBlank { "OPEN" },
        topic = readString("topic").ifBlank { ConsultationTopics.DEFAULT },
        lastMessageText = readString("lastMessageText"),
        lastMessageSenderRole = readString("lastMessageSenderRole").ifBlank { "PATIENT" },
        lastMessageAtMillis = lastAt,
        unreadByOfficer = readInt("unreadByOfficer") ?: 0,
        unreadByPatient = readInt("unreadByPatient") ?: 0,
        createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    )
}

private fun DocumentSnapshot.toConsultationMessageSafe(fallbackPatientId: String): ConsultationMessage? {
    if (!exists()) return null
    val sentMillis = readLong("sentAtMillis")
        ?: getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
        ?: 0L
    return ConsultationMessage(
        id = id,
        consultationId = readString("consultationId").ifBlank { fallbackPatientId },
        patientId = readString("patientId").ifBlank { fallbackPatientId },
        patientUid = readString("patientUid"),
        senderRole = readString("senderRole").ifBlank { "PATIENT" },
        senderUid = readString("senderUid"),
        senderName = readString("senderName"),
        text = readString("text"),
        sentAtMillis = sentMillis,
        createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    )
}

