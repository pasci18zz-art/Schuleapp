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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Winter: Schnee sammelt sich langsam auf Kacheln und Leisten, kleine Eiszapfen hängen darunter,
 * unten im Bild liegen Schneehügel. [LocalSnow] ist die aktuelle Schneehöhe (0 = nichts, 1 = voll),
 * null außerhalb von Winter/Weihnachten.
 */
val LocalSnow = staticCompositionLocalOf<State<Float>?> { null }

/** Läuft in einer Minute von 0 bis 1 (für kleine Animationen: Glitzern, rutschender Schnee). */
val LocalSnowClock = staticCompositionLocalOf<State<Float>?> { null }

object SnowFall {
    /** Wie lange es dauert, bis der Schnee ganz liegt (einmal pro App-Start). */
    const val GROW_MS = 150_000
    internal var reached = 0f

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
 * Die Haube besteht aus vielen weichen, runden Schneeklumpen – wie echter, frisch gefallener Schnee.
 * [corner] = Eckenradius der Fläche, damit der Schnee auf dem geraden Stück liegt und über die Rundung rutscht.
 */
@Composable
fun Modifier.snowCap(corner: Dp = 22.dp, icicles: Boolean = true): Modifier {
    val level = LocalSnow.current ?: return this
    val clock = LocalSnowClock.current
    val dark = LocalSchulColors.current.isDark
    return this.drawWithContent {
        drawContent()
        val l = level.value
        if (l > 0.02f) drawSnowCap(l, clock?.value ?: 0f, corner.toPx(), dark, icicles)
    }
}

/** Weiche Schneefläche aus vereinigten Kreisen: Schatten, Körper mit Verlauf, Lichtkante. */
private fun DrawScope.fluffy(path: Path, top: Float, bottom: Float, dark: Boolean) {
    val dp = density
    translate(top = 1.6f * dp) { drawPath(path, Color(0xFF4A6C9B).copy(alpha = if (dark) 0.38f else 0.20f)) }
    drawPath(
        path,
        Brush.verticalGradient(
            listOf(Color.White, Color(0xFFF6FAFF), Color(0xFFDCE8F6)),
            startY = top,
            endY = bottom,
        ),
        alpha = if (dark) 0.95f else 1f,
    )
}

private fun DrawScope.drawSnowCap(level: Float, t: Float, corner: Float, dark: Boolean, icicles: Boolean) {
    val w = size.width
    val dp = density
    if (w < 40 * dp) return
    val salt = (w / dp).toInt()
    // Höhe wächst mit der Zeit; breite Flächen tragen etwas mehr.
    val maxH = (7f + (w / (420 * dp)).coerceAtMost(1f) * 4f) * dp * level
    val left = corner * 0.18f
    val right = w - corner * 0.18f
    val lumps = ((right - left) / (9 * dp)).toInt().coerceAtLeast(4)
    val cap = Path()
    var top = 0f
    for (i in 0..lumps) {
        val u = i / lumps.toFloat()
        val x = left + (right - left) * u + (noise(i, salt) - 0.5f) * 5 * dp
        // An den Enden flacher (rutscht über die Ecke), dazwischen ungleichmäßig wie echter Schnee.
        val edge = minOf(u, 1f - u)
        val taper = (edge * 7f).coerceIn(0.25f, 1f)
        val hill = 0.75f + 0.25f * sin((u * 2.2f + noise(1, salt)) * PI).toFloat()
        val h = maxH * taper * hill * (0.7f + 0.3f * noise(i, salt + 1))
        val r = (6.5f + 3.5f * noise(i, salt + 2)) * dp * (0.55f + 0.45f * level)
        val cy = r - h // Kreismittelpunkt unter der Oberkante → nur die runde Kuppe ragt heraus.
        cap.addOval(Rect(Offset(x, cy), r))
        top = minOf(top, cy - r)
    }
    // Kleine Schneewülste rutschen über die runden Ecken.
    for ((x, sgn) in listOf(left to -1f, right to 1f)) {
        val r = 4.2f * dp * level
        cap.addOval(Rect(Offset(x + sgn * corner * 0.08f, corner * 0.16f - r * 0.2f), r))
    }
    // Nur oberhalb der Kante zeichnen (sonst läge Schnee auf dem Inhalt).
    clipRect(top = top - 4 * dp, bottom = 2.2f * dp, left = -12 * dp, right = w + 12 * dp) {
        fluffy(cap, top, 2.2f * dp, dark)
    }
    // Glitzern: einzelne Kristalle blitzen kurz auf.
    for (i in 0 until (lumps / 3).coerceAtLeast(2)) {
        val ph = (t * (3 + i % 3) + noise(i, salt + 5)) % 1f
        val a = (1f - abs(ph - 0.5f) * 2f).let { it * it * it }
        if (a < 0.05f) continue
        val x = left + (right - left) * noise(i, salt + 6)
        val y = -maxH * (0.25f + 0.5f * noise(i, salt + 7))
        twinkle(Offset(x, y), (2.6f * a + 0.8f) * dp, Color.White.copy(alpha = a))
    }
    // Ab und zu rutscht ein kleines Schneebröckchen über die Kante und fällt herunter.
    if (level > 0.5f) {
        val ph = (t * 2f + noise(3, salt)) % 1f
        if (ph < 0.22f) {
            val k = ph / 0.22f
            val sideRight = noise(salt, 11) > 0.5f
            val x0 = if (sideRight) w - corner * 0.1f else corner * 0.1f
            val x = x0 + (if (sideRight) 1 else -1) * 6 * dp * k
            val y = corner * 0.15f + 70 * dp * k * k
            for (j in 0 until 3) {
                drawCircle(Color.White.copy(alpha = (1f - k) * 0.95f), (2.2f - j * 0.5f) * dp, Offset(x + (j - 1) * 3 * dp * k, y - j * 4 * dp * k))
            }
        }
    }
    if (!icicles || level < 0.35f) return
    // Eiszapfen unten (passen in den Abstand zwischen den Kacheln): durchscheinend mit Lichtkante und Tropfen.
    val bottom = size.height
    val count = (w / (90 * dp)).toInt().coerceIn(2, 6)
    val grow = ((level - 0.35f) / 0.65f).coerceIn(0f, 1f)
    for (i in 0 until count) {
        val x = corner + (w - 2 * corner) * (i + 0.2f + 0.6f * noise(i, salt + 7)) / count
        val len = (4.5f + 6.5f * noise(i, salt + 8)) * dp * grow
        val half = (1.5f + 1.1f * noise(i, salt + 9)) * dp
        if (len < 1f) continue
        val ice = Path().apply {
            moveTo(x - half, bottom - 0.5f * dp)
            cubicTo(x - half * 0.8f, bottom + len * 0.35f, x - half * 0.15f, bottom + len * 0.8f, x, bottom + len)
            cubicTo(x + half * 0.15f, bottom + len * 0.8f, x + half * 0.8f, bottom + len * 0.35f, x + half, bottom - 0.5f * dp)
            close()
        }
        drawPath(
            ice,
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.9f), Color(0xFFD7ECFF).copy(alpha = 0.75f), Color(0xFFA9D2FF).copy(alpha = 0.3f)),
                startY = bottom,
                endY = bottom + len,
            ),
        )
        drawLine(Color.White.copy(alpha = 0.85f), Offset(x - half * 0.35f, bottom + 0.5f * dp), Offset(x - half * 0.1f, bottom + len * 0.65f), 0.7f * dp, StrokeCap.Round)
        // Tropfen, der sich langsam bildet und fällt.
        val ph = (t * (2 + i % 2) + noise(i, salt + 10)) % 1f
        if (ph > 0.75f) {
            val k = (ph - 0.75f) / 0.25f
            val y = bottom + len + (if (k < 0.5f) 0f else (k - 0.5f) * 2f * 10 * dp)
            drawCircle(Color(0xFFCFE8FF).copy(alpha = if (k < 0.5f) k * 1.6f else (1f - k) * 1.6f), 1.1f * dp, Offset(x, y + 1 * dp))
        }
    }
}

/** Vierstrahliges Funkeln. */
private fun DrawScope.twinkle(c: Offset, r: Float, color: Color) {
    drawLine(color, Offset(c.x - r, c.y), Offset(c.x + r, c.y), r * 0.28f, StrokeCap.Round)
    drawLine(color, Offset(c.x, c.y - r), Offset(c.x, c.y + r), r * 0.28f, StrokeCap.Round)
    drawCircle(color, r * 0.3f, c)
}

private fun abs(f: Float) = if (f < 0) -f else f

/** Raureif in den oberen Ecken und weiche Schneeverwehungen am unteren Bildrand (Hintergrund). */
fun DrawScope.winterGround(level: Float, t: Float, dark: Boolean) {
    val w = size.width
    val h = size.height
    val dp = density
    // Raureif oben links/rechts: zarte Eiskristalle.
    val frost = if (dark) 0.12f else 0.24f
    for ((x, salt) in listOf(0f to 1, w to 2)) {
        val r = w * 0.55f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFE6F2FF).copy(alpha = frost), Color.Transparent), Offset(x, 0f), r), r, Offset(x, 0f))
        for (i in 0 until 7) {
            val ang = noise(i, salt) * PI.toFloat() / 2
            val dist = (24 + 110 * noise(i, salt + 5)) * dp
            val cx = if (x == 0f) dist * cos(ang) else w - dist * cos(ang)
            val cy = dist * sin(ang)
            val rr = (3f + noise(i, salt + 6) * 4f) * dp
            crystal(Offset(cx, cy), rr, 30f * noise(i, salt + 7), Color.White.copy(alpha = frost * 1.8f))
        }
    }
    if (level <= 0.02f) return
    // Verwehungen: viele große, weiche Kreise ergeben runde Schneehügel (hinten bläulicher, vorne weißer).
    for (layer in 0..1) {
        val drift = Path()
        val base = (if (layer == 0) 52f else 34f) * dp * level
        var x = -30 * dp
        var i = 0
        var top = h
        while (x < w + 30 * dp) {
            val r = ((if (layer == 0) 46f else 34f) + 26f * noise(i, 50 + layer)) * dp
            val cy = h - base + r - (10 + 16 * noise(i, 60 + layer)) * dp * level
            drift.addOval(Rect(Offset(x, cy), r))
            top = minOf(top, cy - r)
            x += r * (0.9f + 0.5f * noise(i, 70 + layer))
            i++
        }
        drift.addRect(Rect(0f, h - base * 0.5f, w, h))
        clipRect(top = top - 2 * dp, bottom = h) {
            translate(top = -1.5f * dp) { drawPath(drift, Color(0xFF9FB9DA).copy(alpha = if (dark) 0.35f else 0.35f)) }
            drawPath(
                drift,
                Brush.verticalGradient(
                    if (layer == 0) listOf(Color(0xFFE4EEFA), Color(0xFFCADBF0)) else listOf(Color.White, Color(0xFFE6EFFA)),
                    startY = top,
                    endY = h,
                ),
                alpha = if (dark) 0.62f + 0.2f * layer else 0.9f + 0.1f * layer,
            )
        }
    }
    // Glitzern auf dem Schnee.
    for (i in 0 until 14) {
        val ph = (t * (4 + i % 3) + noise(i, 43)) % 1f
        val a = (1f - abs(ph - 0.5f) * 2f).let { it * it }
        val x = w * noise(i, 41)
        val y = h - (6 + 26 * noise(i, 42)) * dp * level
        twinkle(Offset(x, y), (1.2f + 2.4f * a) * dp, Color.White.copy(alpha = 0.25f + 0.7f * a))
    }
}

/** Zarter Eiskristall für den Raureif. */
private fun DrawScope.crystal(c: Offset, r: Float, angle: Float, color: Color) {
    rotate(angle, c) {
        for (k in 0 until 6) {
            val a = k * PI / 3
            val e = Offset(c.x + (cos(a) * r).toFloat(), c.y + (sin(a) * r).toFloat())
            drawLine(color, c, e, r * 0.12f, StrokeCap.Round)
        }
    }
}

/**
 * Kleine Schneemänner unten links und rechts neben der Leiste (davor gezeichnet, nur wo Platz ist).
 * Sie blinzeln, winken ab und zu und der Schal weht.
 */
fun DrawScope.snowmen(level: Float, t: Float, xmas: Boolean, navTop: Float, bottomY: Float, dark: Boolean) {
    if (level < 0.6f) return
    val w = size.width
    val dp = density
    val navW = 316 * dp
    val margin = (w - navW) / 2f
    val grow = ((level - 0.6f) / 0.4f).coerceIn(0f, 1f)
    val s = dp * (0.6f + 0.4f * grow)
    if (margin >= 36 * dp) {
        snowman(Offset(margin / 2f, bottomY), s * (if (margin > 90 * dp) 1.25f else 1f), t, xmas, false, dark, 0)
    }
    if (margin >= 60 * dp) {
        snowman(Offset(w - margin / 2f, bottomY), s * 0.85f, (t + 0.37f) % 1f, xmas, true, dark, 1)
    }
}

private fun DrawScope.snowman(feet: Offset, s: Float, t: Float, xmas: Boolean, flip: Boolean, dark: Boolean, id: Int) {
    val dir = if (flip) -1f else 1f
    // Bodenschatten.
    drawOval(Color(0xFF4A6C9B).copy(alpha = 0.22f), Offset(feet.x - 16 * s, feet.y - 3 * s), Size(32 * s, 6 * s))
    fun ball(c: Offset, r: Float) {
        drawCircle(Color(0xFF8FA8C8).copy(alpha = if (dark) 0.5f else 0.35f), r, Offset(c.x + 1.2f * s * dir, c.y + 1.2f * s))
        drawCircle(
            Brush.radialGradient(listOf(Color.White, Color(0xFFF1F6FD), Color(0xFFD3E1F2)), Offset(c.x - r * 0.35f * dir, c.y - r * 0.4f), r * 1.5f),
            r,
            c,
        )
    }
    // Leichtes Wippen.
    val bob = sin(t * 2 * PI * 6).toFloat() * 0.6f * s
    val b0 = Offset(feet.x, feet.y - 12 * s)
    val b1 = Offset(feet.x, b0.y - 15 * s + bob * 0.3f)
    val b2 = Offset(feet.x + bob * 0.4f, b1.y - 12 * s + bob)
    // Arme (Stöcke): einer winkt ab und zu.
    val wave = ((t * 3 + id * 0.5f) % 1f).let { if (it < 0.18f) sin(it / 0.18f * PI * 4).toFloat() else 0f }
    val brown = Color(0xFF6B4A2B)
    val armL = Offset(b1.x - 7 * s * dir, b1.y - 1 * s)
    val handL = Offset(armL.x - 11 * s * dir, armL.y - 4 * s)
    drawLine(brown, armL, handL, 1.4f * s, StrokeCap.Round)
    drawLine(brown, Offset(handL.x + 3 * s * dir, handL.y + 1 * s), Offset(handL.x + 1 * s * dir, handL.y - 3 * s), 1f * s, StrokeCap.Round)
    val armR = Offset(b1.x + 7 * s * dir, b1.y - 1 * s)
    val angle = (-35f - 30f * wave) * dir
    val handR = Offset(armR.x + (cos(angle * PI / 180) * 12 * s * dir).toFloat(), armR.y + (sin(angle * PI / 180) * 12 * s).toFloat() * dir)
    drawLine(brown, armR, handR, 1.4f * s, StrokeCap.Round)
    ball(b0, 12 * s)
    ball(b1, 9 * s)
    // Knöpfe.
    for (k in 0..1) drawCircle(Color(0xFF2B2B33), 1.1f * s, Offset(b1.x, b1.y - 3 * s + k * 5 * s))
    ball(b2, 7 * s)
    // Schal mit wehendem Ende.
    val scarf = if (xmas) Color(0xFFD7263D) else Color(0xFF2F7DE1)
    drawRoundRect(scarf, Offset(b2.x - 6.5f * s, b2.y + 4.5f * s), Size(13 * s, 3.2f * s), androidx.compose.ui.geometry.CornerRadius(1.6f * s))
    val flutter = sin(t * 2 * PI * 9 + id).toFloat()
    val tail = Path().apply {
        moveTo(b2.x + 3 * s * dir, b2.y + 6 * s)
        quadraticBezierTo(b2.x + (6 + flutter) * s * dir, b2.y + 10 * s, b2.x + (5 + 2 * flutter) * s * dir, b2.y + 14 * s)
        lineTo(b2.x + (2.5f + 2 * flutter) * s * dir, b2.y + 13.5f * s)
        quadraticBezierTo(b2.x + 3.5f * s * dir, b2.y + 10 * s, b2.x + 0.5f * s * dir, b2.y + 7 * s)
        close()
    }
    drawPath(tail, scarf.copy(red = scarf.red * 0.85f, green = scarf.green * 0.85f, blue = scarf.blue * 0.85f))
    // Gesicht: Augen (blinzeln), Karottennase, Lächeln.
    val blink = ((t * 14 + id * 0.3f) % 1f) < 0.06f
    for (e in listOf(-1, 1)) {
        val eye = Offset(b2.x + e * 2.3f * s + 0.6f * s * dir, b2.y - 1.5f * s)
        if (blink) drawLine(Color(0xFF2B2B33), Offset(eye.x - 0.9f * s, eye.y), Offset(eye.x + 0.9f * s, eye.y), 0.6f * s, StrokeCap.Round)
        else drawCircle(Color(0xFF2B2B33), 0.9f * s, eye)
    }
    val nose = Path().apply {
        moveTo(b2.x + 0.5f * s * dir, b2.y - 0.4f * s)
        lineTo(b2.x + 6 * s * dir, b2.y + 0.6f * s)
        lineTo(b2.x + 0.5f * s * dir, b2.y + 1.4f * s)
        close()
    }
    drawPath(nose, Color(0xFFF08A24))
    for (k in -2..2) {
        val a = k * 0.32f
        drawCircle(Color(0xFF2B2B33), 0.45f * s, Offset(b2.x + sin(a) * 3.4f * s + 0.6f * s * dir, b2.y + 2.4f * s + cos(a) * 0.9f * s))
    }
    // Mütze: Weihnachten rote Zipfelmütze, sonst Zylinder.
    val hatBase = b2.y - 5.5f * s
    if (xmas) {
        val tip = Offset(b2.x - 6 * s * dir + bob, hatBase - 10 * s)
        val hat = Path().apply {
            moveTo(b2.x - 6 * s, hatBase)
            quadraticBezierTo(b2.x - 1 * s * dir, hatBase - 12 * s, tip.x, tip.y)
            quadraticBezierTo(b2.x + 3 * s * dir, hatBase - 6 * s, b2.x + 6 * s, hatBase)
            close()
        }
        drawPath(hat, Color(0xFFD7263D))
        drawRoundRect(Color.White, Offset(b2.x - 7 * s, hatBase - 1.2f * s), Size(14 * s, 3 * s), androidx.compose.ui.geometry.CornerRadius(1.5f * s))
        drawCircle(Color.White, 1.9f * s, tip)
    } else {
        drawRoundRect(Color(0xFF26262E), Offset(b2.x - 7 * s, hatBase - 1 * s), Size(14 * s, 2 * s), androidx.compose.ui.geometry.CornerRadius(1 * s))
        drawRoundRect(Color(0xFF26262E), Offset(b2.x - 4.5f * s, hatBase - 9 * s), Size(9 * s, 8.5f * s), androidx.compose.ui.geometry.CornerRadius(1 * s))
        drawRect(Color(0xFFD7263D), Offset(b2.x - 4.5f * s, hatBase - 3.2f * s), Size(9 * s, 1.6f * s))
    }
    // Ein Schneehäufchen am Fuß.
    drawOval(Color.White.copy(alpha = 0.95f), Offset(feet.x - 15 * s, feet.y - 4 * s), Size(30 * s, 6 * s))
}
