package de.schulplaner.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.schulplaner.app
import de.schulplaner.data.Task
import de.schulplaner.domain.Fmt
import de.schulplaner.ui.components.AttachmentStrip
import de.schulplaner.ui.components.AppSheet
import de.schulplaner.ui.components.CheckCircle
import de.schulplaner.ui.components.FormGroup
import de.schulplaner.ui.components.KindIcons
import de.schulplaner.ui.components.Pill
import de.schulplaner.ui.components.ProgressBar
import de.schulplaner.ui.components.SubjectIcon
import de.schulplaner.ui.components.colors
import de.schulplaner.ui.components.subjectColor
import de.schulplaner.ui.theme.T
import java.time.LocalDate

/** Aufgabe ansehen (aus Stundenplan und Kalender). Unterpunkte lassen sich direkt abhaken. */
@Composable
fun TaskViewSheet(task: Task, onDismiss: () -> Unit) {
    val c = colors
    val repo = LocalContext.current.app.repo
    val subjects by repo.subjects.collectAsStateWithLifecycle()
    val attachments by repo.attachments.collectAsStateWithLifecycle()
    val kinds by repo.taskKinds.collectAsStateWithLifecycle()
    val topics by repo.topics.collectAsStateWithLifecycle()
    val subject = subjects.firstOrNull { it.id == task.subjectId }
    val kind = kindOf(task.type, kinds)
    val files = attachments.filter { it.ownerId == task.id }
    val steps = topics.filter { it.examId == task.id }.sortedBy { it.sortOrder }
    val today = LocalDate.now()
    var askFinish by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val readOnly = de.schulplaner.ui.components.LocalReadOnly.current
    val undo = de.schulplaner.ui.components.LocalUndo.current
    val pins by repo.dailyPins.collectAsStateWithLifecycle()
    fun pinned(stepId: String?) = pins.any { it.taskId == task.id && it.stepId == stepId && !it.hidden }

    AppSheet(onDismiss = onDismiss) { close ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (subject != null) SubjectIcon(subject, 18.dp)
            Text(subject?.name ?: "Ohne Fach", style = T.label, color = c.sub, modifier = Modifier.weight(1f))
            Icon(KindIcons.of(kind.icon), null, tint = c.sub, modifier = Modifier.size(18.dp))
            Text(kind.name, style = T.label, color = c.sub)
            if (!readOnly && !task.done) de.schulplaner.ui.today.PinTodayButton(pinned(null)) { repo.togglePin(task.id, null) }
        }
        Text(
            task.title,
            style = T.title.copy(fontSize = T.section.fontSize * 1.4f, textDecoration = if (task.done) TextDecoration.LineThrough else null),
            color = if (task.done) c.sub else c.text,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            task.dueDate?.let { Pill("fällig ${Fmt.dayDate(LocalDate.ofEpochDay(it))}", c.accentSoft, c.accent) }
            if (task.done) Pill("erledigt", c.line, c.sub)
            else if (task.dueDate != null && task.dueDate < today.toEpochDay()) Pill("überfällig", c.warnSoft, c.warn)
        }
        if (task.description.isNotBlank()) {
            Text(task.description, style = T.bodyRegular, color = c.text, modifier = Modifier.padding(top = 4.dp))
        }
        // Lernzettel: Reiter "Unterpunkte | Fragen" (Fragen sind dieselben wie in der Klausur).
        val lzExam = de.schulplaner.ui.exams.Questions.examOfTask(task.id)
        var questionTab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        if (lzExam != null) {
            de.schulplaner.ui.components.MiniSegmented(
                listOf(false to "Unterpunkte", true to de.schulplaner.ui.exams.questionsLabel(de.schulplaner.ui.exams.openQuestionCount(lzExam))),
                questionTab,
                { questionTab = it },
                Modifier.fillMaxWidth(),
            )
        }
        if (lzExam != null && questionTab) {
            de.schulplaner.ui.exams.QuestionsEditor(lzExam, framed = true)
        } else if (steps.isNotEmpty()) {
            val p = steps.count { it.done } * 100 / steps.size
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Unterpunkte", style = T.label, color = c.sub, modifier = Modifier.weight(1f))
                    Text("$p %", style = T.label, color = if (p == 100) c.good else c.accent)
                }
                ProgressBar(p / 100f, subjectColor(subject?.color))
                FormGroup {
                    steps.forEachIndexed { i, st ->
                        if (i > 0) de.schulplaner.ui.components.FormDivider()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (i % 2 == 1) c.text.copy(alpha = if (c.isDark) 0.045f else 0.035f) else androidx.compose.ui.graphics.Color.Transparent)
                                .padding(end = 12.dp, top = 9.dp, bottom = 9.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            androidx.compose.foundation.layout.Box(Modifier.size(40.dp, 22.dp).wrapContentSize(unbounded = true)) { CheckCircle(st.done, {
                                repo.saveTopic(st.copy(done = !st.done))
                                // Letzter Unterpunkt abgehakt: Aufgabe abschließen?
                                if (!task.done && !st.done && !readOnly && steps.all { it.done || it.id == st.id }) askFinish = true
                            }, square = true, size = 22.dp, checkedColor = c.good) }
                            Text(
                                st.text,
                                style = T.body.copy(lineHeight = 21.sp, textDecoration = if (st.done) TextDecoration.LineThrough else null),
                                color = if (st.done) c.sub else c.text,
                                modifier = Modifier.weight(1f).padding(top = 1.dp, start = 4.dp),
                            )
                            if (!readOnly && !st.done) androidx.compose.foundation.layout.Box(Modifier.offset(y = (-4).dp)) { de.schulplaner.ui.today.PinStepButton(pinned(st.id)) { repo.togglePin(task.id, st.id) } }
                        }
                    }
                }
            }
        }
        if (files.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Anhänge", style = T.label, color = c.sub)
                AttachmentStrip(files, editable = false)
            }
        }
        if (askFinish) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { askFinish = false },
                title = { Text("Aufgabe abschließen?") },
                text = { Text("Alle Unterpunkte sind erledigt.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        askFinish = false
                        repo.setTaskDone(task, true)
                        undo.show("Erledigt") { repo.setTaskDone(task, false) }
                        close()
                    }) { Text("Ja") }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { askFinish = false }) { Text("Nein") } },
            )
        }
    }
}
