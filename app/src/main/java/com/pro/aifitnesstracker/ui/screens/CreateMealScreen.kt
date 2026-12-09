package com.pro.aifitnesstracker.ui.screens

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.foodscan.FoodPhotos
import com.pro.aifitnesstracker.data.foodscan.FoodScanApi
import com.pro.aifitnesstracker.data.meal.MealPlanApi
import com.pro.aifitnesstracker.data.meal.MealType
import com.pro.aifitnesstracker.data.meal.NewRecipe
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.util.AppScope
import com.pro.aifitnesstracker.util.rethrowIfCancellation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private val FieldBg = Color(0xFFF4F4F5)
private val FieldBorder = Color(0xFFDCDCE0)
private val PlaceholderColor = Color(0xFF8A8A8F)

/**
 * "Create Your Own Meal" form. Saving creates a recipe in "Your Meals" and plans it
 * on the chosen day/meal type.
 */
@Composable
fun CreateMealScreen(
    initialMealType: MealType,
    initialDate: Calendar,
    onBack: () -> Unit,
    /** Called once the recipe is saved (not yet planned) with the chosen day and meal type. */
    onSaved: (planDate: String, mealType: MealType) -> Unit,
    onScanFood: (MealType, planDate: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mealApi = remember { MealPlanApi() }
    val scanApi = remember { FoodScanApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }

    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var analyzing by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var mealType by remember { mutableStateOf(initialMealType) }
    var planDate by remember { mutableStateOf(initialDate.clone() as Calendar) }
    var prepMinutes by remember { mutableStateOf("0") }
    var servings by remember { mutableStateOf("1") }
    var calories by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var ingredients by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var showErrors by remember { mutableIntStateOf(0) }
    // Values the last scan filled in, so a new photo can replace them (but not user edits).
    var autoName by remember { mutableStateOf<String?>(null) }
    var autoIngredients by remember { mutableStateOf<String?>(null) }
    var analyzeJob by remember { mutableStateOf<Job?>(null) }

    BackHandler(onBack = onBack)
    LightStatusBarEffect()

    fun numberText(value: Double?): String =
        value?.let { if (it % 1.0 == 0.0) it.toInt().toString() else "%.1f".format(Locale.US, it) }.orEmpty()

    val photoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // A new photo replaces the previous scan: stop it so a late answer can't overwrite this one.
        analyzeJob?.cancel()
        // Use the food-scan analyzer to pre-fill nutrition from the photo.
        analyzeJob = scope.launch {
            // Copy and shrink off the main thread (the photo may even have to be downloaded).
            val file = FoodPhotos.copyToScanFolder(context, uri) ?: run {
                Toast.makeText(context, context.getString(R.string.photo_analyze_failed), Toast.LENGTH_SHORT).show()
                return@launch
            }
            photoUri = uri
            analyzing = true
            var upload: File? = null
            try {
                val shrunk = FoodPhotos.prepareUpload(context, file)
                upload = shrunk
                val result = scanApi.analyze(shrunk, clientId)
                // Replace what the previous photo filled in; keep only what the user typed.
                if (name.isBlank() || name == autoName) {
                    name = result.title
                    autoName = result.title
                }
                calories = result.totalKcal.roundToInt().toString()
                protein = numberText(result.macros.proteinG)
                carbs = numberText(result.macros.carbsG)
                fat = numberText(result.macros.fatG)
                val scannedIngredients = result.items.joinToString("\n") { it.name }
                if (ingredients.isBlank() || ingredients == autoIngredients) {
                    ingredients = scannedIngredients
                    autoIngredients = scannedIngredients
                }
                analyzing = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(context, context.getString(R.string.photo_analyze_failed), Toast.LENGTH_SHORT).show()
                analyzing = false
            } finally {
                // The photo itself is shown from the original picker URI; the copies can go.
                val made = upload
                AppScope.io.launch {
                    if (made != null) FoodPhotos.deleteUpload(made, file)
                    file.delete()
                }
            }
        }
    }

    val nameError = showErrors > 0 && name.isBlank()
    val caloriesValue = calories.toDoubleOrNull()
    val caloriesError = showErrors > 0 && (caloriesValue == null || caloriesValue < 0)

    fun save() {
        if (saving) return
        if (name.isBlank() || caloriesValue == null || caloriesValue < 0) {
            showErrors++
            return
        }
        val draft = NewRecipe(
            title = name.trim().take(200),
            description = description.trim().ifBlank { null },
            mealType = mealType,
            prepMinutes = prepMinutes.toIntOrNull()?.coerceIn(0, 1440),
            servings = (servings.toDoubleOrNull() ?: 1.0).coerceIn(0.1, 50.0),
            caloriesKcal = caloriesValue.coerceAtMost(20000.0),
            proteinG = protein.toDoubleOrNull(),
            carbsG = carbs.toDoubleOrNull(),
            fatG = fat.toDoubleOrNull(),
            fiberG = null,
            ingredients = ingredients.lines().map { it.trim() }.filter { it.isNotEmpty() }
        )
        val dateText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(planDate.time)
        scope.launch {
            saving = true
            try {
                // Only save the recipe; the user picks what goes in the plan from the recipe list.
                mealApi.createRecipe(clientId, draft)
                Toast.makeText(context, context.getString(R.string.meal_saved_choose), Toast.LENGTH_SHORT).show()
                onSaved(dateText, mealType)
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                Toast.makeText(
                    context,
                    e.message ?: context.getString(R.string.meal_update_failed),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                saving = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MealScreenGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Spacer(Modifier.height(8.dp))
        Box(Modifier.padding(horizontal = 20.dp)) {
            MealHeader(title = stringResource(R.string.create_your_own_meal), onBack = onBack)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(24.dp))
            UploadPhotoBox(
                photoUri = photoUri,
                analyzing = analyzing,
                onClick = {
                    photoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )

            FormLabel(stringResource(R.string.meal_name_label))
            FormTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = stringResource(R.string.meal_name_hint),
                isError = nameError
            )

            FormLabel(stringResource(R.string.description_optional))
            FormTextField(
                value = description,
                onValueChange = { description = it },
                placeholder = stringResource(R.string.description_hint)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FormLabel(stringResource(R.string.meal_type_label))
                    MealTypeDropdown(selected = mealType, onSelect = { mealType = it })
                }
                Column(Modifier.weight(1f)) {
                    FormLabel(stringResource(R.string.plan_date_label))
                    PlanDateField(date = planDate, onChange = { planDate = it })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FormLabel(stringResource(R.string.prep_time_label))
                    FormTextField(
                        value = prepMinutes,
                        onValueChange = { prepMinutes = it.filter(Char::isDigit).take(4) },
                        placeholder = "0",
                        keyboardType = KeyboardType.Number
                    )
                }
                Column(Modifier.weight(1f)) {
                    FormLabel(stringResource(R.string.servings_label))
                    FormTextField(
                        value = servings,
                        onValueChange = { servings = it.filter { c -> c.isDigit() || c == '.' }.take(4) },
                        placeholder = "1",
                        keyboardType = KeyboardType.Decimal
                    )
                }
            }

            FormLabel(stringResource(R.string.calories_label))
            FormTextField(
                value = calories,
                onValueChange = { calories = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                placeholder = stringResource(R.string.calories_hint),
                keyboardType = KeyboardType.Decimal,
                isError = caloriesError
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    Triple(R.string.protein_g_label, protein) { v: String -> protein = v },
                    Triple(R.string.carbs_g_label, carbs) { v: String -> carbs = v },
                    Triple(R.string.fat_g_label, fat) { v: String -> fat = v }
                ).forEach { (label, value, setter) ->
                    Column(Modifier.weight(1f)) {
                        FormLabel(stringResource(label))
                        FormTextField(
                            value = value,
                            onValueChange = { setter(it.filter { c -> c.isDigit() || c == '.' }.take(6)) },
                            placeholder = "0",
                            keyboardType = KeyboardType.Decimal
                        )
                    }
                }
            }

            FormLabel(stringResource(R.string.ingredients_label))
            FormTextField(
                value = ingredients,
                onValueChange = { ingredients = it },
                placeholder = stringResource(R.string.ingredients_hint),
                singleLine = false,
                minHeight = 96.dp
            )

            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.or_scan_your_food),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(12.dp))
            ScanYourFoodCard(onScan = {
                onScanFood(mealType, SimpleDateFormat("yyyy-MM-dd", Locale.US).format(planDate.time))
            })
            Spacer(Modifier.height(24.dp))
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MealPurple)
                .clickable(enabled = !saving && !analyzing, onClick = ::save),
            contentAlignment = Alignment.Center
        ) {
            if (saving) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            } else {
                Text(
                    text = stringResource(R.string.save_meal),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun UploadPhotoBox(photoUri: Uri?, analyzing: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (photoUri == null) 78.dp else 160.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, MealPurple, shape)
            .clickable(enabled = !analyzing, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (photoUri != null) {
            AsyncImage(
                model = photoUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x55000000)),
                contentAlignment = Alignment.Center
            ) {
                if (analyzing) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.analyzing_photo),
                            fontFamily = SourceSansPro,
                            fontSize = 14.sp,
                            color = Color.White
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.change_photo),
                        fontFamily = SourceSansPro,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painter = painterResource(R.drawable.ic_camera),
                    contentDescription = null,
                    tint = MealPurple,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.upload_photo),
                    fontFamily = SourceSansPro,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = AssessmentTitleColor
                )
            }
        }
    }
}

@Composable
private fun FormLabel(text: String) {
    Spacer(Modifier.height(16.dp))
    Text(
        text = text,
        fontFamily = SourceSansPro,
        fontSize = 13.sp,
        color = AssessmentTitleColor,
        maxLines = 1
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun FieldContainer(
    isError: Boolean = false,
    minHeight: androidx.compose.ui.unit.Dp = 46.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (minHeight > 46.dp) minHeight else 46.dp)
            .clip(shape)
            .background(FieldBg)
            .border(1.dp, if (isError) MealRemoveText else FieldBorder, shape)
            .padding(horizontal = 14.dp),
        contentAlignment = if (minHeight > 46.dp) Alignment.TopStart else Alignment.CenterStart
    ) {
        content()
    }
}

@Composable
private fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
    singleLine: Boolean = true,
    minHeight: androidx.compose.ui.unit.Dp = 46.dp
) {
    val style = TextStyle(fontFamily = SourceSansPro, fontSize = 14.sp, color = AssessmentTitleColor)
    FieldContainer(isError = isError, minHeight = minHeight) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = style,
            cursorBrush = SolidColor(MealPurple),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (singleLine) Modifier else Modifier.fillMaxHeight().padding(vertical = 12.dp)),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(text = placeholder, style = style.copy(color = PlaceholderColor))
                    }
                    inner()
                }
            }
        )
    }
}

@Composable
private fun MealTypeDropdown(selected: MealType, onSelect: (MealType) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FieldContainer(modifier = Modifier.clickable { expanded = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(selected.labelRes()),
                    fontFamily = SourceSansPro,
                    fontSize = 14.sp,
                    color = AssessmentTitleColor,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_back_chevron),
                    contentDescription = null,
                    tint = AssessmentTitleColor,
                    modifier = Modifier
                        .size(14.dp)
                        .rotate(-90f)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color.White
        ) {
            MealType.entries.forEach { type ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(type.labelRes()),
                            fontFamily = SourceSansPro,
                            color = if (type == selected) MealPurple else AssessmentTitleColor
                        )
                    },
                    onClick = {
                        onSelect(type)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun PlanDateField(date: Calendar, onChange: (Calendar) -> Unit) {
    val context = LocalContext.current
    val label = remember(date.timeInMillis) {
        SimpleDateFormat("MM/dd/yyyy", Locale.US).format(date.time)
    }
    FieldContainer(
        modifier = Modifier.clickable {
            DatePickerDialog(
                context,
                { _, year, month, day ->
                    onChange(
                        (date.clone() as Calendar).apply { set(year, month, day) }
                    )
                },
                date.get(Calendar.YEAR),
                date.get(Calendar.MONTH),
                date.get(Calendar.DAY_OF_MONTH)
            ).show()
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                fontFamily = SourceSansPro,
                fontSize = 14.sp,
                color = AssessmentTitleColor,
                modifier = Modifier.weight(1f)
            )
            Icon(
                painter = painterResource(R.drawable.ic_calendar),
                contentDescription = null,
                tint = AssessmentTitleColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ScanYourFoodCard(onScan: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // Grows with its text so the button never touches the card's edge.
            .heightIn(min = 120.dp)
            .shadow(6.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x14000000))
            .clip(shape)
            .background(Color.White)
            .clickable(onClick = onScan)
    ) {
        Image(
            painter = painterResource(R.drawable.scan_food),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 40.dp)
                .size(124.dp)
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp, top = 16.dp, bottom = 16.dp)
                .width(170.dp)
        ) {
            Text(
                text = stringResource(R.string.scan_your_food),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AssessmentTitleColor
            )
            Text(
                text = stringResource(R.string.scan_food_sub),
                fontFamily = SourceSansPro,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(MealPurple)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.scan_now),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.scan_now),
                    fontFamily = SourceSansPro,
                    fontSize = 11.sp,
                    color = Color.White
                )
            }
        }
    }
}
