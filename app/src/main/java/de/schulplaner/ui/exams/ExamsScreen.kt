package de.schulplaner.ui.exams

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.schulplaner.app
import de.schulplaner.data.Exam
import de.schulplaner.data.ExamTopic
import de.schulplaner.data.Grade
import de.schulplaner.data.Subject
import de.schulplaner.domain.Fmt
import de.schulplaner.domain.Schedule
import de.schulplaner.ui.LocalNavigator
import de.schulplaner.ui.Routes
import de.schulplaner.ui.components.EmptyHint
import de.schulplaner.ui.components.GlassCard
import de.schulplaner.ui.components.GlassIconButton
import de.schulplaner.ui.components.Ic
import de.schulplaner.ui.components.Pill
import de.schulplaner.ui.components.ProgressBar
import de.schulplaner.ui.components.ScreenHeader
import de.schulplaner.ui.components.SectionTitle
import de.schulplaner.ui.components.colors
import de.schulplaner.ui.components.rememberNow
import de.schulplaner.ui.components.screenPadding
import de.schulplaner.ui.components.subjectColor
import de.schulplaner.ui.theme.T
import java.time.LocalDate

@Composable
fun ExamsScreen() {
    val nav = LocalNavigator.current
    val repo = LocalContext.current.app.repo
    val exams by repo.exams.collectAsStateWithLifecycle()
    val subjects by repo.subjects.collectAsStateWithLifecycle()
    val topics by repo.topics.collectAsStateWithLifecycle()
    val grades by repo.grades.collectAsStateWithLifecycle()
    val schedule by repo.scheduleData.collectAsStateWithLifecycle()
    val today = rememberNow().toLocalDate()
    var create by remember { mutableStateOf<Exam?>(null) }
    val readOnly = de.schulplaner.ui.components.LocalReadOnly.current

    val subjectMap = subjects.associateBy { it.id }
    val gradeMap = grades.associateBy { it.id }
    // Vorbei = die Stunde der Klausur ist zu Ende (nicht erst am nächsten Tag).
    val now = rememberNow()
    val upcoming = exams.filter { !de.schulplaner.domain.Timing.examOver(it, now, schedule) }.sortedBy { it.date }
    val past = exams.filter { de.schulplaner.domain.Timing.examOver(it, now, schedule) }.sortedByDescending { it.date }
    var showPast by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = screenPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader(title = "Klausuren", overline = "${upcoming.size} anstehend") {
                if (!readOnly) GlassIconButton(Ic.Plus, "Klausur hinzufügen", {
                    val first = subjects.firstOrNull()
                    val next = first?.let { Schedule.nextOccurrence(it.id, today, schedule) }
                    create = Exam(
                        subjectId = first?.id ?: "",
                        date = (next?.date ?: today.plusDays(7)).toEpochDay(),
                        period = next?.firstPeriod,
                    )
                }, filled = true)
            }
        }
        if (exams.isEmpty()) {
            item {
                GlassCard { EmptyHint(Ic.Exam, "Noch keine Klausuren eingetragen") }
            }
        }
        upcoming.firstOrNull()?.let { e ->
            item(key = "naechste") { NextExamCard(e, subjectMap[e.subjectId], topics, today) { nav.open(Routes.exam(e.id)) } }
        }
        items(upcoming.drop(1), key = { it.id }) { e ->
            ExamCard(e, subjectMap[e.subjectId], topics, null, today) { nav.open(Routes.exam(e.id)) }
        }
        if (past.isNotEmpty()) {
            item {
                // Eingeklappt, damit man sich auf das Nächste konzentrieren kann.
                androidx.compose.foundation.layout.Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                        .clickable { showPast = !showPast }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { SectionTitle("Vergangen (${past.size})") }
                    androidx.compose.material3.Icon(
                        if (showPast) Ic.ChevronDown else Ic.ChevronRight,
                        if (showPast) "Einklappen" else "Aufklappen",
                        tint = de.schulplaner.ui.components.colors.sub,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (showPast) {
                items(past, key = { it.id }) { e ->
                    ExamCard(e, subjectMap[e.subjectId], topics, e.gradeId?.let { gradeMap[it] }, today, dim = true) { nav.open(Routes.exam(e.id)) }
                }
            }
        }
    }

    create?.let { e ->
        ExamEditSheet(e, isNew = true, onDismiss = { create = null }, onSaved = { nav.open(Routes.exam(it.id)) })
    }
}

/** Die nächste Klausur groß: Countdown, Fach, Lernstand als Ring. */
@Composable
private fun NextExamCard(e: Exam, subject: Subject?, topics: List<ExamTopic>, today: LocalDate, onClick: () -> Unit) {
    val white = androidx.compose.ui.graphics.Color.White
    val soft = white.copy(alpha = 0.82f)
    val date = LocalDate.ofEpochDay(e.date)
    val days = Fmt.daysUntil(today, date)
    val ts = topics.filter { it.examId == e.id }
    val done = ts.count { it.done }
    de.schulplaner.ui.components.HeroCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Text("NÄCHSTE ${e.type.uppercase()}", style = T.overline, color = soft)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (days > 0) {
                        Text("$days", style = T.bigNumber, color = white)
                        Text(if (days == 1L) "Tag" else "Tage", style = T.section, color = soft, modifier = Modifier.padding(bottom = 9.dp))
                    } else {
                        Text("Heute", style = T.bigNumber.copy(fontSize = T.bigNumber.fontSize * 0.8f), color = white)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    de.schulplaner.ui.components.SubjectIcon(subject, 19.dp, tint = white)
                    Text(subject?.name ?: "?", style = T.section.copy(fontSize = T.section.fontSize * 1.15f), color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (ts.isNotEmpty()) {
                val p = done.toFloat() / ts.size
                de.schulplaner.ui.components.ProgressRing(p, white, size = 84.dp, stroke = 8.dp, track = white.copy(alpha = 0.24f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(p * 100).toInt()} %", style = T.section, color = white)
                        Text("gelernt", style = T.small.copy(fontSize = T.small.fontSize * 0.85f), color = soft)
                    }
                }
            }
        }
        Text(
            listOfNotNull(e.title.ifBlank { null }, Fmt.dayDate(date), e.period?.let { "$it. Std" }).joinToString(" · "),
            style = T.small.copy(fontSize = T.label.fontSize),
            color = soft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ExamCard(e: Exam, subject: Subject?, topics: List<ExamTopic>, grade: Grade?, today: LocalDate, dim: Boolean = false, onClick: () -> Unit) {
    val c = colors
    val date = LocalDate.ofEpochDay(e.date)
    val days = Fmt.daysUntil(today, date)
    val ts = topics.filter { it.examId == e.id }
    val progress = if (ts.isEmpty()) 0f else ts.count { it.done }.toFloat() / ts.size
    val color = subjectColor(subject?.color)
    // Je näher die Klausur, desto röter die Tage-Kachel.
    val urgent = de.schulplaner.ui.components.urgencyColor(de.schulplaner.ui.components.examUrgency(days))
    val boxColor = if (!dim && grade == null) urgent.copy(alpha = 0.2f) else color.copy(alpha = c.tint)
    GlassCard(Modifier.fillMaxWidth().alpha(if (dim) 0.75f else 1f), padding = PaddingValues(14.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(
                Modifier.size(56.dp).clip(RoundedCornerShape(19.dp)).background(boxColor),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (grade != null) {
                    Text("${grade.points}", style = T.section.copy(fontSize = T.section.fontSize * 1.25f), color = c.text)
                    Text("P", style = T.small, color = c.sub)
                } else if (!dim) {
                    Text("$days", style = T.section.copy(fontSize = T.section.fontSize * 1.25f), color = urgent)
                    Text(if (days == 1L) "Tag" else "Tage", style = T.small, color = c.sub)
                } else {
                    Text("–", style = T.section, color = c.sub)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    de.schulplaner.ui.components.SubjectIcon(subject, 17.dp)
                    Text(subject?.name ?: "?", style = T.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (e.type != "Klausur") Pill(e.type, c.line, c.sub)
                }
                Text(
                    listOfNotNull(e.title.ifBlank { null }, Fmt.dayDate(date), e.period?.let { "$it. Std" }).joinToString(" · "),
                    style = T.small,
                    color = c.sub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!dim && ts.isNotEmpty()) ProgressBar(progress, color)
            }
        }
    }
}
