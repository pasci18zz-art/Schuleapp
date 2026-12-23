package de.schulplaner.data

import de.schulplaner.domain.ScheduleData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Zentrale Stelle für alle Daten. Schreibvorgänge laufen im App-Scope,
 * damit sie nicht abbrechen, wenn ein Bildschirm geschlossen wird.
 */
class Repository(
    private val db: AppDatabase,
    private val scope: CoroutineScope,
    val files: AttachmentStore,
) {
    private val dao = db.dao()

    private fun <T> Flow<List<T>>.state(): StateFlow<List<T>> =
        stateIn(scope, SharingStarted.Eagerly, emptyList())

    val subjects = dao.subjects().state()
    val terms = dao.terms().state()
    val categories = dao.categories().state()
    val grades = dao.grades().state()
    val subjectTerms = dao.subjectTerms().state()
    val slots = dao.slots().state()
    val periods = dao.periods().state()
    val overrides = dao.overrides().state()
    val holidays = dao.holidays().state()
    val tasks = dao.tasks().state()
    val exams = dao.exams().state()
    val topics = dao.topics().state()

    /** Jemals erledigte Aufgaben, auch längst aufgeräumte. */
    val doneTasksEver = dao.doneTasksEver().state()
    val notes = dao.notes().state()
    val events = dao.events().state()
    val letters = dao.letters().state()
    val attachments = dao.attachments().state()

    val sessions = dao.sessions().state()

    /** Die laufende oder pausierte Lernsession (höchstens eine). */
    val currentStudy: StateFlow<StudySession?> = sessions
        .map { list -> list.firstOrNull { !it.finished } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val settings: StateFlow<Map<String, String>> = dao.settings()
        .map { list -> list.associate { it.id to it.value } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    private fun buildSchedule(
        s: List<Subject>,
        sl: List<LessonSlot>,
        p: List<PeriodTime>,
        ov: List<LessonOverride>,
        h: List<Holiday>,
        st: Map<String, String>,
        ev: List<Event> = emptyList(),
    ) = ScheduleData(
        subjects = s.associateBy { it.id },
        slots = sl.filter { slot -> slot.isFree || s.any { it.id == slot.subjectId } },
        periods = p,
        overrides = ov.associateBy { it.id },
        holidays = h,
        abEnabled = st[SettingKeys.AB_ENABLED] == "true",
        abReference = st[SettingKeys.AB_REFERENCE]?.toLongOrNull(),
        events = ev,
    )

    val scheduleData: StateFlow<ScheduleData> = combine(
        combine(subjects, slots, periods) { s, sl, p -> Triple(s, sl, p) },
        overrides,
        holidays,
        settings,
        events,
    ) { (s, sl, p), ov, h, st, ev ->
        buildSchedule(s, sl, p, ov, h, st, ev)
    }.stateIn(scope, SharingStarted.Eagerly, ScheduleData())

    /** Alles, was Widgets brauchen – direkt aus der Datenbank (auch wenn die App gerade erst startet). */
    class Snapshot(
        val schedule: ScheduleData,
        val tasks: List<Task>,
        val kinds: List<TaskKind>,
        val sessions: List<StudySession>,
        val settings: Map<String, String>,
        val exams: List<Exam> = emptyList(),
        val topics: List<ExamTopic> = emptyList(),
    ) {
        val current: StudySession? get() = sessions.firstOrNull { !it.finished }
    }

    suspend fun snapshot(): Snapshot {
        val st = dao.settings().first().associate { it.id to it.value }
        val schedule = buildSchedule(
            dao.subjects().first(), dao.slots().first(), dao.periods().first(),
            dao.overrides().first(), dao.holidays().first(), st, dao.events().first(),
        )
        return Snapshot(
            schedule, dao.tasks().first(), parseKinds(st), dao.sessions().first(), st,
            exams = dao.exams().first(), topics = dao.topics().first(),
        )
    }

    private val kindJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    private val kindListSerializer = kotlinx.serialization.builtins.ListSerializer(TaskKind.serializer())

    /** Aufgabenarten (eigene oder die Vorgaben). */
    private fun parseKinds(st: Map<String, String>): List<TaskKind> =
        st[SettingKeys.TASK_KINDS]
            ?.let { runCatching { kindJson.decodeFromString(kindListSerializer, it) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: TaskKind.defaults

    val taskKinds: StateFlow<List<TaskKind>> = settings
        .map { parseKinds(it) }
        .stateIn(scope, SharingStarted.Eagerly, TaskKind.defaults)

    /** Erledigte Aufgaben 7 Tage nach dem Erledigen endgültig löschen (auf allen Geräten). */
    fun purgeOldDoneTasks() = io {
        val limit = now() - 7L * 24 * 60 * 60 * 1000
        dao.tasks().first().filter { it.done && !it.deleted && (it.doneAt ?: it.updatedAt) < limit }.forEach { t ->
            dao.upsertTask(t.copy(deleted = true, updatedAt = now(), dirty = true))
            deleteAttachmentsOf(t.id)
        }
        // Erledigte Elternbriefe räumen sich ebenfalls nach 7 Tagen auf.
        dao.letters().first().filter { it.done && (it.doneAt ?: it.updatedAt) < limit }.forEach { l ->
            dao.upsertLetter(l.copy(deleted = true, updatedAt = now(), dirty = true))
        }
    }

    // ---------- Tagesaufgaben ----------
    private val pinSerializer = kotlinx.serialization.builtins.ListSerializer(DailyPin.serializer())

    private fun parsePins(st: Map<String, String>): List<DailyPin> =
        st[SettingKeys.DAILY_PINS]?.let { runCatching { kindJson.decodeFromString(pinSerializer, it) }.getOrNull() } ?: emptyList()

    val dailyPins: StateFlow<List<DailyPin>> = settings
        .map { parsePins(it) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private fun savePins(pins: List<DailyPin>) {
        // Alte Einträge (älter als 3 Wochen) fallen weg, damit die Liste klein bleibt.
        val min = LocalDate.now().toEpochDay() - 21
        setSetting(SettingKeys.DAILY_PINS, kindJson.encodeToString(pinSerializer, pins.filter { it.day >= min }))
    }

    fun isPinned(taskId: String, stepId: String? = null): Boolean =
        dailyPins.value.any { it.taskId == taskId && it.stepId == stepId && !it.hidden }

    /** Für heute anpinnen bzw. wieder lösen. */
    fun togglePin(taskId: String, stepId: String? = null) {
        val pins = dailyPins.value
        if (pins.any { it.taskId == taskId && it.stepId == stepId && !it.hidden }) {
            savePins(pins.filterNot { it.taskId == taskId && it.stepId == stepId })
        } else {
            pinToday(taskId, stepId)
        }
    }

    /** In die Tagesaufgaben legen (z. B. per Ziehen aus der Aufgaben-Kachel). */
    fun pinToday(taskId: String, stepId: String? = null) {
        val pins = dailyPins.value.filterNot { it.taskId == taskId && it.stepId == stepId }
        savePins(pins + DailyPin(taskId, stepId, LocalDate.now().toEpochDay()))
    }

    /** Aus den Tagesaufgaben nehmen; automatisch übernommene HA bleiben für heute draußen. */
    fun removeFromDaily(taskId: String, stepId: String? = null) {
        val pins = dailyPins.value.filterNot { it.taskId == taskId && it.stepId == stepId }
        savePins(pins + DailyPin(taskId, stepId, LocalDate.now().toEpochDay(), hidden = true))
    }

    fun unpin(taskId: String, stepId: String? = null) {
        val pins = dailyPins.value
        if (pins.any { it.taskId == taskId && it.stepId == stepId }) savePins(pins.filterNot { it.taskId == taskId && it.stepId == stepId })
    }

    /** Ansichtsmodus an: private Daten (Stimmung) von diesem Gerät entfernen, ohne den Sync zu berühren. */
    fun purgePrivateLocal() {
        scope.launch(Dispatchers.IO) { dao.deleteSettingsLocally(SettingKeys.MOOD_PREFIX) }
    }

    // ---------- Stimmung ----------
    fun setMood(day: Long, mood: Mood?) = setSetting(SettingKeys.MOOD_PREFIX + day, mood?.encode() ?: "")

    fun saveTaskKinds(kinds: List<TaskKind>) = setSetting(SettingKeys.TASK_KINDS, kindJson.encodeToString(kindListSerializer, kinds))

    private fun now() = System.currentTimeMillis()
    /** Wird nach jeder lokalen Änderung aufgerufen (startet den Sync). */
    var onLocalChange: (() -> Unit)? = null

    /** Ansichtsmodus: Dann wird lokal nichts geändert (Sync holt nur Daten). */
    var isReadOnly: () -> Boolean = { false }

    private fun io(block: suspend () -> Unit) {
        if (isReadOnly()) return
        scope.launch(Dispatchers.IO) {
            block()
            onLocalChange?.invoke()
        }
    }

    // ---------- Fächer ----------
    fun saveSubject(s: Subject) = io { dao.upsertSubject(s.copy(updatedAt = now(), dirty = true)) }
    fun deleteSubject(s: Subject) = io {
        dao.upsertSubject(s.copy(deleted = true, updatedAt = now(), dirty = true))
        slots.value.filter { it.subjectId == s.id }.forEach {
            dao.upsertSlot(it.copy(deleted = true, updatedAt = now(), dirty = true))
        }
    }

    // ---------- Halbjahre ----------
    fun saveTerm(t: Term) = io { dao.upsertTerm(t.copy(updatedAt = now(), dirty = true)) }
    fun deleteTerm(t: Term) = io { dao.upsertTerm(t.copy(deleted = true, updatedAt = now(), dirty = true)) }

    fun currentTerm(terms: List<Term>, today: LocalDate = LocalDate.now()): Term? {
        val d = today.toEpochDay()
        return terms.firstOrNull { d in it.startDate..it.endDate }
            ?: terms.filter { it.startDate <= d }.maxByOrNull { it.startDate }
            ?: terms.firstOrNull()
    }

    fun termFor(date: Long): Term? = terms.value.firstOrNull { date in it.startDate..it.endDate }

    // ---------- Noten ----------
    fun saveCategory(c: GradeCategory) = io { dao.upsertCategory(c.copy(updatedAt = now(), dirty = true)) }
    fun deleteCategory(c: GradeCategory) = io {
        dao.upsertCategory(c.copy(deleted = true, updatedAt = now(), dirty = true))
        grades.value.filter { it.categoryId == c.id }.forEach {
            dao.upsertGrade(it.copy(deleted = true, updatedAt = now(), dirty = true))
        }
    }

    fun saveGrade(g: Grade) = io { dao.upsertGrade(g.copy(updatedAt = now(), dirty = true)) }
    fun deleteGrade(g: Grade) = io {
        dao.upsertGrade(g.copy(deleted = true, updatedAt = now(), dirty = true))
        deleteAttachmentsOf(g.id)
    }

    fun setOverride(subjectId: String, termId: String, points: Int?) = io {
        dao.upsertSubjectTerm(
            SubjectTerm(
                id = SubjectTerm.idFor(subjectId, termId),
                subjectId = subjectId,
                termId = termId,
                overridePoints = points,
                updatedAt = now(),
            ),
        )
    }

    /**
     * Sorgt dafür, dass ein Fach in einem Halbjahr Kategorien hat:
     * übernimmt die vom letzten Halbjahr, sonst "Schriftlich 50 % / Mündlich 50 %".
     */
    suspend fun ensureCategories(subjectId: String, termId: String): List<GradeCategory> {
        val existing = dao.categoriesFor(subjectId, termId)
        if (existing.isNotEmpty()) return existing
        val termOrder = terms.value.associate { it.id to it.startDate }
        val currentStart = termOrder[termId] ?: Long.MAX_VALUE
        val previous = dao.categoriesForSubject(subjectId)
            .filter { (termOrder[it.termId] ?: Long.MIN_VALUE) < currentStart }
            .groupBy { it.termId }
            .maxByOrNull { termOrder[it.key] ?: Long.MIN_VALUE }
            ?.value
        val template = previous?.map { it.copy(id = newId(), termId = termId) } ?: listOf(
            GradeCategory(subjectId = subjectId, termId = termId, name = "Schriftlich", kind = CategoryKind.WRITTEN, weight = 50.0, sortOrder = 0),
            GradeCategory(subjectId = subjectId, termId = termId, name = "Mündlich", kind = CategoryKind.ORAL, weight = 50.0, sortOrder = 1),
        )
        template.forEach { dao.upsertCategory(it.copy(updatedAt = now(), dirty = true)) }
        return template
    }

    // ---------- Stundenplan ----------
    fun saveSlot(s: LessonSlot) = io { dao.upsertSlot(s.copy(updatedAt = now(), dirty = true)) }
    fun deleteSlot(s: LessonSlot) = io { dao.upsertSlot(s.copy(deleted = true, updatedAt = now(), dirty = true)) }

    fun savePeriod(p: PeriodTime) = io { dao.upsertPeriod(p.copy(updatedAt = now(), dirty = true)) }
    fun deletePeriod(p: PeriodTime) = io { dao.upsertPeriod(p.copy(deleted = true, updatedAt = now(), dirty = true)) }

    fun saveOverride(o: LessonOverride) = io {
        val empty = !o.cancelled && o.room.isBlank() && o.note.isBlank()
        dao.upsertOverride(o.copy(deleted = empty, updatedAt = now(), dirty = true))
    }

    fun saveHoliday(h: Holiday) = io { dao.upsertHoliday(h.copy(updatedAt = now(), dirty = true)) }
    fun deleteHoliday(h: Holiday) = io { dao.upsertHoliday(h.copy(deleted = true, updatedAt = now(), dirty = true)) }

    // ---------- Aufgaben ----------
    fun saveTask(t: Task) = io {
        val created = if (t.createdAt == 0L) now() else t.createdAt
        dao.upsertTask(t.copy(createdAt = created, updatedAt = now(), dirty = true))
    }

    /** Speichert die Unterpunkte einer Aufgabe: geänderte schreiben, entfernte löschen. */
    fun saveSteps(taskId: String, steps: List<ExamTopic>) = io {
        val before = topics.value.filter { it.examId == taskId }
        val keep = steps.map { it.id }.toSet()
        before.filter { it.id !in keep }.forEach {
            dao.upsertTopic(it.copy(deleted = true, updatedAt = now(), dirty = true))
        }
        steps.forEachIndexed { i, st ->
            val old = before.firstOrNull { it.id == st.id }
            val item = st.copy(examId = taskId, sortOrder = i)
            if (old == null || old.text != item.text || old.done != item.done || old.sortOrder != item.sortOrder) {
                dao.upsertTopic(item.copy(updatedAt = now(), dirty = true))
            }
        }
    }

    fun setTaskDone(t: Task, done: Boolean) = saveTask(t.copy(done = done, doneAt = if (done) now() else null))
    fun deleteTask(t: Task) = io {
        dao.upsertTask(t.copy(deleted = true, updatedAt = now(), dirty = true))
        deleteAttachmentsOf(t.id)
    }

    // ---------- Klausuren ----------
    fun saveExam(e: Exam) = io {
        dao.upsertExam(e.copy(updatedAt = now(), dirty = true))
        // Lernzettel nur noch per Knopf in der Klausur; ein bestehender zieht Fach und Datum nach.
        updateLernzettel(e, create = false)
    }

    fun deleteExam(e: Exam) = io {
        dao.upsertExam(e.copy(deleted = true, updatedAt = now(), dirty = true))
        dao.task(lernzettelId(e.id))?.takeIf { !it.deleted }?.let {
            dao.upsertTask(it.copy(deleted = true, updatedAt = now(), dirty = true))
        }
        topics.value.filter { it.examId == e.id }.forEach {
            dao.upsertTopic(it.copy(deleted = true, updatedAt = now(), dirty = true))
        }
        deleteAttachmentsOf(e.id)
    }

    fun saveTopic(t: ExamTopic) = io {
        dao.upsertTopic(t.copy(updatedAt = now(), dirty = true))
        if (dao.exam(t.examId) != null) mirrorTopics(t.examId)
    }

    fun deleteTopic(t: ExamTopic) = io {
        dao.upsertTopic(t.copy(deleted = true, updatedAt = now(), dirty = true))
        if (dao.exam(t.examId) != null) mirrorTopics(t.examId)
    }

    // ---------- Lernzettel zu Klausuren ----------

    /** Aufgabe "Lernzettel" zu einer Klausur: feste ID, damit beide Geräte dieselbe meinen. */
    fun lernzettelId(examId: String) = "lz_$examId"

    /**
     * Neue Klausur: Aufgabe "Lernzettel" (gleiches Fach, fällig am Tag davor) anlegen.
     * Bestehende: Fach und Datum nachziehen. Eine gelöschte Lernzettel-Aufgabe bleibt gelöscht.
     */
    private suspend fun updateLernzettel(e: Exam, create: Boolean) {
        val st = dao.settings().first().associate { it.id to it.value }
        val id = lernzettelId(e.id)
        val existing = dao.task(id)
        val due = e.date - 1
        if (existing == null) {
            if (!create) return
            val kind = st[SettingKeys.LZ_KIND] ?: TaskType.EXTRA
            dao.upsertTask(
                Task(id = id, title = "Lernzettel", subjectId = e.subjectId, type = kind, dueDate = due, createdAt = now(), updatedAt = now(), dirty = true),
            )
            mirrorTopics(e.id)
        } else if (!existing.deleted && (existing.subjectId != e.subjectId || (!existing.done && existing.dueDate != due))) {
            dao.upsertTask(existing.copy(subjectId = e.subjectId, dueDate = if (existing.done) existing.dueDate else due, updatedAt = now(), dirty = true))
        }
    }

    /**
     * Themen der Klausur als Unterpunkte in die Lernzettel-Aufgabe übernehmen (gleicher Text und Reihenfolge,
     * eigener Haken). Unterpunkte heißen "lz_<Themen-ID>"; selbst ergänzte Punkte bleiben unberührt.
     */
    private suspend fun mirrorTopics(examId: String) {
        val taskId = lernzettelId(examId)
        val task = dao.task(taskId) ?: return
        if (task.deleted) return
        val all = dao.allTopics()
        val topics = all.filter { it.examId == examId && !it.deleted }
        val steps = all.filter { it.examId == taskId }
        topics.forEach { t ->
            val sid = "lz_${t.id}"
            val s = steps.firstOrNull { it.id == sid }
            when {
                s == null -> dao.upsertTopic(ExamTopic(id = sid, examId = taskId, text = t.text, sortOrder = t.sortOrder, updatedAt = now(), dirty = true))
                !s.deleted && (s.text != t.text || s.sortOrder != t.sortOrder) ->
                    dao.upsertTopic(s.copy(text = t.text, sortOrder = t.sortOrder, updatedAt = now(), dirty = true))
            }
        }
        val keep = topics.map { "lz_${it.id}" }.toSet()
        steps.filter { it.id.startsWith("lz_") && it.id !in keep && !it.deleted }.forEach {
            dao.upsertTopic(it.copy(deleted = true, updatedAt = now(), dirty = true))
        }
    }

    /** Knopf in der Klausur: Lernzettel-Aufgabe mit den Themen als Unterpunkten anlegen (bzw. eine gelöschte wiederherstellen). */
    fun createLernzettel(e: Exam) = io {
        val existing = dao.task(lernzettelId(e.id))
        if (existing != null && existing.deleted) {
            dao.upsertTask(existing.copy(deleted = false, done = false, dueDate = e.date - 1, subjectId = e.subjectId, updatedAt = now(), dirty = true))
            mirrorTopics(e.id)
        } else {
            updateLernzettel(e, create = true)
        }
    }

    /** Für alle kommenden Klausuren ohne Lernzettel einen anlegen. */
    fun createMissingLernzettel() = io {
        val today = LocalDate.now().toEpochDay()
        exams.value.filter { it.date >= today }.forEach { e ->
            if (dao.task(lernzettelId(e.id)) == null) updateLernzettel(e, create = true)
        }
    }

    /** Trägt das Ergebnis einer Klausur als schriftliche Note ein (oder aktualisiert sie). */
    fun setExamResult(exam: Exam, points: Int?) = io {
        val existing = exam.gradeId?.let { dao.grade(it) }
        if (points == null) {
            existing?.let { dao.upsertGrade(it.copy(deleted = true, updatedAt = now(), dirty = true)) }
            dao.upsertExam(exam.copy(gradeId = null, updatedAt = now(), dirty = true))
            return@io
        }
        val term = termFor(exam.date) ?: currentTerm(terms.value) ?: return@io
        val cats = ensureCategories(exam.subjectId, term.id)
        val cat = cats.firstOrNull { it.kind == CategoryKind.WRITTEN } ?: cats.first()
        val grade = (existing ?: Grade()).copy(
            subjectId = exam.subjectId,
            termId = term.id,
            categoryId = cat.id,
            points = points,
            title = exam.title.ifBlank { exam.type },
            date = exam.date,
            deleted = false,
            updatedAt = now(),
            dirty = true,
        )
        dao.upsertGrade(grade)
        dao.upsertExam(exam.copy(gradeId = grade.id, updatedAt = now(), dirty = true))
    }

    // ---------- Notizen ----------
    // ---------- Termine und Elternbriefe ----------
    fun saveEvent(e: Event) = io { dao.upsertEvent(e.copy(updatedAt = now(), dirty = true)) }
    fun deleteEvent(e: Event) = io { dao.upsertEvent(e.copy(deleted = true, updatedAt = now(), dirty = true)) }
    fun restoreEvent(e: Event) = io { dao.upsertEvent(e.copy(deleted = false, updatedAt = now(), dirty = true)) }

    fun saveLetter(l: Letter) = io { dao.upsertLetter(l.copy(updatedAt = now(), dirty = true)) }
    fun deleteLetter(l: Letter) = io { dao.upsertLetter(l.copy(deleted = true, updatedAt = now(), dirty = true)) }
    fun setLetterDone(l: Letter, done: Boolean) =
        saveLetter(l.copy(done = done, doneAt = if (done) now() else null))

    fun saveNote(n: SubjectNote) = io { dao.upsertNote(n.copy(updatedAt = now(), dirty = true)) }
    fun deleteNote(n: SubjectNote) = io { dao.upsertNote(n.copy(deleted = true, updatedAt = now(), dirty = true)) }

    // ---------- Anhänge ----------
    fun addAttachment(a: Attachment) = io { dao.upsertAttachment(a.copy(updatedAt = now(), dirty = true)) }
    fun deleteAttachment(a: Attachment) = io {
        dao.upsertAttachment(a.copy(deleted = true, updatedAt = now(), dirty = true))
        files.fileFor(a).delete()
    }

    /** Für abgebrochene neue Einträge: schon hinzugefügte Fotos wieder entfernen. */
    fun discardAttachments(ownerId: String) = io { deleteAttachmentsOf(ownerId) }

    private suspend fun deleteAttachmentsOf(ownerId: String) {
        // Dateien bleiben liegen, damit "Rückgängig" sie wiederherstellen kann.
        attachments.value.filter { it.ownerId == ownerId }.forEach {
            dao.upsertAttachment(it.copy(deleted = true, updatedAt = now(), dirty = true))
        }
    }

    private suspend fun restoreAttachmentsOf(ownerId: String) {
        dao.attachmentsIncludingDeleted(ownerId).filter { it.deleted }.forEach {
            dao.upsertAttachment(it.copy(deleted = false, updatedAt = now(), dirty = true))
        }
    }

    /** Rückgängig für gelöschte Aufgabe/Note. */
    fun restoreTask(t: Task) = io {
        dao.upsertTask(t.copy(deleted = false, updatedAt = now(), dirty = true))
        restoreAttachmentsOf(t.id)
    }

    fun restoreGrade(g: Grade) = io {
        dao.upsertGrade(g.copy(deleted = false, updatedAt = now(), dirty = true))
        restoreAttachmentsOf(g.id)
    }

    // ---------- Lernsessions (Stoppuhr) ----------

    private suspend fun write(block: suspend () -> Unit) {
        if (isReadOnly()) return
        block()
        onLocalChange?.invoke()
    }

    /** Start, Pause oder Weiter – je nach Zustand der aktuellen Session. */
    suspend fun toggleStudyNow() = write {
        val t = now()
        val cur = dao.currentSession()
        when {
            cur == null -> {
                val st = dao.settings().first().associate { it.id to it.value }
                val kind = st[SettingKeys.STUDY_KIND]?.takeIf { it in StudyKind.all } ?: StudyKind.LEARN
                val subject = st[SettingKeys.STUDY_SUBJECT]?.ifBlank { null }
                dao.upsertSession(StudySession(kind = kind, subjectId = subject, startedAt = t, runningSince = t, updatedAt = t))
            }
            cur.runningSince != null -> dao.upsertSession(cur.copy(elapsedMs = cur.totalMs(t), runningSince = null, updatedAt = t, dirty = true))
            else -> dao.upsertSession(cur.copy(runningSince = t, updatedAt = t, dirty = true))
        }
    }

    /** Beendet die aktuelle Session. Unter einer Minute wird sie verworfen (versehentlich gestartet). */
    suspend fun stopStudyNow() = write {
        val t = now()
        val cur = dao.currentSession() ?: return@write
        val total = cur.totalMs(t)
        if (total < 60_000) {
            dao.upsertSession(cur.copy(deleted = true, finished = true, runningSince = null, updatedAt = t, dirty = true))
        } else {
            dao.upsertSession(cur.copy(elapsedMs = total, runningSince = null, finished = true, endedAt = t, updatedAt = t, dirty = true))
        }
    }

    /** Art wählen: für die laufende Session und als Vorauswahl für die nächste. */
    suspend fun setStudyKindNow(kind: String) = write {
        val t = now()
        dao.upsertSetting(Setting(SettingKeys.STUDY_KIND, kind, updatedAt = t, dirty = true))
        dao.currentSession()?.let { dao.upsertSession(it.copy(kind = kind, updatedAt = t, dirty = true)) }
    }

    /** Aufgabe abhaken (aus dem Widget). */
    suspend fun completeTaskNow(id: String) = write {
        val t = dao.task(id) ?: return@write
        if (!t.done) dao.upsertTask(t.copy(done = true, doneAt = now(), updatedAt = now(), dirty = true))
    }

    /** Monster-Zähler für heute um [delta] ändern (nie unter 0). */
    fun addMonster(delta: Int) = io {
        val key = SettingKeys.MONSTER_PREFIX + LocalDate.now().toEpochDay()
        val current = dao.setting(key)?.takeIf { !it.deleted }?.value?.toIntOrNull() ?: 0
        dao.upsertSetting(Setting(key, (current + delta).coerceAtLeast(0).toString(), updatedAt = now(), dirty = true))
    }

    /**
     * Art und Fach festlegen; mit [start] wird eine neue Session gestartet (bzw. die pausierte fortgesetzt),
     * sonst nur die laufende Session geändert.
     */
    fun startStudy(kind: String, subjectId: String?, start: Boolean) = io {
        val t = now()
        dao.upsertSetting(Setting(SettingKeys.STUDY_KIND, kind, updatedAt = t, dirty = true))
        dao.upsertSetting(Setting(SettingKeys.STUDY_SUBJECT, subjectId ?: "", updatedAt = t, dirty = true))
        val cur = dao.currentSession()
        when {
            cur == null && start -> dao.upsertSession(StudySession(kind = kind, subjectId = subjectId, startedAt = t, runningSince = t, updatedAt = t))
            cur != null -> dao.upsertSession(
                cur.copy(kind = kind, subjectId = subjectId, runningSince = if (start) cur.runningSince ?: t else cur.runningSince, updatedAt = t, dirty = true),
            )
        }
    }

    /** Monster-Zähler eines beliebigen Tages direkt setzen (zum Korrigieren). */
    fun setMonster(day: Long, value: Int) = io {
        dao.upsertSetting(Setting(SettingKeys.MONSTER_PREFIX + day, value.coerceAtLeast(0).toString(), updatedAt = now(), dirty = true))
    }

    fun toggleStudy() = io { toggleStudyNow() }
    fun stopStudy() = io { stopStudyNow() }
    fun setStudyKind(kind: String) = io { setStudyKindNow(kind) }

    fun setStudySubject(subjectId: String?) = io {
        val t = now()
        dao.upsertSetting(Setting(SettingKeys.STUDY_SUBJECT, subjectId ?: "", updatedAt = t, dirty = true))
        dao.currentSession()?.let { dao.upsertSession(it.copy(subjectId = subjectId, updatedAt = t, dirty = true)) }
    }

    fun saveSession(s: StudySession) = io { dao.upsertSession(s.copy(updatedAt = now(), dirty = true)) }
    fun deleteSession(s: StudySession) = io { dao.upsertSession(s.copy(deleted = true, updatedAt = now(), dirty = true)) }
    fun restoreSession(s: StudySession) = io { dao.upsertSession(s.copy(deleted = false, updatedAt = now(), dirty = true)) }

    // ---------- Einstellungen ----------
    fun setSetting(key: String, value: String) = io {
        dao.upsertSetting(Setting(id = key, value = value, updatedAt = now(), dirty = true))
    }

    /** Legt beim ersten Start Stundenzeiten, Halbjahre und A/B-Woche an. */
    suspend fun seedIfNeeded() {
        if (dao.setting(SettingKeys.SEEDED) != null) return
        // Sehr alte Zeit: echte Änderungen (auch vom anderen Gerät) gewinnen immer gegen die Vorgaben.
        val t = 1L
        // Typische 45-Minuten-Raster, in den Einstellungen änderbar.
        val times = listOf(
            7 * 60 + 45 to 8 * 60 + 30,
            8 * 60 + 30 to 9 * 60 + 15,
            9 * 60 + 35 to 10 * 60 + 20,
            10 * 60 + 20 to 11 * 60 + 5,
            11 * 60 + 20 to 12 * 60 + 5,
            12 * 60 + 5 to 12 * 60 + 50,
            13 * 60 + 30 to 14 * 60 + 15,
            14 * 60 + 15 to 15 * 60,
        )
        times.forEachIndexed { i, (s, e) ->
            dao.upsertPeriod(PeriodTime(PeriodTime.idFor(i + 1), i + 1, s, e, updatedAt = t))
        }
        // Halbjahre E1–Q4 (Aug–Jan / Feb–Jul), Daten in den Einstellungen anpassbar.
        val today = LocalDate.now()
        val schoolYearStart = if (today.monthValue >= 8) today.year else today.year - 1
        // Wer gerade in Q1 ist, hat die E-Phase im Schuljahr davor gehabt.
        val eStartYear = schoolYearStart - 1
        val names = listOf("E1", "E2", "Q1", "Q2", "Q3", "Q4")
        names.forEachIndexed { i, name ->
            val year = eStartYear + i / 2
            val start = if (i % 2 == 0) LocalDate.of(year, 8, 1) else LocalDate.of(year + 1, 2, 1)
            val end = if (i % 2 == 0) LocalDate.of(year + 1, 1, 31) else LocalDate.of(year + 1, 7, 31)
            dao.upsertTerm(Term(id = "term_$name", name = name, startDate = start.toEpochDay(), endDate = end.toEpochDay(), sortOrder = i, updatedAt = t))
        }
        val monday = de.schulplaner.domain.Schedule.mondayOf(today).toEpochDay()
        dao.upsertSetting(Setting(SettingKeys.AB_ENABLED, "true", updatedAt = t))
        dao.upsertSetting(Setting(SettingKeys.AB_REFERENCE, monday.toString(), updatedAt = t))
        dao.upsertSetting(Setting(SettingKeys.SEEDED, "true", updatedAt = t))
    }

    /** Trägt die Hessen-Ferien und Feiertage einmalig ein (bzw. erneut, wenn [force]). */
    suspend fun seedHessenHolidays(force: Boolean = false) {
        if (!force && dao.setting(SettingKeys.HESSEN_HOLIDAYS) != null) return
        val t = if (force) now() else 1L
        HessenHolidays.all(t).forEach { dao.upsertHoliday(it) }
        dao.upsertSetting(Setting(SettingKeys.HESSEN_HOLIDAYS, "true", updatedAt = t))
    }

    fun reloadHessenHolidays() = io { seedHessenHolidays(force = true) }

    /** Frischer Stand direkt aus der Datenbank (für die Eltern-Benachrichtigung im Hintergrund). */
    suspend fun alertSnapshot(): AlertSnapshot =
        AlertSnapshot(dao.letters().first(), dao.grades().first(), dao.subjects().first(), dao.categories().first())

    /** Wartet, bis die Daten einmal aus der Datenbank geladen wurden. */
    suspend fun awaitLoaded() {
        dao.settings().first()
    }
}

data class AlertSnapshot(
    val letters: List<Letter>,
    val grades: List<Grade>,
    val subjects: List<Subject>,
    val categories: List<GradeCategory>,
)
