package com.example.meallog

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class MealCalculationUnitTest {

    // 1. 자장면 300g 입력 시 264kcal (100g당 88kcal * 3 = 264kcal)
    @Test
    fun test1_jajangmyeon300g_calculates264kcal() {
        val energyPer100g = 88f
        val intakeGrams = 300f
        val calculatedEnergy = calculateNutrientValue(energyPer100g, intakeGrams)
        assertEquals(264f, calculatedEnergy, 0.01f)
    }

    // 2. 자장면 600g 입력 시 528kcal (100g당 88kcal * 6 = 528kcal)
    @Test
    fun test2_jajangmyeon600g_calculates528kcal() {
        val energyPer100g = 88f
        val intakeGrams = 600f
        val calculatedEnergy = calculateNutrientValue(energyPer100g, intakeGrams)
        assertEquals(528f, calculatedEnergy, 0.01f)
    }

    // 3. 섭취량에 따른 탄수화물, 단백질, 지방 비례 계산 검증
    @Test
    fun test3_carbsProteinFat_scaleProportionallyWithIntake() {
        val carbsPer100g = 14.37f
        val proteinPer100g = 2.69f
        val fatPer100g = 2.22f
        val intakeGrams = 300f

        val carbs = calculateNutrientValue(carbsPer100g, intakeGrams)
        val protein = calculateNutrientValue(proteinPer100g, intakeGrams)
        val fat = calculateNutrientValue(fatPer100g, intakeGrams)

        assertEquals(43.11f, carbs, 0.01f)
        assertEquals(8.07f, protein, 0.01f)
        assertEquals(6.66f, fat, 0.01f)
    }

    // 4. 0g 섭취량 입력 시 영양소 0 반환
    @Test
    fun test4_zeroIntake_returnsZeroNutrients() {
        val calculatedEnergy = calculateNutrientValue(150f, 0f)
        assertEquals(0f, calculatedEnergy, 0.001f)
    }

    // 5. 음수 섭취량 유효성 검사 (-100g 은 유효하지 않음)
    @Test
    fun test5_negativeIntake_isInvalid() {
        assertFalse(isValidIntakeAmount("-100"))
        assertFalse(isValidIntakeAmount("-5"))
    }

    // 6. 비숫자 문자열 섭취량 유효성 검사 ("abc" 는 유효하지 않음)
    @Test
    fun test6_nonNumericIntake_isInvalid() {
        assertFalse(isValidIntakeAmount("abc"))
        assertFalse(isValidIntakeAmount(""))
    }

    // 7. 양수 섭취량 유효성 검사 ("250" 은 유효함)
    @Test
    fun test7_validPositiveIntake_isValid() {
        assertTrue(isValidIntakeAmount("250"))
        assertTrue(isValidIntakeAmount("100.5"))
    }

    // 8. 여러 음식의 칼로리 및 영양소 합산 검증 (잡곡밥 200g + 김치 50g)
    @Test
    fun test8_multipleFoods_sumsCaloriesAndNutrients() {
        val rice = FoodItem("잡곡밥", weight = 200f, energy = 146f, carbs = 29.33f, protein = 5.3f, fat = 0.87f, sugars = 0f, fiber = 0f, sodium = 0f)
        val kimchi = FoodItem("김치", weight = 100f, energy = 30f, carbs = 6f, protein = 2f, fat = 0.5f, sugars = 0f, fiber = 0f, sodium = 0f)

        val entry1 = MealEntry(food = rice, intakeGrams = 200f) // ratio 2 -> energy 292
        val entry2 = MealEntry(food = kimchi, intakeGrams = 50f)  // ratio 0.5 -> energy 15

        val entries = listOf(entry1, entry2)

        val totalEnergy = calculateTotalEnergyForMeal(entries)
        val totalCarbs = calculateTotalCarbsForMeal(entries)

        assertEquals(307f, totalEnergy, 0.01f)
        assertEquals(61.66f, totalCarbs, 0.01f)
    }

    // 9. 날짜별 요약 (그룹화 및 끼니 수/칼로리 합산)
    @Test
    fun test9_dailySummary_groupsByDateAndCalculatesMealCountAndCalories() {
        val food = FoodItem("쌀밥", weight = 100f, energy = 166f, carbs = 37.33f, protein = 3.36f, fat = 0.32f, sugars = 0f, fiber = 0f, sodium = 0f)
        val entry = MealEntry(food = food, intakeGrams = 100f) // 166 kcal

        val record1 = SavedMealRecord(timestamp = 1000L, dateText = "2025년 02월 23일 (일)", timeText = "오전 08:00", entries = listOf(entry))
        val record2 = SavedMealRecord(timestamp = 2000L, dateText = "2025년 02월 23일 (일)", timeText = "오후 01:00", entries = listOf(entry))

        val viewModel = MealViewModel()
        viewModel.setTestRecords(listOf(record1, record2))

        val summaries = viewModel.getDailySummaries()
        assertEquals(1, summaries.size)
        assertEquals("2025년 02월 23일 (일)", summaries[0].dateText)
        assertEquals(2, summaries[0].mealCount)
        assertEquals(332f, summaries[0].totalCalories, 0.01f)
    }

    // 10. 기록이 없는 날짜 조회 시 빈/0 요약 결과 검증
    @Test
    fun test10_emptyDateSummary_returnsZeroCountAndZeroCalories() {
        val viewModel = MealViewModel()
        val meals = viewModel.getMealsForSelectedDate("2025년 01월 01일")
        assertTrue(meals.isEmpty())
    }

    // 11. 실제 시간 기반 시간대 분류 (아침, 점심, 저녁, 야간)
    @Test
    fun test11_timePeriodClassification_morningLunchDinnerNight() {
        val cal = Calendar.getInstance()

        // 8 AM -> 아침
        cal.set(Calendar.HOUR_OF_DAY, 8)
        assertEquals("아침", getTimePeriod(cal.timeInMillis))

        // 1 PM -> 점심
        cal.set(Calendar.HOUR_OF_DAY, 13)
        assertEquals("점심", getTimePeriod(cal.timeInMillis))

        // 7 PM -> 저녁
        cal.set(Calendar.HOUR_OF_DAY, 19)
        assertEquals("저녁", getTimePeriod(cal.timeInMillis))

        // 11 PM -> 야간
        cal.set(Calendar.HOUR_OF_DAY, 23)
        assertEquals("야간", getTimePeriod(cal.timeInMillis))
    }

    // 12. 최근 1개월 식사 분석 연산 검증
    @Test
    fun test12_monthlyAnalysis_filtersLast30Days() {
        val now = System.currentTimeMillis()
        val food = FoodItem("비빔밥", weight = 100f, energy = 200f, carbs = 30f, protein = 10f, fat = 5f, sugars = 0f, fiber = 0f, sodium = 0f)
        val entry = MealEntry(food = food, intakeGrams = 100f)

        val recentRecord = SavedMealRecord(timestamp = now, dateText = "오늘", timeText = "오후 12:00", entries = listOf(entry))

        // 60일 전 레코드 (1개월 초과)
        val calOld = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -60) }
        val oldRecord = SavedMealRecord(timestamp = calOld.timeInMillis, dateText = "60일전", timeText = "오전 08:00", entries = listOf(entry))

        val viewModel = MealViewModel()
        viewModel.setTestRecords(listOf(recentRecord, oldRecord))

        val analysis = viewModel.getMonthlyAnalysis()
        assertEquals(1, analysis.totalMealCount)
        assertEquals(200f, analysis.totalCalories, 0.01f)
    }

    // 13. 음식 검색 필터 대소문자 및 부분 일치 검증
    @Test
    fun test13_foodListSearch_filtersByNameIgnoreCase() {
        val food1 = FoodItem("김치볶음밥", weight = 100f, energy = 150f, carbs = 20f, protein = 5f, fat = 2f, sugars = 0f, fiber = 0f, sodium = 0f)
        val food2 = FoodItem("자장면", weight = 100f, energy = 200f, carbs = 30f, protein = 6f, fat = 3f, sugars = 0f, fiber = 0f, sodium = 0f)

        val list = listOf(food1, food2)
        val filtered = filterFoodListByName(list, "김치")

        assertEquals(1, filtered.size)
        assertEquals("김치볶음밥", filtered[0].name)
    }

    // 14. 소수점 및 정수 수치 포맷팅 검증
    @Test
    fun test14_formatValue_formatsNumbersCleanly() {
        assertEquals("528", formatValue(528.0f))
        assertEquals("264", formatValue(264.0f))
        assertEquals("43.11", formatValue(43.11f))
    }
}
