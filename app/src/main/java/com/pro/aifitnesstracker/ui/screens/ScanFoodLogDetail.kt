package com.pro.aifitnesstracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.data.ClientIdStore
import com.pro.aifitnesstracker.data.foodscan.FoodScanApi
import com.pro.aifitnesstracker.data.foodscan.FoodScanLogDetail
import com.pro.aifitnesstracker.data.foodscan.FoodScanLogSummary
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro
import com.pro.aifitnesstracker.ui.theme.TextSecondary
import com.pro.aifitnesstracker.util.runCatchingCancellable
import java.util.Locale
import kotlin.math.roundToInt

private val DetailPurple = Color(0xFF635BFF)
private val DetailTile = Color(0xFFF3F1FB)

/**
 * One logged scan: calories, macros and the foods in it. The server can't change a log, so
 * the only action is delete (through [onDelete], which asks first); null hides it.
 */
@Composable
fun FoodScanLogDetailDialog(
    log: FoodScanLogSummary,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val api = remember { FoodScanApi() }
    val clientId = remember { ClientIdStore.getOrCreate(context) }
    var detail by remember(log.id) { mutableStateOf<FoodScanLogDetail?>(null) }
    var failed by remember(log.id) { mutableStateOf(false) }

    LaunchedEffect(log.id) {
        val loaded = runCatchingCancellable { api.getLog(clientId, log.id) }.getOrNull()
        if (loaded == null) failed = true else detail = loaded
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White)
                .padding(22.dp)
        ) {
            Text(
                text = log.title,
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                color = AssessmentTitleColor
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(
                    R.string.food_scan_meta,
                    log.mealTypeLabel.ifBlank { log.mealType.replaceFirstChar { it.titlecase(Locale.US) } },
                    log.localTime
                ),
                fontFamily = SourceSansPro,
                fontSize = 13.sp,
                color = TextSecondary
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.scan_kcal_value, log.totalKcal.roundToInt()),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                color = DetailPurple
            )
            Spacer(Modifier.height(14.dp))

            val d = detail
            when {
                d != null -> Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MacroTile(stringResource(R.string.macro_protein), d.macros.proteinG, Modifier.weight(1f))
                        MacroTile(stringResource(R.string.macro_carbs), d.macros.carbsG, Modifier.weight(1f))
                        MacroTile(stringResource(R.string.macro_fats), d.macros.fatG, Modifier.weight(1f))
                        MacroTile(stringResource(R.string.fiber), d.macros.fiberG, Modifier.weight(1f))
                    }
                    if (d.items.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.scan_log_foods),
                            fontFamily = SourceSansPro,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = AssessmentTitleColor
                        )
                        d.items.forEachIndexed { index, item ->
                            if (index > 0) HorizontalDivider(color = Color(0xFFEDEDF2))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.name,
                                    fontFamily = SourceSansPro,
                                    fontSize = 14.sp,
                                    color = AssessmentTitleColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(
                                        R.string.scan_log_item_amount,
                                        item.grams.roundToInt(),
                                        item.kcal.roundToInt()
                                    ),
                                    fontFamily = SourceSansPro,
                                    fontSize = 13.sp,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.scan_log_cant_edit),
                        fontFamily = SourceSansPro,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = TextSecondary
                    )
                }
                failed -> Text(
                    text = stringResource(R.string.scan_log_detail_failed),
                    fontFamily = SourceSansPro,
                    fontSize = 14.sp,
                    color = TextSecondary
                )
                else -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = DetailPurple)
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onDelete != null) {
                    DetailButton(
                        text = stringResource(R.string.delete),
                        background = Color(0xFFFFE9E9),
                        textColor = Color(0xFFEB5757),
                        onClick = onDelete,
                        modifier = Modifier.weight(1f)
                    )
                }
                DetailButton(
                    text = stringResource(R.string.close),
                    background = DetailPurple,
                    textColor = Color.White,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MacroTile(label: String, grams: Double?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(DetailTile)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            // A dash, not 0 g, when the server has no value.
            text = grams?.let { stringResource(R.string.grams_value, it.roundToInt().toString()) } ?: "–",
            fontFamily = SourceSansPro,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = AssessmentTitleColor
        )
        Text(
            text = label,
            fontFamily = SourceSansPro,
            fontSize = 11.sp,
            color = TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun DetailButton(
    text: String,
    background: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, fontFamily = SourceSansPro, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = textColor)
    }
}
