package com.pro.aifitnesstracker.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.runtime.Composable

private enum class Muscle { Delts, Chest, Abs, Biceps, Forearms, Quads, Shins, UpperBack, LowerBack, Triceps, Glutes, Hamstrings, Calves }

private fun FocusArea.muscles(): Set<Muscle> = when (this) {
    FocusArea.FullBody -> Muscle.entries.toSet()
    FocusArea.Chest -> setOf(Muscle.Chest)
    FocusArea.Back -> setOf(Muscle.UpperBack, Muscle.LowerBack)
    FocusArea.Shoulders -> setOf(Muscle.Delts)
    FocusArea.Arms -> setOf(Muscle.Biceps, Muscle.Triceps, Muscle.Forearms)
    FocusArea.Abs -> setOf(Muscle.Abs)
    FocusArea.Legs -> setOf(Muscle.Quads, Muscle.Glutes, Muscle.Hamstrings)
    FocusArea.Calves -> setOf(Muscle.Calves, Muscle.Shins)
}

/**
 * Front and back body outline with the muscles of [areas] filled in [highlight].
 * "Full Body" only lights everything when it is the exercise's only area.
 */
@Composable
fun MuscleDiagram(
    areas: List<FocusArea>,
    highlight: Color,
    modifier: Modifier = Modifier,
    base: Color = Color(0xFFC9C9CF)
) {
    val specific = areas.filter { it != FocusArea.FullBody }
    val active = (specific.ifEmpty { areas }).flatMap { it.muscles() }.toSet()
    Canvas(modifier = modifier) {
        // Each figure lives in a 100 x 200 box; two figures side by side.
        val unit = minOf(size.width / 220f, size.height / 200f)
        val figureWidth = 100f * unit
        val gap = size.width - figureWidth * 2
        val top = (size.height - 200f * unit) / 2f
        drawFigure(Offset(gap / 3f, top), unit, front = true, active, highlight, base)
        drawFigure(Offset(gap / 3f * 2 + figureWidth, top), unit, front = false, active, highlight, base)
    }
}

private fun DrawScope.drawFigure(
    origin: Offset,
    u: Float,
    front: Boolean,
    active: Set<Muscle>,
    highlight: Color,
    base: Color
) {
    fun color(m: Muscle?) = if (m != null && m in active) highlight else base
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, m: Muscle?) = drawRoundRect(
        color = color(m),
        topLeft = Offset(origin.x + x * u, origin.y + y * u),
        size = Size(w * u, h * u),
        cornerRadius = CornerRadius(r * u)
    )
    fun oval(cx: Float, cy: Float, w: Float, h: Float, m: Muscle?) = drawOval(
        color = color(m),
        topLeft = Offset(origin.x + (cx - w / 2) * u, origin.y + (cy - h / 2) * u),
        size = Size(w * u, h * u)
    )
    fun mirror(block: (side: Int) -> Unit) { block(-1); block(1) }

    // Head and neck
    oval(50f, 12f, 16f, 20f, null)
    rect(45f, 20f, 10f, 9f, 3f, null)
    // Torso background
    rect(34f, 28f, 32f, 56f, 9f, null)
    // Shoulders
    mirror { s -> oval(50f + s * 18f, 34f, 14f, 13f, Muscle.Delts) }
    // Arms
    mirror { s -> rect(50f + s * 22f - 4f, 40f, 8f, 26f, 4f, if (front) Muscle.Biceps else Muscle.Triceps) }
    mirror { s -> rect(50f + s * 24f - 3.5f, 67f, 7f, 26f, 3.5f, Muscle.Forearms) }
    mirror { s -> oval(50f + s * 24.5f, 97f, 7f, 8f, null) }
    if (front) {
        mirror { s -> oval(50f + s * 8f, 40f, 15f, 13f, Muscle.Chest) }
        rect(43f, 49f, 14f, 32f, 4f, Muscle.Abs)
    } else {
        rect(37f, 31f, 26f, 26f, 7f, Muscle.UpperBack)
        rect(42f, 58f, 16f, 22f, 5f, Muscle.LowerBack)
    }
    // Hips
    rect(36f, 80f, 28f, 16f, 7f, null)
    if (!front) mirror { s -> oval(50f + s * 7f, 89f, 14f, 13f, Muscle.Glutes) }
    // Legs
    mirror { s -> rect(50f + s * 7.5f - 6.5f, 95f, 13f, 48f, 6f, if (front) Muscle.Quads else Muscle.Hamstrings) }
    mirror { s -> rect(50f + s * 7.5f - 5f, 145f, 10f, 44f, 5f, if (front) Muscle.Shins else Muscle.Calves) }
    mirror { s -> oval(50f + s * 8.5f, 193f, 11f, 6f, null) }
}
