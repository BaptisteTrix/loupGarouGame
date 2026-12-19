package com.nuitdeloups.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.random.Random

/** Décor dessiné par l'application : ciel, lune ou soleil levant, forêt, village. */
@Composable
fun Scenery(day: Boolean, hero: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        sky(day)
        if (!day) stars()
        if (hero) {
            val r = minOf(size.width * 0.33f, size.height * 0.17f)
            val moon = Offset(size.width / 2, size.height * 0.07f + r)
            moon(moon, r)
            cliff(moon, r)
            wolf(Offset(moon.x - r * 0.72f, moon.y - r * 0.62f), r * 1.55f, Color(0xFF070914))
        } else if (day) {
            sun(Offset(size.width * 0.5f, size.height * 0.74f), size.width * 0.17f)
        } else {
            moon(Offset(size.width * 0.82f, size.height * 0.13f), size.width * 0.11f)
        }
        forest(if (day) Color(0xFF3B2232) else Color(0xFF12183A), 0.74f, 0.075f, 11)
        village(day)
        forest(if (day) Color(0xFF1E101C) else Color(0xFF070914), 0.93f, 0.055f, 23)
        // Voile pour garder le texte lisible sur les écrans de jeu.
        if (!hero) drawRect(Color(if (day) 0x66140A14 else 0x73050716))
    }
}

private fun DrawScope.sky(day: Boolean) {
    val colors = if (day) listOf(Color(0xFF221B40), Color(0xFF6E3552), Color(0xFFC9664A), Color(0xFFF2AD62))
    else listOf(Color(0xFF04050F), Color(0xFF0D1230), Color(0xFF232A5C), Color(0xFF3A3A6E))
    drawRect(Brush.verticalGradient(colors, endY = size.height * 0.8f))
}

private fun DrawScope.stars() {
    val random = Random(7)
    repeat(130) {
        val at = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height * 0.6f)
        val radius = (0.4f + random.nextFloat() * 1.1f) * density
        drawCircle(Color.White.copy(alpha = 0.25f + random.nextFloat() * 0.65f), radius, at)
    }
}

private fun DrawScope.moon(center: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0x66F6E7B0), Color.Transparent), center, r * 2.1f), r * 2.1f, center)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF8DC), Color(0xFFE9D48F)), center + Offset(-r * 0.3f, -r * 0.3f), r * 1.5f), r, center)
    val crater = Color(0x2E8A7434)
    drawCircle(crater, r * 0.17f, center + Offset(r * 0.42f, -r * 0.34f))
    drawCircle(crater, r * 0.11f, center + Offset(r * 0.55f, r * 0.22f))
    drawCircle(crater, r * 0.22f, center + Offset(-r * 0.45f, r * 0.12f))
    drawCircle(crater, r * 0.08f, center + Offset(-r * 0.05f, -r * 0.62f))
}

private fun DrawScope.sun(center: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0x99FFD58A), Color.Transparent), center, r * 2.6f), r * 2.6f, center)
    drawCircle(Color(0xFFFFE0A3), r, center)
}

private fun DrawScope.cliff(moon: Offset, r: Float) {
    val y = moon.y - r * 0.62f + r * 1.55f * 0.94f
    // Éperon rocheux qui part du bord gauche de l'écran.
    val path = Path().apply {
        moveTo(0f, y - r * 0.12f)
        lineTo(moon.x - r * 1.1f, y + r * 0.04f)
        lineTo(moon.x - r * 0.72f, y - r * 0.02f)
        lineTo(moon.x + r * 0.35f, y - r * 0.02f)
        lineTo(moon.x + r * 0.5f, y + r * 0.08f)
        lineTo(moon.x + r * 0.92f, y + r * 0.14f)
        lineTo(moon.x + r * 0.5f, y + r * 0.22f)
        lineTo(moon.x + r * 0.15f, y + r * 0.2f)
        lineTo(moon.x - r * 0.3f, y + r * 0.34f)
        lineTo(moon.x - r * 0.75f, y + r * 0.32f)
        lineTo(moon.x - r * 1.15f, y + r * 0.5f)
        lineTo(0f, y + r * 0.56f)
        close()
    }
    drawPath(path, Color(0xFF070914))
}

/** Silhouette de loup assis hurlant, décrite dans un carré de 100 unités. */
private val wolfShape = floatArrayOf(
    30f, 95f, 14f, 97f, 3f, 91f, 1f, 83f, 9f, 88f, 20f, 88f, 26f, 84f, 26f, 73f, 31f, 62f, 40f, 54f,
    45f, 46f, 43f, 44f, 49f, 39f, 47f, 36f, 52f, 31f, 51f, 24f, 46f, 11f, 56f, 19f, 61f, 18f,
    68f, 11f, 79f, 1f, 84f, 3f, 81f, 8f, 74f, 15f, 83f, 12f, 82f, 17f, 73f, 22f, 71f, 27f,
    74f, 33f, 70f, 36f, 72f, 43f, 67f, 46f, 68f, 54f, 65f, 62f, 63f, 78f, 63f, 90f, 69f, 93f,
    69f, 95f, 56f, 95f, 56f, 80f, 53f, 70f, 51f, 80f, 46f, 87f, 53f, 92f, 53f, 95f,
)

fun DrawScope.wolf(topLeft: Offset, side: Float, color: Color) {
    val path = Path()
    for (i in wolfShape.indices step 2) {
        val x = topLeft.x + wolfShape[i] / 100f * side
        val y = topLeft.y + wolfShape[i + 1] / 100f * side
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

private fun DrawScope.forest(color: Color, base: Float, height: Float, seed: Int) {
    val random = Random(seed)
    val ground = size.height * base
    var x = -10f
    while (x < size.width + 20f) {
        val h = size.height * height * (0.5f + random.nextFloat() * 0.7f)
        val w = h * 0.55f
        val tree = Path()
        // Trois étages de branches par sapin.
        for (level in 0..2) {
            val top = ground - h + level * h * 0.24f
            val half = w * (0.28f + level * 0.14f)
            tree.moveTo(x, top)
            tree.lineTo(x + half, top + h * 0.46f)
            tree.lineTo(x - half, top + h * 0.46f)
            tree.close()
        }
        drawPath(tree, color)
        x += w * (0.45f + random.nextFloat() * 0.35f)
    }
    drawRect(color, Offset(0f, ground - size.height * height * 0.12f), Size(size.width, size.height - ground + size.height * height * 0.12f))
}

private fun DrawScope.village(day: Boolean) {
    val wall = if (day) Color(0xFF2C1826) else Color(0xFF0B0F27)
    val glass = if (day) Color(0xFF8A5A52) else Color(0xFFFFC552)
    val u = size.width / 100f
    val ground = size.height * 0.815f

    fun house(left: Float, width: Float, height: Float, roof: Float, windows: Int) {
        val x = left * u
        val w = width * u
        val h = height * u
        drawRect(wall, Offset(x, ground - h), Size(w, h + size.height * 0.1f))
        drawPath(Path().apply {
            moveTo(x - u, ground - h)
            lineTo(x + w / 2, ground - h - roof * u)
            lineTo(x + w + u, ground - h)
            close()
        }, wall)
        drawRect(wall, Offset(x + w * 0.72f, ground - h - roof * u * 0.8f), Size(u * 1.6f, roof * u * 0.7f))
        repeat(windows) { i ->
            val wx = x + w * (i + 1) / (windows + 1) - u * 1.1f
            val wy = ground - h * 0.68f
            if (!day) drawCircle(Brush.radialGradient(listOf(Color(0x55FFC552), Color.Transparent), Offset(wx + u * 1.1f, wy + u * 1.4f), u * 5f), u * 5f, Offset(wx + u * 1.1f, wy + u * 1.4f))
            drawRect(glass, Offset(wx, wy), Size(u * 2.2f, u * 2.8f))
            drawRect(wall, Offset(wx + u * 0.95f, wy), Size(u * 0.3f, u * 2.8f))
        }
    }

    house(4f, 13f, 9f, 8f, 1)
    house(20f, 17f, 12f, 10f, 2)
    // Clocher
    house(42f, 9f, 24f, 15f, 1)
    drawRect(wall, Offset(46.3f * u, ground - 44f * u), Size(u * 0.4f, u * 6f))
    drawRect(wall, Offset(44.8f * u, ground - 42.5f * u), Size(u * 3.4f, u * 0.4f))
    house(52f, 15f, 11f, 9f, 2)
    house(70f, 11f, 8f, 9f, 1)
    house(83f, 15f, 12f, 8f, 2)
}
