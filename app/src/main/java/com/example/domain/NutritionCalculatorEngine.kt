package com.example.domain

import android.content.Context
import kotlin.math.pow
import kotlin.math.roundToInt

enum class DailyActivityLevel(
    val wireValue: String,
    val label: String,
    val description: String,
    val factorPercent: Double
) {
    VERY_LIGHT(
        wireValue = "VERY_LIGHT",
        label = "Sangat Ringan",
        description = "Banyak duduk / istirahat di rumah",
        factorPercent = 0.10
    ),
    LIGHT(
        wireValue = "LIGHT",
        label = "Ringan",
        description = "Kerja kantor, ibu rumah tangga, jalan santai",
        factorPercent = 0.20
    ),
    MODERATE(
        wireValue = "MODERATE",
        label = "Sedang",
        description = "Banyak berdiri/berjalan, olahraga rutin 3–5x/minggu",
        factorPercent = 0.30
    ),
    HEAVY(
        wireValue = "HEAVY",
        label = "Berat",
        description = "Pekerjaan fisik berat / olahraga intensif",
        factorPercent = 0.40
    );

    companion object {
        fun fromWire(raw: String?): DailyActivityLevel =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: LIGHT
    }
}

enum class WhoBmiCategory(
    val label: String,
    val adjustmentPercent: Double,
    val guidance: String
) {
    UNDERWEIGHT(
        label = "Berat Badan Kurang",
        adjustmentPercent = 0.20,
        guidance = "Kalori ditambah bertahap (+20%) dengan protein cukup agar berat badan menuju ideal tanpa melonjakkan gula darah."
    ),
    NORMAL(
        label = "Berat Badan Ideal (Normal)",
        adjustmentPercent = 0.0,
        guidance = "Pertahankan pola makan 3J (Jadwal, Jumlah, Jenis) agar berat badan dan gula darah tetap stabil."
    ),
    OVERWEIGHT(
        label = "Berat Badan Berlebih",
        adjustmentPercent = -0.20,
        guidance = "Kalori dikurangi bertahap (-20%) sesuai pedoman WHO & PERKENI untuk meningkatkan sensitivitas insulin."
    ),
    OBESE_1(
        label = "Obesitas Tingkat I",
        adjustmentPercent = -0.25,
        guidance = "Defisit kalori terkontrol (-25%) disertai peningkatan porsi sayur berserat tinggi dan aktivitas aerobik rutin."
    ),
    OBESE_2(
        label = "Obesitas Tingkat II",
        adjustmentPercent = -0.30,
        guidance = "Defisit kalori terkontrol (-30%) di bawah pemantauan petugas kesehatan; utamakan karbohidrat kompleks dan sayur."
    )
}

data class HouseholdPortionItem(
    val groupName: String,
    val dailyUrtSummary: String,
    val exampleFoods: String,
    val approxGramsInfo: String
)

data class MealScheduleSlot(
    val mealTitle: String,
    val timeWindow: String,
    val calorieSharePercent: Int,
    val approxCalories: Int,
    val items: List<String>
)

data class NutritionPlanResult(
    val weightKg: Double,
    val heightCm: Double,
    val bmi: Double,
    val bmiCategory: WhoBmiCategory,
    val idealBodyWeightKg: Double,
    val basalCalories: Int,
    val targetCalories: Int,
    val carbGrams: Int,
    val proteinGrams: Int,
    val fatGrams: Int,
    val fiberGrams: Int,
    val dailyPortions: List<HouseholdPortionItem>,
    val mealSchedule: List<MealScheduleSlot>,
    val guidelineNote: String
)

/**
 * WHO Asia-Pacific & PERKENI / Kemenkes RI Diabetes Mellitus Nutrition Calculator.
 * Translates clinical calorie targets (1100–2500 kcal) into everyday Indonesian household
 * measurements (Ukuran Rumah Tangga / URT: centong nasi, potong tahu/tempe, mangkuk sayur, dll.).
 */
object NutritionCalculatorEngine {

    private data class DietSheetExchanges(
        val kcal: Int,
        val riceCentong: Double,
        val animalPortions: Double,
        val plantPortions: Double,
        val vegBowls: Double,
        val fruitPortions: Double,
        val oilTeaspoons: Double
    )

    // Standard Kemenkes RI / PERKENI Diabetes Diet Exchange Sheets (Daftar Bahan Makanan Penukar)
    private val STANDARD_SHEETS = listOf(
        DietSheetExchanges(1100, riceCentong = 2.5, animalPortions = 2.0, plantPortions = 2.0, vegBowls = 3.0, fruitPortions = 2.0, oilTeaspoons = 3.0),
        DietSheetExchanges(1300, riceCentong = 3.0, animalPortions = 2.0, plantPortions = 2.0, vegBowls = 3.0, fruitPortions = 3.0, oilTeaspoons = 3.0),
        DietSheetExchanges(1500, riceCentong = 4.0, animalPortions = 2.5, plantPortions = 2.0, vegBowls = 3.0, fruitPortions = 3.0, oilTeaspoons = 4.0),
        DietSheetExchanges(1700, riceCentong = 4.5, animalPortions = 3.0, plantPortions = 3.0, vegBowls = 3.0, fruitPortions = 3.0, oilTeaspoons = 4.0),
        DietSheetExchanges(1900, riceCentong = 5.5, animalPortions = 3.0, plantPortions = 3.0, vegBowls = 3.5, fruitPortions = 3.5, oilTeaspoons = 5.0),
        DietSheetExchanges(2100, riceCentong = 6.0, animalPortions = 3.5, plantPortions = 3.0, vegBowls = 3.5, fruitPortions = 4.0, oilTeaspoons = 5.0),
        DietSheetExchanges(2300, riceCentong = 7.0, animalPortions = 3.5, plantPortions = 3.5, vegBowls = 4.0, fruitPortions = 4.0, oilTeaspoons = 6.0),
        DietSheetExchanges(2500, riceCentong = 7.5, animalPortions = 4.0, plantPortions = 4.0, vegBowls = 4.0, fruitPortions = 4.0, oilTeaspoons = 6.0)
    )

    fun calculate(
        weightKg: Double,
        heightCm: Double,
        ageYears: Int,
        gender: String,
        activityLevel: DailyActivityLevel
    ): NutritionPlanResult {
        val safeWeight = weightKg.coerceIn(25.0, 250.0)
        val safeHeight = heightCm.coerceIn(110.0, 220.0)
        val heightMeters = safeHeight / 100.0
        val bmi = (safeWeight / heightMeters.pow(2)).let { (it * 10.0).roundToInt() / 10.0 }

        // WHO Asia-Pacific BMI classification (recommended for Indonesian adults by Kemenkes & PERKENI)
        val bmiCategory = when {
            bmi < 18.5 -> WhoBmiCategory.UNDERWEIGHT
            bmi < 23.0 -> WhoBmiCategory.NORMAL
            bmi < 25.0 -> WhoBmiCategory.OVERWEIGHT
            bmi < 30.0 -> WhoBmiCategory.OBESE_1
            else -> WhoBmiCategory.OBESE_2
        }

        val isMale = gender.trim().startsWith("L", ignoreCase = true) ||
            gender.trim().equals("Male", ignoreCase = true)

        // Modified Broca Ideal Body Weight (PERKENI)
        val baseBroca = (safeHeight - 100.0).coerceAtLeast(35.0)
        val ibw = if ((isMale && safeHeight < 160.0) || (!isMale && safeHeight < 150.0)) {
            baseBroca
        } else {
            baseBroca * 0.90
        }
        val roundedIbw = (ibw * 10.0).roundToInt() / 10.0

        // Basal calorie requirement (30 kcal/kg IBW male, 25 kcal/kg IBW female)
        val basal = (roundedIbw * if (isMale) 30.0 else 25.0).roundToInt()

        // Age correction per PERKENI/WHO
        val ageCorrectionPercent = when {
            ageYears >= 70 -> -0.20
            ageYears >= 60 -> -0.10
            ageYears >= 40 -> -0.05
            else -> 0.0
        }

        val rawTarget = basal * (1.0 + activityLevel.factorPercent + ageCorrectionPercent + bmiCategory.adjustmentPercent)
        val clampedTarget = rawTarget.coerceIn(1100.0, 2500.0)

        // Snap to nearest Kemenkes standard DM diet sheet (1100, 1300, ..., 2500)
        val sheet = STANDARD_SHEETS.minByOrNull { kotlin.math.abs(it.kcal - clampedTarget) }
            ?: STANDARD_SHEETS[3]

        val targetKcal = sheet.kcal

        // WHO / PERKENI Diabetes Macronutrient distribution: 50% Carb, 20% Protein, 25–30% Fat
        val carbGrams = ((targetKcal * 0.50) / 4.0).roundToInt()
        val proteinGrams = ((targetKcal * 0.20) / 4.0).roundToInt()
        val fatGrams = ((targetKcal * 0.25) / 9.0).roundToInt()
        val fiberGrams = if (targetKcal >= 1900) 30 else 25

        val dailyPortions = listOf(
            HouseholdPortionItem(
                groupName = "Makanan Pokok (Karbohidrat)",
                dailyUrtSummary = "${formatHalf(sheet.riceCentong)} centong nasi / hari",
                exampleFoods = "1 centong nasi (±100g) dapat ditukar: 2 lembar roti tawar gandum, 2 buah kentang sedang, atau 1 potong sedang singkong/ubi rebus.",
                approxGramsInfo = "Total ±${(sheet.riceCentong * 100).roundToInt()} g nasi matang"
            ),
            HouseholdPortionItem(
                groupName = "Lauk Hewani Rendah Lemak",
                dailyUrtSummary = "${formatHalf(sheet.animalPortions)} potong sedang / hari",
                exampleFoods = "1 potong = 1 potong sedang ikan kembung/bandeng/tongkol, 1 potong ayam tanpa kulit, atau 1 butir telur ayam rebus.",
                approxGramsInfo = "Total ±${(sheet.animalPortions * 45).roundToInt()} g lauk hewani"
            ),
            HouseholdPortionItem(
                groupName = "Lauk Nabati (Tahu / Tempe)",
                dailyUrtSummary = "${formatHalf(sheet.plantPortions)} potong sedang / hari",
                exampleFoods = "1 porsi = 1 potong besar tahu (atau 2 potong kecil) / 2 potong sedang tempe / 2 sendok makan kacang hijau rebus tanpa gula.",
                approxGramsInfo = "Total ±${(sheet.plantPortions * 50).roundToInt()} g tahu/tempe"
            ),
            HouseholdPortionItem(
                groupName = "Sayuran Berserat Tinggi",
                dailyUrtSummary = "${formatHalf(sheet.vegBowls)} mangkuk sayur / hari",
                exampleFoods = "Bayam, kangkung, brokoli, buncis, sawi, labu siam, tauge, timun, atau tomat. Boleh dimakan lebih banyak untuk menahan lapar.",
                approxGramsInfo = "Total ±${(sheet.vegBowls * 100).roundToInt()} g sayur matang"
            ),
            HouseholdPortionItem(
                groupName = "Buah Indeks Glikemik Rendah",
                dailyUrtSummary = "${formatHalf(sheet.fruitPortions)} porsi buah / hari",
                exampleFoods = "1 porsi = 1 buah apel/jeruk/pir sedang, 1 potong sedang pepaya, 1 buah jambu biji, atau 1 potong besar semangka (hindari jus manis).",
                approxGramsInfo = "Konsumsi utuh (bukan jus ditambah gula)"
            ),
            HouseholdPortionItem(
                groupName = "Minyak / Lemak Masakan",
                dailyUrtSummary = "Maks. ${formatHalf(sheet.oilTeaspoons)} sendok teh / hari",
                exampleFoods = "Utamakan cara memasak rebus, kukus, panggang, pepes, atau tumis sedikit minyak. Hindari gorengan, santan kental, dan gula pasir.",
                approxGramsInfo = "±${(sheet.oilTeaspoons * 5).roundToInt()} g minyak/lemak total"
            )
        )

        val mealSchedule = buildMealSchedule(sheet)

        return NutritionPlanResult(
            weightKg = safeWeight,
            heightCm = safeHeight,
            bmi = bmi,
            bmiCategory = bmiCategory,
            idealBodyWeightKg = roundedIbw,
            basalCalories = basal,
            targetCalories = targetKcal,
            carbGrams = carbGrams,
            proteinGrams = proteinGrams,
            fatGrams = fatGrams,
            fiberGrams = fiberGrams,
            dailyPortions = dailyPortions,
            mealSchedule = mealSchedule,
            guidelineNote = "Dihitung berdasarkan klasifikasi IMT WHO Asia-Pasifik, rumus BBI & kebutuhan kalori PERKENI PGDM, serta Daftar Bahan Makanan Penukar (URT) Kemenkes RI."
        )
    }

    private fun buildMealSchedule(sheet: DietSheetExchanges): List<MealScheduleSlot> {
        // Distribute rice centong across Breakfast (~25%), Lunch (~40%), Dinner (~35%)
        val lunchRice = roundToHalf((sheet.riceCentong * 0.40).coerceAtLeast(1.0))
        val breakfastRice = roundToHalf((sheet.riceCentong * 0.25).coerceAtLeast(0.5))
        val dinnerRice = roundToHalf((sheet.riceCentong - lunchRice - breakfastRice).coerceAtLeast(0.5))

        val lunchAnimal = if (sheet.animalPortions >= 3.0) 1.5 else 1.0
        val breakfastAnimal = if (sheet.animalPortions >= 2.5) 1.0 else 0.5
        val dinnerAnimal = roundToHalf((sheet.animalPortions - lunchAnimal - breakfastAnimal).coerceAtLeast(0.5))

        val lunchPlant = if (sheet.plantPortions >= 3.0) 1.5 else 1.0
        val dinnerPlant = if (sheet.plantPortions >= 2.0) 1.0 else 0.5
        val breakfastPlant = roundToHalf((sheet.plantPortions - lunchPlant - dinnerPlant).coerceAtLeast(0.0))

        val morningSnackFruit = if (sheet.fruitPortions >= 2.0) 1.0 else 0.5
        val afternoonSnackFruit = 1.0
        val extraFruitAtMeals = roundToHalf((sheet.fruitPortions - morningSnackFruit - afternoonSnackFruit).coerceAtLeast(0.0))

        val vegPerMeal = roundToHalf((sheet.vegBowls / 3.0).coerceAtLeast(1.0))

        val breakfastItems = buildList {
            add("Nasi ${formatHalf(breakfastRice)} centong (atau ${formatHalf(breakfastRice * 2)} lembar roti tawar gandum)")
            add("Lauk hewani: ${formatHalf(breakfastAnimal)} porsi (misal 1 butir telur rebus / ikan kukus)")
            if (breakfastPlant > 0.0) {
                add("Lauk nabati: ${formatHalf(breakfastPlant)} potong tahu atau tempe kukus/bacem tanpa gula")
            }
            add("Sayur: ${formatHalf(vegPerMeal)} mangkuk sayur bening/rebus + air putih hangat")
        }

        val morningSnackItems = listOf(
            "Buah segar: ${formatHalf(morningSnackFruit)} porsi (misal 1 buah apel/jeruk sedang atau 1 potong pepaya)",
            "Air putih atau teh tawar tanpa gula"
        )

        val lunchItems = buildList {
            add("Nasi ${formatHalf(lunchRice)} centong sedang")
            add("Lauk hewani: ${formatHalf(lunchAnimal)} potong sedang ikan/ayam tanpa kulit (pepes/panggang/kuah bening)")
            add("Lauk nabati: ${formatHalf(lunchPlant)} potong sedang tahu atau tempe")
            add("Sayur: ${formatHalf(vegPerMeal)} mangkuk besar sayur (lalapan, tumis buncis, sayur asem, atau sop)")
            if (extraFruitAtMeals >= 1.0) {
                add("Buah pencuci mulut: 1 potong sedang pepaya atau 1 buah jambu biji")
            }
        }

        val afternoonSnackItems = listOf(
            "Buah segar: ${formatHalf(afternoonSnackFruit)} porsi (misal 1 buah pir / 1 potong sedang melon / 1 potong pepaya)",
            "Opsional: 3 keping krakers tawar gandum bila terasa lapar sebelum sore"
        )

        val dinnerItems = buildList {
            add("Nasi ${formatHalf(dinnerRice)} centong sedang (porsi lebih ringan dari makan siang)")
            add("Lauk hewani: ${formatHalf(dinnerAnimal)} potong sedang ikan atau ayam tanpa kulit")
            add("Lauk nabati: ${formatHalf(dinnerPlant)} potong sedang tahu atau tempe")
            add("Sayur: ${formatHalf(vegPerMeal)} mangkuk sayur matang")
            if (extraFruitAtMeals >= 2.0) {
                add("Buah malam: 1 buah apel kecil (bila gula darah sebelum tidur stabil)")
            }
        }

        return listOf(
            MealScheduleSlot(
                mealTitle = "Sarapan Pagi",
                timeWindow = "06.30 – 07.30 WIB",
                calorieSharePercent = 20,
                approxCalories = (sheet.kcal * 0.20).roundToInt(),
                items = breakfastItems
            ),
            MealScheduleSlot(
                mealTitle = "Selingan Pagi",
                timeWindow = "09.30 – 10.00 WIB",
                calorieSharePercent = 10,
                approxCalories = (sheet.kcal * 0.10).roundToInt(),
                items = morningSnackItems
            ),
            MealScheduleSlot(
                mealTitle = "Makan Siang",
                timeWindow = "12.00 – 13.00 WIB",
                calorieSharePercent = 35,
                approxCalories = (sheet.kcal * 0.35).roundToInt(),
                items = lunchItems
            ),
            MealScheduleSlot(
                mealTitle = "Selingan Sore",
                timeWindow = "15.30 – 16.00 WIB",
                calorieSharePercent = 10,
                approxCalories = (sheet.kcal * 0.10).roundToInt(),
                items = afternoonSnackItems
            ),
            MealScheduleSlot(
                mealTitle = "Makan Malam",
                timeWindow = "18.00 – 19.00 WIB",
                calorieSharePercent = 25,
                approxCalories = (sheet.kcal * 0.25).roundToInt(),
                items = dinnerItems
            )
        )
    }

    private fun roundToHalf(value: Double): Double = (value * 2.0).roundToInt() / 2.0

    fun formatHalf(value: Double): String {
        val rounded = roundToHalf(value)
        val whole = rounded.toInt()
        return if (rounded - whole >= 0.49) {
            if (whole == 0) "½" else "$whole½"
        } else {
            whole.toString()
        }
    }
}

data class SavedNutritionInputs(
    val weightKg: Double?,
    val heightCm: Double?,
    val activityLevel: DailyActivityLevel
)

object NutritionInputStorage {
    private const val PREF_NAME = "cerdas_dabetes_nutrition_prefs"
    private const val KEY_WEIGHT = "weight_kg"
    private const val KEY_HEIGHT = "height_cm"
    private const val KEY_ACTIVITY = "activity_level"

    fun load(context: Context): SavedNutritionInputs {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val w = prefs.getString(KEY_WEIGHT, null)?.toDoubleOrNull()
        val h = prefs.getString(KEY_HEIGHT, null)?.toDoubleOrNull()
        val act = DailyActivityLevel.fromWire(prefs.getString(KEY_ACTIVITY, null))
        return SavedNutritionInputs(weightKg = w, heightCm = h, activityLevel = act)
    }

    fun save(context: Context, weightKg: Double, heightCm: Double, activityLevel: DailyActivityLevel) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_WEIGHT, weightKg.toString())
            .putString(KEY_HEIGHT, heightCm.toString())
            .putString(KEY_ACTIVITY, activityLevel.wireValue)
            .apply()
    }
}
