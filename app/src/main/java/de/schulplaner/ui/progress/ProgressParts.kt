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
    val lessons = Color(0xFF3E7BFA) to Color(0xFF35C2E8)
    val tasks = Color(0xFFFF7A45) to Color(0xFFFFB938)
    val study = Color(0xFF18A974) to Color(0xFF8BD94E)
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
    val sessions by repo.sessions.collectAsStateWithLifecycle()
    val exams by repo.exams.collectAsStateWithLifecycle()
    val grades by repo.grades.collectAsStateWithLifecycle()
    val settings by repo.settings.collectAsStateWithLifecycle()
    val now = rememberNow()
    return remember(schedule, tasks, sessions, exams, grades, settings, now) {
        val ms = System.currentTimeMillis()
        val goal = Progress.goalMinutes(settings)
        val badges = Progress.badges(now, ms, schedule, sessions, tasks, exams, grades, settings)
        val perDay = Progress.perDay(sessions, ms)
        ProgressState(
            today = now.toLocalDate(),
            rings = Progress.rings(now, ms, schedule, tasks, sessions, goal),
            streak = Progress.streak(perDay, now.toLocalDate(), schedule),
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

/** Drei ineinanderliegende Ringe: Unterricht (außen), Aufgaben, Lernzeit (innen). Beim Öffnen füllen sie sich. */
@Composable
fun DayRings(r: Progress.Rings, size: Dp, modifier: Modifier = Modifier) {
    val c = colors
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val spec = tween<Float>(1100, easing = FastOutSlowInEasing)
    val a by animateFloatAsState(if (shown) r.lessonPart else 0f, spec, label = "r1")
    val b by animateFloatAsState(if (shown) r.taskPart else 0f, spec, label = "r2")
    val d by animateFloatAsState(if (shown) r.studyPart else 0f, spec, label = "r3")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = this.size.width * 0.115f
            val gap = stroke * 0.24f
            listOf(RingLook.lessons to a, RingLook.tasks to b, RingLook.study to d).forEachIndexed { i, (cols, part) ->
                val inset = stroke / 2 + i * (stroke + gap)
                val arc = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
                val at = Offset(inset, inset)
                drawArc(cols.first.copy(alpha = if (c.isDark) 0.22f else 0.15f), 0f, 360f, false, at, arc, style = Stroke(stroke))
                if (part > 0.001f) {
                    // Verlauf läuft mit dem Bogen; um 90° gedreht, damit er oben beginnt.
                    rotate(-90f) {
                        drawArc(
                            Brush.sweepGradient(0f to cols.first, 0.92f to cols.second, 1f to cols.first),
                            0f, 360f * part, false, at, arc, style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                }
            }
        }
        if (r.complete) Icon(Ic.Check, "Alles geschafft", tint = c.good, modifier = Modifier.size(size * 0.2f))
    }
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

fun badgeIcon(b: Progress.Badge): ImageVector = when (b) {
    Progress.Badge.FIRST -> Sym.Star
    Progress.Badge.STREAK3, Progress.Badge.STREAK7, Progress.Badge.STREAK21 -> Ic.Flame
    Progress.Badge.HOURS10, Progress.Badge.HOURS50, Progress.Badge.HOURS100 -> Ic.Hourglass
    Progress.Badge.MARATHON -> Ic.Bolt
    Progress.Badge.EARLY -> Ic.Sun
    Progress.Badge.NIGHT -> Ic.Moon
    Progress.Badge.SUBJECTS -> Ic.Layers
    Progress.Badge.TASKS10 -> Ic.Tasks
    Progress.Badge.CLEAN -> Ic.Sparkle
    Progress.Badge.EXAM3 -> Ic.Exam
    Progress.Badge.GRADE13, Progress.Badge.GRADE15 -> Ic.Trophy
}

private fun badgeColors(b: Progress.Badge): Pair<Color, Color> = when (b) {
    Progress.Badge.FIRST -> Color(0xFF6C7BFF) to Color(0xFF9C6BFF)
    Progress.Badge.STREAK3 -> Color(0xFFFFA63D) to Color(0xFFF2742B)
    Progress.Badge.STREAK7 -> Color(0xFFFF7A3D) to Color(0xFFE0384A)
    Progress.Badge.STREAK21 -> Color(0xFFE8416F) to Color(0xFF8E3BD8)
    Progress.Badge.HOURS10 -> Color(0xFF4BC1B4) to Color(0xFF1C8E9C)
    Progress.Badge.HOURS50 -> Color(0xFF3F9BF0) to Color(0xFF3659D6)
    Progress.Badge.HOURS100 -> Color(0xFFF3C141) to Color(0xFFD6872A)
    Progress.Badge.MARATHON -> Color(0xFFFFC53D) to Color(0xFFF08A24)
    Progress.Badge.EARLY -> Color(0xFFFFC46B) to Color(0xFFFF7D7D)
    Progress.Badge.NIGHT -> Color(0xFF5560C9) to Color(0xFF2A2F78)
    Progress.Badge.SUBJECTS -> Color(0xFFE76BB0) to Color(0xFF9A4FE0)
    Progress.Badge.TASKS10 -> Color(0xFF63C76B) to Color(0xFF24935C)
    Progress.Badge.CLEAN -> Color(0xFF59C9F0) to Color(0xFF3B86E8)
    Progress.Badge.EXAM3 -> Color(0xFFEF7E6B) to Color(0xFFCB3F5B)
    Progress.Badge.GRADE13 -> Color(0xFFB9C4D6) to Color(0xFF7686A3)
    Progress.Badge.GRADE15 -> Color(0xFFFFD75E) to Color(0xFFE09A1F)
}

/** Medaille: verdient farbig mit Glanz, sonst grau mit Fortschritt als Bogen. */
@Composable
fun BadgeMedal(s: Progress.BadgeState, size: Dp) {
    val c = colors
    val (a, b) = badgeColors(s.badge)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.width / 2
            val m = Offset(r, r)
            if (s.earned) {
                // Gezackter Rand wie bei einer Plakette.
                for (i in 0 until 12) {
                    val ang = Math.toRadians(i * 30.0)
                    drawCircle(b, r * 0.2f, Offset(m.x + (kotlin.math.cos(ang) * r * 0.78f).toFloat(), m.y + (kotlin.math.sin(ang) * r * 0.78f).toFloat()))
                }
                drawCircle(b, r * 0.86f, m)
                drawCircle(Brush.linearGradient(listOf(a, b), Offset(0f, 0f), Offset(r * 2, r * 2)), r * 0.76f, m)
                drawArc(Color.White.copy(alpha = 0.45f), 190f, 80f, false, Offset(r * 0.36f, r * 0.36f), Size(r * 1.28f, r * 1.28f), style = Stroke(r * 0.06f, cap = StrokeCap.Round))
            } else {
                drawCircle(c.sub.copy(alpha = 0.12f), r * 0.86f, m)
                val w = r * 0.1f
                val at = Offset(r * 0.14f + w / 2, r * 0.14f + w / 2)
                val arc = Size(r * 1.72f - w, r * 1.72f - w)
                if (s.part > 0f) drawArc(a, -90f, 360f * s.part, false, at, arc, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        Icon(badgeIcon(s.badge), null, tint = if (s.earned) Color.White else c.sub.copy(alpha = 0.7f), modifier = Modifier.size(size * 0.38f))
    }
}

internal fun minutesText(ms: Long) = StudyLook.short(ms)
