package de.schulplaner.ui.wrapped

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import de.schulplaner.ui.components.colors
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toIntSize
import de.schulplaner.ui.components.Ic
import de.schulplaner.ui.components.subjectColor
import de.schulplaner.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val SLIDE_MS = 7500

/** Farbverläufe der Folien – kräftig und bunt wie bei Musik-Rückblicken. */
internal fun slideColors(i: Int): List<Color> = when (i % 8) {
    0 -> listOf(Color(0xFF5B21B6), Color(0xFFDB2777), Color(0xFFF97316))
    1 -> listOf(Color(0xFF0F766E), Color(0xFF0E7490), Color(0xFF1E3A8A))
    2 -> listOf(Color(0xFFBE123C), Color(0xFFDB2777), Color(0xFF7C3AED))
    3 -> listOf(Color(0xFF047857), Color(0xFF059669), Color(0xFF0D9488))
    4 -> listOf(Color(0xFFC2410C), Color(0xFFDB2777), Color(0xFF9D174D))
    5 -> listOf(Color(0xFF1E3A8A), Color(0xFF4338CA), Color(0xFF6D28D9))
    6 -> listOf(Color(0xFF6D28D9), Color(0xFF9333EA), Color(0xFFC026D3))
    else -> listOf(Color(0xFF111827), Color(0xFF14532D), Color(0xFF064E3B))
}

private val Big = T.hero.copy(fontSize = 54.sp, lineHeight = 58.sp, letterSpacing = (-1.5).sp)
private val Head = T.hero.copy(fontSize = 30.sp, lineHeight = 34.sp)
private val Over = T.overline.copy(fontSize = 13.sp, letterSpacing = 1.6.sp)
private val Body = T.body.copy(fontSize = 17.sp, lineHeight = 23.sp)

private class Slide(val colors: List<Color>, val content: @Composable ColumnScope.() -> Unit)

/** Bewegte, weiche Farbkreise im Hintergrund einer Folie. */
@Composable
internal fun StoryBlobs(colors: List<Color>, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "blobs")
    val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart), label = "a")
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        for (i in 0 until 4) {
            val ang = (a + i / 4f) * 2 * PI
            val cx = w * (0.5f + 0.38f * cos(ang + i).toFloat())
            val cy = h * (0.5f + 0.34f * sin(ang * (if (i % 2 == 0) 1 else -1) + i * 1.7).toFloat())
            val r = maxOf(w, h) * (0.32f + 0.08f * i)
            val col = colors[(i + 1) % colors.size].copy(alpha = 0.55f)
            drawCircle(Brush.radialGradient(listOf(col, Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
        }
        // Ein paar Ringe für den Look.
        for (i in 0 until 3) {
            val r = minOf(w, h) * (0.25f + 0.2f * i) * (1f + 0.05f * sin((a * 2 + i) * 2 * PI).toFloat())
            drawCircle(Color.White.copy(alpha = 0.06f), r, Offset(w * 0.85f, h * 0.18f), style = androidx.compose.ui.graphics.drawscope.Stroke(18f + i * 10f))
        }
    }
}

/** Zahl, die beim Erscheinen hochzählt. */
@Composable
private fun CountUp(target: Float, style: androidx.compose.ui.text.TextStyle, delayMs: Int = 250, format: (Float) -> String) {
    val v = remember { Animatable(0f) }
    LaunchedEffect(target) {
        delay(delayMs.toLong())
        v.animateTo(target, tween(1500, easing = FastOutSlowInEasing))
    }
    Text(format(v.value), style = style, color = Color.White)
}

/** Einblenden mit kleiner Verzögerung (gestaffelt). */
@Composable
private fun Appear(delayMs: Int, content: @Composable () -> Unit) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        p.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    Box(Modifier.graphicsLayer { alpha = p.value; translationY = (1f - p.value) * 40.dp.toPx() }) { content() }
}

@Composable
private fun Fact(text: String, delayMs: Int) {
    Appear(delayMs) {
        Row(
            Modifier.padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { Text(text, style = Body, color = Color.White) }
    }
}

/** Große Zahl mit Erklärung daneben. */
@Composable
private fun BigRow(number: String, text: String, delayMs: Int) {
    Appear(delayMs) {
        Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(number, style = Big.copy(fontSize = 44.sp, lineHeight = 48.sp), color = Color.White, maxLines = 1)
            Text(text, style = Body, color = Color.White.copy(alpha = 0.92f), modifier = Modifier.weight(1f))
        }
    }
}

/** Balken, die nacheinander hochwachsen; der höchste leuchtet. */
@Composable
private fun StoryBars(bars: List<Pair<String, Long>>) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(250)
        grow.animateTo(1f, tween(1500, easing = LinearEasing))
    }
    val max = bars.maxOf { it.second }.coerceAtLeast(1)
    Row(Modifier.padding(top = 22.dp).fillMaxWidth().height(210.dp), horizontalArrangement = Arrangement.spacedBy(if (bars.size > 8) 6.dp else 10.dp), verticalAlignment = Alignment.Bottom) {
        bars.forEachIndexed { i, (label, ms) ->
            val top = ms == max
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Canvas(Modifier.weight(1f).fillMaxWidth()) {
                    val r = androidx.compose.ui.geometry.CornerRadius(minOf(size.width / 2, 10.dp.toPx()))
                    drawRoundRect(Color.White.copy(alpha = 0.10f), cornerRadius = r)
                    // Jeder Balken startet etwas später als der davor.
                    val from = i * 0.5f / bars.size
                    val p = FastOutSlowInEasing.transform(((grow.value - from) / 0.5f).coerceIn(0f, 1f))
                    val h = size.height * ms / max * p
                    if (h > 1f) drawRoundRect(
                        if (top) Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFC23D))) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.55f))),
                        Offset(0f, size.height - h),
                        androidx.compose.ui.geometry.Size(size.width, h),
                        r,
                    )
                }
                Text(label, style = T.smallBold.copy(fontSize = if (bars.size == 5 || bars.size == 6) 10.sp else 12.sp), color = Color.White.copy(alpha = if (top) 1f else 0.8f), maxLines = 1, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Lernuhr: 24 Strahlen, je länger, desto mehr wurde um diese Uhrzeit gelernt. */
@Composable
private fun StoryClock(byHour: List<Long>, peak: Int) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(250)
        grow.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
    }
    val max = byHour.max().coerceAtLeast(1)
    Box(Modifier.padding(top = 18.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(270.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height / 2)
                val out = size.width * 0.41f
                val inner = size.width * 0.17f
                drawCircle(Color.White.copy(alpha = 0.10f), out, c)
                drawCircle(Color.White.copy(alpha = 0.22f), out, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                byHour.forEachIndexed { h, ms ->
                    val ang = (h + 0.5) / 24 * 2 * PI - PI / 2
                    val len = (out - inner) * (0.04f + 0.96f * ms / max * grow.value)
                    val dir = Offset(cos(ang).toFloat(), sin(ang).toFloat())
                    drawLine(
                        if (h == peak) Color(0xFFFFD35C) else Color.White.copy(alpha = if (ms > 0) 0.9f else 0.25f),
                        c + dir * inner,
                        c + dir * (inner + len),
                        strokeWidth = size.width * 0.034f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            }
            Text("$peak Uhr", style = Head.copy(fontSize = 21.sp), color = Color.White)
            val mark = T.smallBold.copy(fontSize = 13.sp)
            Text("0", style = mark, color = Color.White, modifier = Modifier.align(Alignment.TopCenter))
            Text("6", style = mark, color = Color.White, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp))
            Text("12", style = mark, color = Color.White, modifier = Modifier.align(Alignment.BottomCenter))
            Text("18", style = mark, color = Color.White, modifier = Modifier.align(Alignment.CenterStart))
        }
    }
}

private fun pct(now: Long, before: Long): Int = if (before <= 0) 0 else ((now - before) * 100 / before).toInt()

/** Hält die offene Story. Sie liegt direkt in der App über allem (kein eigenes Fenster, sonst bleiben oben und unten Streifen). */
class StoryHost {
    var stats by mutableStateOf<WrapStats?>(null)
        private set
    private var onClose: () -> Unit = {}

    fun show(stats: WrapStats, onClose: () -> Unit) {
        this.onClose = onClose
        this.stats = stats
    }

    fun hide() {
        stats = null
    }

    fun close() {
        hide()
        onClose()
    }
}

val LocalStoryHost = androidx.compose.runtime.staticCompositionLocalOf { StoryHost() }

/** Story-Ansicht wie bei Musik-Rückblicken: Folien mit Fortschrittsbalken, Antippen = weiter/zurück, Halten = Pause. */
@Composable
fun WrappedStory(stats: WrapStats, showMonster: Boolean, onClose: () -> Unit) {
    val slides = remember(stats, showMonster) { buildSlides(stats, showMonster) }
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var progress by remember(index) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val last = slides.size - 1
    LaunchedEffect(index, paused) {
        if (paused || index == last) return@LaunchedEffect
        // Selbst gezählt statt animiert: Sind Animationen am Gerät aus, liefen die Folien sonst sofort durch.
        val from = progress
        val start = androidx.compose.runtime.withFrameMillis { it }
        while (progress < 1f) {
            val now = androidx.compose.runtime.withFrameMillis { it }
            progress = (from + (now - start).toFloat() / SLIDE_MS).coerceAtMost(1f)
        }
        if (index < last) index++
    }
    val slide = slides[index]
    androidx.activity.compose.BackHandler(onBack = onClose)
    // Uhr und Wischleiste hell, solange die bunte Story offen ist.
    val view = androidx.compose.ui.platform.LocalView.current
    val dark = colors.isDark
    androidx.compose.runtime.DisposableEffect(dark) {
        val bars = (view.context as? android.app.Activity)?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = !dark
            bars?.isAppearanceLightNavigationBars = !dark
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(slide.colors))
            .pointerInput(slides.size) {
                detectTapGestures(
                    onPress = {
                        paused = true
                        tryAwaitRelease()
                        paused = false
                    },
                    onTap = { pos ->
                        if (pos.x < size.width / 3f) {
                            if (index > 0) index--
                        } else if (index < last) {
                            index++
                        }
                    },
                )
            },
    ) {
        StoryBlobs(slide.colors, Modifier.fillMaxSize())
        AnimatedContent(
            index,
            transitionSpec = { (fadeIn(tween(380)) + scaleIn(tween(420), initialScale = 0.94f)) togetherWith fadeOut(tween(220)) },
            label = "slide",
            modifier = Modifier.fillMaxSize(),
        ) { i ->
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 26.dp)
                    .padding(top = 64.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Column(Modifier.widthIn(max = 560.dp).align(Alignment.CenterHorizontally).fillMaxWidth()) {
                    slides[i].content(this)
                }
            }
        }
        // Oben: Fortschritt je Folie und Schließen.
        Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                slides.indices.forEach { k ->
                    val f = when {
                        k < index -> 1f
                        k == index -> if (k == last) 1f else progress
                        else -> 0f
                    }
                    Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(Color.White))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Schulplaner Wrapped · ${stats.period.label}", style = T.smallBold, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
                Icon(
                    Ic.Close,
                    "Schließen",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClose).padding(7.dp),
                )
            }
        }
    }
}

private fun buildSlides(s: WrapStats, showMonster: Boolean): List<Slide> {
    val p = s.period
    val list = mutableListOf<Slide>()
    var c = 0
    fun add(content: @Composable ColumnScope.() -> Unit) {
        list += Slide(slideColors(c++), content)
    }

    // 1) Intro
    add {
        Appear(0) { Text("SCHULPLANER WRAPPED", style = Over, color = Color.White.copy(alpha = 0.85f)) }
        Appear(200) { Text(p.headline, style = Big, color = Color.White, modifier = Modifier.padding(top = 8.dp)) }
        Appear(450) { Text(p.label, style = Head.copy(fontSize = 22.sp), color = Color.White.copy(alpha = 0.9f), modifier = Modifier.padding(top = 6.dp)) }
        Appear(900) {
            Text(
                if (s.isEmpty) "Hier war noch nicht viel los – aber schauen wir trotzdem mal rein." else "Lass uns zurückschauen, was du geschafft hast.",
                style = Body,
                color = Color.White,
                modifier = Modifier.padding(top = 26.dp),
            )
        }
        if (s.studyMs > 0 && s.studyFrom > p.start) {
            Appear(1400) {
                Text(
                    "Deine Lernzeit läuft seit dem ${WrapFmt.date(s.studyFrom, p.start)} mit – ab da gelten die Zahlen.",
                    style = Body.copy(fontSize = 14.sp, lineHeight = 19.sp),
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 14.dp),
                )
            }
        }
    }

    // 2) Lernzeit
    if (s.studyMs > 0) add {
        Appear(0) { Text("Du hast gelernt", style = Head, color = Color.White) }
        Appear(150) {
            CountUp((s.studyMs / 60_000).toFloat(), Big.copy(fontSize = 64.sp, lineHeight = 70.sp)) { WrapFmt.duration((it * 60_000).toLong()) }
        }
        Fact("an ${s.studyDays} ${if (s.studyDays == 1) "Tag" else "Tagen"} · ${s.sessions} ${if (s.sessions == 1) "Session" else "Sessions"}", 900)
        if (s.previousStudyMs > 0) {
            val d = pct(s.studyMs, s.previousStudyMs)
            Fact(
                when {
                    d > 0 -> "$d % mehr als in ${p.previousLabel} 📈"
                    d < 0 -> "${abs(d)} % weniger als in ${p.previousLabel}"
                    else -> "genauso viel wie in ${p.previousLabel}"
                },
                1200,
            )
        }
        Fact("Ø ${WrapFmt.duration(s.studyPerDay)} pro Tag, auf alle ${s.studySpan} Tage gerechnet", 1500)
        if (s.studyDays in 1 until s.studySpan) Fact("Ø ${WrapFmt.duration(s.studyPerLearnDay)} an Tagen, an denen du gelernt hast", 1800)
        s.byKind.entries.sortedByDescending { it.value }.firstOrNull()?.let { (k, ms) ->
            Fact("Meiste Zeit: ${WrapFmt.studyKind(k)} (${WrapFmt.duration(ms)})", 2100)
        }
    }

    // 2b) Vergleiche
    if (s.studyMs >= 30 * 60_000L) add {
        Appear(0) { Text("Das wären auch", style = Head, color = Color.White) }
        s.comparisons.forEachIndexed { i, (n, t) -> BigRow(n, t, 400 + i * 550) }
        Appear(2300) { Text("Aber du hast gelernt. Respekt.", style = Body.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, modifier = Modifier.padding(top = 26.dp)) }
    }

    // 2c) Verlauf
    if (s.bars.count { it.second > 0 } > 1) add {
        Appear(0) { Text(if (p.kind == WrapKind.WEEK) "Tag für Tag" else if (p.kind == WrapKind.MONTH) "Woche für Woche" else "Monat für Monat", style = Head, color = Color.White) }
        StoryBars(s.bars)
        s.bestDay?.let { (d, ms) ->
            Fact("Rekordtag: ${WrapFmt.weekday(d.dayOfWeek)}, ${WrapFmt.date(d, p.start)}", 1500)
            Fact("${WrapFmt.duration(ms)} an einem einzigen Tag 🏆", 1800)
        }
    }

    // 3) Top-Fächer
    if (s.topSubjects.isNotEmpty()) add {
        Appear(0) { Text("Deine Top-Fächer", style = Head, color = Color.White) }
        val max = s.topSubjects.maxOf { it.ms }.coerceAtLeast(1)
        s.topSubjects.forEachIndexed { i, st ->
            Appear(300 + i * 280) {
                val grow = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(300L + i * 280)
                    grow.animateTo(st.ms.toFloat() / max, tween(900, easing = FastOutSlowInEasing))
                }
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = Head.copy(fontSize = if (i == 0) 40.sp else 30.sp), color = Color.White, modifier = Modifier.widthIn(min = 40.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(st.subject?.name ?: "Ohne Fach", style = Body.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(WrapFmt.duration(st.ms), style = Body, color = Color.White.copy(alpha = 0.9f))
                        }
                        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.18f))) {
                            Box(
                                Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(grow.value)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Brush.horizontalGradient(listOf(Color.White, subjectColor(st.subject?.color).copy(alpha = 0.9f)))),
                            )
                        }
                    }
                }
            }
        }
    }

    // 3b) Lernuhr
    if (s.studyMs > 0) add {
        val peak = s.byHour.indices.maxByOrNull { s.byHour[it] } ?: 0
        Appear(0) { Text("Deine Lernuhr", style = Head, color = Color.White) }
        StoryClock(s.byHour, peak)
        val share = (s.byHour[peak] * 100 / s.byHour.sum().coerceAtLeast(1)).toInt()
        Fact("$share % deiner Lernzeit liegen zwischen $peak und ${(peak + 1) % 24} Uhr", 1400)
        val late = (s.byHour.filterIndexed { h, _ -> h >= 20 || h < 5 }.sum() * 100 / s.byHour.sum().coerceAtLeast(1)).toInt()
        if (late > 0) Fact("$late % nach 20 Uhr 🌙", 1700)
    }

    // 4) Lerntyp
    if (s.studyMs > 0) add {
        val (name, text) = s.persona
        Appear(0) { Text("Dein Lerntyp", style = Over, color = Color.White.copy(alpha = 0.85f)) }
        Appear(250) { Text(name, style = Big, color = Color.White, modifier = Modifier.padding(top = 6.dp)) }
        Appear(600) { Text(text, style = Body, color = Color.White, modifier = Modifier.padding(top = 10.dp)) }
        var d = 1000
        s.favouriteWeekday?.let { Fact("Am liebsten ${WrapFmt.weekdayPlural(it)}", d); d += 250 }
        s.favouriteHour?.let { Fact("Meist so gegen $it Uhr", d); d += 250 }
        if (s.longestSessionMs > 0) { Fact("Längste Session: ${WrapFmt.duration(s.longestSessionMs)}", d); d += 250 }
        if (s.longestStreak > 1) Fact("${s.longestStreak} Tage am Stück gelernt 🔥", d)
    }

    // 5) Aufgaben
    if (s.tasksDone > 0) add {
        Appear(0) { Text("Abgehakt!", style = Head, color = Color.White) }
        Appear(150) { CountUp(s.tasksDone.toFloat(), Big.copy(fontSize = 84.sp, lineHeight = 88.sp)) { "${it.roundToInt()}" } }
        Appear(300) { Text(if (s.tasksDone == 1) "Aufgabe erledigt" else "Aufgaben erledigt", style = Head.copy(fontSize = 22.sp), color = Color.White) }
        var d = 900
        if (s.homeworkDone > 0) { Fact(if (s.homeworkDone == 1) "davon 1 Hausaufgabe" else "davon ${s.homeworkDone} Hausaufgaben", d); d += 250 }
        s.onTimePercent?.let { Fact("$it % rechtzeitig fertig${if (it >= 90) " – stark!" else ""}", d); d += 250 }
        s.topTaskSubject?.let { Fact("Die meisten in ${it.name}", d); d += 250 }
        s.busiestTaskDay?.takeIf { it.second > 1 }?.let { (day, n) -> Fact("Am fleißigsten: ${WrapFmt.date(day, p.start)} mit $n Stück", d) }
    }

    // 6) Unterricht: immer Schulstunden UND Zeitstunden
    if (s.lessonPeriods + s.cancelledPeriods > 0) add {
        Appear(0) { Text("In der Schule gesessen", style = Head, color = Color.White) }
        Appear(150) { CountUp(s.lessonPeriods.toFloat(), Big.copy(fontSize = 84.sp, lineHeight = 88.sp)) { "${it.roundToInt()}" } }
        Appear(300) { Text(if (s.lessonPeriods == 1) "Schulstunde" else "Schulstunden", style = Head.copy(fontSize = 22.sp), color = Color.White) }
        Appear(600) { Text("= ${WrapFmt.clockHours(s.lessonMinutes)} reiner Unterricht, ohne Pausen", style = Body, color = Color.White.copy(alpha = 0.92f), modifier = Modifier.padding(top = 4.dp)) }
        var d = 1000
        if (s.schoolDays > 0) {
            val since = s.lessonsFrom?.takeIf { p.kind != WrapKind.WEEK }?.let { " seit ${WrapFmt.date(it, p.start)}" } ?: ""
            Fact("an ${s.schoolDays} ${if (s.schoolDays == 1) "Schultag" else "Schultagen"}$since", d); d += 250
            Fact("Ø ${WrapFmt.one(s.lessonPeriods.toDouble() / s.schoolDays)} Schulstunden am Tag (${WrapFmt.duration(s.lessonMinutes * 60_000L / s.schoolDays)})", d); d += 250
        }
        if (s.cancelledPeriods > 0) {
            Fact("${s.cancelledPeriods} ${if (s.cancelledPeriods == 1) "Stunde fiel" else "Stunden fielen"} aus = ${WrapFmt.duration(s.cancelledMinutes * 60_000L)} geschenkt 🎉", d); d += 250
        }
        s.topLessonSubject?.let { Fact("Am häufigsten: ${it.name}", d); d += 250 }
        if (s.events > 0) Fact("${s.events} ${if (s.events == 1) "Termin" else "Termine"} statt Unterricht", d)
    }

    // 6b) Schule in Tagen am Stück
    if (s.lessonMinutes >= 24 * 60) add {
        Appear(0) { Text("Ohne Pause wären das", style = Head, color = Color.White) }
        Appear(150) { CountUp(s.lessonMinutes / 1440f, Big.copy(fontSize = 84.sp, lineHeight = 88.sp)) { WrapFmt.one(it.toDouble()) } }
        Appear(300) { Text("Tage und Nächte Unterricht am Stück", style = Head.copy(fontSize = 22.sp, lineHeight = 27.sp), color = Color.White) }
        s.longestSchoolDay?.let { (day, n) -> Fact("Längster Schultag: ${WrapFmt.weekday(day.dayOfWeek)} mit $n Schulstunden", 1000) }
        // Nur vergleichen, wenn die Lernuhr etwa so lange mitläuft wie der Unterricht gezählt wird.
        if (s.studyMs > 0 && s.lessonsFrom?.let { !s.studyFrom.isAfter(it.plusDays(14)) } == true) {
            val per = s.studyMs / 60_000.0 / (s.lessonMinutes / 60.0)
            Fact("Auf jede Stunde Schule kamen ${WrapFmt.one(per)} Minuten Lernen zu Hause", 1300)
        }
    }

    // 7) Klausuren & Noten
    if (s.exams > 0 || s.grades > 0) add {
        Appear(0) { Text("Klausuren & Noten", style = Head, color = Color.White) }
        if (s.exams > 0) {
            Appear(150) { CountUp(s.exams.toFloat(), Big.copy(fontSize = 84.sp, lineHeight = 88.sp)) { "${it.roundToInt()}" } }
            Appear(300) { Text(if (s.exams == 1) "Klausur geschrieben" else "Klausuren geschrieben", style = Head.copy(fontSize = 22.sp), color = Color.White) }
        }
        var d = 900
        s.averagePoints?.let {
            Fact("Ø ${String.format(Locale.GERMANY, "%.1f", it)} Punkte aus ${s.grades} ${if (s.grades == 1) "Note" else "Noten"}", d); d += 250
        }
        s.bestGrade?.let { (pts, sub) -> Fact("Beste Note: $pts P${sub?.let { " in ${it.name}" } ?: ""} 🏆", d) }
    }

    // 7b) Neue Abzeichen
    if (s.badges.isNotEmpty()) add {
        Appear(0) { Text(if (s.badges.size == 1) "Ein neues Abzeichen" else "${s.badges.size} neue Abzeichen", style = Head, color = Color.White) }
        s.badges.take(9).chunked(3).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                row.forEachIndexed { i, b ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        Appear(350 + (r * 3 + i) * 160) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                de.schulplaner.ui.progress.BadgeMedal(b, 78.dp)
                                Text(b.title, style = T.smallBold, color = Color.White, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                                b.earnedOn?.let { Text(de.schulplaner.ui.progress.badgeDate(it, p.start), style = T.small, color = Color.White.copy(alpha = 0.8f)) }
                            }
                        }
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
        if (s.badges.size > 9) Appear(1900) { Text("und ${s.badges.size - 9} weitere", style = Body, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(top = 16.dp)) }
    }

    // 8) Monster
    if (showMonster && s.monster > 0) add {
        Appear(0) { Text("Monster-Bilanz", style = Head, color = Color(0xFF9BFF6B)) }
        Appear(150) { CountUp(s.monster.toFloat(), Big.copy(fontSize = 84.sp, lineHeight = 88.sp)) { "${it.roundToInt()}" } }
        Appear(300) { Text(if (s.monster == 1) "Dose" else "Dosen", style = Head.copy(fontSize = 22.sp), color = Color.White) }
        val mg = s.caffeineMg
        Fact("= ${if (mg >= 1000) String.format(Locale.GERMANY, "%.1f g", mg / 1000.0) else "$mg mg"} Koffein ⚡", 900)
        Fact("= ${WrapFmt.one(s.monster / 2.0)} Liter – oder ${mg / 63} Espressi", 1150)
        if (s.previousMonster > 0) {
            val d = s.monster - s.previousMonster
            Fact(if (d > 0) "$d mehr als in ${p.previousLabel}" else if (d < 0) "${-d} weniger als in ${p.previousLabel}" else "genauso viele wie in ${p.previousLabel}", 1400)
        }
    }

    // 9) Zusammenfassung zum Teilen
    add { Summary(s, showMonster) }
    return list
}

/** Letzte Folie: Übersichtskarte zum Teilen. */
@Composable
private fun ColumnScope.Summary(s: WrapStats, showMonster: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val cols = slideColors(0)
    Appear(0) {
        Column(
            Modifier
                .fillMaxWidth()
                .drawWithContent {
                    layer.record(this, layoutDirection, size.toIntSize()) { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(cols))
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
                .padding(22.dp),
        ) {
            Text("SCHULPLANER WRAPPED", style = Over, color = Color.White.copy(alpha = 0.85f))
            Text(s.period.headline, style = Head, color = Color.White, modifier = Modifier.padding(top = 4.dp))
            Text(s.period.label, style = Body, color = Color.White.copy(alpha = 0.85f))
            val items = buildList {
                add("Lernzeit" to WrapFmt.duration(s.studyMs))
                add("Aufgaben" to "${s.tasksDone}")
                add("Ø pro Tag" to WrapFmt.duration(s.studyPerDay))
                add("Schulstunden" to "${s.lessonPeriods}")
                add("Lerntyp" to s.persona.first)
                s.topSubjects.firstOrNull()?.subject?.let { add("Top-Fach" to it.name) }
                s.averagePoints?.let { add("Ø Punkte" to String.format(Locale.GERMANY, "%.1f", it)) }
                if (showMonster && s.monster > 0) add("Monster" to "${s.monster}")
                if (s.exams > 0) add("Klausuren" to "${s.exams}")
            }.take(8)
            items.chunked(2).forEach { row ->
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { (k, v) ->
                        Column(Modifier.weight(1f)) {
                            Text(k.uppercase(), style = T.overline, color = Color.White.copy(alpha = 0.75f))
                            Text(v, style = Head.copy(fontSize = 22.sp, lineHeight = 26.sp), color = Color.White, maxLines = 1)
                        }
                    }
                    if (row.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
    Appear(500) {
        Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.Center) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.White)
                    .clickable {
                        scope.launch {
                            runCatching {
                                val img = layer.toImageBitmap()
                                shareImage(ctx, img.asAndroidBitmap())
                            }
                        }
                    }
                    .padding(horizontal = 26.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Teilen", style = T.section.copy(fontSize = 17.sp), color = Color(0xFF1A1030), textAlign = TextAlign.Center)
            }
        }
    }
}
