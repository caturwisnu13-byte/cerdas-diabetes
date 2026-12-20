package com.example.domain

import com.example.model.DmType
import com.example.model.GlucoseTestType
import com.example.model.RiskCategory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class WhoLabInterpretation(
    val parameterNameId: String,
    val whoOfficialTerm: String,
    val formattedValue: String,
    val secondaryValue: String,
    val whoClassification: String,
    val referenceRangeText: String,
    val riskCategory: RiskCategory
)

data class ClinicalEvaluation(
    val glucoseMgDl: Double,
    val glucoseMmolL: Double,
    val testType: GlucoseTestType,
    val whoStatus: String,
    val riskCategory: RiskCategory,
    val recommendedIntervalHours: Double,
    val recommendedNextCheckMillis: Long,
    val nextCheckScheduleTitle: String,
    val suggestedNextTestType: GlucoseTestType,
    val algorithmRationale: String,
    val guidelineReference: String,
    val educationTitle: String,
    val educationSummary: String,
    val actionSteps: List<String>,
    val warningSigns: List<String>
)

/**
 * Clinical decision engine implementing:
 * - WHO (World Health Organization) Classification & Diagnostic Criteria for Diabetes Mellitus (2006/2011/2019)
 * - WHO HEARTS-D Module: Diagnosis and Management of Type 2 Diabetes
 * - Pedoman Pengendalian Diabetes Melitus Nasional (Kemenkes RI)
 * - Konsensus Pengelolaan & Pencegahan DM Tipe 2 & Panduan PGDM (PERKENI)
 */
object DiabetesClinicalEngine {

    fun mgDlToMmolL(mgDl: Double): Double {
        val raw = mgDl / 18.0182
        return (raw * 10.0).roundToInt() / 10.0
    }

    fun evaluateBaselineHba1c(hba1cPercent: Double): WhoLabInterpretation {
        val (classification, risk) = when {
            hba1cPercent < 5.7 -> "Normoglikemia (Normal)" to RiskCategory.TERKENDALI
            hba1cPercent < 6.5 -> "Prediabetes / Risiko Tinggi (WHO/ADA)" to RiskCategory.WASPADA
            hba1cPercent < 7.0 -> "Diabetes Melitus — Terkendali Baik (Target Kemenkes < 7,0%)" to RiskCategory.TERKENDALI
            hba1cPercent < 8.0 -> "Diabetes Melitus — Terkendali Sedang (WHO >= 6,5%)" to RiskCategory.WASPADA
            hba1cPercent < 9.0 -> "Diabetes Melitus — Belum Terkendali (Risiko Tinggi)" to RiskCategory.TINGGI
            else -> "Diabetes Melitus — Hiperglikemia Kronis Berat" to RiskCategory.KRITIS
        }
        return WhoLabInterpretation(
            parameterNameId = "HbA1c (Hemoglobin Terglikasi)",
            whoOfficialTerm = "Glycated Haemoglobin (HbA1c) — WHO 2011",
            formattedValue = String.format(Locale.US, "%.1f%%", hba1cPercent),
            secondaryValue = "Target kendali DM: < 7,0%",
            whoClassification = classification,
            referenceRangeText = "Normal < 5,7% | Prediabetes 5,7–6,4% | DM >= 6,5%",
            riskCategory = risk
        )
    }

    fun evaluateBaselineFpg(fpgMgDl: Double): WhoLabInterpretation {
        val mmol = mgDlToMmolL(fpgMgDl)
        val (classification, risk) = when {
            fpgMgDl < 70.0 -> "Hipoglikemia (< 70 mg/dL)" to RiskCategory.HIPOGLIKEMIA
            fpgMgDl < 110.0 -> "Normoglikemia / Normal (WHO < 110 mg/dL)" to RiskCategory.TERKENDALI
            fpgMgDl < 126.0 -> "Glukosa Darah Puasa Terganggu / Impaired Fasting Glucose (IFG — WHO)" to RiskCategory.WASPADA
            fpgMgDl < 200.0 -> "Diabetes Melitus (Kriteria WHO >= 126 mg/dL)" to RiskCategory.TINGGI
            else -> "Hiperglikemia Puasa Bermakna (Kriteria WHO >= 126 mg/dL)" to RiskCategory.KRITIS
        }
        return WhoLabInterpretation(
            parameterNameId = "Gula Darah Puasa (GDP)",
            whoOfficialTerm = "Fasting Plasma Glucose (FPG) — WHO",
            formattedValue = "${fpgMgDl.roundToInt()} mg/dL",
            secondaryValue = String.format(Locale.US, "%.1f mmol/L", mmol),
            whoClassification = classification,
            referenceRangeText = "Normal < 110 | IFG 110–125 | DM >= 126 mg/dL (>= 7,0 mmol/L)",
            riskCategory = risk
        )
    }

    fun evaluateBaselinePostPrandial(ppMgDl: Double): WhoLabInterpretation {
        val mmol = mgDlToMmolL(ppMgDl)
        val (classification, risk) = when {
            ppMgDl < 70.0 -> "Hipoglikemia (< 70 mg/dL)" to RiskCategory.HIPOGLIKEMIA
            ppMgDl < 140.0 -> "Normoglikemia / Normal (WHO < 140 mg/dL)" to RiskCategory.TERKENDALI
            ppMgDl < 200.0 -> "Toleransi Glukosa Terganggu / Impaired Glucose Tolerance (IGT — WHO)" to RiskCategory.WASPADA
            ppMgDl < 250.0 -> "Diabetes Melitus (Kriteria WHO >= 200 mg/dL)" to RiskCategory.TINGGI
            else -> "Hiperglikemia Post-Prandial Berat (>= 250 mg/dL)" to RiskCategory.KRITIS
        }
        return WhoLabInterpretation(
            parameterNameId = "Gula Darah 2 Jam Post-Prandial",
            whoOfficialTerm = "2-Hour Post-Load Plasma Glucose (2hPG) — WHO",
            formattedValue = "${ppMgDl.roundToInt()} mg/dL",
            secondaryValue = String.format(Locale.US, "%.1f mmol/L", mmol),
            whoClassification = classification,
            referenceRangeText = "Normal < 140 | IGT 140–199 | DM >= 200 mg/dL (>= 11,1 mmol/L)",
            riskCategory = risk
        )
    }

    fun evaluateBaselineRandomGlucose(rpgMgDl: Double): WhoLabInterpretation {
        val mmol = mgDlToMmolL(rpgMgDl)
        val (classification, risk) = when {
            rpgMgDl < 70.0 -> "Hipoglikemia (< 70 mg/dL)" to RiskCategory.HIPOGLIKEMIA
            rpgMgDl < 140.0 -> "Normoglikemia / Normal (< 140 mg/dL)" to RiskCategory.TERKENDALI
            rpgMgDl < 200.0 -> "Perlu Konfirmasi / Pemantauan (140–199 mg/dL)" to RiskCategory.WASPADA
            rpgMgDl < 250.0 -> "Hiperglikemia / Kriteria DM WHO (>= 200 mg/dL + Gejala Klasik)" to RiskCategory.TINGGI
            else -> "Hiperglikemia Sewaktu Berat (>= 250 mg/dL)" to RiskCategory.KRITIS
        }
        return WhoLabInterpretation(
            parameterNameId = "Gula Darah Sewaktu (GDS)",
            whoOfficialTerm = "Random Plasma Glucose (RPG) — WHO",
            formattedValue = "${rpgMgDl.roundToInt()} mg/dL",
            secondaryValue = String.format(Locale.US, "%.1f mmol/L", mmol),
            whoClassification = classification,
            referenceRangeText = "Normal < 140 | Waspada 140–199 | DM >= 200 mg/dL (>= 11,1 mmol/L)",
            riskCategory = risk
        )
    }

    /**
     * Evaluates a patient's self-monitored blood glucose reading and calculates the
     * automatic follow-up re-check schedule using WHO/Kemenkes RI/PERKENI risk-tier rules.
     */
    fun evaluateGlucoseCheck(
        glucoseMgDl: Double,
        testType: GlucoseTestType,
        dmType: DmType,
        baselineHba1c: Double,
        measuredAtMillis: Long = System.currentTimeMillis()
    ): ClinicalEvaluation {
        val mmol = mgDlToMmolL(glucoseMgDl)
        val isInsulin = dmType == DmType.DM2_INSULIN
        val uncontrolledHba1c = baselineHba1c >= 7.0

        // 1. DARURAT HIPOGLIKEMIA (< 70 mg/dL)
        if (glucoseMgDl < 70.0) {
            val intervalHours = 0.25 // 15 menit (Aturan 15-15 PERKENI / Kemenkes / WHO)
            val nextMillis = measuredAtMillis + (15L * 60L * 1000L)
            return ClinicalEvaluation(
                glucoseMgDl = glucoseMgDl,
                glucoseMmolL = mmol,
                testType = testType,
                whoStatus = if (glucoseMgDl < 54.0) "Hipoglikemia Berat (< 54 mg/dL / < 3,0 mmol/L)" else "Hipoglikemia (< 70 mg/dL / < 3,9 mmol/L)",
                riskCategory = RiskCategory.HIPOGLIKEMIA,
                recommendedIntervalHours = intervalHours,
                recommendedNextCheckMillis = nextMillis,
                nextCheckScheduleTitle = "Cek ulang dalam 15 menit (Aturan 15-15)",
                suggestedNextTestType = GlucoseTestType.GDS,
                algorithmRationale = "Gula darah < 70 mg/dL masuk kategori Darurat Hipoglikemia. Algoritma Kemenkes RI & PERKENI mewajibkan evaluasi ulang 15 menit pasca-koreksi glukosa kerja cepat.",
                guidelineReference = "Pedoman Pengendalian DM Nasional Kemenkes RI & Konsensus PERKENI (Tata Laksana Hipoglikemia — Rule of 15)",
                educationTitle = "Tindakan Segera: Aturan 15-15 Hipoglikemia",
                educationSummary = "Segera konsumsi 15 gram gula kerja cepat (3 sdt gula pasir larut air atau 1/2 gelas jus manis), istirahat total, lalu cek ulang gula darah 15 menit lagi.",
                actionSteps = listOf(
                    "Konsumsi segera 15 gram karbohidrat kerja cepat: 2–3 sendok teh gula pasir dilarutkan dalam air hangat, 120 ml jus buah manis, atau 3 tablet glukosa.",
                    "Hentikan aktivitas fisik/berkendara dan duduk atau berbaring dengan tenang.",
                    "Cek ulang gula darah tepat 15 menit kemudian menggunakan alarm pengingat.",
                    "Jika hasil masih < 70 mg/dL, ulangi pemberian 15 gram gula. Setelah >= 70 mg/dL, konsumsi makanan ringan berkarbohidrat kompleks."
                ),
                warningSigns = listOf(
                    "Segera ke IGD / hubungi petugas kesehatan bila muncul kebingungan, bicara pelo, keringat dingin hebat, kejang, atau penurunan kesadaran.",
                    "Jangan memberikan makanan/minuman lewat mulut bila pasien tidak sadar."
                )
            )
        }

        // 2. RISIKO KRITIS — HIPERGLIKEMIA BERAT (>= 250 mg/dL)
        if (glucoseMgDl >= 250.0) {
            val intervalHours = if (isInsulin || glucoseMgDl >= 300.0) 2.0 else 4.0
            val nextMillis = measuredAtMillis + (intervalHours * 3600.0 * 1000.0).toLong()
            val intervalLabel = if (intervalHours == 2.0) "2 jam lagi" else "4 jam lagi"
            return ClinicalEvaluation(
                glucoseMgDl = glucoseMgDl,
                glucoseMmolL = mmol,
                testType = testType,
                whoStatus = if (glucoseMgDl >= 300.0) "Hiperglikemia Kritis (>= 300 mg/dL)" else "Hiperglikemia Berat (>= 250 mg/dL)",
                riskCategory = RiskCategory.KRITIS,
                recommendedIntervalHours = intervalHours,
                recommendedNextCheckMillis = nextMillis,
                nextCheckScheduleTitle = "Cek ulang intensif dalam $intervalLabel",
                suggestedNextTestType = GlucoseTestType.GDS,
                algorithmRationale = "Kadar glukosa >= 250 mg/dL berisiko krisis hiperglikemia (KAD/HHS). Pasien ${dmType.shortLabel} memerlukan pemantauan ketat tiap $intervalLabel hingga < 250 mg/dL.",
                guidelineReference = "Pedoman Pengendalian DM Nasional Kemenkes RI, PERKENI PGDM & WHO HEARTS-D",
                educationTitle = "Waspada Hiperglikemia Berat — Pemantauan Ketat",
                educationSummary = "Perbanyak minum air putih, tunda olahraga berat, pastikan obat/insulin sesuai resep dokter, dan cek ulang $intervalLabel. Segera hubungi petugas kesehatan bila tetap >= 250 mg/dL.",
                actionSteps = listOf(
                    "Perbanyak minum air putih secara bertahap (kecuali ada pembatasan cairan dari dokter) untuk mencegah dehidrasi.",
                    "Hindari olahraga berat saat gula darah >= 250 mg/dL karena dapat memicu ketosis/KAD.",
                    "Periksa kembali kepatuhan jadwal insulin atau Obat Hipoglikemik Oral (OHO) — JANGAN menggandakan dosis tanpa arahan dokter.",
                    "Lakukan pengecekan ulang $intervalLabel dan pantau respons dari petugas kesehatan di dashboard."
                ),
                warningSigns = listOf(
                    "Segera ke IGD jika disertai mual/muntah berulang, nyeri perut, napas cepat dan dalam berbau aseton/buah, sangat haus, atau lemas berat."
                )
            )
        }

        // Determine High vs Borderline vs Controlled based on test type per Kemenkes RI / PERKENI / WHO
        val isHigh = when (testType) {
            GlucoseTestType.GDP -> glucoseMgDl >= 130.0
            GlucoseTestType.GD2JPP -> glucoseMgDl >= 180.0
            GlucoseTestType.GDS -> glucoseMgDl >= 200.0
        }

        val isBorderline = when (testType) {
            GlucoseTestType.GDP -> glucoseMgDl in 110.0..129.9
            GlucoseTestType.GD2JPP -> glucoseMgDl in 140.0..179.9
            GlucoseTestType.GDS -> glucoseMgDl in 140.0..199.9
        }

        // 3. RISIKO TINGGI — HIPERGLIKEMIA DI ATAS TARGET KENDALI
        if (isHigh) {
            val intervalHours = if (isInsulin) 6.0 else 24.0
            val nextMillis = measuredAtMillis + (intervalHours * 3600.0 * 1000.0).toLong()
            val scheduleTitle = if (isInsulin) {
                "Cek ulang dalam 6 jam (sebelum makan berikutnya)"
            } else {
                "Cek ulang besok (24 jam lagi / GDP pagi)"
            }
            val nextType = if (isInsulin) GlucoseTestType.GDS else GlucoseTestType.GDP
            return ClinicalEvaluation(
                glucoseMgDl = glucoseMgDl,
                glucoseMmolL = mmol,
                testType = testType,
                whoStatus = when (testType) {
                    GlucoseTestType.GDP -> "Hiperglikemia Puasa (Di Atas Target Kemenkes >= 130 mg/dL)"
                    GlucoseTestType.GD2JPP -> "Hiperglikemia Post-Prandial (>= 180 mg/dL)"
                    GlucoseTestType.GDS -> "Hiperglikemia Sewaktu (Kriteria WHO >= 200 mg/dL)"
                },
                riskCategory = RiskCategory.TINGGI,
                recommendedIntervalHours = intervalHours,
                recommendedNextCheckMillis = nextMillis,
                nextCheckScheduleTitle = scheduleTitle,
                suggestedNextTestType = nextType,
                algorithmRationale = if (isInsulin) {
                    "Hasil di atas target kendali pada DM Tipe 2 dengan Insulin memerlukan pemantauan 3–4x/hari (tiap 6 jam) sesuai Panduan PGDM PERKENI."
                } else {
                    "Hasil di atas target kendali pada DM Tipe 2 tanpa Insulin memerlukan evaluasi harian (tiap 24 jam) hingga gula darah kembali ke rentang target."
                },
                guidelineReference = "Panduan Pemantauan Glukosa Darah Mandiri (PGDM) PERKENI & Pedoman Pengendalian DM Kemenkes RI",
                educationTitle = "Gula Darah Di Atas Target — Evaluasi 3J & Terapi",
                educationSummary = "Gula darah melebihi target kendali nasional (GDP 80–130, GD2JPP < 180 mg/dL). Evaluasi pola makan 3J, lakukan jalan santai 30 menit, dan patuhi jadwal obat/insulin.",
                actionSteps = listOf(
                    "Terapkan pola makan 3J (Jumlah porsi terukur, Jenis karbohidrat kompleks tinggi serat, Jadwal makan teratur) dan hentikan minuman/camilan manis.",
                    "Lakukan aktivitas fisik intensitas ringan–sedang seperti jalan kaki 20–30 menit bila kondisi tubuh bugar.",
                    "Pastikan obat antidiabetes (OHO) atau suntikan insulin digunakan tepat waktu dan tepat dosis.",
                    "Catat pemicu (jenis makanan, stres, kurang tidur, atau lupa obat) agar petugas kesehatan dapat mengevaluasi terapi Anda."
                ),
                warningSigns = listOf(
                    "Hubungi petugas kesehatan bila gula darah tetap tinggi selama 2–3 hari berturut-turut atau meningkat >= 250 mg/dL."
                )
            )
        }

        // 4. RISIKO SEDANG — RENTANG WASPADA / BORDERLINE
        if (isBorderline) {
            val intervalHours = if (isInsulin) 12.0 else 72.0
            val nextMillis = measuredAtMillis + (intervalHours * 3600.0 * 1000.0).toLong()
            val scheduleTitle = if (isInsulin) {
                "Cek ulang dalam 12 jam (2 kali sehari)"
            } else {
                "Cek ulang dalam 3 hari (2–3 kali/minggu)"
            }
            val nextType = if (isInsulin) GlucoseTestType.GD2JPP else GlucoseTestType.GDP
            return ClinicalEvaluation(
                glucoseMgDl = glucoseMgDl,
                glucoseMmolL = mmol,
                testType = testType,
                whoStatus = when (testType) {
                    GlucoseTestType.GDP -> "Rentang Waspada / IFG (110–129 mg/dL)"
                    GlucoseTestType.GD2JPP -> "Rentang Waspada / IGT (140–179 mg/dL)"
                    GlucoseTestType.GDS -> "Rentang Waspada (140–199 mg/dL)"
                },
                riskCategory = RiskCategory.WASPADA,
                recommendedIntervalHours = intervalHours,
                recommendedNextCheckMillis = nextMillis,
                nextCheckScheduleTitle = scheduleTitle,
                suggestedNextTestType = nextType,
                algorithmRationale = if (isInsulin) {
                    "Gula darah mendekati batas atas target pada pengguna insulin; disarankan cek 2 kali sehari (interval 12 jam) untuk memantau stabilitas."
                } else {
                    "Gula darah pada zona waspada (WHO IFG/IGT); Pedoman PGDM PERKENI menyarankan cek 2–3 kali per minggu (tiap 3 hari)."
                },
                guidelineReference = "WHO Classification of Hyperglycaemia & Panduan PGDM PERKENI / Kemenkes RI",
                educationTitle = "Gula Darah Zona Waspada — Jaga Kestabilan",
                educationSummary = "Kadar gula darah mendekati batas atas target. Perbanyak sayuran berserat, kurangi nasi putih berlebih/gula tambahan, jaga hidrasi, dan cek ulang sesuai jadwal.",
                actionSteps = listOf(
                    "Isi setengah piring dengan sayuran non-tepung, seperempat protein tanpa lemak, dan seperempat karbohidrat kompleks (Metode Piring Model T Kemenkes RI).",
                    "Cukupi minum air putih 8 gelas/hari dan hindari camilan tinggi indeks glikemik di malam hari.",
                    "Pertahankan olahraga aerobik rutin 150 menit/minggu (misal jalan cepat 30 menit, 5 hari/minggu).",
                    "Tetap konsumsi obat atau insulin rutin sesuai jadwal dokter."
                ),
                warningSigns = listOf(
                    "Segera cek ulang lebih awal bila merasakan sering haus, sering buang air kecil malam hari, atau cepat lelah."
                )
            )
        }

        // 5. RISIKO RENDAH — TERKENDALI OPTIMAL
        val intervalHours = when {
            isInsulin -> 24.0
            uncontrolledHba1c -> 72.0
            else -> 168.0 // 7 hari (1 minggu sekali) untuk DM2 non-insulin terkendali stabil
        }
        val nextMillis = measuredAtMillis + (intervalHours * 3600.0 * 1000.0).toLong()
        val scheduleTitle = when {
            isInsulin -> "Cek rutin besok (24 jam lagi — pengguna insulin)"
            uncontrolledHba1c -> "Cek rutin dalam 3 hari (HbA1c awal >= 7,0%)"
            else -> "Cek berkala dalam 7 hari (1 minggu sekali)"
        }
        val rationale = when {
            isInsulin -> "Gula darah terkendali baik! Namun pasien DM Tipe 2 dengan Insulin tetap dianjurkan cek minimal 1x sehari (tiap 24 jam) sesuai PERKENI PGDM untuk mencegah hipoglikemia."
            uncontrolledHba1c -> "Gula darah saat ini baik, tetapi HbA1c awal (${String.format(Locale.US, "%.1f%%", baselineHba1c)}) masih >= 7,0%. Disarankan pemantauan tiap 3 hari hingga HbA1c mencapai target."
            else -> "Gula darah dan HbA1c awal (< 7,0%) terkendali optimal pada DM Tipe 2 tanpa Insulin. Sesuai Pedoman Kemenkes RI & PERKENI, cukup pemantauan berkala 1x seminggu (7 hari)."
        }
        return ClinicalEvaluation(
            glucoseMgDl = glucoseMgDl,
            glucoseMmolL = mmol,
            testType = testType,
            whoStatus = "Normoglikemia / Terkendali Optimal (Target WHO & Kemenkes)",
            riskCategory = RiskCategory.TERKENDALI,
            recommendedIntervalHours = intervalHours,
            recommendedNextCheckMillis = nextMillis,
            nextCheckScheduleTitle = scheduleTitle,
            suggestedNextTestType = GlucoseTestType.GDP,
            algorithmRationale = rationale,
            guidelineReference = "Pedoman Pengendalian DM Nasional Kemenkes RI, PERKENI PGDM & WHO HEARTS-D",
            educationTitle = "Hasil Terkendali Baik — Pertahankan 4 Pilar DM",
            educationSummary = "Selamat! Gula darah berada dalam target kendali Kemenkes RI & WHO. Pertahankan pola makan 3J, olahraga rutin 150 menit/minggu, kepatuhan obat, dan cek HbA1c tiap 3–6 bulan.",
            actionSteps = listOf(
                "Pertahankan 4 Pilar Pengendalian DM Kemenkes RI: Edukasi berkelanjutan, Terapi Nutrisi Medis (3J), Latihan Fisik teratur, dan Kepatuhan Obat.",
                "Lakukan pemeriksaan kesehatan rutin (tekanan darah, perawatan kaki diabetes, profil lipid, dan HbA1c) setiap 3–6 bulan di Puskesmas/RS.",
                "Tetap aktifkan pengingat cek berkala agar tren gula darah terus terpantau oleh petugas kesehatan."
            ),
            warningSigns = listOf(
                "Meskipun terkendali, tetap waspada gejala hipoglikemia (gemetar, keringat dingin, pusing) terutama bagi pengguna insulin atau sulfonilurea."
            )
        )
    }

    fun calculateAgeFromBirthDateIso(birthDateIso: String): Int {
        return try {
            val parts = birthDateIso.trim().split("-")
            if (parts.size != 3) return 0
            val year = parts[0].toInt()
            val month = parts[1].toInt() - 1
            val day = parts[2].toInt()
            val today = Calendar.getInstance()
            val dob = Calendar.getInstance().apply { set(year, month, day) }
            var age = today.get(Calendar.YEAR) - dob.get(Calendar.YEAR)
            if (today.get(Calendar.DAY_OF_YEAR) < dob.get(Calendar.DAY_OF_YEAR)) {
                age--
            }
            age.coerceIn(0, 130)
        } catch (_: Exception) {
            0
        }
    }

    fun formatDateTimeIndonesian(epochMillis: Long): String {
        if (epochMillis <= 0L) return "-"
        val formatter = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID"))
        return "${formatter.format(Date(epochMillis))} WIB"
    }

    fun formatBirthDateIndonesian(birthDateIso: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(birthDateIso) ?: return birthDateIso
            SimpleDateFormat("dd MMMM yyyy", Locale("id", "ID")).format(date)
        } catch (_: Exception) {
            birthDateIso
        }
    }
}
