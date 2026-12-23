package de.schulplaner.ui.progress

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.schulplaner.app
import de.schulplaner.domain.Fmt
import de.schulplaner.domain.Progress
import de.schulplaner.domain.Schedule
import de.schulplaner.ui.LocalNavigator
import de.schulplaner.ui.components.AppSheet
import de.schulplaner.ui.components.GlassCard
import de.schulplaner.ui.components.GlassIconButton
import de.schulplaner.ui.components.HeroCard
import de.schulplaner.ui.components.Ic
import de.schulplaner.ui.components.LocalConfetti
import de.schulplaner.ui.components.LocalReadOnly
import de.schulplaner.ui.components.ProgressBar
import de.schulplaner.ui.components.ScreenHeader
import de.schulplaner.ui.components.Stepper
import de.schulplaner.ui.components.appear
import de.schulplaner.ui.components.colors
import de.schulplaner.ui.components.screenPadding
import de.schulplaner.ui.theme.T
import kotlinx.coroutines.delay
import java.time.LocalDate

/** Seite "Dein Fortschritt": Level, Tagesringe, Serie mit Lernkalender und Abzeichen. */
@Composable
fun ProgressScreen() {
    val c = colors
    val nav = LocalNavigator.current
    val repo = LocalContext.current.app.repo
    val readOnly = LocalReadOnly.current
    val s = rememberProgress()
    var open by remember { mutableStateOf<Progress.BadgeState?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(screenPadding()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Ic.ChevronLeft, "Zurück", { nav.back() })
        }
        ScreenHeader(title = "Fortschritt", overline = "${s.badges.count { it.earned }} von ${s.badges.size} Abzeichen", top = 2.dp)

        HeroCard(Modifier.fillMaxWidth().appear(0)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Text("${s.level.number}", style = T.bigNumber.copy(fontSize = if (s.level.number > 99) 30.sp else 40.sp), color = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text("LEVEL", style = T.overline, color = Color.White.copy(alpha = 0.8f))
                    Text(s.level.title, style = T.title.copy(fontSize = 25.sp), color = Color.White, maxLines = 1)
                }
            }
            ProgressBar(s.level.part, Color.White, Modifier.padding(top = 16.dp), height = 8.dp, track = Color.White.copy(alpha = 0.25f))
            Text(
                "Noch ${s.level.to - s.level.points} Punkte bis Level ${s.level.number + 1}",
                style = T.small,
                color = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        GlassCard(Modifier.fillMaxWidth().appear(1), padding = PaddingValues(18.dp)) {
            Text("Heute", style = T.section, color = c.text, modifier = Modifier.padding(bottom = 14.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                DayRings(s.rings, 128.dp)
                RingLegend(s.rings, Modifier.weight(1f))
            }
            if (!readOnly) {
                Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tagesziel", style = T.body, color = c.text)
                        Text("Minuten Lernzeit pro Tag", style = T.small, color = c.sub)
                    }
                    Stepper(
                        "${s.goalMinutes}",
                        onMinus = { repo.setSetting(Progress.GOAL_KEY, (s.goalMinutes - 5).coerceAtLeast(5).toString()) },
                        onPlus = { repo.setSetting(Progress.GOAL_KEY, (s.goalMinutes + 5).coerceAtMost(600).toString()) },
                    )
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth().appear(2), padding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (s.streak == 1) "1 Lerntag in Folge" else "${s.streak} Lerntage in Folge", style = T.section, color = c.text)
                    Text("Wochenenden und Ferien unterbrechen nicht", style = T.small, color = c.sub)
                }
                StreakChip(s.streak)
            }
            Heatmap(s.perDay, s.today, s.goalMinutes, Modifier.padding(top = 16.dp))
        }

        // Zuletzt verdient: die neuesten zuerst.
        val recent = s.badges.filter { it.earned }.sortedByDescending { it.earnedOn }.take(3)
        if (recent.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth().appear(3), padding = PaddingValues(18.dp)) {
                Text("Zuletzt verdient", style = T.section, color = c.text, modifier = Modifier.padding(bottom = 6.dp))
                recent.forEach { b ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { open = b }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        BadgeMedal(b, 52.dp)
                        Column(Modifier.weight(1f)) {
                            Text(b.title, style = T.body, color = c.text)
                            Text(b.about, style = T.small, color = c.sub)
                        }
                        Text(b.earnedOn?.let { badgeDate(it, s.today) } ?: "", style = T.label, color = c.accent)
                    }
                }
            }
        }

        Progress.Group.entries.forEachIndexed { gi, group ->
            val list = s.badges.filter { it.badge.group == group }
            GlassCard(Modifier.fillMaxWidth().appear(4 + gi), padding = PaddingValues(horizontal = 10.dp, vertical = 18.dp)) {
                Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(group.title, style = T.section, color = c.text, modifier = Modifier.weight(1f))
                    Text("${list.count { it.earned }}/${list.size}", style = T.label, color = c.sub)
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val per = if (maxWidth > 520.dp) 6 else 4
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Verdiente zuerst, dann was am nächsten dran ist.
                        list.sortedWith(compareByDescending<Progress.BadgeState> { it.earned }.thenByDescending { it.part }).chunked(per).forEach { row ->
                            Row {
                                row.forEach { b -> BadgeCell(b, s.today, Modifier.weight(1f)) { open = b } }
                                repeat(per - row.size) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }

    open?.let { b ->
        AppSheet(onDismiss = { open = null }) { _ ->
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BadgeMedal(b, 132.dp)
                Text(b.title, style = T.title.copy(fontSize = 24.sp), color = c.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                Text(b.about, style = T.body, color = c.sub, textAlign = TextAlign.Center)
                val on = b.earnedOn
                if (on != null) {
                    val ago = java.time.temporal.ChronoUnit.DAYS.between(on, s.today)
                    Text("${tierNames[b.badge.tier]} · verdient am ${Fmt.full(on)}${if (on.year == s.today.year) "" else " ${on.year}"}", style = T.label, color = c.good, textAlign = TextAlign.Center)
                    Text(
                        when (ago) { 0L -> "Heute"; 1L -> "Gestern"; else -> "Vor $ago Tagen" },
                        style = T.small,
                        color = c.sub,
                    )
                } else if (!b.hidden) {
                    ProgressBar(b.part, c.accent, Modifier.padding(top = 8.dp, start = 40.dp, end = 40.dp), height = 8.dp)
                    Text("${b.value.coerceAtMost(b.badge.target)} von ${b.badge.target} ${b.badge.unit}".trim(), style = T.label, color = c.accent)
                }
            }
        }
    }
}

/** Ein Abzeichen im Raster: Medaille, Name und darunter der Tag oder der Stand. */
@Composable
private fun BadgeCell(b: Progress.BadgeState, today: LocalDate, modifier: Modifier, onClick: () -> Unit) {
    val c = colors
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BadgeMedal(b, 64.dp)
        Text(
            b.title,
            style = T.smallBold.copy(fontSize = 11.sp, lineHeight = 13.sp),
            color = if (b.earned) c.text else c.sub,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
        )
        Text(
            b.earnedOn?.let { badgeDate(it, today) } ?: if (b.hidden) "geheim" else "${b.value.coerceAtMost(b.badge.target)}/${b.badge.target}",
            style = T.small.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
            color = if (b.earned) c.accent else c.sub.copy(alpha = 0.8f),
            maxLines = 1,
        )
    }
}

/** Lernkalender: ein Kästchen pro Tag, je dunkler, desto mehr gelernt. */
@Composable
private fun Heatmap(perDay: Map<LocalDate, Long>, today: LocalDate, goalMinutes: Int, modifier: Modifier = Modifier) {
    val c = colors
    val empty = c.sub.copy(alpha = 0.13f)
    val strong = c.accent
    val weak = lerp(if (c.isDark) Color(0xFF1B1F27) else Color.White, strong, 0.32f)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val weeks = (maxWidth / 19.dp).toInt().coerceIn(10, 40)
        val cell = maxWidth / weeks
        val monday = Schedule.mondayOf(today)
        Column {
            Canvas(Modifier.fillMaxWidth().height(cell * 7)) {
                val w = size.width / weeks
                val pad = w * 0.1f
                for (x in 0 until weeks) {
                    val start = monday.minusWeeks((weeks - 1 - x).toLong())
                    for (y in 0 until 7) {
                        val d = start.plusDays(y.toLong())
                        if (d.isAfter(today)) continue
                        val min = (perDay[d] ?: 0L) / 60_000f
                        val f = (min / (goalMinutes * 1.4f)).coerceIn(0f, 1f)
                        val at = Offset(x * w + pad, y * w + pad)
                        val box = Size(w - 2 * pad, w - 2 * pad)
                        val r = CornerRadius(w * 0.24f)
                        drawRoundRect(if (min < 1f) empty else lerp(weak, strong, f), at, box, r)
                        if (d == today) {
                            drawRoundRect(c.text.copy(alpha = 0.7f), at, box, r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx()))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Letzte $weeks Wochen", style = T.small, color = c.sub, modifier = Modifier.weight(1f))
                Text("weniger", style = T.small, color = c.sub)
                listOf(empty, weak, lerp(weak, strong, 0.5f), strong).forEach { Box(Modifier.size(11.dp).clip(RoundedCornerShape(3.dp)).background(it)) }
                Text("mehr", style = T.small, color = c.sub)
            }
        }
    }
}

/** Merkt neu verdiente Abzeichen und feiert sie kurz oben im Bild. */
@Composable
fun BadgeWatcher(modifier: Modifier = Modifier) {
    if (LocalReadOnly.current) return
    val c = colors
    val repo = LocalContext.current.app.repo
    val settings by repo.settings.collectAsStateWithLifecycle()
    val s = rememberProgress()
    val confetti = LocalConfetti.current
    var ready by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf<List<Progress.BadgeState>>(emptyList()) }
    var visible by remember { mutableStateOf(false) }
    // Erst wenn alle Daten geladen sind, sonst sähe jedes Abzeichen neu aus.
    LaunchedEffect(Unit) {
        delay(3500)
        ready = true
    }
    val fresh = if (ready && settings.isNotEmpty()) Progress.unsaved(s.badges, settings) else emptyList()
    val key = fresh.joinToString(",") { it.badge.id }
    LaunchedEffect(key) {
        if (fresh.isEmpty()) return@LaunchedEffect
        // Neueste zuerst; gespeichert wird der wirkliche Tag, nicht der von heute.
        show = fresh.sortedByDescending { it.earnedOn }
        fresh.forEach { repo.setSetting(Progress.BADGE_PREFIX + it.badge.id, it.earnedOn!!.toEpochDay().toString()) }
        visible = true
        confetti.celebrate()
    }
    // Früher wurde immer der Tag des Entdeckens gespeichert: still auf den wirklichen Tag berichtigen.
    val wrong = if (ready && settings.isNotEmpty()) Progress.misdated(s.badges, settings) else emptyList()
    LaunchedEffect(wrong.joinToString(",") { it.badge.id }) {
        wrong.forEach { repo.setSetting(Progress.BADGE_PREFIX + it.badge.id, it.earnedOn!!.toEpochDay().toString()) }
    }
    LaunchedEffect(visible) {
        if (visible) {
            delay(5200)
            visible = false
        }
    }
    AnimatedVisibility(
        visible,
        modifier.statusBarsPadding().padding(top = 10.dp, start = 16.dp, end = 16.dp),
        enter = slideInVertically(spring(dampingRatio = 0.65f, stiffness = 300f)) { -it * 2 } + fadeIn(),
        exit = slideOutVertically(tween(260)) { -it * 2 } + fadeOut(),
    ) {
        val first = show.firstOrNull() ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(26.dp)
        val pop by animateFloatAsState(if (visible) 1f else 0.6f, spring(dampingRatio = 0.4f), label = "badge-pop")
        Row(
            Modifier.shadow(16.dp, shape).clip(shape).background(c.sheet).clickable { visible = false }.padding(start = 12.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BadgeMedal(first, 48.dp * pop.coerceIn(0.5f, 1.15f))
            Column {
                Text(if (show.size == 1) "Neues Abzeichen" else "${show.size} Abzeichen freigeschaltet", style = T.small, color = c.sub)
                Text(if (show.size == 1) first.badge.title else "Unter „Dein Tag“ ansehen", style = T.section, color = c.text)
            }
        }
    }
}
