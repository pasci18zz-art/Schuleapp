package de.schulplaner.ui.wrapped

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.schulplaner.app
import de.schulplaner.ui.LocalNavigator
import de.schulplaner.ui.Routes
import de.schulplaner.ui.components.GlassCard
import de.schulplaner.ui.components.GlassIconButton
import de.schulplaner.ui.components.Ic
import de.schulplaner.ui.components.LocalReadOnly
import de.schulplaner.ui.components.Segmented
import de.schulplaner.ui.components.colors
import de.schulplaner.ui.components.rememberNow
import de.schulplaner.ui.components.screenPadding
import de.schulplaner.ui.theme.T
import java.time.LocalDate

/** Von außen gewünschter Rückblick (z. B. vom Hinweis auf der Startseite): wird beim Öffnen gleich abgespielt. */
object WrappedLaunch {
    var pending: Pair<WrapKind, Int>? = null

    fun open(nav: de.schulplaner.ui.AppNavigator, kind: WrapKind, offset: Int) {
        pending = kind to offset
        nav.open(Routes.WRAPPED)
    }

    /** Welcher Rückblick gerade passt (Jahr > Monat > Woche), sonst null. */
    fun offer(today: LocalDate): Pair<WrapKind, Int>? {
        val last = today.lengthOfMonth()
        return when {
            today.monthValue == 12 && today.dayOfMonth >= 20 -> WrapKind.YEAR to 0
            today.monthValue == 1 && today.dayOfMonth <= 7 -> WrapKind.YEAR to -1
            today.dayOfMonth <= 3 -> WrapKind.MONTH to -1
            today.dayOfMonth >= last - 1 -> WrapKind.MONTH to 0
            today.dayOfWeek == java.time.DayOfWeek.SUNDAY -> WrapKind.WEEK to 0
            today.dayOfWeek == java.time.DayOfWeek.MONDAY -> WrapKind.WEEK to -1
            else -> null
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("rueckblick", Context.MODE_PRIVATE)
    fun dismissed(ctx: Context, key: String) = prefs(ctx).getBoolean(key, false)
    fun dismiss(ctx: Context, key: String) = prefs(ctx).edit().putBoolean(key, true).apply()
}

/** Gemeinsame Berechnung für Bildschirm und Hinweis. */
@Composable
fun rememberWrapStats(period: WrapPeriod): WrapStats {
    val repo = LocalContext.current.app.repo
    val sessions by repo.sessions.collectAsStateWithLifecycle()
    val tasks by repo.doneTasksEver.collectAsStateWithLifecycle()
    val exams by repo.exams.collectAsStateWithLifecycle()
    val grades by repo.grades.collectAsStateWithLifecycle()
    val subjects by repo.subjects.collectAsStateWithLifecycle()
    val settings by repo.settings.collectAsStateWithLifecycle()
    val schedule by repo.scheduleData.collectAsStateWithLifecycle()
    val today = rememberNow().toLocalDate()
    val badges = de.schulplaner.ui.progress.rememberProgress().badges
    return remember(period, sessions, tasks, exams, grades, subjects, settings, schedule, today, badges) {
        WrapStats.compute(period, today, sessions, tasks, exams, grades, subjects.associateBy { it.id }, settings, schedule, badges)
    }
}

/** Rückblick-Seite: Zeitraum wählen, Vorschau sehen und als Story abspielen. */
@Composable
fun WrappedScreen() {
    val c = colors
    val nav = LocalNavigator.current
    val readOnly = LocalReadOnly.current
    val today = rememberNow().toLocalDate()
    val launch = remember { WrappedLaunch.pending.also { WrappedLaunch.pending = null } }
    var kind by rememberSaveable { mutableStateOf(launch?.first ?: WrapKind.WEEK) }
    var offset by rememberSaveable { mutableIntStateOf(launch?.second ?: 0) }
    var playing by rememberSaveable { mutableStateOf(launch != null) }
    val period = WrapPeriod.of(kind, today, offset)
    val stats = rememberWrapStats(period)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(screenPadding()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Ic.ChevronLeft, "Zurück", { nav.back() })
        }
        Column(Modifier.padding(horizontal = 6.dp)) {
            Text("WRAPPED", style = T.overline, color = c.accent)
            Text("Rückblick", style = T.hero, color = c.text)
        }
        Segmented(WrapKind.entries.map { it to it.label }, kind, {
            kind = it
            offset = 0
        })
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Ic.ChevronLeft, "Früher", { offset-- }, size = 40.dp)
            Text(period.label, style = T.section, color = c.text, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Box(Modifier.size(40.dp)) {
                if (offset < 0) GlassIconButton(Ic.ChevronRight, "Später", { offset++ }, size = 40.dp)
            }
        }

        // Cover zum Abspielen.
        val cover = slideColors(0)
        Box(
            Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(cover))
                .clickable { playing = true },
        ) {
            StoryBlobs(cover, Modifier.matchParentSize())
            Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
                Text("SCHULPLANER WRAPPED", style = T.overline, color = Color.White.copy(alpha = 0.85f))
                Text(period.headline, style = T.hero.copy(fontSize = 38.sp), color = Color.White)
                Text(period.label, style = T.body, color = Color.White.copy(alpha = 0.85f))
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(18.dp).size(54.dp).clip(CircleShape).background(Color.White),
                contentAlignment = Alignment.Center,
            ) { PlayIcon(Color(0xFF1A1030)) }
        }

        // Kurzübersicht.
        class Tile(val icon: androidx.compose.ui.graphics.vector.ImageVector, val tint: Long, val label: String, val value: String, val detail: String)
        val from = if (stats.studyFrom > period.start && stats.studyMs > 0) "seit ${WrapFmt.date(stats.studyFrom, today)}" else "über ${stats.studySpan} Tage"
        val tiles = buildList {
            add(Tile(Ic.Clock, 0xFF18A974, "Lernzeit", WrapFmt.duration(stats.studyMs), "an ${stats.studyDays} ${if (stats.studyDays == 1) "Tag" else "Tagen"}"))
            add(Tile(Ic.Hourglass, 0xFF2F9FD8, "Ø Lernzeit pro Tag", WrapFmt.duration(stats.studyPerDay), from))
            stats.bestDay?.let { (d, ms) -> add(Tile(Ic.Trophy, 0xFFE09A1F, "Rekordtag", WrapFmt.duration(ms), "am ${WrapFmt.date(d, today)}")) }
            add(Tile(Ic.Check, 0xFFF07B3F, "Aufgaben erledigt", "${stats.tasksDone}", stats.onTimePercent?.let { "$it % pünktlich" } ?: "im Zeitraum"))
            add(Tile(Ic.Calendar, 0xFF3E7BFA, "Schulstunden", "${stats.lessonPeriods}", "= ${WrapFmt.clockHours(stats.lessonMinutes)}"))
            add(Tile(Ic.Exam, 0xFFE5566D, "Klausuren", "${stats.exams}", "geschrieben"))
            stats.averagePoints?.let { add(Tile(Ic.Grades, 0xFF8A5CE0, "Ø Punkte", WrapFmt.one(it), "aus ${stats.grades} ${if (stats.grades == 1) "Note" else "Noten"}")) }
            if (stats.badges.isNotEmpty()) add(Tile(Ic.Trophy, 0xFFB14FD8, "Abzeichen", "${stats.badges.size}", "neu verdient"))
            if (!readOnly) add(Tile(Ic.Sparkle, 0xFFD6336C, "Monster", "${stats.monster}", "= ${WrapFmt.one(stats.monster / 2.0)} Liter"))
        }
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { tile ->
                    GlassCard(Modifier.weight(1f), padding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                        de.schulplaner.ui.components.IconChip(tile.icon, Color(tile.tint), size = 32.dp, solid = true)
                        Text(tile.value, style = T.title.copy(fontSize = 24.sp), color = c.text, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                        Text(tile.label, style = T.label, color = c.text, maxLines = 1)
                        Text(tile.detail, style = T.small, color = c.sub, maxLines = 1)
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
        Box(Modifier.height(90.dp))
    }

    val story = LocalStoryHost.current
    androidx.compose.runtime.DisposableEffect(playing, stats) {
        if (playing) story.show(stats) { playing = false }
        onDispose { story.hide() }
    }
}

/** Hinweis auf der Startseite: "Dein Wochenrückblick ist da". */
@Composable
fun WrappedBanner(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val today = rememberNow().toLocalDate()
    val offer = WrappedLaunch.offer(today) ?: return
    val period = WrapPeriod.of(offer.first, today, offer.second)
    var gone by remember(period.key) { mutableStateOf(WrappedLaunch.dismissed(ctx, period.key)) }
    if (gone) return
    val name = when (offer.first) {
        WrapKind.WEEK -> "Dein Wochenrückblick"
        WrapKind.MONTH -> "Dein ${WrapPeriod.monthNames[period.start.monthValue - 1]}-Rückblick"
        WrapKind.YEAR -> "Dein Jahresrückblick ${period.start.year}"
    }
    val cols = slideColors(0)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(cols))
            .clickable { WrappedLaunch.open(nav, offer.first, offer.second) }
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Ic.Sparkle, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = T.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = Color.White, maxLines = 1)
            Text("Antippen zum Abspielen", style = T.small, color = Color.White.copy(alpha = 0.85f))
        }
        Icon(
            Ic.Close,
            "Ausblenden",
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(34.dp).clip(CircleShape).clickable {
                WrappedLaunch.dismiss(ctx, period.key)
                gone = true
            }.padding(8.dp),
        )
    }
}

@Composable
internal fun PlayIcon(color: Color) {
    androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.22f, size.height * 0.1f)
            lineTo(size.width * 0.92f, size.height * 0.5f)
            lineTo(size.width * 0.22f, size.height * 0.9f)
            close()
        }
        drawPath(p, color)
    }
}

/** Teilt ein Bild (PNG) über das Android-Teilen-Menü. */
internal fun shareImage(ctx: Context, bitmap: android.graphics.Bitmap) {
    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
    val file = java.io.File(dir, "rueckblick.png")
    file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, "Rückblick teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
