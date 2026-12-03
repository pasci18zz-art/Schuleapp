package de.schulplaner.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Winter: Schnee sammelt sich langsam auf Kacheln und Leisten, kleine Eiszapfen hängen darunter,
 * unten im Bild liegen Schneehügel. [LocalSnow] ist die aktuelle Schneehöhe (0 = nichts, 1 = voll),
 * null außerhalb von Winter/Weihnachten.
 */
val LocalSnow = staticCompositionLocalOf<State<Float>?> { null }

object SnowFall {
    /** Wie lange es dauert, bis der Schnee ganz liegt (einmal pro App-Start). */
    const val GROW_MS = 150_000
    private var reached = 0f

    @Composable
    fun rememberLevel(active: Boolean): State<Float>? {
        if (!active) return null
        val anim = remember { Animatable(reached) }
        LaunchedEffect(Unit) {
            val left = ((1f - anim.value) * GROW_MS).toInt()
            if (left > 0) {
                anim.animateTo(1f, tween(left, easing = LinearEasing)) { reached = value }
            }
        }
        return anim.asState()
    }
}

fun Season.isWinter() = this == Season.WINTER || this == Season.XMAS

private fun noise(i: Int, salt: Int): Float {
    var x = (i * 374761393 + salt * 668265263)
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFFFF) / 0xFFFFFF.toFloat()
}

/**
 * Schneehaube oben auf einer Fläche (über den oberen Rand hinaus gezeichnet) und kleine Eiszapfen am unteren Rand.
 * [corner] = Eckenradius der Fläche, damit der Schnee auf dem geraden Stück liegt und über die Rundung rutscht.
 */
@Composable
fun Modifier.snowCap(corner: Dp = 22.dp, icicles: Boolean = true): Modifier {
    val level = LocalSnow.current ?: return this
    val dark = LocalSchulColors.current.isDark
    return this.drawWithContent {
        drawContent()
        val l = level.value
        if (l > 0.02f) drawSnowCap(l, corner.toPx(), dark, icicles)
    }
}

private fun DrawScope.drawSnowCap(level: Float, corner: Float, dark: Boolean, icicles: Boolean) {
    val w = size.width
    if (w < 40 * density) return
    val dp = density
    val maxH = (6f + (w / (420 * dp)).coerceAtMost(1f) * 4f) * dp
    val h = maxH * level
    // Eigene Form pro Breite, damit nicht alle Hauben gleich aussehen.
    val salt = (w / dp).toInt()
    val left = corner * 0.28f
    val right = w - corner * 0.28f
    val step = 16 * dp
    val n = ((right - left) / step).toInt().coerceAtLeast(2)
    val pts = (0..n).map { i ->
        val x = left + (right - left) * i / n
        val edge = minOf(i, n - i).toFloat()
        // An den Enden flacher (rutscht über die Ecke), in der Mitte voller.
        val taper = (edge / 2.2f).coerceAtMost(1f)
        val bump = 0.62f + 0.38f * noise(i, salt)
        Offset(x, -h * bump * taper)
    }
    val yEnd = corner * 0.22f
    val p = Path().apply {
        moveTo(left - corner * 0.12f, yEnd)
        lineTo(pts.first().x, pts.first().y)
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val mid = Offset((a.x + b.x) / 2, (a.y + b.y) / 2 - h * 0.18f)
            quadraticBezierTo(a.x + (b.x - a.x) * 0.5f, minOf(a.y, b.y) - h * 0.22f, mid.x, mid.y)
            quadraticBezierTo(mid.x + (b.x - mid.x) * 0.5f, b.y - h * 0.05f, b.x, b.y)
        }
        lineTo(right + corner * 0.12f, yEnd)
        // Unterkante liegt knapp auf dem Rand der Fläche, mit kleinen Wellen.
        val drips = 5
        for (k in drips downTo 1) {
            val x = left + (right - left) * (k - 0.5f) / drips
            quadraticBezierTo(x + step * 0.3f, 2.6f * dp * level, x, 1.2f * dp)
        }
        lineTo(left - corner * 0.12f, yEnd)
        close()
    }
    // Leichter Schatten unter der Haube, dann der Schnee selbst.
    drawPath(p, Color(0xFF5B7FB0).copy(alpha = if (dark) 0.35f else 0.18f))
    translate(top = -0.8f * dp) {
        drawPath(
            p,
            Brush.verticalGradient(
                listOf(Color.White, Color(0xFFF2F7FF), Color(0xFFD9E7F7)),
                startY = -h,
                endY = 3 * dp,
            ),
            alpha = if (dark) 0.93f else 0.98f,
        )
    }
    // Funkeln im Schnee.
    for (i in 0 until (n / 2).coerceAtLeast(1)) {
        val x = left + (right - left) * noise(i, salt + 3)
        val y = -h * (0.3f + 0.5f * noise(i, salt + 4))
        drawCircle(Color(0xFFBFD9FF).copy(alpha = 0.9f), 0.9f * dp, Offset(x, y))
    }
    if (!icicles || level < 0.35f) return
    // Eiszapfen unten (passen in den Abstand zwischen den Kacheln).
    val bottom = size.height
    val count = (w / (90 * dp)).toInt().coerceIn(2, 6)
    val grow = ((level - 0.35f) / 0.65f).coerceIn(0f, 1f)
    for (i in 0 until count) {
        val x = corner + (w - 2 * corner) * (i + 0.2f + 0.6f * noise(i, salt + 7)) / count
        val len = (4f + 6f * noise(i, salt + 8)) * dp * grow
        val half = (1.6f + 1.2f * noise(i, salt + 9)) * dp
        if (len < 1f) continue
        val ice = Path().apply {
            moveTo(x - half, bottom - 0.5f * dp)
            quadraticBezierTo(x - half * 0.4f, bottom + len * 0.6f, x, bottom + len)
            quadraticBezierTo(x + half * 0.4f, bottom + len * 0.6f, x + half, bottom - 0.5f * dp)
            close()
        }
        drawPath(
            ice,
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.95f), Color(0xFFCFE6FF).copy(alpha = 0.85f), Color(0xFFA9D2FF).copy(alpha = 0.35f)),
                startY = bottom,
                endY = bottom + len,
            ),
        )
        drawCircle(Color.White.copy(alpha = 0.8f * grow), 0.9f * dp, Offset(x, bottom + len - 0.8f * dp))
    }
}

/** Schneehügel am unteren Bildrand und Raureif in den oberen Ecken (Hintergrund). */
fun DrawScope.winterGround(level: Float, t: Float, dark: Boolean) {
    val w = size.width
    val h = size.height
    val dp = density
    // Raureif oben links/rechts.
    val frost = if (dark) 0.10f else 0.22f
    for ((x, salt) in listOf(0f to 1, w to 2)) {
        val r = w * 0.55f
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFE6F2FF).copy(alpha = frost), Color.Transparent), Offset(x, 0f), r),
            r,
            Offset(x, 0f),
        )
        for (i in 0 until 9) {
            val ang = noise(i, salt) * PI.toFloat() / 2
            val dist = (20 + 120 * noise(i, salt + 5)) * dp
            val cx = if (x == 0f) dist * kotlin.math.cos(ang) else w - dist * kotlin.math.cos(ang)
            val cy = dist * kotlin.math.sin(ang)
            drawCircle(Color.White.copy(alpha = frost * 1.6f), (0.8f + noise(i, salt + 6) * 1.4f) * dp, Offset(cx, cy))
        }
    }
    if (level <= 0.02f) return
    // Zwei Hügelketten, die langsam wachsen.
    for (layer in 0..1) {
        val base = (if (layer == 0) 46f else 30f) * dp * level
        val amp = (if (layer == 0) 14f else 10f) * dp * level
        val shift = if (layer == 0) 0.13f else 0.61f
        val hills = Path().apply {
            moveTo(0f, h)
            var x = 0f
            val stepX = 6 * dp
            while (x <= w + stepX) {
                val u = x / w
                val y = h - base - amp * (sin((u * 2.3f + shift) * 2 * PI).toFloat() * 0.6f + sin((u * 5.1f + shift * 3) * 2 * PI).toFloat() * 0.4f)
                lineTo(x, y)
                x += stepX
            }
            lineTo(w, h)
            close()
        }
        val top = h - base - amp
        drawPath(
            hills,
            Brush.verticalGradient(
                if (layer == 0) listOf(Color(0xFFDCE9F8), Color(0xFFF4F8FF)) else listOf(Color.White, Color(0xFFEAF2FC)),
                startY = top,
                endY = h,
            ),
            alpha = if (dark) 0.55f + 0.2f * layer else 0.85f + 0.1f * layer,
        )
    }
    // Ein paar glitzernde Punkte auf den Hügeln.
    for (i in 0 until 12) {
        val x = w * noise(i, 41)
        val y = h - (6 + 22 * noise(i, 42)) * dp * level
        val tw = (sin((t * 6 + noise(i, 43)) * 2 * PI).toFloat() + 1f) / 2f
        drawCircle(Color.White.copy(alpha = 0.3f + 0.6f * tw), (0.8f + tw) * dp, Offset(x, y))
    }
}
