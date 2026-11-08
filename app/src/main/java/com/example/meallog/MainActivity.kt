package com.example.meallog

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.meallog.ui.theme.MealLogTheme
import androidx.core.net.toUri
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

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
    val ratio: Float get() = intakeGrams / 100f
    val totalEnergy: Float get() = food.energy * ratio
    val totalCarbs: Float get() = food.carbs * ratio
    val totalProtein: Float get() = food.protein * ratio
    val totalFat: Float get() = food.fat * ratio
    val totalSugars: Float get() = food.sugars * ratio
    val totalFiber: Float get() = food.fiber * ratio
    val totalSodium: Float get() = food.sodium * ratio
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
    var foodList by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }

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

    // 한 끼 식사 목록 및 선택/수정 상태
    var mealEntries by remember { mutableStateOf<List<MealEntry>>(emptyList()) }
    var selectedFood by remember { mutableStateOf<FoodItem?>(null) }
    var editingMealEntry by remember { mutableStateOf<MealEntry?>(null) }

    LaunchedEffect(Unit) {
        foodList = loadFoodData(context)
    }

    val filteredFoodList = remember(foodList, searchQuery) {
        if (searchQuery.isBlank()) {
            foodList
        } else {
            foodList.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("식품 영양 정보 리스트") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            )
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 검색 창
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("음식 이름 검색...") },
                leadingIcon = {
                    Text(
                        text = "🔍",
                        fontSize = 16.sp
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Text(
                                text = "✕",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                    // 1. 한 끼 식사 정보 (날짜/시간, 사진, 영양소 합계) 카드
                    item {
                        MealSummaryCard(
                            selectedDateText = selectedDateText,
                            selectedTimeText = selectedTimeText,
                            onDateClick = {
                                showDatePicker(context, mealCalendar) { selectedDateText = it }
                            },
                            onTimeClick = {
                                showTimePicker(context, mealCalendar) { selectedTimeText = it }
                            },
                            selectedImageUri = selectedImageUri,
                            onSelectPhoto = {
                                photoPickerLauncher.launch("image/*")
                            },
                            onRemovePhoto = {
                                selectedImageUri = null
                            },
                            mealEntries = mealEntries,
                            onEditEntry = { entry -> editingMealEntry = entry },
                            onDeleteEntry = { entry ->
                                mealEntries = mealEntries.filter { it.id != entry.id }
                            },
                            onClearAll = { mealEntries = emptyList() }
                        )
                    }

                    // 2. 데이터 출처 카드
                    item {
                        DataSourceAttributionCard()
                    }

                    // 3. 검색된 음식 목록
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

        // 음식 선택 다이얼로그 (식사에 추가)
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

        // 식사 항목 수정 다이얼로그 (섭취량 수정)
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
    }
}

@Composable
fun MealSummaryCard(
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
    onClearAll: () -> Unit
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
            // Header: Title & Clear All
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "🍽️ 한 끼 식사 기록",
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
                            text = "전체 삭제",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 식사 날짜 & 시간 선택 영역
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    modifier = Modifier
                        .clickable { onDateClick() }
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
                    modifier = Modifier
                        .clickable { onTimeClick() }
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

            // 식사 사진 등록/미리보기 섹션
            MealPhotoSection(
                selectedImageUri = selectedImageUri,
                onSelectPhoto = onSelectPhoto,
                onRemovePhoto = onRemovePhoto
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 총 칼로리 / 주요 영양성분 요약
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
        }
    }
}

@Composable
fun MealPhotoSection(
    selectedImageUri: Uri?,
    onSelectPhoto: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    val context = LocalContext.current
    var imageBitmap by remember(selectedImageUri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(selectedImageUri) {
        if (selectedImageUri != null) {
            try {
                context.contentResolver.openInputStream(selectedImageUri)?.use { inputStream ->
                    val bitmap = BitmapFactory.decodeStream(inputStream)
                    imageBitmap = bitmap?.asImageBitmap()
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
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Image(
                        bitmap = imageBitmap!!,
                        contentDescription = "식사 사진 미리보기",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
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
                // 섭취량 입력 필드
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

                // 계산된 총 칼로리 표시 Card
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


