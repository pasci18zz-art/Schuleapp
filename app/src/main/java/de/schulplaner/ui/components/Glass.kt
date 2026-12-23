package de.schulplaner.ui.components

import de.schulplaner.ui.theme.LocalArtClock
import de.schulplaner.ui.theme.frostCrystals
import de.schulplaner.ui.theme.isWinter
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.flow.collectLatest
import de.schulplaner.ui.theme.snowCap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import de.schulplaner.ui.theme.fairyLights
import de.schulplaner.ui.theme.seasonParticles
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.schulplaner.ui.theme.LocalSchulColors
import de.schulplaner.ui.theme.SchulColors
import de.schulplaner.ui.theme.T

val colors: SchulColors
    @Composable get() = LocalSchulColors.current

fun subjectColor(argb: Long?): Color = if (argb == null) Color(0xFF7C8A9E) else Color(argb)

/** Ansichtsmodus: true = auf diesem Gerät nur anschauen, nichts ändern. */
val LocalReadOnly = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Der weiche Farbhintergrund als winziges Bild (wenige Pixel, hochskaliert = automatisch weich).
 * Seite und Glas-Kacheln zeichnen dasselbe Bild; ein echter Weichzeichner je Kachel war auf dem Tablet zu langsam.
 */
class Backdrop {
    var image by mutableStateOf<ImageBitmap?>(null)
    var size by mutableStateOf(androidx.compose.ui.geometry.Size.Zero)
}

val LocalBackdrop = androidx.compose.runtime.staticCompositionLocalOf<Backdrop?> { null }

private const val BACK_W = 40

/** Berechnet die treibenden Farbflächen (und Raureif oben) für eine Fläche von [w] × [h]. [a], [b] = 0..1. */
private fun paintBackdrop(c: SchulColors, w: Float, h: Float, a: Float, b: Float, frost: Boolean): ImageBitmap {
    val iw = BACK_W
    val ih = (BACK_W * h / w).toInt().coerceIn(8, 160)
    // Größe nach der kürzeren Seite: Auf dem Tablet überlappen sich die Flächen sonst völlig.
    val u = minOf(w, h * 0.72f)
    // Im hellen Design zarter, damit sich die Farben nicht zu Grau mischen.
    val soft = if (c.isDark) 0.95f else 0.72f
    class Orb(val color: Color, val strength: Float, val x: Float, val y: Float, val r: Float)
    val orbs = buildList {
        add(Orb(c.orb1, c.orb1.alpha * soft, w * (0.05f + 0.30f * a), h * (0.03f + 0.08f * b), u * 1.05f))
        add(Orb(c.orb2, c.orb2.alpha * soft, w * (1.0f - 0.22f * b), h * (0.40f + 0.14f * a), u * 0.95f))
        add(Orb(c.orb3, c.orb3.alpha * soft, w * (0.08f + 0.28f * b), h * (0.95f - 0.1f * a), u * 1.0f))
        if (frost) {
            val f = Color(0xFFE6F2FF)
            val s = if (c.isDark) 0.12f else 0.24f
            add(Orb(f, s, 0f, 0f, w * 0.55f))
            add(Orb(f, s, w, 0f, w * 0.55f))
        }
    }
    val px = IntArray(iw * ih)
    for (y in 0 until ih) {
        val py = (y + 0.5f) / ih * h
        for (x in 0 until iw) {
            val qx = (x + 0.5f) / iw * w
            var r = c.bg.red
            var g = c.bg.green
            var bl = c.bg.blue
            for (o in orbs) {
                val dx = qx - o.x
                val dy = py - o.y
                val d = kotlin.math.sqrt(dx * dx + dy * dy) / o.r
                if (d >= 1f) continue
                val k = o.strength * (1f - d)
                r += (o.color.red - r) * k
                g += (o.color.green - g) * k
                bl += (o.color.blue - bl) * k
            }
            px[y * iw + x] = (0xFF shl 24) or ((r * 255 + 0.5f).toInt() shl 16) or ((g * 255 + 0.5f).toInt() shl 8) or (bl * 255 + 0.5f).toInt()
        }
    }
    return android.graphics.Bitmap.createBitmap(px, iw, ih, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Zeichnet das Hintergrundbild so, dass [at] (Lage dieser Fläche in der App) zum großen Bild passt. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBackdrop(b: Backdrop, at: Offset = Offset.Zero) {
    val img = b.image ?: return
    withTransform({
        translate(-at.x, -at.y)
        scale(b.size.width / img.width, b.size.height / img.height, Offset.Zero)
    }) { drawImage(img, filterQuality = FilterQuality.Low) }
}

/** Startseite: Langes Drücken auf eine Kachel öffnet "Startseite anpassen" (nur dort gesetzt). */
val LocalTileEdit = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Lebendiger Hintergrund mit treibenden Farbflächen; Kacheln darüber zeigen ihn matt durch.
 * [still] = etwas liegt darüber (Fenster, Rückblick): Dann ruhen alle Bewegungen und kosten nichts.
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier, still: () -> Boolean = { false }, content: @Composable BoxScope.() -> Unit) {
    val c = colors
    val season = de.schulplaner.ui.theme.LocalSeason.current
    val winter = season.isWinter()
    val t = rememberInfiniteTransition(label = "bg")
    val drift = t.animateFloat(0f, 1f, infiniteRepeatable(tween(40000, easing = LinearEasing), RepeatMode.Restart), label = "drift")
    // Eine Minute pro Durchlauf: Blätter, Schnee, Blüten, Funkeln (nur, wenn ein Thema gewählt ist).
    val minute = t.animateFloat(0f, 1f, infiniteRepeatable(tween(60000, easing = LinearEasing), RepeatMode.Restart), label = "season")
    val isStill by androidx.compose.runtime.rememberUpdatedState(still)
    // Nur so oft neu zeichnen, wie man es sieht: Teilchen 60-mal, Lichter und Punkte 20-mal pro Sekunde.
    @Composable
    fun calm(clock: androidx.compose.runtime.State<Float>, steps: Int) = remember(clock) {
        var last = 0f
        androidx.compose.runtime.derivedStateOf {
            if (!isStill()) last = (clock.value * steps).toInt() / steps.toFloat()
            last
        }
    }
    val slowDrift = calm(drift, 800)
    val particles = calm(minute, 3600)
    val lights = calm(minute, 1200)
    val topInset = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // Winter: Schnee sammelt sich langsam auf Kacheln, Leisten und unten im Bild.
    val snow = de.schulplaner.ui.theme.SnowFall.rememberLevel(winter)
    val back = remember { Backdrop() }
    LaunchedEffect(c, winter) {
        androidx.compose.runtime.snapshotFlow { back.size }.collectLatest { s ->
            if (s.width < 1f || s.height < 1f) return@collectLatest
            var first = true // neue Farben auch dann, wenn gerade ein Fenster offen ist
            while (true) {
                // Die Farbflächen treiben so langsam, dass vier neue Bilder pro Sekunde reichen.
                val ms = withFrameMillis { it }
                fun wave(period: Int): Float = (ms % (2 * period)).let { if (it < period) it else 2 * period - it } / period.toFloat()
                if (first || !isStill()) {
                    first = false
                    back.image = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        paintBackdrop(c, s.width, s.height, wave(23000), wave(31000), winter)
                    }
                }
                kotlinx.coroutines.delay(250)
            }
        }
    }
    Box(modifier.fillMaxSize().background(c.bg).onSizeChanged { back.size = androidx.compose.ui.geometry.Size(it.width.toFloat(), it.height.toFloat()) }) {
        // Jede Schicht für sich: Bewegt sich nur der Schnee, bleibt der Rest, wie er ist.
        Box(
            Modifier.fillMaxSize().graphicsLayer().drawBehind {
                drawBackdrop(back)
                if (winter) frostCrystals(c.isDark)
            },
        )
        Box(
            Modifier.fillMaxSize().graphicsLayer().drawBehind {
                // Große, zarte Lichtkreise, die langsam nach oben schweben (ganze Umläufe → kein Sprung).
                val dv = slowDrift.value
                for (i in 0 until 7) {
                    val x = size.width * ((0.13f + i * 0.382f) % 1f)
                    val p = (dv * (1 + i % 2) + i * 0.618f) % 1f
                    val y = size.height * (1.12f - p * 1.24f)
                    val r = (12f + (i * 5 % 7) * 5f) * density
                    // Hell: weiße Lichtpunkte (farbige wirken dort wie graue Flecken).
                    val glow = if (c.isDark) (if (i % 2 == 0) c.heroStart else c.heroEnd).copy(alpha = 0.09f) else Color.White.copy(alpha = 0.22f)
                    drawCircle(glow, r, Offset(x, y))
                }
            },
        )
        if (season == de.schulplaner.ui.theme.Season.XMAS) {
            Box(Modifier.fillMaxSize().graphicsLayer().drawBehind { fairyLights(lights.value, topInset.toPx() + 2.dp.toPx()) })
        }
        if (season != de.schulplaner.ui.theme.Season.STANDARD) {
            Box(Modifier.fillMaxSize().graphicsLayer().drawBehind { seasonParticles(season, particles.value, c.isDark, front = false) })
        }
        androidx.compose.runtime.CompositionLocalProvider(
            LocalBackdrop provides back,
            de.schulplaner.ui.theme.LocalSnow provides snow,
            LocalArtClock provides (if (snow != null) lights else null),
        ) {
            Box(Modifier.fillMaxSize(), content = content)
        }
        // Ein paar größere Teilchen schweben auch vor den Inhalten (fangen keine Berührungen ab).
        if (season != de.schulplaner.ui.theme.Season.STANDARD) {
            Box(Modifier.fillMaxSize().graphicsLayer().drawBehind { seasonParticles(season, particles.value, c.isDark, front = true) })
        }
    }
}

/** Mattes Glas: der weiche Hintergrund an dieser Stelle mit leichter Tönung (in Fenstern: nur die Tönung). */
@Composable
fun Modifier.frosted(tint: Color = colors.card): Modifier {
    val back = LocalBackdrop.current ?: return this.background(tint)
    val c = colors
    val at = remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned {
            // Beim Scrollen reichen grobe Schritte: Der Hintergrund ist so weich, dass man sie nicht sieht.
            val p = it.positionInRoot()
            if ((p - at.value).getDistanceSquared() > 64f) at.value = p
        }
        .drawBehind {
            drawRect(c.bg)
            // Nur der eigene Ausschnitt; die Rundung schneidet das clip davor.
            clipRect { drawBackdrop(back, at.value) }
            drawRect(tint)
        }
        // Inhalt in eigener Ebene: Er wird nicht neu gezeichnet, wenn sich nur der Hintergrund bewegt.
        .graphicsLayer()
}

/** Gibt beim Drücken leicht nach (wie bei Samsung). */
@Composable
fun Modifier.pressable(onClick: (() -> Unit)?, onLongClick: (() -> Unit)? = null, role: Role = Role.Button): Modifier {
    if (onClick == null && onLongClick == null) return this
    val click = onClick ?: {}
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "press")
    return this
        .scale(scale)
        .then(
            if (onLongClick != null) {
                Modifier.combinedClickableCompat(source, click, onLongClick)
            } else {
                Modifier.clickable(interactionSource = source, indication = null, role = role, onClick = click)
            },
        )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(source: MutableInteractionSource, onClick: () -> Unit, onLongClick: () -> Unit) =
    this.then(
        Modifier.combinedClickable(interactionSource = source, indication = null, onClick = onClick, onLongClick = onLongClick),
    )

/** Kachel aus mattem Glas: leicht durchsichtig, damit der Hintergrund durchschimmert. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    /** Höhe weich ändern. Innen statt über [modifier], sonst werden Schatten und Schnee abgeschnitten. */
    animateSize: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = colors
    val tileEdit = LocalTileEdit.current
    Column(
        modifier
            .pressable(onClick, onLongClick ?: tileEdit)
            .snowCap()
            .shadow(if (c.isDark) 0.dp else 7.dp, shape, ambientColor = c.cardShadow, spotColor = c.cardShadow)
            .clip(shape)
            .frosted()
            .background(Brush.verticalGradient(listOf(c.glassShine, Color.Transparent), endY = 260f))
            .border(1.dp, c.cardBorder, shape)
            .then(if (animateSize) Modifier.animateContentSize() else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Große Überschrift oben auf jeder Seite (One-UI-Stil). */
@Composable
fun ScreenHeader(
    title: String,
    overline: String? = null,
    chip: String? = null,
    modifier: Modifier = Modifier,
    /** Abstand nach oben; auf Unterseiten steht schon der Zurück-Knopf darüber. */
    top: Dp = 28.dp,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = colors
    Row(
        modifier.fillMaxWidth().padding(start = 6.dp, end = 0.dp, top = top, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            if (overline != null || chip != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (overline != null) Text(overline, style = T.body.copy(fontSize = T.label.fontSize), color = c.sub)
                    if (chip != null) Pill(chip)
                }
                Spacer(Modifier.height(4.dp))
            }
            // Passt die Überschrift nicht (viele Knöpfe daneben), wird sie kleiner statt abgeschnitten.
            var fit by remember(title) { androidx.compose.runtime.mutableFloatStateOf(1f) }
            Text(
                title,
                style = T.hero.copy(fontSize = T.hero.fontSize * fit),
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (it.hasVisualOverflow && fit > 0.56f) fit -= 0.06f },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** Kleines Kennzeichen, z. B. "A-Woche". */
@Composable
fun Pill(text: String, background: Color = colors.accentSoft, color: Color = colors.accent, modifier: Modifier = Modifier) {
    Text(
        text,
        style = T.smallBold,
        color = color,
        modifier = modifier.clip(RoundedCornerShape(50)).background(background).padding(horizontal = 10.dp, vertical = 3.dp),
        maxLines = 1,
    )
}

/** Runder Glas-Knopf mit Symbol. */
@Composable
fun GlassIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, size: Dp = 44.dp, filled: Boolean = false) {
    val c = colors
    Box(
        Modifier
            .size(size)
            .pressable(onClick)
            .clip(CircleShape)
            .then(if (filled) Modifier.background(Brush.linearGradient(listOf(c.heroStart, c.heroEnd))) else Modifier.frosted())
            .border(1.dp, if (filled) Color.Transparent else c.cardBorder, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = if (filled) Color.White else c.text, modifier = Modifier.size(20.dp))
    }
}

/** Kleiner runder Knopf in Kacheln (z. B. "+"). */
@Composable
fun SoftIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, tint: Color = colors.accent, background: Color = colors.accentSoft) {
    Box(
        Modifier.size(34.dp).pressable(onClick).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/** Farbiges Symbol-Kästchen für Kachel-Überschriften und Listen. [solid] = kräftiger Verlauf mit weißem Symbol. */
@Composable
fun IconChip(icon: ImageVector, tint: Color = colors.accent, size: Dp = 34.dp, solid: Boolean = false) {
    val shape = RoundedCornerShape(size * 0.34f)
    val fill = if (solid) {
        Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(tint, Color.White, 0.18f), tint))
    } else {
        Brush.linearGradient(listOf(tint.copy(alpha = 0.22f), tint.copy(alpha = 0.12f)))
    }
    Box(Modifier.size(size).clip(shape).background(fill), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (solid) Color.White else tint, modifier = Modifier.size(size * 0.54f))
    }
}

@Composable
fun SubjectDot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** Abhak-Kreis mit Animation. */
@Composable
fun CheckCircle(checked: Boolean, onToggle: () -> Unit, ringColor: Color = colors.sub, size: Dp = 26.dp, square: Boolean = false, checkedColor: Color = colors.accent) {
    val c = colors
    val readOnly = LocalReadOnly.current
    val bg by animateColorAsState(if (checked) checkedColor else Color.Transparent, tween(180), label = "check-bg")
    val border by animateColorAsState(if (checked) checkedColor else ringColor, tween(180), label = "check-border")
    val shape = if (square) RoundedCornerShape(8.dp) else CircleShape
    // Konfetti nur beim echten Antippen (nicht beim Filterwechsel oder Sync) – in einer Ebene über der ganzen App.
    val confetti = LocalConfetti.current
    val center = remember { arrayOf(Offset.Unspecified) }
    Box(
        Modifier
            .size(size + 18.dp)
            .onGloballyPositioned { center[0] = it.boundsInRoot().center }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Checkbox, enabled = !readOnly) {
                if (!checked && center[0] != Offset.Unspecified) confetti.pop(center[0])
                onToggle()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size).clip(shape).background(bg).border(BorderStroke(2.dp, border), shape),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(checked, enter = scaleIn(spring(dampingRatio = 0.5f)), exit = scaleOut(tween(120))) {
                Icon(Ic.Check, null, tint = if (checkedColor == c.accent) c.accentInk else Color.White, modifier = Modifier.size(size * 0.55f))
            }
        }
    }
}

/** Fortschrittsring (Lernstand). */
@Composable
fun ProgressRing(progress: Float, color: Color, size: Dp = 64.dp, stroke: Dp = 7.dp, track: Color = colors.line, content: @Composable BoxScope.() -> Unit = {}) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val inset = s / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - s, this.size.height - s)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(s))
            if (animated > 0f) {
                drawArc(color, -90f, 360f * animated, false, Offset(inset, inset), arcSize, style = Stroke(s, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/** Fortschrittsbalken. */
@Composable
fun ProgressBar(progress: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp, track: Color = colors.line) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(600), label = "bar")
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(track)) {
        Box(Modifier.fillMaxWidth(animated).height(height).clip(RoundedCornerShape(50)).background(color))
    }
}

/** Segment-Umschalter (z. B. Offen / Alle / Erledigt). */
@Composable
fun <K> Segmented(
    options: List<Pair<K, String>>,
    selected: K,
    onSelect: (K) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?>? = null,
) {
    val c = colors
    SlidingSegments(
        options, selected, onSelect,
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .frosted(c.glassTrack)
            .border(1.dp, c.cardBorder, RoundedCornerShape(22.dp))
            .padding(4.dp),
        itemHeight = 38.dp, gap = 4.dp, radius = 18.dp,
        indicator = c.accent, activeText = c.accentInk, inactiveText = c.sub,
        textStyle = T.label.copy(fontSize = T.body.fontSize * 0.93f),
        indicatorShadow = true,
        icons = icons,
    )
}

/**
 * Umschalter mit gleitender Glas-Markierung (wie "Liquid Glass"): Die Markierung ist zu 90 % deckend,
 * hat oben einen zarten Glanz und dehnt sich beim Gleiten kurz wie ein Tropfen.
 */
@Composable
fun <K> SlidingSegments(
    options: List<Pair<K, String>>,
    selected: K,
    onSelect: (K) -> Unit,
    modifier: Modifier,
    itemHeight: Dp,
    gap: Dp,
    radius: Dp,
    indicator: Color,
    activeText: Color,
    inactiveText: Color,
    textStyle: androidx.compose.ui.text.TextStyle,
    indicatorShadow: Boolean = false,
    icons: List<ImageVector?>? = null,
) {
    val c = colors
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val posState = animateFloatAsState(index.toFloat(), spring(dampingRatio = 0.66f, stiffness = 380f), label = "seg-pos")
    val pos by posState
    val shape = RoundedCornerShape(radius)
    val shine = if (c.isDark) 0.12f else 0.2f
    val shadowColor = if (indicator.luminance() > 0.7f) Color(0x55101828) else indicator
    val travel = kotlin.math.abs(pos - index).coerceAtMost(1f)
    // Eigenes Layout statt BoxWithConstraints: so funktioniert der Umschalter auch in Zeilen,
    // die ihre Höhe nach dem Inhalt richten (IntrinsicSize), z. B. auf dem Tablet.
    androidx.compose.ui.layout.Layout(
        modifier = modifier,
        content = {
            Box(
                Modifier
                    .graphicsLayer {
                        scaleX = 1f + 0.2f * travel
                        scaleY = 1f - 0.08f * travel
                    }
                    .then(if (indicatorShadow && !c.isDark) Modifier.shadow(5.dp, shape, ambientColor = shadowColor, spotColor = shadowColor) else Modifier)
                    .clip(shape)
                    .background(indicator.copy(alpha = indicator.alpha * 0.95f))
                    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = shine), Color.Transparent)))
                    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = shine * 1.4f), Color.White.copy(alpha = 0.05f))), shape),
            )
            options.forEachIndexed { i, (key, label) ->
                val f = (1f - kotlin.math.abs(pos - i)).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .clip(shape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(key) },
                    contentAlignment = Alignment.Center,
                ) {
                    val tint = androidx.compose.ui.graphics.lerp(inactiveText, activeText, f)
                    val icon = icons?.getOrNull(i)
                    if (icon != null) {
                        Icon(icon, label, tint = tint, modifier = Modifier.size(18.dp))
                    } else {
                        Text(label, style = textStyle, color = tint, maxLines = 1)
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val n = options.size.coerceAtLeast(1)
        val gapPx = gap.roundToPx()
        val heightPx = itemHeight.roundToPx()
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else (n * 72.dp.roundToPx() + gapPx * (n - 1))
        val itemW = ((width - gapPx * (n - 1)) / n).coerceAtLeast(0)
        val fixed = androidx.compose.ui.unit.Constraints.fixed(itemW, heightPx)
        val placeables = measurables.map { it.measure(fixed) }
        layout(width, heightPx) {
            // Die Markierung liest die Animation erst beim Platzieren – das spart Neuaufbau.
            placeables.first().place(((itemW + gapPx) * posState.value).toInt(), 0)
            placeables.drop(1).forEachIndexed { i, p -> p.place(i * (itemW + gapPx), 0) }
        }
    }
}

/** Auswahl-Chip. */
@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, leading: (@Composable () -> Unit)? = null) {
    val c = colors
    val bg by animateColorAsState(if (selected) c.accentSoft else c.card, tween(180), label = "chip")
    Row(
        Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(1.dp, if (selected) Color.Transparent else c.cardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        leading?.invoke()
        Text(label, style = T.label, color = if (selected) c.accent else c.sub, maxLines = 1)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, color: Color = colors.sub) {
    Text(text, style = T.label, color = color, modifier = modifier.padding(start = 8.dp, top = 4.dp, bottom = 2.dp))
}

@Composable
fun EmptyHint(icon: ImageVector, text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    val c = colors
    Column(
        modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconChip(icon, c.accent, size = 64.dp)
        Text(text, style = T.body, color = c.sub, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Text(
                action,
                style = T.label,
                color = c.accentInk,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(c.accent).clickable(onClick = onAction).padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

/** Zeile in einer Liste: Abhaken, Titel, Untertitel. */
@Composable
fun TaskRow(
    title: String,
    subtitle: String,
    dotColor: Color?,
    done: Boolean,
    overdue: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = colors
    val titleColor by animateColorAsState(if (done) c.sub else c.text, tween(200), label = "title")
    val alpha by animateFloatAsState(if (done) 0.55f else 1f, tween(250), label = "done-alpha")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .graphicsLayer { this.alpha = alpha }
            .padding(end = 10.dp, top = 1.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckCircle(done, onToggle, ringColor = if (overdue) c.warn else c.sub)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = T.body.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                if (dotColor != null) SubjectDot(dotColor, 8.dp)
                Text(subtitle, style = T.small, color = if (overdue && !done) c.warn else c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(colors.line))
}

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))


/** Kacheln gleiten beim ersten Anzeigen nacheinander herein. */
@Composable
fun Modifier.appear(index: Int): Modifier {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(60L * index)
        anim.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 260f))
    }
    return this.graphicsLayer {
        // Ohne Zwischenbild einblenden: sonst werden Schatten und das Leuchten der Sonne dabei am Rand abgeschnitten.
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        alpha = anim.value.coerceIn(0f, 1f)
        translationY = (1f - anim.value) * 28.dp.toPx()
    }
}

/** Farbige Hauptkachel mit Verlauf und sanftem Glanz, der ab und zu darüberläuft. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = colors
    val tileEdit = LocalTileEdit.current
    val shape = RoundedCornerShape(24.dp)
    val t = rememberInfiniteTransition(label = "hero")
    val shine = t.animateFloat(-1f, 2.5f, infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart), label = "shine")
    Column(
        modifier
            .pressable(onClick, tileEdit)
            .snowCap()
            .shadow(if (c.isDark) 0.dp else 10.dp, shape, ambientColor = c.heroStart, spotColor = c.heroStart)
            .clip(shape)
            .background(Brush.linearGradient(listOf(c.heroStart, c.heroEnd)))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent)))
            .drawBehind {
                // Zwei weiche Kreise als Deko im Hintergrund der Kachel.
                drawCircle(Color.White.copy(alpha = 0.10f), size.height * 0.9f, Offset(size.width * 0.95f, -size.height * 0.1f))
                drawCircle(Color.White.copy(alpha = 0.07f), size.height * 0.55f, Offset(size.width * 0.78f, size.height * 1.05f))
                val x = shine.value * size.width
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent),
                        start = Offset(x - size.width * 0.3f, 0f),
                        end = Offset(x, size.height),
                    ),
                )
            }
            // Inhalt in eigener Ebene, damit der wandernde Glanz ihn nicht jedes Mal neu zeichnet.
            .graphicsLayer()
            .padding(18.dp),
        content = content,
    )
}


/** Symbol des Fachs in seiner Farbe (ohne Symbol: Farbpunkt). */
@Composable
fun SubjectIcon(subject: de.schulplaner.data.Subject?, size: Dp = 18.dp, tint: Color = subjectColor(subject?.color)) {
    val icon = SubjectIcons.of(subject)
    if (icon != null) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size))
    } else {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) { SubjectDot(tint, size * 0.55f) }
    }
}

/** Farbmarke einer Stunde: Punkt für Einzelstunden, abgerundeter Balken für Doppelstunden. */
@Composable
fun LessonMark(color: Color, length: Int) {
    if (length >= 2) {
        Box(Modifier.size(width = 6.dp, height = 34.dp).clip(RoundedCornerShape(3.dp)).background(color))
    } else {
        Box(Modifier.width(6.dp), contentAlignment = Alignment.Center) { SubjectDot(color, 10.dp) }
    }
}

/** Grün → Gelb → Orange → Rot, je dringender ([level] 0 = entspannt, 1 = sehr dringend). */
fun urgencyColor(level: Float): Color {
    val stops = listOf(0f to Color(0xFF3FA36B), 0.4f to Color(0xFFE0A21F), 0.7f to Color(0xFFEB6B2E), 1f to Color(0xFFE03B3B))
    val l = level.coerceIn(0f, 1f)
    for (i in 1 until stops.size) {
        val (p1, c1) = stops[i - 1]
        val (p2, c2) = stops[i]
        if (l <= p2) return androidx.compose.ui.graphics.lerp(c1, c2, (l - p1) / (p2 - p1))
    }
    return stops.last().second
}

/** Klausuren: ab 3 Wochen entspannt, morgen/heute ganz rot. */
fun examUrgency(days: Long): Float = when {
    days <= 1 -> 1f
    days >= 21 -> 0f
    else -> 1f - (days - 1) / 20f
}

/** Aufgaben: je mehr offen sind, desto röter (ab 8 ganz rot). */
fun taskUrgency(open: Int): Float = (open / 8f).coerceIn(0f, 1f)
