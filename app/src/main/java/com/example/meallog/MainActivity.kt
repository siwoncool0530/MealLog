package com.example.meallog

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import com.example.meallog.ui.theme.MealLogTheme
import androidx.core.net.toUri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

// 1. 기본 데이터 모델
data class FoodItem(
    val name: String,
    val weight: Float,
    val energy: Float,
    val carbs: Float,
    val protein: Float,
    val fat: Float,
    val sugars: Float,
    val fiber: Float,
    val sodium: Float,
)

data class MealEntry(
    val id: String = UUID.randomUUID().toString(),
    val food: FoodItem,
    val intakeGrams: Float
) {
    @Suppress("unused")
    val ratio: Float get() = calculateNutrientRatio(intakeGrams)
    val totalEnergy: Float get() = calculateNutrientValue(food.energy, intakeGrams)
    val totalCarbs: Float get() = calculateNutrientValue(food.carbs, intakeGrams)
    val totalProtein: Float get() = calculateNutrientValue(food.protein, intakeGrams)
    val totalFat: Float get() = calculateNutrientValue(food.fat, intakeGrams)
    val totalSugars: Float get() = calculateNutrientValue(food.sugars, intakeGrams)
    val totalFiber: Float get() = calculateNutrientValue(food.fiber, intakeGrams)
    val totalSodium: Float get() = calculateNutrientValue(food.sodium, intakeGrams)
}

data class SavedMealRecord(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long,
    val dateText: String,
    val timeText: String,
    val photoPath: String? = null,
    val entries: List<MealEntry>
) {
    val totalEnergy: Float get() = entries.sumOf { it.totalEnergy.toDouble() }.toFloat()
    val totalCarbs: Float get() = entries.sumOf { it.totalCarbs.toDouble() }.toFloat()
    val totalProtein: Float get() = entries.sumOf { it.totalProtein.toDouble() }.toFloat()
    val totalFat: Float get() = entries.sumOf { it.totalFat.toDouble() }.toFloat()
    val totalSugars: Float get() = entries.sumOf { it.totalSugars.toDouble() }.toFloat()
    val totalFiber: Float get() = entries.sumOf { it.totalFiber.toDouble() }.toFloat()
    val totalSodium: Float get() = entries.sumOf { it.totalSodium.toDouble() }.toFloat()

    val foodNamesSummary: String get() = entries.joinToString(", ") { "${it.food.name} (${formatValue(it.intakeGrams)}g)" }
}

// 2. 날짜별 요약 및 시간대별 분석 데이터 모델
data class DailySummary(
    val dateText: String,
    val mealCount: Int,
    val totalCalories: Float,
    val totalCarbs: Float,
    val totalProtein: Float,
    val totalFat: Float,
    val meals: List<SavedMealRecord>
)

data class TimePeriodAnalysis(
    val periodName: String, // "아침", "점심", "저녁", "야간"
    val mealCount: Int,
    val totalCalories: Float,
    val totalCarbs: Float,
    val totalProtein: Float,
    val totalFat: Float
)

data class MonthlyAnalysis(
    val totalCalories: Float,
    val totalCarbs: Float,
    val totalProtein: Float,
    val totalFat: Float,
    val totalMealCount: Int,
    val periodAnalysisList: List<TimePeriodAnalysis>,
    val mealsInLastMonth: List<SavedMealRecord>
)

// --- 검증된 계산 및 유효성 검사 헬퍼 함수들 (단위 테스트 대상) ---
@Suppress("unused")
fun calculateNutrientRatio(intakeGrams: Float): Float = intakeGrams / 100f

@Suppress("unused")
fun calculateNutrientValue(per100g: Float, intakeGrams: Float): Float {
    if (intakeGrams <= 0f) return 0f
    return per100g * (intakeGrams / 100f)
}

@Suppress("unused")
fun isValidIntakeAmount(intakeInput: String): Boolean {
    val amount = intakeInput.toFloatOrNull()
    return amount != null && amount > 0f
}

@Suppress("unused")
fun calculateTotalEnergyForMeal(entries: List<MealEntry>): Float {
    return entries.sumOf { it.totalEnergy.toDouble() }.toFloat()
}

@Suppress("unused")
fun calculateTotalCarbsForMeal(entries: List<MealEntry>): Float {
    return entries.sumOf { it.totalCarbs.toDouble() }.toFloat()
}

@Suppress("unused")
fun calculateTotalProteinForMeal(entries: List<MealEntry>): Float {
    return entries.sumOf { it.totalProtein.toDouble() }.toFloat()
}

@Suppress("unused")
fun calculateTotalFatForMeal(entries: List<MealEntry>): Float {
    return entries.sumOf { it.totalFat.toDouble() }.toFloat()
}

fun filterFoodListByName(foodList: List<FoodItem>, query: String): List<FoodItem> {
    if (query.isBlank()) return foodList
    return foodList.filter { it.name.contains(query.trim(), ignoreCase = true) }
}

// 3. Repository 패턴
object MealRepository {
    private const val FILE_NAME = "saved_meals.json"

    private fun getFile(context: Context): File {
        return File(context.filesDir, FILE_NAME)
    }

    @Synchronized
    fun getSavedMeals(context: Context): List<SavedMealRecord> {
        val file = getFile(context)
        if (!file.exists()) return emptyList()

        val list = mutableListOf<SavedMealRecord>()
        try {
            val jsonString = file.readText(Charsets.UTF_8)
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(parseRecord(obj))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list.sortedByDescending { it.timestamp }
    }

    @Synchronized
    fun saveMeal(context: Context, record: SavedMealRecord) {
        val meals = getSavedMeals(context).toMutableList()
        val existingIndex = meals.indexOfFirst { it.id == record.id }
        if (existingIndex >= 0) {
            meals[existingIndex] = record
        } else {
            meals.add(0, record)
        }
        writeMeals(context, meals)
    }

    @Synchronized
    fun deleteMeal(context: Context, recordId: String) {
        val meals = getSavedMeals(context).toMutableList()
        val target = meals.find { it.id == recordId }
        if (target != null) {
            target.photoPath?.let { path ->
                try {
                    val photoFile = File(path)
                    if (photoFile.exists()) {
                        photoFile.delete()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            meals.removeAll { it.id == recordId }
            writeMeals(context, meals)
        }
    }

    private fun writeMeals(context: Context, meals: List<SavedMealRecord>) {
        try {
            val jsonArray = JSONArray()
            for (record in meals) {
                jsonArray.put(serializeRecord(record))
            }
            getFile(context).writeText(jsonArray.toString(2), Charsets.UTF_8)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun serializeRecord(record: SavedMealRecord): JSONObject {
        val obj = JSONObject()
        obj.put("id", record.id)
        obj.put("timestamp", record.timestamp)
        obj.put("dateText", record.dateText)
        obj.put("timeText", record.timeText)
        obj.put("photoPath", record.photoPath ?: JSONObject.NULL)

        val entriesArray = JSONArray()
        for (entry in record.entries) {
            val entryObj = JSONObject()
            entryObj.put("id", entry.id)
            entryObj.put("intakeGrams", entry.intakeGrams)

            val foodObj = JSONObject()
            foodObj.put("name", entry.food.name)
            foodObj.put("weight", entry.food.weight)
            foodObj.put("energy", entry.food.energy)
            foodObj.put("carbs", entry.food.carbs)
            foodObj.put("protein", entry.food.protein)
            foodObj.put("fat", entry.food.fat)
            foodObj.put("sugars", entry.food.sugars)
            foodObj.put("fiber", entry.food.fiber)
            foodObj.put("sodium", entry.food.sodium)

            entryObj.put("food", foodObj)
            entriesArray.put(entryObj)
        }
        obj.put("entries", entriesArray)
        return obj
    }

    private fun parseRecord(obj: JSONObject): SavedMealRecord {
        val id = obj.getString("id")
        val timestamp = obj.getLong("timestamp")
        val dateText = obj.getString("dateText")
        val timeText = obj.getString("timeText")
        val photoPath = if (obj.isNull("photoPath")) null else obj.getString("photoPath")

        val entriesList = mutableListOf<MealEntry>()
        val entriesArray = obj.getJSONArray("entries")
        for (i in 0 until entriesArray.length()) {
            val entryObj = entriesArray.getJSONObject(i)
            val entryId = entryObj.getString("id")
            val intakeGrams = entryObj.getDouble("intakeGrams").toFloat()

            val foodObj = entryObj.getJSONObject("food")
            val food = FoodItem(
                name = foodObj.getString("name"),
                weight = foodObj.getDouble("weight").toFloat(),
                energy = foodObj.getDouble("energy").toFloat(),
                carbs = foodObj.getDouble("carbs").toFloat(),
                protein = foodObj.getDouble("protein").toFloat(),
                fat = foodObj.getDouble("fat").toFloat(),
                sugars = foodObj.getDouble("sugars").toFloat(),
                fiber = foodObj.getDouble("fiber").toFloat(),
                sodium = foodObj.getDouble("sodium").toFloat()
            )
            entriesList.add(MealEntry(id = entryId, food = food, intakeGrams = intakeGrams))
        }

        return SavedMealRecord(
            id = id,
            timestamp = timestamp,
            dateText = dateText,
            timeText = timeText,
            photoPath = photoPath,
            entries = entriesList
        )
    }
}

// 4. ViewModel 패턴
class MealViewModel : ViewModel() {
    var savedMealRecords by mutableStateOf<List<SavedMealRecord>>(emptyList())
        private set

    var selectedSummaryDateText by mutableStateOf<String?>(null)

    fun loadSavedMeals(context: Context) {
        savedMealRecords = MealRepository.getSavedMeals(context)
        if (selectedSummaryDateText == null && savedMealRecords.isNotEmpty()) {
            selectedSummaryDateText = savedMealRecords.first().dateText
        }
    }

    fun setTestRecords(records: List<SavedMealRecord>) {
        savedMealRecords = records
    }

    fun saveMeal(context: Context, record: SavedMealRecord) {
        MealRepository.saveMeal(context, record)
        savedMealRecords = MealRepository.getSavedMeals(context)
        selectedSummaryDateText = record.dateText
    }

    fun deleteMeal(context: Context, recordId: String) {
        MealRepository.deleteMeal(context, recordId)
        savedMealRecords = MealRepository.getSavedMeals(context)
    }

    fun getDailySummaries(): List<DailySummary> {
        val grouped = savedMealRecords.groupBy { it.dateText }
        return grouped.map { (dateText, meals) ->
            DailySummary(
                dateText = dateText,
                mealCount = meals.size,
                totalCalories = meals.sumOf { it.totalEnergy.toDouble() }.toFloat(),
                totalCarbs = meals.sumOf { it.totalCarbs.toDouble() }.toFloat(),
                totalProtein = meals.sumOf { it.totalProtein.toDouble() }.toFloat(),
                totalFat = meals.sumOf { it.totalFat.toDouble() }.toFloat(),
                meals = meals.sortedByDescending { it.timestamp }
            )
        }.sortedByDescending { summary ->
            summary.meals.maxOfOrNull { it.timestamp } ?: 0L
        }
    }

    fun getMealsForSelectedDate(dateText: String): List<SavedMealRecord> {
        return savedMealRecords.filter { it.dateText == dateText }
    }

    fun getMonthlyAnalysis(): MonthlyAnalysis {
        val oneMonthAgoTime = Calendar.getInstance().apply {
            add(Calendar.MONTH, -1)
        }.timeInMillis

        val monthlyMeals = savedMealRecords.filter { it.timestamp >= oneMonthAgoTime }

        val totalCalories = monthlyMeals.sumOf { it.totalEnergy.toDouble() }.toFloat()
        val totalCarbs = monthlyMeals.sumOf { it.totalCarbs.toDouble() }.toFloat()
        val totalProtein = monthlyMeals.sumOf { it.totalProtein.toDouble() }.toFloat()
        val totalFat = monthlyMeals.sumOf { it.totalFat.toDouble() }.toFloat()

        val periods = listOf("아침", "점심", "저녁", "야간")
        val periodList = periods.map { periodName ->
            val mealsInPeriod = monthlyMeals.filter { getTimePeriod(it.timestamp) == periodName }
            TimePeriodAnalysis(
                periodName = periodName,
                mealCount = mealsInPeriod.size,
                totalCalories = mealsInPeriod.sumOf { it.totalEnergy.toDouble() }.toFloat(),
                totalCarbs = mealsInPeriod.sumOf { it.totalCarbs.toDouble() }.toFloat(),
                totalProtein = mealsInPeriod.sumOf { it.totalProtein.toDouble() }.toFloat(),
                totalFat = mealsInPeriod.sumOf { it.totalFat.toDouble() }.toFloat()
            )
        }

        return MonthlyAnalysis(
            totalCalories = totalCalories,
            totalCarbs = totalCarbs,
            totalProtein = totalProtein,
            totalFat = totalFat,
            totalMealCount = monthlyMeals.size,
            periodAnalysisList = periodList,
            mealsInLastMonth = monthlyMeals.sortedByDescending { it.timestamp }
        )
    }
}

// 시간대 구분 로직
fun getTimePeriod(timestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..10 -> "아침"   // 05:00 ~ 10:59
        in 11..16 -> "점심"  // 11:00 ~ 16:59
        in 17..21 -> "저녁"  // 17:00 ~ 21:59
        else -> "야간"      // 22:00 ~ 04:59
    }
}

fun getTimePeriodIcon(periodName: String): String {
    return when (periodName) {
        "아침" -> "🌅"
        "점심" -> "☀️"
        "저녁" -> "🌙"
        "야간" -> "🌃"
        else -> "🍽️"
    }
}

fun getTimePeriodRange(periodName: String): String {
    return when (periodName) {
        "아침" -> "05:00~10:59"
        "점심" -> "11:00~16:59"
        "저녁" -> "17:00~21:59"
        "야간" -> "22:00~04:59"
        else -> ""
    }
}

fun savePhotoToInternalStorage(context: Context, sourceUri: Uri): String? {
    return try {
        if (sourceUri.scheme == "file") {
            val file = File(sourceUri.path ?: "")
            if (file.exists() && file.absolutePath.contains(context.filesDir.absolutePath)) {
                return file.absolutePath
            }
        }
        val fileName = "meal_photo_${UUID.randomUUID()}.jpg"
        val photoFile = File(context.filesDir, fileName)
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(photoFile).use { output ->
                input.copyTo(output)
            }
        }
        photoFile.absolutePath
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MealLogTheme {
                FoodListScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodListScreen() {
    val context = LocalContext.current
    val viewModel = remember { MealViewModel() }

    var selectedTab by remember { mutableIntStateOf(0) } // 0: 식사 작성, 1: 식사 기록, 2: 식사 분석

    var foodList by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }

    // 다이얼로그 상태
    var viewingRecord by remember { mutableStateOf<SavedMealRecord?>(null) }
    var recordToDelete by remember { mutableStateOf<SavedMealRecord?>(null) }

    // 식사 수정 중인 레코드 ID
    var editingRecordId by remember { mutableStateOf<String?>(null) }

    // 식사 날짜 및 시간 상태 (기본값: 현재 날짜/시간)
    val mealCalendar = remember { Calendar.getInstance() }
    var selectedDateText by remember { mutableStateOf(formatDate(mealCalendar)) }
    var selectedTimeText by remember { mutableStateOf(formatTime(mealCalendar)) }

    // 식사 사진 Uri 상태 및 Gallery 런처
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImageUri = uri
        }
    }

    // 현재 작성 중인 한 끼 식사 항목들
    var mealEntries by remember { mutableStateOf<List<MealEntry>>(emptyList()) }
    var selectedFood by remember { mutableStateOf<FoodItem?>(null) }
    var editingMealEntry by remember { mutableStateOf<MealEntry?>(null) }

    // 데이터 로드
    LaunchedEffect(Unit) {
        foodList = loadFoodData(context)
        viewModel.loadSavedMeals(context)
    }

    val filteredFoodList = remember(foodList, searchQuery) {
        filterFoodListByName(foodList, searchQuery)
    }

    fun resetMealForm() {
        mealEntries = emptyList()
        selectedImageUri = null
        editingRecordId = null
        mealCalendar.timeInMillis = System.currentTimeMillis()
        selectedDateText = formatDate(mealCalendar)
        selectedTimeText = formatTime(mealCalendar)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "식품 영양 정보 및 식사 일기",
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Text("📝", fontSize = 18.sp) },
                    label = {
                        Text(
                            text = if (editingRecordId != null) "식사 수정" else "식사 작성",
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        viewModel.loadSavedMeals(context)
                        selectedTab = 1
                    },
                    icon = { Text("📖", fontSize = 18.sp) },
                    label = {
                        Text(
                            text = "식사 기록 (${viewModel.savedMealRecords.size})",
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = {
                        viewModel.loadSavedMeals(context)
                        selectedTab = 2
                    },
                    icon = { Text("📊", fontSize = 18.sp) },
                    label = {
                        Text(
                            text = "식사 분석",
                            fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> {
                    // [Tab 0: 식사 작성 화면]
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        placeholder = { Text("음식 이름 검색...") },
                        leadingIcon = { Text("🔍", fontSize = 16.sp) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium
                    )

                    if (foodList.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                MealSummaryCard(
                                    isEditing = editingRecordId != null,
                                    selectedDateText = selectedDateText,
                                    selectedTimeText = selectedTimeText,
                                    onDateClick = {
                                        showDatePicker(context, mealCalendar) { selectedDateText = it }
                                    },
                                    onTimeClick = {
                                        showTimePicker(context, mealCalendar) { selectedTimeText = it }
                                    },
                                    selectedImageUri = selectedImageUri,
                                    onSelectPhoto = { photoPickerLauncher.launch("image/*") },
                                    onRemovePhoto = { selectedImageUri = null },
                                    mealEntries = mealEntries,
                                    onEditEntry = { entry -> editingMealEntry = entry },
                                    onDeleteEntry = { entry ->
                                        mealEntries = mealEntries.filter { it.id != entry.id }
                                    },
                                    onClearAll = { mealEntries = emptyList() },
                                    onSaveMeal = {
                                        if (mealEntries.isEmpty()) {
                                            Toast.makeText(context, "식사에 하나 이상의 음식을 추가해 주세요.", Toast.LENGTH_SHORT).show()
                                            return@MealSummaryCard
                                        }

                                        val photoPath = selectedImageUri?.let { uri ->
                                            savePhotoToInternalStorage(context, uri)
                                        }

                                        val recordId = editingRecordId ?: UUID.randomUUID().toString()
                                        val record = SavedMealRecord(
                                            id = recordId,
                                            timestamp = mealCalendar.timeInMillis,
                                            dateText = selectedDateText,
                                            timeText = selectedTimeText,
                                            photoPath = photoPath,
                                            entries = mealEntries
                                        )

                                        viewModel.saveMeal(context, record)

                                        Toast.makeText(
                                            context,
                                            if (editingRecordId != null) "식사 기록이 수정되었습니다." else "식사 기록이 저장되었습니다.",
                                            Toast.LENGTH_SHORT
                                        ).show()

                                        resetMealForm()
                                        selectedTab = 1
                                    },
                                    onCancelEdit = {
                                        resetMealForm()
                                        Toast.makeText(context, "수정이 취소되었습니다.", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }

                            item {
                                DataSourceAttributionCard()
                            }

                            if (filteredFoodList.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "'$searchQuery' 검색 결과가 없습니다.",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                items(filteredFoodList) { food ->
                                    FoodItemCard(
                                        food = food,
                                        onClick = { selectedFood = food }
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // [Tab 1: 식사 기록 및 날짜별 요약 화면]
                    val dailySummaries = viewModel.getDailySummaries()
                    val activeDate = viewModel.selectedSummaryDateText ?: formatDate(Calendar.getInstance())
                    val activeSummary = dailySummaries.find { it.dateText == activeDate }
                    val mealsForActiveDate = viewModel.getMealsForSelectedDate(activeDate)

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "📊 날짜별 칼로리 & 끼니 요약",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )

                                        OutlinedButton(
                                            onClick = {
                                                showDatePicker(context, mealCalendar) { pickedDate ->
                                                    viewModel.selectedSummaryDateText = pickedDate
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Text(
                                                text = "📅 날짜 선택",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp)
                                        ) {
                                            Text(
                                                text = activeDate,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))

                                            if (activeSummary != null && activeSummary.mealCount > 0) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column {
                                                        Text(
                                                            text = "총 섭취 끼니 수",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Text(
                                                            text = "총 ${activeSummary.mealCount}끼 섭취",
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }

                                                    Column(horizontalAlignment = Alignment.End) {
                                                        Text(
                                                            text = "하루 총 칼로리",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Text(
                                                            text = "${formatValue(activeSummary.totalCalories)} kcal",
                                                            style = MaterialTheme.typography.headlineSmall,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(8.dp))
                                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                                Spacer(modifier = Modifier.height(6.dp))

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceAround
                                                ) {
                                                    Text(
                                                        text = "탄수화물: ${formatValue(activeSummary.totalCarbs)}g",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = "단백질: ${formatValue(activeSummary.totalProtein)}g",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = "지방: ${formatValue(activeSummary.totalFat)}g",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            } else {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "총 0끼 섭취",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = "0 kcal",
                                                        style = MaterialTheme.typography.headlineSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "선택하신 날짜에는 저장된 식사 기록이 없습니다.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                    }

                                    if (dailySummaries.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = "기록이 저장된 날짜 빠른 선택",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            dailySummaries.take(3).forEach { summary ->
                                                FilterChip(
                                                    selected = summary.dateText == activeDate,
                                                    onClick = { viewModel.selectedSummaryDateText = summary.dateText },
                                                    label = {
                                                        Text(
                                                            text = "${summary.dateText.substringAfter("년 ").substringBefore("일") + "일"} (${summary.mealCount}끼)",
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text(
                                text = "🍽️ $activeDate 식사 목록 (${mealsForActiveDate.size}개)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (mealsForActiveDate.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "선택한 날짜에 기록된 식사가 없습니다.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(mealsForActiveDate, key = { it.id }) { record ->
                                SavedMealRecordCard(
                                    record = record,
                                    onClick = { viewingRecord = record }
                                )
                            }
                        }
                    }
                }
                2 -> {
                    // [Tab 2: 최근 1개월 식사 분석 화면]
                    MealAnalysisScreen(
                        viewModel = viewModel,
                        onMealClick = { viewingRecord = it }
                    )
                }
            }
        }

        // 음식 선택 다이얼로그
        selectedFood?.let { food ->
            FoodDetailDialog(
                food = food,
                initialIntakeGrams = food.weight,
                confirmButtonText = "식사에 추가",
                onDismiss = { selectedFood = null },
                onConfirm = { intakeGrams ->
                    mealEntries = mealEntries + MealEntry(food = food, intakeGrams = intakeGrams)
                    selectedFood = null
                }
            )
        }

        // 식사 항목 수정 다이얼로그 (개별 섭취량)
        editingMealEntry?.let { entry ->
            FoodDetailDialog(
                food = entry.food,
                initialIntakeGrams = entry.intakeGrams,
                confirmButtonText = "수정 완료",
                onDismiss = { editingMealEntry = null },
                onConfirm = { newIntakeGrams ->
                    mealEntries = mealEntries.map {
                        if (it.id == entry.id) it.copy(intakeGrams = newIntakeGrams) else it
                    }
                    editingMealEntry = null
                }
            )
        }

        // 저장된 식사 기록 상세 다이얼로그
        viewingRecord?.let { record ->
            SavedMealDetailDialog(
                record = record,
                onDismiss = { viewingRecord = null },
                onEdit = {
                    editingRecordId = record.id
                    mealCalendar.timeInMillis = record.timestamp
                    selectedDateText = record.dateText
                    selectedTimeText = record.timeText
                    selectedImageUri = record.photoPath?.let { Uri.fromFile(File(it)) }
                    mealEntries = record.entries

                    viewingRecord = null
                    selectedTab = 0
                    Toast.makeText(context, "식사 기록을 편집 모드로 불러왔습니다.", Toast.LENGTH_SHORT).show()
                },
                onDelete = {
                    recordToDelete = record
                }
            )
        }

        // 삭제 확인 AlertDialog
        recordToDelete?.let { record ->
            AlertDialog(
                onDismissRequest = { recordToDelete = null },
                title = { Text("식사 기록 삭제", fontWeight = FontWeight.Bold) },
                text = { Text("정말로 이 식사 기록(${record.dateText} ${record.timeText})을 삭제하시겠습니까?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteMeal(context, record.id)
                            recordToDelete = null
                            viewingRecord = null
                            Toast.makeText(context, "식사 기록이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("삭제", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { recordToDelete = null }) {
                        Text("취소")
                    }
                }
            )
        }
    }
}

// 식사 분석 화면 UI Composable
@Composable
fun MealAnalysisScreen(
    viewModel: MealViewModel,
    onMealClick: (SavedMealRecord) -> Unit
) {
    val analysis = viewModel.getMonthlyAnalysis()

    if (analysis.totalMealCount == 0) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📊", fontSize = 48.sp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "최근 1개월간 저장된 식사 기록이 없습니다.",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "'식사 작성' 탭에서 식사를 등록하시면 시간대별 및 영양소 분석 결과가 이곳에 표시됩니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 최근 1개월 총 영양소 요약 Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "📊 최근 1개월 영양 섭취 분석",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "최근 30일간 총 ${analysis.totalMealCount}회의 식사 기록 분석",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "총 칼로리",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                )
                                Text(
                                    text = "${formatValue(analysis.totalCalories)} kcal",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                NutrientSummaryBox("총 탄수화물", "${formatValue(analysis.totalCarbs)}g")
                                NutrientSummaryBox("총 단백질", "${formatValue(analysis.totalProtein)}g")
                                NutrientSummaryBox("총 지방", "${formatValue(analysis.totalFat)}g")
                            }
                        }
                    }
                }
            }

            // 2. 시간대별 칼로리 섭취 비율 그래프 Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "📈 시간대별 칼로리 섭취 비율 그래프",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "기록된 식사 시간 기준 (아침, 점심, 저녁, 야간)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        analysis.periodAnalysisList.forEach { period ->
                            val ratio = if (analysis.totalCalories > 0f) period.totalCalories / analysis.totalCalories else 0f
                            val percentage = (ratio * 100).toInt()

                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(getTimePeriodIcon(period.periodName), fontSize = 14.sp)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "${period.periodName} (${getTimePeriodRange(period.periodName)})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "${formatValue(period.totalCalories)} kcal ($percentage%)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp)),
                                    color = when (period.periodName) {
                                        "아침" -> MaterialTheme.colorScheme.primary
                                        "점심" -> MaterialTheme.colorScheme.secondary
                                        "저녁" -> MaterialTheme.colorScheme.tertiary
                                        else -> MaterialTheme.colorScheme.outline
                                    },
                                    trackColor = MaterialTheme.colorScheme.surface
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }

            // 3. 시간대별 세부 영양소 섭취 현황
            item {
                Text(
                    text = "🕒 시간대별 세부 영양소 섭취 현황",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            items(analysis.periodAnalysisList) { period ->
                TimePeriodDetailCard(period = period)
            }

            // 4. 최근 1개월 날짜별 식사 시간 및 음식 이름 목록 Header
            item {
                Text(
                    text = "📅 최근 1개월 식사 히스토리 (${analysis.mealsInLastMonth.size}건)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            items(analysis.mealsInLastMonth, key = { it.id }) { record ->
                SavedMealRecordCard(
                    record = record,
                    onClick = { onMealClick(record) }
                )
            }
        }
    }
}

@Composable
fun TimePeriodDetailCard(period: TimePeriodAnalysis) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(getTimePeriodIcon(period.periodName), fontSize = 22.sp)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "${period.periodName} 식사",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${getTimePeriodRange(period.periodName)} · ${period.mealCount}회 섭취",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${formatValue(period.totalCalories)} kcal",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "탄 ${formatValue(period.totalCarbs)}g · 단 ${formatValue(period.totalProtein)}g · 지 ${formatValue(period.totalFat)}g",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SavedMealRecordCard(
    record: SavedMealRecord,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                LocalImagePreview(
                    imagePathOrUri = record.photoPath,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${record.dateText} ${record.timeText}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = record.foodNamesSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "총 ${formatValue(record.totalEnergy)} kcal",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "상세보기 >",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun SavedMealDetailDialog(
    record: SavedMealRecord,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "식사 기록 상세",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${record.dateText}  ${record.timeText}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!record.photoPath.isNullOrEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(8.dp))
                    ) {
                        LocalImagePreview(
                            imagePathOrUri = record.photoPath,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "총 칼로리",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${formatValue(record.totalEnergy)} kcal",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            NutrientSummaryBox("탄수화물", "${formatValue(record.totalCarbs)}g")
                            NutrientSummaryBox("단백질", "${formatValue(record.totalProtein)}g")
                            NutrientSummaryBox("지방", "${formatValue(record.totalFat)}g")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            Text(
                                text = "당류: ${formatValue(record.totalSugars)}g",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                            Text(
                                text = "식이섬유: ${formatValue(record.totalFiber)}g",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                            Text(
                                text = "나트륨: ${formatValue(record.totalSodium)}mg",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                Text(
                    text = "섭취한 음식 목록 (${record.entries.size}개)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    record.entries.forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.food.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "탄 ${formatValue(entry.totalCarbs)}g · 단 ${formatValue(entry.totalProtein)}g · 지 ${formatValue(entry.totalFat)}g",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${formatValue(entry.intakeGrams)}g (${formatValue(entry.totalEnergy)} kcal)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = onEdit) {
                    Text("수정")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기")
            }
        }
    )
}

@Composable
fun MealSummaryCard(
    isEditing: Boolean,
    selectedDateText: String,
    selectedTimeText: String,
    onDateClick: () -> Unit,
    onTimeClick: () -> Unit,
    selectedImageUri: Uri?,
    onSelectPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    mealEntries: List<MealEntry>,
    onEditEntry: (MealEntry) -> Unit,
    onDeleteEntry: (MealEntry) -> Unit,
    onClearAll: () -> Unit,
    onSaveMeal: () -> Unit,
    onCancelEdit: () -> Unit
) {
    val totalEnergy = mealEntries.sumOf { it.totalEnergy.toDouble() }.toFloat()
    val totalCarbs = mealEntries.sumOf { it.totalCarbs.toDouble() }.toFloat()
    val totalProtein = mealEntries.sumOf { it.totalProtein.toDouble() }.toFloat()
    val totalFat = mealEntries.sumOf { it.totalFat.toDouble() }.toFloat()
    val totalSugars = mealEntries.sumOf { it.totalSugars.toDouble() }.toFloat()
    val totalFiber = mealEntries.sumOf { it.totalFiber.toDouble() }.toFloat()
    val totalSodium = mealEntries.sumOf { it.totalSodium.toDouble() }.toFloat()

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isEditing) "✏️ 식사 기록 수정" else "🍽️ 한 끼 식사 기록",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "${mealEntries.size}개 항목",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                if (mealEntries.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "전체 비우기",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    modifier = Modifier.clickable { onDateClick() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📅 $selectedDateText",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    modifier = Modifier.clickable { onTimeClick() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "⏰ $selectedTimeText",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            MealPhotoSection(
                selectedImageUri = selectedImageUri,
                onSelectPhoto = onSelectPhoto,
                onRemovePhoto = onRemovePhoto
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "총 칼로리",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Text(
                        text = "${formatValue(totalEnergy)} kcal",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NutrientSummaryBox(label = "탄수화물", value = "${formatValue(totalCarbs)}g")
                    NutrientSummaryBox(label = "단백질", value = "${formatValue(totalProtein)}g")
                    NutrientSummaryBox(label = "지방", value = "${formatValue(totalFat)}g")
                }
            }

            if (mealEntries.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Text(
                        text = "당류: ${formatValue(totalSugars)}g",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Text(
                        text = "식이섬유: ${formatValue(totalFiber)}g",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Text(
                        text = "나트륨: ${formatValue(totalSodium)}mg",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f))
            Spacer(modifier = Modifier.height(8.dp))

            if (mealEntries.isEmpty()) {
                Text(
                    text = "아래 목록에서 음식을 선택하고 '식사에 추가' 버튼을 누르면 이 곳에 한 끼 식사 영양소가 합산됩니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                Text(
                    text = "추가한 음식 목록",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    mealEntries.forEach { entry ->
                        MealEntryItemRow(
                            entry = entry,
                            onEdit = { onEditEntry(entry) },
                            onDelete = { onDeleteEntry(entry) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isEditing) {
                    OutlinedButton(
                        onClick = onCancelEdit,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("수정 취소")
                    }
                }
                Button(
                    onClick = onSaveMeal,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = if (isEditing) "💾 식사 수정 완료" else "💾 식사 저장",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun MealPhotoSection(
    selectedImageUri: Uri?,
    onSelectPhoto: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    if (selectedImageUri != null) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                LocalImagePreview(
                    imagePathOrUri = selectedImageUri.toString(),
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSelectPhoto,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("📷 사진 변경", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onRemovePhoto,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("🗑️ 사진 삭제", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    } else {
        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectPhoto() },
            colors = CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "📷 식사 사진 등록 (갤러리에서 선택)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun LocalImagePreview(
    imagePathOrUri: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var imageBitmap by remember(imagePathOrUri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(imagePathOrUri) {
        if (!imagePathOrUri.isNullOrEmpty()) {
            try {
                if (imagePathOrUri.startsWith("content://")) {
                    val uri = Uri.parse(imagePathOrUri)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val b = BitmapFactory.decodeStream(input)
                        imageBitmap = b?.asImageBitmap()
                    }
                } else if (imagePathOrUri.startsWith("file://")) {
                    val uri = Uri.parse(imagePathOrUri)
                    val file = File(uri.path ?: "")
                    if (file.exists()) {
                        val b = BitmapFactory.decodeFile(file.absolutePath)
                        imageBitmap = b?.asImageBitmap()
                    }
                } else {
                    val file = File(imagePathOrUri)
                    if (file.exists()) {
                        val b = BitmapFactory.decodeFile(file.absolutePath)
                        imageBitmap = b?.asImageBitmap()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                imageBitmap = null
            }
        } else {
            imageBitmap = null
        }
    }

    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap!!,
            contentDescription = "식사 사진",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = modifier
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Text("📷", fontSize = 28.sp)
            }
        }
    }
}

fun formatDate(calendar: Calendar): String {
    val sdf = SimpleDateFormat("yyyy년 MM월 dd일 (EEE)", Locale.KOREAN)
    return sdf.format(calendar.time)
}

fun formatTime(calendar: Calendar): String {
    val sdf = SimpleDateFormat("a hh:mm", Locale.KOREAN)
    return sdf.format(calendar.time)
}

fun showDatePicker(context: Context, calendar: Calendar, onDateSelected: (String) -> Unit) {
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            calendar.set(Calendar.YEAR, year)
            calendar.set(Calendar.MONTH, month)
            calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)
            onDateSelected(formatDate(calendar))
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    ).show()
}

fun showTimePicker(context: Context, calendar: Calendar, onTimeSelected: (String) -> Unit) {
    TimePickerDialog(
        context,
        { _, hourOfDay, minute ->
            calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
            calendar.set(Calendar.MINUTE, minute)
            onTimeSelected(formatTime(calendar))
        },
        calendar.get(Calendar.HOUR_OF_DAY),
        calendar.get(Calendar.MINUTE),
        false
    ).show()
}

@Composable
fun NutrientSummaryBox(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
fun MealEntryItemRow(
    entry: MealEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = entry.food.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${formatValue(entry.intakeGrams)}g",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "(${formatValue(entry.totalEnergy)} kcal)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(32.dp)
                ) {
                    Text("✏️", fontSize = 13.sp)
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Text(
                        text = "✕",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun DataSourceAttributionCard() {
    val context = LocalContext.current
    val url = "https://various.foodsafetykorea.go.kr/nutrient/general/down/historyList.do"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val intent = Intent(Intent.ACTION_VIEW, url.toUri())
                context.startActivity(intent)
            },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "데이터 출처",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "식품의약품안전처 식품영양성분 데이터베이스",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "웹사이트 방문하기 ↗",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun FoodItemCard(
    food: FoodItem,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = food.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "${formatValue(food.energy)} kcal (100g)",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                NutrientInfo(label = "식품중량", value = "${formatValue(food.weight)}g")
                NutrientInfo(label = "탄수화물", value = "${formatValue(food.carbs)}g")
                NutrientInfo(label = "단백질", value = "${formatValue(food.protein)}g")
                NutrientInfo(label = "지방", value = "${formatValue(food.fat)}g")
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "식사에 추가하기 >",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun FoodDetailDialog(
    food: FoodItem,
    initialIntakeGrams: Float = food.weight,
    confirmButtonText: String = "식사에 추가",
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit
) {
    var intakeInput by remember { mutableStateOf(formatValue(initialIntakeGrams)) }

    val intakeAmount = intakeInput.toFloatOrNull()
    val isValidInput = intakeAmount != null && intakeAmount > 0f
    val ratio = if (intakeAmount != null && intakeAmount > 0f) intakeAmount / 100f else 0f

    val calcEnergy = food.energy * ratio
    val calcCarbs = food.carbs * ratio
    val calcProtein = food.protein * ratio
    val calcFat = food.fat * ratio
    val calcSugars = food.sugars * ratio
    val calcFiber = food.fiber * ratio
    val calcSodium = food.sodium * ratio

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = food.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "100g당 ${formatValue(food.energy)} kcal (기본 1회 제공량: ${formatValue(food.weight)}g)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = intakeInput,
                    onValueChange = { newValue ->
                        if (newValue.isEmpty() || newValue.all { it.isDigit() || it == '.' }) {
                            intakeInput = newValue
                        }
                    },
                    label = { Text("섭취량 입력 (g)") },
                    placeholder = { Text("예: 300") },
                    singleLine = true,
                    isError = !isValidInput && intakeInput.isNotEmpty(),
                    supportingText = {
                        if (!isValidInput) {
                            Text(
                                text = "0보다 큰 올바른 섭취량(g)을 입력해 주세요.",
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(
                                text = "100g당 영양성분 비례 계산 중",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isValidInput)
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        else
                            MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "계산된 칼로리",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (isValidInput) "${formatValue(calcEnergy)} kcal" else "- kcal",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text(
                    text = "섭취량 맞춤 영양성분",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                DetailNutrientRow(
                    label = "탄수화물",
                    value = if (isValidInput) "${formatValue(calcCarbs)} g" else "-"
                )
                DetailNutrientRow(
                    label = "단백질",
                    value = if (isValidInput) "${formatValue(calcProtein)} g" else "-"
                )
                DetailNutrientRow(
                    label = "지방",
                    value = if (isValidInput) "${formatValue(calcFat)} g" else "-"
                )
                DetailNutrientRow(
                    label = "당류",
                    value = if (isValidInput) "${formatValue(calcSugars)} g" else "-"
                )
                DetailNutrientRow(
                    label = "식이섬유",
                    value = if (isValidInput) "${formatValue(calcFiber)} g" else "-"
                )
                DetailNutrientRow(
                    label = "나트륨",
                    value = if (isValidInput) "${formatValue(calcSodium)} mg" else "-"
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    intakeAmount?.let { amount ->
                        if (amount > 0f) {
                            onConfirm(amount)
                        }
                    }
                },
                enabled = isValidInput
            ) {
                Text(confirmButtonText)
            }
        }
    )
}

@Composable
fun DetailNutrientRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun NutrientInfo(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun formatValue(value: Float): String {
    val rounded = kotlin.math.round(value * 100) / 100f
    return if (rounded % 1f == 0f) {
        rounded.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
    }
}

fun loadFoodData(context: Context): List<FoodItem> {
    val foodList = mutableListOf<FoodItem>()
    try {
        context.assets.open("food_data.csv").bufferedReader(Charsets.UTF_8).use { reader ->
            val lines = reader.readLines()
            for (i in 1 until lines.size) {
                val line = lines[i].trim()
                if (line.isEmpty()) continue
                val tokens = line.split(",")
                if (tokens.size >= 9) {
                    foodList.add(
                        FoodItem(
                            name = tokens[0].trim(),
                            weight = tokens[1].trim().toFloatOrNull() ?: 0f,
                            energy = tokens[2].trim().toFloatOrNull() ?: 0f,
                            carbs = tokens[3].trim().toFloatOrNull() ?: 0f,
                            protein = tokens[4].trim().toFloatOrNull() ?: 0f,
                            fat = tokens[5].trim().toFloatOrNull() ?: 0f,
                            sugars = tokens[6].trim().toFloatOrNull() ?: 0f,
                            fiber = tokens[7].trim().toFloatOrNull() ?: 0f,
                            sodium = tokens[8].trim().toFloatOrNull() ?: 0f
                        )
                    )
                }
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return foodList
}

@Preview(showBackground = true)
@Composable
fun FoodListScreenPreview() {
    MealLogTheme {
        FoodListScreen()
    }
}
