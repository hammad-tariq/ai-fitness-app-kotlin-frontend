package com.pro.aifitnesstracker.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pro.aifitnesstracker.R
import com.pro.aifitnesstracker.ui.theme.AssessmentTitleColor
import com.pro.aifitnesstracker.ui.theme.SourceSansPro

/** Time window a progress chart can show. */
enum class ChartRange(@StringRes val labelRes: Int, val days: Int) {
    Week(R.string.week, 7),
    Month(R.string.month, 30),
    Year(R.string.year, 365)
}

/** The "Week ▾" pill: tapping it opens a menu to pick another [ChartRange]. */
@Composable
fun RangeDropdownPill(
    selected: ChartRange,
    onSelect: (ChartRange) -> Unit,
    background: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    options: List<ChartRange> = ChartRange.entries
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(background)
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(selected.labelRes),
                fontFamily = SourceSansPro,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = contentColor
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                painter = painterResource(R.drawable.ic_dropdown),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(10.dp)
                    .rotate(if (expanded) 180f else 0f)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color.White
        ) {
            options.forEach { range ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(range.labelRes),
                            fontFamily = SourceSansPro,
                            fontWeight = if (range == selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp,
                            color = AssessmentTitleColor
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(range)
                    }
                )
            }
        }
    }
}
