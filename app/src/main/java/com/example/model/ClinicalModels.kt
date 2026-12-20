package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PortalRole(val wireValue: String, val labelId: String) {
    PASIEN("pasien", "Pasien"),
    PETUGAS("petugas", "Petugas Kesehatan");

    companion object {
        fun fromWire(raw: String?): PortalRole =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: PASIEN
    }
}

enum class DmType(
    val wireValue: String,
    val displayLabel: String,
    val shortLabel: String
) {
    DM2_INSULIN(
        wireValue = "DM2_INSULIN",
        displayLabel = "DM Tipe 2 dengan Terapi Insulin",
        shortLabel = "DM Tipe 2 + Insulin"
    ),
    DM2_NON_INSULIN(
        wireValue = "DM2_NON_INSULIN",
        displayLabel = "DM Tipe 2 tanpa Terapi Insulin",
        shortLabel = "DM Tipe 2 Tanpa Insulin"
    );

    companion object {
        fun fromWire(raw: String?): DmType =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: DM2_NON_INSULIN
    }
}

enum class GlucoseTestType(
    val wireValue: String,
    val shortTitle: String,
    val whoFullName: String,
    val indonesianDescription: String
) {
    GDP(
        wireValue = "GDP",
        shortTitle = "GDP",
        whoFullName = "Fasting Plasma Glucose (FPG)",
        indonesianDescription = "Gula Darah Puasa (puasa minimal 8 jam)"
    ),
    GD2JPP(
        wireValue = "GD2JPP",
        shortTitle = "GD2JPP",
        whoFullName = "2-Hour Post-Prandial Plasma Glucose (2hPG)",
        indonesianDescription = "Gula Darah 2 Jam Post-Prandial (2 jam sesudah makan)"
    ),
    GDS(
        wireValue = "GDS",
        shortTitle = "GDS",
        whoFullName = "Random Plasma Glucose (RPG)",
        indonesianDescription = "Gula Darah Sewaktu (tanpa persiapan puasa)"
    );

    companion object {
        fun fromWire(raw: String?): GlucoseTestType =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: GDS
    }
}

enum class RiskCategory(
    val wireValue: String,
    val displayLabel: String,
    val severityRank: Int
) {
    HIPOGLIKEMIA("HIPOGLIKEMIA", "Darurat Hipoglikemia", 5),
    KRITIS("KRITIS", "Risiko Kritis (Hiperglikemia Berat)", 4),
    TINGGI("TINGGI", "Risiko Tinggi (Belum Terkendali)", 3),
    WASPADA("WASPADA", "Risiko Sedang (Waspada)", 2),
    TERKENDALI("TERKENDALI", "Risiko Rendah (Terkendali)", 1);

    companion object {
        fun fromWire(raw: String?): RiskCategory =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: TERKENDALI
    }
}

enum class AttachmentStorageMode(val wireValue: String, val displayLabel: String) {
    LINK("LINK", "Tautan Eksternal"),
    FIRESTORE_INLINE("FIRESTORE_INLINE", "File Langsung"),
    FIRESTORE_CHUNKS("FIRESTORE_CHUNKS", "File Tersimpan");

    companion object {
        fun fromWire(raw: String?): AttachmentStorageMode {
            val normalized = raw?.trim()?.uppercase().orEmpty()
            return when (normalized) {
                "FIRESTORE_CHUNKS", "CHUNKS", "CHUNKED", "MEDIA_CHUNKS" -> FIRESTORE_CHUNKS
                "FIRESTORE_INLINE", "INLINE", "BASE64", "DATA_URL" -> FIRESTORE_INLINE
                else -> LINK
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = PortalRole.PASIEN.wireValue,
    val facilityName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun portalRole(): PortalRole = PortalRole.fromWire(role)
}

@Keep
@IgnoreExtraProperties
data class PatientProfile(
    @DocumentId val id: String = "",
    val patientCode: String = "",
    val officerUid: String = "",
    val officerName: String = "",
    val officerFacility: String = "",
    val patientUid: String = "",
    val patientEmail: String = "",
    val username: String = "",
    val fullName: String = "",
    val birthDateIso: String = "",
    val ageYears: Int = 0,
    val gender: String = "Laki-laki",
    val address: String = "",
    val dmType: String = DmType.DM2_NON_INSULIN.wireValue,
    val baselineHba1c: Double = 6.5,
    val baselineFpg: Double = 126.0,
    val baselinePostPrandial: Double = 200.0,
    val baselineRandomGlucose: Double = 200.0,
    val officerClinicalNote: String = "",
    val lastGlucoseMgDl: Double? = null,
    val lastTestType: String? = null,
    val lastRiskCategory: String? = null,
    val lastCheckedAtMillis: Long? = null,
    val nextCheckAtMillis: Long? = null,
    val nextCheckLabel: String? = null,
    val reminderActive: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun diagnosisType(): DmType = DmType.fromWire(dmType)
    fun latestRisk(): RiskCategory? = lastRiskCategory?.let { RiskCategory.fromWire(it) }
    fun latestTestType(): GlucoseTestType? = lastTestType?.let { GlucoseTestType.fromWire(it) }
}

@Keep
@IgnoreExtraProperties
data class GlucoseReading(
    @DocumentId val id: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val officerUid: String = "",
    val patientUid: String = "",
    val patientEmail: String = "",
    val glucoseMgDl: Double = 0.0,
    val glucoseMmolL: Double = 0.0,
    val testType: String = GlucoseTestType.GDS.wireValue,
    val whoStatus: String = "",
    val riskCategory: String = RiskCategory.TERKENDALI.wireValue,
    val recommendedIntervalHours: Double = 24.0,
    val nextCheckAtMillis: Long = 0L,
    val nextCheckLabel: String = "",
    val educationSummary: String = "",
    val patientNote: String = "",
    val officerFeedback: String = "",
    val reviewedByOfficer: Boolean = false,
    val measuredAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedTestType(): GlucoseTestType = GlucoseTestType.fromWire(testType)
    fun parsedRiskCategory(): RiskCategory = RiskCategory.fromWire(riskCategory)
}

@Keep
@IgnoreExtraProperties
data class PatientVisit(
    val id: String = "",
    val visitDate: String = "",
    val visitTimestampMillis: Long = 0L,
    val visitType: String = "Kunjungan Kontrol",
    val officerName: String = "",
    val facilityName: String = "",
    val chiefComplaint: String = "",
    val bloodPressure: String = "",
    val weightKg: Double? = null,
    val heightCm: Double? = null,
    val bmi: Double? = null,
    val hba1c: Double? = null,
    val fpgMgDl: Double? = null,
    val postPrandialMgDl: Double? = null,
    val randomGlucoseMgDl: Double? = null,
    val diagnosis: String = "",
    val medicationPlan: String = "",
    val notes: String = "",
    val nextVisitDate: String = ""
)

@Keep
@IgnoreExtraProperties
data class EducationAttachment(
    val attachmentId: String = "",
    val fileName: String = "Lampiran",
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long? = null,
    val storageMode: AttachmentStorageMode = AttachmentStorageMode.LINK,
    val url: String = "",
    val inlineBase64: String = "",
    val chunkCount: Int? = null
) {
    fun isImage(): Boolean = mimeType.startsWith("image/", ignoreCase = true) ||
        fileName.endsWith(".jpg", ignoreCase = true) ||
        fileName.endsWith(".jpeg", ignoreCase = true) ||
        fileName.endsWith(".png", ignoreCase = true) ||
        fileName.endsWith(".webp", ignoreCase = true)

    fun isPdf(): Boolean = mimeType.equals("application/pdf", ignoreCase = true) ||
        fileName.endsWith(".pdf", ignoreCase = true)

    fun isVideo(): Boolean = mimeType.startsWith("video/", ignoreCase = true) ||
        fileName.endsWith(".mp4", ignoreCase = true)

    fun isAudio(): Boolean = mimeType.startsWith("audio/", ignoreCase = true) ||
        fileName.endsWith(".mp3", ignoreCase = true) ||
        fileName.endsWith(".m4a", ignoreCase = true)

    fun isText(): Boolean = mimeType.startsWith("text/", ignoreCase = true) ||
        fileName.endsWith(".txt", ignoreCase = true) ||
        fileName.endsWith(".md", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class EducationMaterial(
    val id: String = "",
    val title: String = "",
    val category: String = "Edukasi Diabetes",
    val summary: String = "",
    val content: String = "",
    val targetDmTypes: List<String> = listOf("ALL"),
    val published: Boolean = true,
    val authorName: String = "",
    val updatedAtMillis: Long = 0L,
    val attachments: List<EducationAttachment> = emptyList()
) {
    fun matchesDmType(patientDmType: String?): Boolean {
        if (targetDmTypes.isEmpty()) return true
        val normalizedTargets = targetDmTypes.map { it.trim().uppercase() }
        if (normalizedTargets.any { it.isBlank() || it == "ALL" || it == "SEMUA" || it == "UMUM" || it == "GENERAL" }) {
            return true
        }
        val normalizedPatient = patientDmType?.trim()?.uppercase().orEmpty()
        if (normalizedPatient.isBlank()) return true
        return normalizedTargets.any { it == normalizedPatient }
    }

    fun targetDmDisplayLabel(): String {
        val normalized = targetDmTypes.map { it.trim().uppercase() }
        return when {
            normalized.isEmpty() || normalized.any { it == "ALL" || it == "SEMUA" || it == "UMUM" } -> "Semua Pasien DM"
            normalized.contains("DM2_INSULIN") && normalized.contains("DM2_NON_INSULIN") -> "Semua Pasien DM Tipe 2"
            normalized.contains("DM2_INSULIN") -> "Khusus DM Tipe 2 + Insulin"
            normalized.contains("DM2_NON_INSULIN") -> "Khusus DM Tipe 2 Tanpa Insulin"
            else -> targetDmTypes.joinToString(", ")
        }
    }
}

data class ResolvedAttachmentBytes(
    val attachmentKey: String,
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ResolvedAttachmentBytes) return false
        return attachmentKey == other.attachmentKey &&
            fileName == other.fileName &&
            mimeType == other.mimeType &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = attachmentKey.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

object ConsultationTopics {
    val ALL: List<String> = listOf(
        "Keluhan Gula Darah",
        "Terapi Obat & Insulin",
        "Pola Makan & Diet",
        "Jadwal Kontrol & Lab",
        "Efek Samping & Keluhan Fisik",
        "Konsultasi Umum"
    )
    const val DEFAULT = "Konsultasi Umum"
}

@Keep
@IgnoreExtraProperties
data class ConsultationThread(
    val id: String = "",
    val patientId: String = "",
    val patientUid: String = "",
    val patientCode: String = "",
    val patientName: String = "",
    val officerUid: String = "",
    val officerName: String = "",
    val officerFacility: String = "",
    val status: String = "OPEN",
    val topic: String = ConsultationTopics.DEFAULT,
    val lastMessageText: String = "",
    val lastMessageSenderRole: String = "PATIENT",
    val lastMessageAtMillis: Long = 0L,
    val unreadByOfficer: Int = 0,
    val unreadByPatient: Int = 0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConsultationMessage(
    val id: String = "",
    val consultationId: String = "",
    val patientId: String = "",
    val patientUid: String = "",
    val senderRole: String = "PATIENT",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val sentAtMillis: Long = 0L,
    val createdAt: Timestamp? = null
) {
    fun isFromPatient(): Boolean = senderRole.equals("PATIENT", ignoreCase = true) ||
        senderRole.equals("PASIEN", ignoreCase = true)
}

