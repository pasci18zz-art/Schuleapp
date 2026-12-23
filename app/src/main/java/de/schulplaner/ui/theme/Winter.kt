package de.schulplaner.ui.theme

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Winter: Schnee sammelt sich langsam auf Kacheln und Leisten,
 * unten liegt eine Schneedecke vor den Inhalten. [LocalSnow] ist die aktuelle Schneehöhe (0 = nichts, 1 = voll),
 * null außerhalb von Winter/Weihnachten.
 */
val LocalSnow = staticCompositionLocalOf<State<Float>?> { null }

/** Läuft in einer Minute von 0 bis 1 (für kleine Bewegungen); steht still, solange etwas darüber offen ist. */
val LocalArtClock = staticCompositionLocalOf<State<Float>?> { null }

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

/** Fertig gezeichnete Schneehaube: Wird nur neu gemalt, wenn Breite oder Schneehöhe sich ändern, sonst bloß als Bild gezeigt. */
private class CapCache {
    var key = 0L
    var image: ImageBitmap? = null
    var up = 0f
    var side = 0f
}

private const val CAP_STEPS = 12

/**
 * Schneehaube oben auf einer Fläche.
 * Der Schnee liegt wie eine weiche Decke auf der Kante: Er folgt den runden Ecken, läuft dort dünn aus
 * und hängt unten in kleinen Wellen etwas über. [corner] = Eckenradius der Fläche.
 */
@Composable
fun Modifier.snowCap(corner: Dp = 24.dp): Modifier {
    val level = LocalSnow.current ?: return this
    val dark = LocalSchulColors.current.isDark
    val cache = remember { CapCache() }
    // Wächst in Stufen und je Kachel etwas versetzt: So wird fast nie und nie überall zugleich neu gezeichnet.
    val shift = remember { cache.hashCode() % 97 / 97f }
    val step = remember(level) { derivedStateOf { if (level.value >= 1f) CAP_STEPS else (level.value * CAP_STEPS + shift - 0.5f).toInt().coerceIn(0, CAP_STEPS) } }
    return this.drawWithContent {
        drawContent()
        if (step.value > 0) drawSnowCap(cache, step.value, corner.toPx(), dark)
    }
}

/** Weiches Rauschen (0..1) entlang einer Strecke, [cell] = Länge einer Welle. */
private fun lump(x: Float, salt: Int, cell: Float): Float {
    val i = kotlin.math.floor(x / cell).toInt()
    val f = x / cell - i
    val s = f * f * (3 - 2 * f)
    return noise(i, salt) * (1 - s) + noise(i + 1, salt) * s
}

private fun Path.smooth(pts: List<Offset>, start: Boolean) {
    if (start) moveTo(pts[0].x, pts[0].y) else lineTo(pts[0].x, pts[0].y)
    for (i in 0 until pts.size - 1) {
        val a = pts[i]
        val b = pts[i + 1]
        quadTo(a.x, a.y, (a.x + b.x) / 2, (a.y + b.y) / 2)
    }
    lineTo(pts.last().x, pts.last().y)
}

private fun capPath(w: Float, dp: Float, level: Float, corner: Float, salt: Int): Path {
    val ang = 1.15f // so weit läuft der Schnee um die Ecke (Bogenmaß)
    val arc = corner * ang
    val mid = (w - 2 * corner).coerceAtLeast(0f)
    val len = 2 * arc + mid
    val n = (len / (5 * dp)).toInt().coerceAtLeast(12)
    val upper = ArrayList<Offset>(n + 1)
    val lower = ArrayList<Offset>(n + 1)
    for (i in 0..n) {
        val s = len * i / n
        val nx: Float
        val ny: Float
        val px: Float
        val py: Float
        if (s < arc) {
            val a = ang - s / corner
            nx = -sin(a); ny = -cos(a)
            px = corner + nx * corner; py = corner + ny * corner
        } else if (s > arc + mid) {
            val a = (s - arc - mid) / corner
            nx = sin(a); ny = -cos(a)
            px = w - corner + nx * corner; py = corner + ny * corner
        } else {
            nx = 0f; ny = -1f
            px = corner + s - arc; py = 0f
        }
        val u = s / dp
        val edge = minOf(s, len - s)
        val taper = sin((edge / (26 * dp)).coerceAtMost(1f) * PI.toFloat() / 2)
        val h = (3.2f + 6.5f * lump(u, salt, 46f) + 2.2f * lump(u, salt + 1, 17f)) * dp * level * taper
        val drip = lump(u, salt + 2, 15f)
        val d = (1.4f + 4.6f * drip * drip * drip + 1.6f * lump(u, salt + 3, 40f)) * dp * level * (edge / (9 * dp)).coerceAtMost(1f)
        upper += Offset(px + nx * h, py + ny * h)
        lower += Offset(px - nx * d, py - ny * d)
    }
    return Path().apply {
        smooth(upper, true)
        smooth(lower.asReversed(), false)
        close()
    }
}

private fun DrawScope.drawSnowCap(cache: CapCache, step: Int, cornerPx: Float, dark: Boolean) {
    val w = size.width
    val dp = density
    if (w < 40 * dp) return
    val corner = minOf(cornerPx, w / 2, size.height / 2)
    val key = ((step * 100_000L + w.toLong()) * 1000 + (corner / dp).toLong()) * 2 + (if (dark) 1 else 0)
    if (cache.key != key || cache.image == null) {
        cache.key = key
        cache.up = 14 * dp
        cache.side = 6 * dp
        cache.image = paintCap(w, dp, step.toFloat() / CAP_STEPS, corner, dark, cache.up, cache.side)
    }
    cache.image?.let { drawImage(it, Offset(-cache.side, -cache.up)) }
}

private fun paintCap(w: Float, dp: Float, level: Float, corner: Float, dark: Boolean, up: Float, side: Float): ImageBitmap {
    val bmp = Bitmap.createBitmap((w + 2 * side).toInt().coerceAtLeast(1), (up + corner * 0.62f + 14 * dp).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val cv = AndroidCanvas(bmp)
    cv.translate(side, up)
    val salt = (w / dp).toInt()
    val cap = capPath(w, dp, level, corner, salt)
    // Weicher Schatten auf der Kachel, dann der Schnee selbst.
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = if (dark) 0x8805070C.toInt() else 0x4D34568C
    p.maskFilter = BlurMaskFilter(2.6f * dp, BlurMaskFilter.Blur.NORMAL)
    cv.save()
    cv.translate(0f, 2.2f * dp)
    cv.drawPath(cap, p)
    cv.restore()
    p.maskFilter = null
    p.color = -1
    p.shader = LinearGradient(
        0f, -10 * dp, 0f, 8 * dp,
        intArrayOf(-1, 0xFFF7FBFF.toInt(), if (dark) 0xFFC3D5EC.toInt() else 0xFFD3E3F6.toInt()), null, Shader.TileMode.CLAMP,
    )
    cv.drawPath(cap, p)
    // Ein paar glitzernde Körnchen.
    p.shader = null
    for (i in 0 until (w / (16 * dp)).toInt()) {
        p.color = if (noise(i, salt + 5) > 0.5f) 0xCCFFFFFF.toInt() else 0x66A9C6EA
        cv.drawCircle(corner + (w - 2 * corner) * noise(i, salt + 6), (3f - 6f * noise(i, salt + 7)) * dp * level, (0.35f + 0.45f * noise(i, salt + 8)) * dp, p)
    }
    return bmp.asImageBitmap()
}

/** Vierstrahliges Funkeln. */
private fun DrawScope.twinkle(c: Offset, r: Float, color: Color) {
    drawLine(color, Offset(c.x - r, c.y), Offset(c.x + r, c.y), r * 0.28f, StrokeCap.Round)
    drawLine(color, Offset(c.x, c.y - r), Offset(c.x, c.y + r), r * 0.28f, StrokeCap.Round)
    drawCircle(color, r * 0.3f, c)
}

private fun abs(f: Float) = if (f < 0) -f else f

/** Raureif in den oberen Ecken: zarte Eiskristalle (Hintergrund, bewegt sich nicht). */
fun DrawScope.frostCrystals(dark: Boolean) {
    val w = size.width
    val dp = density
    val frost = if (dark) 0.12f else 0.24f
    for ((x, salt) in listOf(0f to 1, w to 2)) {
        for (i in 0 until 7) {
            val ang = noise(i, salt) * PI.toFloat() / 2
            val dist = (24 + 110 * noise(i, salt + 5)) * dp
            val cx = if (x == 0f) dist * cos(ang) else w - dist * cos(ang)
            val cy = dist * sin(ang)
            val rr = (3f + noise(i, salt + 6) * 4f) * dp
            crystal(Offset(cx, cy), rr, 30f * noise(i, salt + 7), Color.White.copy(alpha = frost * 1.8f))
        }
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

/** Höhe der Schneedecke über dem unteren Bildrand (ohne Wischleiste). */
private const val GROUND_DP = 150f

/**
 * Schneedecke am unteren Bildrand. Sie liegt VOR den Seiten: Was nach unten scrollt, versinkt dahinter.
 * Einmal gemalt und danach nur noch als Bild gezeigt; fängt keine Berührungen ab.
 */
@Composable
fun SnowGround(modifier: Modifier = Modifier) {
    val level = LocalSnow.current ?: return
    val clock = LocalArtClock.current ?: return
    val dark = LocalSchulColors.current.isDark
    val dp = LocalDensity.current.density
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(modifier.fillMaxWidth().height(GROUND_DP.dp + inset)) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val image by produceState<ImageBitmap?>(null, w, h, dark) {
            value = withContext(Dispatchers.Default) { paintGround(w, h, inset.value * dp, dp, dark) }
        }
        // Wächst langsam aus dem Boden; in kleinen Stufen, damit nicht jedes Bild neu gezeichnet wird.
        val up = remember(level) { derivedStateOf { (level.value * 240).toInt() / 240f } }
        Canvas(Modifier.fillMaxSize()) {
            val l = up.value
            image?.let { if (l > 0.02f) drawImage(it, Offset(0f, (1f - l) * GROUND_DP * 0.72f * dp)) }
        }
        // Glitzern auf dem Schnee.
        Canvas(Modifier.fillMaxSize()) {
            if (up.value < 0.5f) return@Canvas
            val t = clock.value
            val n = (size.width / (38 * dp)).toInt().coerceIn(8, 26)
            for (i in 0 until n) {
                val ph = (t * (4 + i % 3) + noise(i, 43)) % 1f
                val a = (1f - abs(ph - 0.5f) * 2f).let { it * it * it }
                if (a < 0.04f) continue
                val at = Offset(size.width * (i + noise(i, 41)) / n, size.height - inset.toPx() - (4 + 52 * noise(i, 42)) * dp * up.value)
                twinkle(at, (0.8f + 2.8f * a) * dp, (if (dark || i % 3 > 0) Color.White else Color(0xFF8FBDF5)).copy(alpha = a))
            }
        }
    }
}

/** Kammlinie einer Schneewehe (Höhe in dp über der Wischleiste). [e] = 0 in der Mitte, 1 am Rand. */
private fun crest(layer: Int, u: Float, e: Float): Float = when (layer) {
    0 -> 64f + 17f * lump(u, 5, 170f) + 9f * e * e + 4f * lump(u, 6, 60f)
    1 -> 40f + 22f * lump(u, 15, 210f) + 14f * e * e + 4f * lump(u, 16, 52f)
    else -> 14f + 22f * lump(u, 25, 240f) + 3f * lump(u, 26, 44f)
} + 1.1f * lump(u, layer * 9 + 40, 13f)

private fun paintGround(w: Int, h: Int, inset: Float, dp: Float, dark: Boolean): ImageBitmap {
    // Etwas höher als die Fläche: Beim Wachsen wird das Bild nach unten geschoben.
    val bmp = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val cv = AndroidCanvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val base = h - inset
    fun argb(a: Float, rgb: Int) = ((a * 255).toInt().coerceIn(0, 255) shl 24) or (rgb and 0xFFFFFF)

    // Schneedunst: Kacheln verblassen, bevor sie in der Decke verschwinden.
    val fog = if (dark) 0x141C30 else 0xE4EDFB
    p.shader = LinearGradient(0f, base - 132 * dp, 0f, base - 64 * dp, argb(0f, fog), argb(if (dark) 0.8f else 0.88f, fog), Shader.TileMode.CLAMP)
    cv.drawRect(0f, base - 132 * dp, w.toFloat(), h.toFloat(), p)
    p.shader = null

    val tops = if (dark) intArrayOf(0x7488AE, 0x98ACCD, 0xC6D4EA) else intArrayOf(0xE3EDFA, 0xF4F8FE, 0xFFFFFF)
    val lows = if (dark) intArrayOf(0x56698F, 0x6F84A9, 0x93A6C6) else intArrayOf(0xC6D8F0, 0xD6E4F6, 0xE4EDFA)
    val shade = if (dark) 0x050A16 else 0x4A6EA8
    val dent = if (dark) 0x26385F else 0x96B6E2
    for (layer in 0..2) {
        val line = Path()
        var x = -24 * dp
        var top = h.toFloat()
        var first = true
        while (x <= w + 24 * dp) {
            val y = base - crest(layer, x / dp, abs(x / w - 0.5f) * 2f) * dp
            if (first) line.moveTo(x, y) else line.lineTo(x, y)
            first = false
            top = minOf(top, y)
            x += 3 * dp
        }
        val hill = Path(line).apply {
            lineTo(w + 24 * dp, h + 40 * dp)
            lineTo(-24 * dp, h + 40 * dp)
            close()
        }
        // Schatten auf das, was dahinter liegt.
        p.style = Paint.Style.FILL
        p.color = argb(if (dark) 0.5f else 0.24f, shade)
        p.maskFilter = BlurMaskFilter((if (layer == 0) 10f else 7f) * dp, BlurMaskFilter.Blur.NORMAL)
        cv.drawPath(hill, p)
        // Der Schnee, mit fluffig-weicher Kante.
        p.color = -1
        p.maskFilter = BlurMaskFilter(1.1f * dp, BlurMaskFilter.Blur.NORMAL)
        p.shader = LinearGradient(0f, top, 0f, top + 64 * dp, argb(1f, tops[layer]), argb(1f, lows[layer]), Shader.TileMode.CLAMP)
        cv.drawPath(hill, p)
        p.shader = null
        cv.save()
        cv.clipPath(hill)
        // Sanfte Mulden.
        p.maskFilter = null
        for (i in 0..(w / (120 * dp)).toInt()) {
            val r = (44 + 40 * noise(i, layer + 61)) * dp
            cv.save()
            cv.translate((i + noise(i, layer + 60)) * 120 * dp, top + (36 + 22 * noise(i, layer + 62)) * dp)
            cv.scale(1.9f, 0.38f)
            p.shader = RadialGradient(0f, 0f, r, argb(if (dark) 0.26f else 0.24f, dent), argb(0f, dent), Shader.TileMode.CLAMP)
            cv.drawCircle(0f, 0f, r, p)
            cv.restore()
        }
        p.shader = null
        // Licht auf dem Kamm.
        p.style = Paint.Style.STROKE
        p.strokeWidth = 9 * dp
        p.color = argb(if (dark) 0.4f else 0.95f, if (dark) 0xECF4FF else 0xFFFFFF)
        p.maskFilter = BlurMaskFilter(4f * dp, BlurMaskFilter.Blur.NORMAL)
        cv.save()
        cv.translate(0f, 3 * dp)
        cv.drawPath(line, p)
        cv.restore()
        // Feine Körnung.
        p.style = Paint.Style.FILL
        p.maskFilter = null
        for (i in 0 until (w / dp * 0.9f).toInt()) {
            p.color = if (noise(i, layer + 72) > 0.5f) argb(if (dark) 0.2f else 0.75f, 0xFFFFFF) else argb(if (dark) 0.14f else 0.16f, if (dark) 0x1E2D50 else 0x80A4D6)
            cv.drawCircle(w * noise(i, layer + 70), top + 80 * dp * noise(i, layer + 71), (0.35f + 0.5f * noise(i, layer + 73)) * dp, p)
        }
        cv.restore()
    }
    return bmp.asImageBitmap()
}
