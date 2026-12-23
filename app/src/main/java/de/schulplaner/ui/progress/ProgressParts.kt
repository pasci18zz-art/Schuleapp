package de.schulplaner.ui.progress

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.schulplaner.app
import de.schulplaner.domain.Progress
import de.schulplaner.ui.components.GlassCard
import de.schulplaner.ui.components.Ic
import de.schulplaner.ui.components.Sym
import de.schulplaner.ui.components.colors
import de.schulplaner.ui.components.rememberNow
import de.schulplaner.ui.study.StudyLook
import de.schulplaner.ui.study.rememberTicker
import de.schulplaner.ui.theme.T
import java.time.LocalDate

/** Farben der drei Tagesringe (je Verlauf von … nach). */
object RingLook {
    val lessons = Color(0xFF2F6BFF) to Color(0xFF38D3F5)
    val tasks = Color(0xFFFF5A4A) to Color(0xFFFFC23D)
    val study = Color(0xFF12B886) to Color(0xFFB4F05A)
    val flame = Color(0xFFFF7A2F)
}

/** Alles, was Kachel und Seite brauchen. */
class ProgressState(
    val today: LocalDate,
    val rings: Progress.Rings,
    val streak: Int,
    val level: Progress.Level,
    val badges: List<Progress.BadgeState>,
    val perDay: Map<LocalDate, Long>,
    val goalMinutes: Int,
)

@Composable
fun rememberProgress(): ProgressState {
    val repo = LocalContext.current.app.repo
    val schedule by repo.scheduleData.collectAsStateWithLifecycle()
    val tasks by repo.tasks.collectAsStateWithLifecycle()
    val finished by repo.doneTasksEver.collectAsStateWithLifecycle()
    val sessions by repo.sessions.collectAsStateWithLifecycle()
    val exams by repo.exams.collectAsStateWithLifecycle()
    val grades by repo.grades.collectAsStateWithLifecycle()
    val settings by repo.settings.collectAsStateWithLifecycle()
    val now = rememberNow()
    val today = now.toLocalDate()
    // Abzeichen gehen durch alle Daten: nur neu rechnen, wenn sich Daten ändern oder eine Stunde vergangen ist.
    val hour = now.hour
    val badges = remember(schedule, tasks, finished, sessions, exams, grades, settings, today, hour) {
        Progress.badges(now, System.currentTimeMillis(), schedule, sessions, tasks.filter { !it.done } + finished, exams, grades, settings)
    }
    return remember(schedule, tasks, sessions, exams, settings, now, badges) {
        val ms = System.currentTimeMillis()
        val goal = Progress.goalMinutes(settings)
        val perDay = Progress.perDay(sessions, ms)
        ProgressState(
            today = today,
            rings = Progress.rings(now, ms, schedule, tasks, sessions, goal),
            streak = Progress.streak(perDay, today, schedule),
            level = Progress.level(
                sessions.sumOf { it.totalMs(ms) },
                exams.count { de.schulplaner.domain.Timing.examOver(it, now, schedule) },
                badges.count { it.earned },
            ),
            badges = badges,
            perDay = perDay,
            goalMinutes = goal,
        )
    }
}

/**
 * Drei ineinanderliegende Ringe: Unterricht (außen), Aufgaben, Lernzeit (innen). Beim Öffnen füllen sie sich nacheinander.
 * Jeder Bogen läuft von dunkel nach hell und endet in einer leuchtenden Kugel; in der Mitte steht, wie viel vom Tag geschafft ist.
 */
@Composable
fun DayRings(r: Progress.Rings, size: Dp, modifier: Modifier = Modifier) {
    val c = colors
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    @Composable
    fun part(v: Float, i: Int) = animateFloatAsState(if (shown) v else 0f, tween(1100, delayMillis = i * 130, easing = FastOutSlowInEasing), label = "ring$i")
    val a = part(r.lessonPart, 0)
    val b = part(r.taskPart, 1)
    val d = part(r.studyPart, 2)
    val all = (r.lessonPart.coerceAtMost(1f) + r.taskPart.coerceAtMost(1f) + r.studyPart) / 3f
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val full = this.size.width
            val stroke = full * 0.086f
            val gap = full * 0.026f
            ring(RingLook.lessons, a.value, stroke / 2, stroke, c.isDark)
            ring(RingLook.tasks, b.value, stroke / 2 + stroke + gap, stroke, c.isDark)
            ring(RingLook.study, d.value, stroke / 2 + 2 * (stroke + gap), stroke, c.isDark)
        }
        if (r.complete) {
            Icon(Ic.Check, "Alles geschafft", tint = c.good, modifier = Modifier.size(size * 0.24f))
        } else {
            val num = with(LocalDensity.current) { (size * 0.155f).toSp() }
            Text("${(all * 100).toInt()}%", style = T.title.copy(fontSize = num, letterSpacing = (-0.3).sp), color = c.text, maxLines = 1)
        }
    }
}

private fun DrawScope.ring(cols: Pair<Color, Color>, part: Float, inset: Float, stroke: Float, dark: Boolean) {
    val r = size.width / 2 - inset
    val arc = Size(2 * r, 2 * r)
    val at = Offset(center.x - r, center.y - r)
    // Rille.
    drawCircle(cols.first.copy(alpha = if (dark) 0.20f else 0.12f), r, style = Stroke(stroke))
    if (part <= 0.004f) return
    val sweep = 360f * part.coerceAtMost(1f)
    val (from, to) = cols
    rotate(-90f) {
        // Der Verlauf reicht genau vom Anfang bis zur Spitze des Bogens.
        val brush = Brush.sweepGradient(0f to from, (sweep / 360f).coerceIn(0.01f, 0.999f) to to, 1f to to, center = center)
        drawArc(brush, 0f, sweep, false, at, arc, style = Stroke(stroke))
        // Runder Anfang (halb, damit er bei vollem Ring nicht über der Spitze liegt).
        drawArc(from, 180f, 180f, true, Offset(center.x + r - stroke / 2, center.y - stroke / 2), Size(stroke, stroke))
    }
    // Leuchtende Spitze mit weichem Schatten auf den Bogen dahinter.
    val ang = Math.toRadians(sweep - 90.0)
    val tip = Offset(center.x + (cos(ang) * r).toFloat(), center.y + (sin(ang) * r).toFloat())
    val ahead = Offset((-sin(ang) * stroke * 0.16f).toFloat(), (cos(ang) * stroke * 0.16f).toFloat())
    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent), tip + ahead, stroke * 0.74f), stroke * 0.74f, tip + ahead)
    drawCircle(to, stroke / 2, tip)
    drawCircle(Color.White.copy(alpha = 0.95f), stroke * 0.19f, tip)
}

@Composable
private fun RingRow(icon: ImageVector, tint: Color, label: String, value: String) {
    val c = colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, style = T.small, color = c.sub, maxLines = 1, modifier = Modifier.weight(1f))
        Text(value, style = T.label, color = c.text, maxLines = 1)
    }
}

@Composable
fun RingLegend(r: Progress.Rings, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        RingRow(Ic.Calendar, RingLook.lessons.first, "Unterricht", if (r.lessons == 0) "frei" else "${r.lessonsDone}/${r.lessons}")
        RingRow(Ic.Tasks, RingLook.tasks.first, "Aufgaben", if (r.tasks == 0) "nichts offen" else "${r.tasksDone}/${r.tasks}")
        RingRow(Ic.Clock, RingLook.study.first, "Lernzeit", "${r.studyMs / 60_000}/${r.goalMs / 60_000} min")
    }
}

/** Kleine Flamme mit der Zahl der Lerntage in Folge. */
@Composable
fun StreakChip(streak: Int, modifier: Modifier = Modifier) {
    val c = colors
    val on = streak > 0
    val tint = if (on) RingLook.flame else c.sub
    Row(
        modifier.clip(RoundedCornerShape(50)).background(tint.copy(alpha = if (on) 0.16f else 0.10f)).padding(start = 7.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(Ic.Flame, "Lernserie", tint = tint, modifier = Modifier.size(16.dp))
        Text("$streak", style = T.label, color = if (c.isDark) lerp(tint, Color.White, 0.3f) else lerp(tint, Color.Black, 0.28f))
    }
}

/** Startseiten-Kachel "Dein Tag": Ringe, Serie und Level. */
@Composable
fun RingsTile(modifier: Modifier = Modifier, half: Boolean = false, onOpen: () -> Unit) {
    val c = colors
    val repo = LocalContext.current.app.repo
    // Während die Lernuhr läuft, wächst der grüne Ring mit.
    val cur by repo.currentStudy.collectAsStateWithLifecycle()
    rememberTicker(cur?.isRunning == true)
    val s = rememberProgress()
    GlassCard(modifier.fillMaxWidth(), padding = PaddingValues(14.dp), onClick = onOpen) {
        if (half) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Dein Tag", style = T.section, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                StreakChip(s.streak)
            }
            DayRings(s.rings, 104.dp, Modifier.padding(top = 12.dp).align(Alignment.CenterHorizontally))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                DayRings(s.rings, 104.dp)
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Dein Tag", style = T.section, color = c.text)
                            Text("Level ${s.level.number} · ${s.level.title}", style = T.small, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        StreakChip(s.streak)
                    }
                    RingLegend(s.rings)
                }
            }
        }
    }
}

/** Eigene Symbole für Abzeichen, die es sonst in der App nicht gibt. */
private object Bi {
    val Ghost by lazy { Ic.icon("ghost", "M5 20.5V11a7 7 0 0 1 14 0v9.5l-2.3-1.9-2.4 1.9-2.3-1.9-2.3 1.9-2.4-1.9z", "M9.6 10.6v.8M14.4 10.6v.8") }
    val Rocket by lazy { Ic.icon("rocket", "M12 3c3.3 2.2 4.6 5.6 4.6 9v3.4H7.4V12c0-3.4 1.3-6.8 4.6-9z", "M7.4 11.6 4.4 15v2.8l3-1.4M16.6 11.6l3 3.4v2.8l-3-1.4", "M10.4 18.4c0 1.6 1.6 3 1.6 3s1.6-1.4 1.6-3", "M12 9.2v.1") }
    val Crown by lazy { Ic.icon("crown", "M5 19h14", "m5 15.5-1.6-8.4 4.9 3.7L12 5l3.7 5.8 4.9-3.7L19 15.5z") }
    val Question by lazy { Ic.icon("question", "M8.6 9a3.4 3.4 0 1 1 5.2 2.9c-1.2.7-1.8 1.4-1.8 2.7", "M12 18.4v.1", stroke = 2.4f) }
    val Medal by lazy { Ic.icon("medal", "M8.3 3 12 10l3.7-7", "M12 21a5.4 5.4 0 1 0 0-10.8 5.4 5.4 0 0 0 0 10.8z", "M12 13.6v4") }
    val Loop by lazy { Ic.icon("loop", "M4.5 12a7.5 7.5 0 0 1 13-5l2 2", "M19.7 4.5V9h-4.5", "M19.5 12a7.5 7.5 0 0 1-13 5l-2-2", "M4.3 19.5V15h4.5") }
    val Cup by lazy { Ic.icon("cup", "M5 9h11v6a4.5 4.5 0 0 1-4.5 4.5h-2A4.5 4.5 0 0 1 5 15z", "M16 10.5h1.5a2.5 2.5 0 0 1 0 5H16", "M8.5 3.5v2.3M12.5 3.5v2.3") }
}

fun badgeIcon(b: Progress.Badge): ImageVector = when (b) {
    Progress.Badge.FIRST -> Sym.Star
    Progress.Badge.HOURS10, Progress.Badge.HOURS50, Progress.Badge.HOURS100 -> Ic.Hourglass
    Progress.Badge.HOURS250 -> Bi.Crown
    Progress.Badge.MARATHON -> Ic.Bolt
    Progress.Badge.TUNNEL -> Ic.Eye
    Progress.Badge.DAY5H -> Bi.Rocket
    Progress.Badge.WEEK10H -> Ic.Calendar
    Progress.Badge.SUBJECTS -> Ic.Layers
    Progress.Badge.JUGGLER -> Sym.Dots
    Progress.Badge.SPECIALIST -> Ic.Target
    Progress.Badge.SESSIONS5 -> Bi.Loop
    Progress.Badge.STREAK3, Progress.Badge.STREAK7, Progress.Badge.STREAK21, Progress.Badge.STREAK50 -> Ic.Flame
    Progress.Badge.DAYS100 -> Bi.Cup
    Progress.Badge.GOAL10 -> Ic.Target
    Progress.Badge.EARLY -> Ic.Sun
    Progress.Badge.NIGHT -> Ic.Moon
    Progress.Badge.LONGDAY -> Ic.Clock
    Progress.Badge.WEEKEND -> Sym.House
    Progress.Badge.HOLIDAY -> Ic.Palm
    Progress.Badge.COMEBACK -> Bi.Loop
    Progress.Badge.TASKS10 -> Ic.Tasks
    Progress.Badge.TASKS50 -> Sym.Flower
    Progress.Badge.TASKS200 -> Ic.Bolt
    Progress.Badge.CLEAN -> Ic.Sparkle
    Progress.Badge.CLEANUP -> Ic.Trash
    Progress.Badge.AHEAD -> Ic.Hourglass
    Progress.Badge.PUNCTUAL -> Ic.Clock
    Progress.Badge.EXAM3, Progress.Badge.EXAM10 -> Ic.Exam
    Progress.Badge.TRIPLE -> Ic.Layers
    Progress.Badge.PREPARED -> Ic.Book
    Progress.Badge.GRADE13 -> Bi.Medal
    Progress.Badge.GRADE15 -> Ic.Trophy
    Progress.Badge.COLLECTOR -> Sym.Star
    Progress.Badge.RISE -> Bi.Rocket
    Progress.Badge.ALLROUND10 -> Ic.Grades
    Progress.Badge.MIDNIGHT -> Bi.Ghost
    Progress.Badge.ANSWER42 -> Sym.Idee
    Progress.Badge.FRIDAY13 -> Ic.Alert
    Progress.Badge.XMAS -> Sym.Tree
    Progress.Badge.NEWYEAR -> Ic.Sparkle
    Progress.Badge.LASTMIN -> Bi.Cup
}

/** Farben je Abzeichen (Verlauf); Reihen wie Serie oder Stunden werden mit jeder Stufe kräftiger. */
private val palettes = listOf(
    Color(0xFF6C7BFF) to Color(0xFF8A4DF0), Color(0xFF4BC1B4) to Color(0xFF137A8B), Color(0xFFFF9A3D) to Color(0xFFE2552B),
    Color(0xFFE76BB0) to Color(0xFF9A3FD8), Color(0xFF63C76B) to Color(0xFF15805A), Color(0xFF59B9F5) to Color(0xFF2F62DE),
    Color(0xFFFFC53D) to Color(0xFFEE7D1C), Color(0xFFF0687A) to Color(0xFFB62A5B), Color(0xFF5B66D8) to Color(0xFF272C74),
)

private fun badgeColors(b: Progress.Badge): Pair<Color, Color> = when (b) {
    Progress.Badge.FIRST, Progress.Badge.HOURS250, Progress.Badge.AHEAD, Progress.Badge.ANSWER42 -> palettes[0]
    Progress.Badge.HOURS10, Progress.Badge.WEEKEND, Progress.Badge.HOLIDAY, Progress.Badge.ALLROUND10 -> palettes[1]
    Progress.Badge.STREAK3, Progress.Badge.DAYS100, Progress.Badge.WEEK10H, Progress.Badge.LASTMIN, Progress.Badge.TASKS50 -> palettes[2]
    Progress.Badge.SUBJECTS, Progress.Badge.JUGGLER, Progress.Badge.STREAK50, Progress.Badge.COLLECTOR, Progress.Badge.NEWYEAR -> palettes[3]
    Progress.Badge.TASKS10, Progress.Badge.GOAL10, Progress.Badge.COMEBACK, Progress.Badge.XMAS, Progress.Badge.PREPARED -> palettes[4]
    Progress.Badge.HOURS50, Progress.Badge.CLEAN, Progress.Badge.SESSIONS5, Progress.Badge.PUNCTUAL, Progress.Badge.TUNNEL -> palettes[5]
    Progress.Badge.HOURS100, Progress.Badge.MARATHON, Progress.Badge.EARLY, Progress.Badge.GRADE15, Progress.Badge.TASKS200 -> palettes[6]
    Progress.Badge.STREAK7, Progress.Badge.STREAK21, Progress.Badge.DAY5H, Progress.Badge.EXAM3, Progress.Badge.EXAM10, Progress.Badge.TRIPLE, Progress.Badge.RISE, Progress.Badge.CLEANUP -> palettes[7]
    Progress.Badge.NIGHT, Progress.Badge.LONGDAY, Progress.Badge.SPECIALIST, Progress.Badge.GRADE13, Progress.Badge.MIDNIGHT, Progress.Badge.FRIDAY13 -> palettes[8]
}

/** Metallrand je Stufe: Bronze, Silber, Gold, Kristall (hell, mittel, dunkel). */
private val rims = listOf(
    Triple(Color(0xFFF3C9A0), Color(0xFFB8713D), Color(0xFF7B4522)),
    Triple(Color(0xFFFFFFFF), Color(0xFFAEBBD0), Color(0xFF66748F)),
    Triple(Color(0xFFFFF3B0), Color(0xFFEDB02E), Color(0xFF9A5F0C)),
    Triple(Color(0xFFC9F7FF), Color(0xFFB48CFF), Color(0xFFFF77C8)),
)

val tierNames = listOf("Bronze", "Silber", "Gold", "Kristall")

/** Vieleck mit runden Ecken; [r2] = zweiter Radius für jede zweite Ecke (Stern). */
private fun polygon(n: Int, c: Offset, r: Float, turn: Double, soft: Float, r2: Float = r): Path {
    val pts = List(n) { i ->
        val a = turn + i * 2 * PI / n
        val rr = if (i % 2 == 1) r2 else r
        Offset(c.x + (cos(a) * rr).toFloat(), c.y + (sin(a) * rr).toFloat())
    }
    val p = Path()
    for (i in 0 until n) {
        val at = pts[i]
        val prev = pts[(i + n - 1) % n]
        val next = pts[(i + 1) % n]
        val inD = (prev - at).getDistance()
        val outD = (next - at).getDistance()
        val t = minOf(soft, inD / 2, outD / 2)
        val s = at + (prev - at) * (t / inD)
        val e = at + (next - at) * (t / outD)
        if (i == 0) p.moveTo(s.x, s.y) else p.lineTo(s.x, s.y)
        p.quadraticTo(at.x, at.y, e.x, e.y)
    }
    p.close()
    return p
}

/** Form je Stufe: Zahnrad-Plakette, Sechseck, Stern, geschliffener Edelstein. */
private fun medalShape(tier: Int, c: Offset, r: Float): Path = when (tier) {
    0 -> polygon(24, c, r, -PI / 2, r * 0.1f, r * 0.88f)
    1 -> polygon(6, c, r * 1.04f, -PI / 2, r * 0.24f)
    2 -> polygon(16, c, r * 1.05f, -PI / 2, r * 0.12f, r * 0.84f)
    else -> polygon(8, c, r * 1.03f, -PI / 2 + PI / 8, r * 0.16f)
}

/** Medaille: verdient mit Metallrand, Glanz und (ab Kristall) Strahlen, sonst grau mit Fortschritt als Bogen. */
@Composable
fun BadgeMedal(s: Progress.BadgeState, size: Dp) {
    val c = colors
    val (a, b) = badgeColors(s.badge)
    val tier = s.badge.tier
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        // Formen einmal berechnen und merken.
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val full = this.size.width
                val m = Offset(full / 2, full / 2)
                val r = full / 2 * 0.86f
                val outer = medalShape(tier, m, r)
                val inner = medalShape(tier, m, r * 0.83f)
                val rim = rims[tier]
                val metal = Brush.linearGradient(0f to rim.first, 0.35f to rim.second, 0.55f to rim.first, 1f to rim.third, start = Offset(m.x - r, m.y - r), end = Offset(m.x + r, m.y + r))
                val fill = Brush.linearGradient(listOf(a, b), Offset(m.x - r * 0.6f, m.y - r * 0.8f), Offset(m.x + r * 0.6f, m.y + r * 0.8f))
                val shine = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.52f), Color.Transparent), Offset(m.x - r * 0.3f, m.y - r * 0.75f), r * 1.25f)
                val stripe = Path().apply {
                    moveTo(m.x - r * 0.1f, m.y - r); lineTo(m.x + r * 0.35f, m.y - r); lineTo(m.x - r * 0.35f, m.y + r); lineTo(m.x - r * 0.8f, m.y + r); close()
                }
                onDrawBehind {
                    if (!s.earned) {
                        drawPath(inner, c.sub.copy(alpha = 0.12f))
                        val w = r * 0.09f
                        val rr = r * 1.02f
                        drawCircle(c.sub.copy(alpha = 0.10f), rr, m, style = Stroke(w))
                        if (s.part > 0f && !s.hidden) {
                            drawArc(a, -90f, 360f * s.part, false, Offset(m.x - rr, m.y - rr), Size(2 * rr, 2 * rr), style = Stroke(w, cap = StrokeCap.Round))
                        }
                        return@onDrawBehind
                    }
                    if (tier == 3) {
                        for (i in 0 until 16) rotate(i * 22.5f, m) {
                            val len = full * (if (i % 2 == 0) 0.6f else 0.54f)
                            val ray = Path().apply { moveTo(m.x - full * 0.04f, m.y); lineTo(m.x, m.y - len); lineTo(m.x + full * 0.04f, m.y); close() }
                            drawPath(ray, Brush.verticalGradient(listOf(a.copy(alpha = 0f), a.copy(alpha = 0.6f)), startY = m.y - len, endY = m.y - full * 0.36f))
                        }
                    }
                    for (k in 1..3) translate(top = full * 0.014f * k) { drawPath(outer, Color(0xFF1E2850).copy(alpha = if (c.isDark) 0.20f else 0.09f)) }
                    drawPath(outer, metal)
                    drawPath(inner, fill)
                    clipPath(inner) {
                        if (tier == 3) {
                            // Schliff: Facetten wie bei einem Edelstein.
                            val light = floatArrayOf(0.28f, 0.10f, 0.02f, 0f, 0.05f, 0f, 0.12f, 0.30f)
                            for (i in 0 until 8) {
                                fun corner(k: Int): Offset = (-PI / 2 + PI / 8 + k * PI / 4).let { Offset(m.x + (cos(it) * r).toFloat(), m.y + (sin(it) * r).toFloat()) }
                                val facet = Path().apply { moveTo(m.x, m.y); corner(i).let { lineTo(it.x, it.y) }; corner(i + 1).let { lineTo(it.x, it.y) }; close() }
                                drawPath(facet, Color.White.copy(alpha = light[i]))
                            }
                        }
                        drawRect(shine)
                        drawPath(stripe, Color.White.copy(alpha = 0.13f))
                    }
                    drawPath(inner, Color.Black.copy(alpha = 0.16f), style = Stroke(full * 0.012f))
                }
            },
        )
        val icon = if (s.hidden) Bi.Question else badgeIcon(s.badge)
        if (s.earned) Icon(icon, null, tint = Color.Black.copy(alpha = 0.22f), modifier = Modifier.offset(y = size * 0.018f).size(size * 0.38f))
        Icon(icon, null, tint = if (s.earned) Color.White else c.sub.copy(alpha = 0.6f), modifier = Modifier.size(size * 0.38f))
    }
}

/** "verdient am": Tag, in früheren Jahren mit Jahreszahl. */
fun badgeDate(d: LocalDate, today: LocalDate): String =
    "${d.dayOfMonth}. ${de.schulplaner.ui.wrapped.WrapPeriod.monthShort[d.monthValue - 1]}" + if (d.year == today.year) "" else " ${d.year}"

internal fun minutesText(ms: Long) = StudyLook.short(ms)
