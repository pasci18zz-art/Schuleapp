package de.schulplaner.domain

import de.schulplaner.data.Exam
import de.schulplaner.data.Grade
import de.schulplaner.data.StudySession
import de.schulplaner.data.Task
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Fortschritt aus den vorhandenen Daten: Tagesringe, Lernserie, Level und Abzeichen. */
object Progress {
    /** Tagesziel fürs Lernen in Minuten (synchronisiert). */
    const val GOAL_KEY = "study_goal_min"
    const val DEFAULT_GOAL = 45

    /** Verdiente Abzeichen: "badge_<id>" = Tag (epochDay). So bleiben sie, auch wenn alte Aufgaben gelöscht werden. */
    const val BADGE_PREFIX = "badge_"

    fun goalMinutes(settings: Map<String, String>): Int = settings[GOAL_KEY]?.toIntOrNull()?.coerceIn(5, 600) ?: DEFAULT_GOAL

    fun dayOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Gelernte Zeit pro Tag. */
    fun perDay(sessions: List<StudySession>, now: Long): Map<LocalDate, Long> =
        sessions.groupBy { dayOf(it.startedAt) }.mapValues { (_, l) -> l.sumOf { it.totalMs(now) } }

    private fun restDay(d: LocalDate, schedule: ScheduleData) =
        d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY || Schedule.holidayOn(d, schedule) != null

    /**
     * Aktuelle Serie: Tage mit Lernzeit. Wochenenden und Ferien ohne Lernen unterbrechen sie nicht,
     * und heute zählt erst, wenn schon gelernt wurde (bricht die Serie aber auch nicht).
     */
    fun streak(perDay: Map<LocalDate, Long>, today: LocalDate, schedule: ScheduleData): Int {
        fun learned(d: LocalDate) = (perDay[d] ?: 0L) >= 60_000L
        val first = perDay.keys.minOrNull() ?: return 0
        var n = if (learned(today)) 1 else 0
        var d = today.minusDays(1)
        while (!d.isBefore(first)) {
            if (learned(d)) n++ else if (!restDay(d, schedule)) break
            d = d.minusDays(1)
        }
        return n
    }

    data class Rings(
        /** Unterricht: vergangene und alle Stunden heute (0 von 0 = frei). */
        val lessonsDone: Int,
        val lessons: Int,
        val tasksDone: Int,
        val tasks: Int,
        val studyMs: Long,
        val goalMs: Long,
    ) {
        val lessonPart: Float get() = if (lessons == 0) 1f else lessonsDone.toFloat() / lessons
        val taskPart: Float get() = if (tasks == 0) 1f else tasksDone.toFloat() / tasks
        val studyPart: Float get() = if (goalMs <= 0) 0f else (studyMs.toFloat() / goalMs).coerceIn(0f, 1f)
        val complete: Boolean get() = lessonPart >= 1f && taskPart >= 1f && studyPart >= 1f
    }

    fun rings(now: LocalDateTime, nowMs: Long, schedule: ScheduleData, tasks: List<Task>, sessions: List<StudySession>, goalMinutes: Int): Rings {
        val today = now.toLocalDate()
        val held = Schedule.lessonsOn(today, schedule).filter { !it.isFree }
        var all = 0
        var done = 0
        held.forEach { l ->
            for (p in l.firstPeriod..l.lastPeriod) {
                if (l.cancelledAt(p)) continue
                all++
                val end = schedule.periodByNumber[p]?.let { today.atTime(it.endMinute / 60, it.endMinute % 60) } ?: l.endDateTime
                if (end != null && !now.isBefore(end)) done++
            }
        }
        val t = today.toEpochDay()
        val doneToday = tasks.count { it.done && it.doneAt?.let(::dayOf) == today }
        // Offen für heute: alles bis heute Fällige.
        val open = tasks.count { !it.done && it.dueDate != null && it.dueDate <= t }
        val study = sessions.filter { dayOf(it.startedAt) == today }.sumOf { it.totalMs(nowMs) }
        return Rings(done, all, doneToday, doneToday + open, study, goalMinutes * 60_000L)
    }

    // ---------- Level ----------
    data class Level(val number: Int, val title: String, val points: Long, val from: Long, val to: Long) {
        val part: Float get() = ((points - from).toFloat() / (to - from).coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    private val titles = listOf(
        "Neuling", "Entdecker", "Mitdenker", "Dranbleiber", "Durchblicker", "Streber", "Überflieger", "Meisterhirn", "Professor", "Genie", "Legende",
    )

    /** Punkte: 1 pro Lernminute, 50 pro geschriebener Klausur, 25 pro Abzeichen. Jede Stufe braucht 60 Punkte mehr als die davor. */
    fun level(studyMs: Long, examsWritten: Int, badges: Int): Level {
        val pts = studyMs / 60_000 + examsWritten * 50L + badges * 25L
        var n = 1
        var from = 0L
        var step = 60L
        while (pts >= from + step) {
            from += step
            step += 60
            n++
        }
        return Level(n, titles[((n - 1) / 2).coerceIn(0, titles.lastIndex)], pts, from, from + step)
    }

    // ---------- Abzeichen ----------
    enum class Group(val title: String) {
        LEARN("Lernzeit"), HABIT("Dranbleiben"), TASKS("Aufgaben"), EXAMS("Klausuren & Noten"), SECRET("Geheim"),
    }

    /** [tier]: 0 Bronze, 1 Silber, 2 Gold, 3 Kristall. Geheime Abzeichen verraten erst nach dem Verdienen, worum es geht. */
    enum class Badge(val id: String, val title: String, val about: String, val target: Int, val group: Group, val tier: Int, val unit: String = "") {
        FIRST("start", "Erster Schritt", "Zum ersten Mal die Lernuhr benutzt", 1, Group.LEARN, 0),
        HOURS10("std10", "Zehn Stunden", "10 Stunden gelernt", 10, Group.LEARN, 0, "Std."),
        HOURS50("std50", "Fünfzig Stunden", "50 Stunden gelernt", 50, Group.LEARN, 1, "Std."),
        HOURS100("std100", "Hundert Stunden", "100 Stunden gelernt", 100, Group.LEARN, 2, "Std."),
        HOURS250("std250", "Zeitmillionär", "250 Stunden gelernt", 250, Group.LEARN, 3, "Std."),
        MARATHON("marathon", "Marathon", "90 Minuten am Stück gelernt", 90, Group.LEARN, 1, "min"),
        TUNNEL("tunnel", "Im Tunnel", "3 Stunden am Stück gelernt", 180, Group.LEARN, 2, "min"),
        DAY5H("vollgas", "Vollgas", "5 Stunden an einem einzigen Tag gelernt", 300, Group.LEARN, 3, "min"),
        WEEK10H("powerwoche", "Powerwoche", "10 Stunden in einer Woche gelernt", 10, Group.LEARN, 2, "Std."),
        SUBJECTS("vielfalt", "Allrounder", "Für 6 verschiedene Fächer gelernt", 6, Group.LEARN, 0, "Fächer"),
        JUGGLER("jongleur", "Jongleur", "4 Fächer an einem Tag gelernt", 4, Group.LEARN, 1, "Fächer"),
        SPECIALIST("spezialist", "Spezialgebiet", "20 Stunden in ein einziges Fach gesteckt", 20, Group.LEARN, 2, "Std."),
        SESSIONS5("intervall", "Intervalltraining", "5 Lernrunden an einem Tag", 5, Group.LEARN, 1, "Runden"),

        STREAK3("serie3", "Warmgelaufen", "3 Lerntage in Folge", 3, Group.HABIT, 0, "Tage"),
        STREAK7("serie7", "In Flammen", "7 Lerntage in Folge", 7, Group.HABIT, 1, "Tage"),
        STREAK21("serie21", "Unaufhaltsam", "21 Lerntage in Folge", 21, Group.HABIT, 2, "Tage"),
        STREAK50("serie50", "Naturgewalt", "50 Lerntage in Folge", 50, Group.HABIT, 3, "Tage"),
        DAYS100("tage100", "Stammgast", "An 100 verschiedenen Tagen gelernt", 100, Group.HABIT, 3, "Tage"),
        GOAL10("ziel10", "Zielsicher", "10-mal das Tagesziel geschafft", 10, Group.HABIT, 1, "Tage"),
        EARLY("frueh", "Frühaufsteher", "Vor 8 Uhr gelernt", 1, Group.HABIT, 0),
        NIGHT("nacht", "Nachteule", "Nach 22 Uhr gelernt", 1, Group.HABIT, 0),
        LONGDAY("frueh_spaet", "Von früh bis spät", "Am selben Tag vor 9 und nach 20 Uhr gelernt", 1, Group.HABIT, 2),
        WEEKEND("wochenende", "Wochenendkrieger", "Samstag und Sonntag gelernt", 1, Group.HABIT, 1),
        HOLIDAY("ferien", "Ferien? Egal.", "In den Ferien gelernt", 1, Group.HABIT, 1),
        COMEBACK("comeback", "Comeback", "Nach mindestens 14 Tagen Pause wieder losgelegt", 1, Group.HABIT, 0),

        TASKS10("auf10", "Abräumer", "10 Aufgaben in 7 Tagen erledigt", 10, Group.TASKS, 0, "Aufgaben"),
        TASKS50("auf50", "Fleißbiene", "50 Aufgaben erledigt", 50, Group.TASKS, 1, "Aufgaben"),
        TASKS200("auf200", "Maschine", "200 Aufgaben erledigt", 200, Group.TASKS, 3, "Aufgaben"),
        CLEAN("leer", "Blitzblank", "Alle Aufgaben erledigt", 1, Group.TASKS, 0),
        CLEANUP("kommando", "Aufräumkommando", "5 Aufgaben an einem Tag erledigt", 5, Group.TASKS, 1, "Aufgaben"),
        AHEAD("voraus", "Zeitreisender", "Eine Aufgabe 5 Tage vor der Frist erledigt", 5, Group.TASKS, 1, "Tage"),
        PUNCTUAL("puenktlich", "Schweizer Uhrwerk", "20 Aufgaben hintereinander pünktlich erledigt", 20, Group.TASKS, 2, "in Folge"),

        EXAM3("klausur3", "Klausurprofi", "3 Klausuren geschrieben", 3, Group.EXAMS, 0, "Klausuren"),
        EXAM10("klausur10", "Abgehärtet", "10 Klausuren geschrieben", 10, Group.EXAMS, 2, "Klausuren"),
        TRIPLE("dreierpack", "Dreierpack", "3 Klausuren in einer Woche überstanden", 3, Group.EXAMS, 2, "Klausuren"),
        PREPARED("vorbereitet", "Bestens gerüstet", "In der Woche vor einer Klausur 5 Stunden dafür gelernt", 5, Group.EXAMS, 2, "Std."),
        GRADE13("note13", "Bestnote", "Eine Note mit 13 Punkten oder mehr", 13, Group.EXAMS, 1, "Punkte"),
        GRADE15("note15", "Perfekt", "15 Punkte geholt", 15, Group.EXAMS, 3, "Punkte"),
        COLLECTOR("sammler", "Punktesammler", "5 Noten mit 13 Punkten oder mehr", 5, Group.EXAMS, 2, "Noten"),
        RISE("aufwaerts", "Raketenstart", "Im selben Fach 3 Punkte besser als beim letzten Mal", 3, Group.EXAMS, 1, "Punkte"),
        ALLROUND10("rundum", "Rundum stark", "In 6 Fächern 10 Punkte oder mehr geholt", 6, Group.EXAMS, 2, "Fächer"),

        MIDNIGHT("geisterstunde", "Geisterstunde", "Um Mitternacht gelernt", 1, Group.SECRET, 2),
        ANSWER42("antwort42", "Die Antwort auf alles", "Genau 42 Minuten gelernt", 1, Group.SECRET, 3),
        FRIDAY13("freitag13", "Kein Aberglaube", "An einem Freitag, dem 13., gelernt", 1, Group.SECRET, 2),
        XMAS("weihnachten", "Streber unterm Baum", "Zwischen Heiligabend und dem 2. Feiertag gelernt", 1, Group.SECRET, 2),
        NEWYEAR("neujahr", "Guter Vorsatz", "Am 1. Januar gelernt", 1, Group.SECRET, 2),
        LASTMIN("druecker", "Auf den letzten Drücker", "Eine Aufgabe am Tag der Abgabe vor 8 Uhr erledigt", 1, Group.SECRET, 1),
    }

    data class BadgeState(val badge: Badge, val value: Int, val earnedOn: LocalDate?) {
        val earned: Boolean get() = earnedOn != null
        val part: Float get() = if (earned) 1f else (value.toFloat() / badge.target).coerceIn(0f, 1f)
        val hidden: Boolean get() = !earned && badge.group == Group.SECRET
        val title: String get() = if (hidden) "???" else badge.title
        val about: String get() = if (hidden) "Geheimes Abzeichen – finde selbst heraus, wie du es bekommst" else badge.about
    }

    /** Zählt [events] der Reihe nach hoch und gibt Summe und den Tag zurück, an dem [target] erreicht war. */
    private fun reach(events: List<Pair<LocalDate, Long>>, target: Long): Pair<Long, LocalDate?> {
        var sum = 0L
        var on: LocalDate? = null
        for ((d, n) in events) {
            sum += n
            if (on == null && sum >= target) on = d
        }
        return sum to on
    }

    /** Größter Wert und der erste Tag, an dem [target] erreicht war. */
    private fun peak(events: List<Pair<LocalDate, Long>>, target: Long): Pair<Long, LocalDate?> =
        (events.maxOfOrNull { it.second } ?: 0L) to events.filter { it.second >= target }.minOfOrNull { it.first }

    /**
     * Alle Abzeichen. Der Tag wird rückblickend aus den Daten berechnet (wann war es wirklich geschafft?);
     * gespeichert ist nur, was sich nicht mehr nachrechnen lässt – im Zweifel gilt der frühere Tag.
     */
    fun badges(
        now: LocalDateTime,
        nowMs: Long,
        schedule: ScheduleData,
        sessions: List<StudySession>,
        tasks: List<Task>,
        exams: List<Exam>,
        grades: List<Grade>,
        settings: Map<String, String>,
    ): List<BadgeState> {
        val today = now.toLocalDate()
        val zone = ZoneId.systemDefault()
        val hourMs = 3_600_000L

        class Run(val s: StudySession) {
            val ms = s.totalMs(nowMs)
            val start: LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(s.startedAt), zone)
            val day: LocalDate = start.toLocalDate()
            val end: LocalDateTime = start.plusSeconds(ms / 1000)
        }
        val runs = sessions.sortedBy { it.startedAt }.map(::Run).filter { it.ms >= 60_000L }
        val perDay = runs.groupBy { it.day }.toSortedMap()
        val dayMs = perDay.map { (d, l) -> d to l.sumOf { it.ms } }
        fun firstRun(test: (Run) -> Boolean): Pair<Long, LocalDate?> = runs.firstOrNull(test).let { (if (it == null) 0L else 1L) to it?.day }
        fun hours(target: Int): Pair<Long, LocalDate?> = reach(runs.map { it.day to it.ms }, target * hourMs).let { it.first / hourMs to it.second }

        // Serien: einmal vom ersten Tag bis heute durchgehen.
        val streakDays = mutableListOf<Pair<LocalDate, Long>>()
        if (perDay.isNotEmpty()) {
            var n = 0L
            var d = perDay.firstKey()
            while (!d.isAfter(today)) {
                if (d in perDay) streakDays += d to ++n else if (d != today && !restDay(d, schedule)) n = 0
                d = d.plusDays(1)
            }
        }
        val streakNow = streak(dayMs.toMap(), today, schedule).toLong()
        fun series(target: Int): Pair<Long, LocalDate?> = streakNow to peak(streakDays, target.toLong()).second

        class Done(val t: Task) {
            val at: LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(t.doneAt ?: 0L), zone)
            val day: LocalDate = at.toLocalDate()
        }
        val done = tasks.filter { it.done && (it.doneAt ?: 0L) > 0L }.sortedBy { it.doneAt }.map(::Done)
        val written = exams.filter { Timing.examOver(it, now, schedule) }.sortedBy { it.date }
        val marks = grades.filter { it.date > 0 }.sortedBy { it.date }
        fun day(epoch: Long): LocalDate = LocalDate.ofEpochDay(epoch)
        fun marks(min: Int, target: Int): Pair<Long, LocalDate?> = reach(marks.filter { it.points >= min }.map { day(it.date) to 1L }, target.toLong())
        fun bestMark(target: Int): Pair<Long, LocalDate?> =
            (grades.maxOfOrNull { it.points } ?: 0).toLong() to marks.firstOrNull { it.points >= target }?.let { day(it.date) }

        fun compute(b: Badge): Pair<Long, LocalDate?> = when (b) {
            Badge.FIRST -> firstRun { true }
            Badge.HOURS10, Badge.HOURS50, Badge.HOURS100, Badge.HOURS250 -> hours(b.target)
            Badge.MARATHON, Badge.TUNNEL -> peak(runs.map { it.day to it.ms / 60_000 }, b.target.toLong())
            Badge.DAY5H -> peak(dayMs.map { it.first to it.second / 60_000 }, b.target.toLong())
            Badge.WEEK10H -> {
                val weeks = runs.groupBy { Schedule.mondayOf(it.day) }.map { (_, l) -> reach(l.map { it.day to it.ms }, b.target * hourMs) }
                (weeks.maxOfOrNull { it.first } ?: 0L) / hourMs to weeks.mapNotNull { it.second }.minOrNull()
            }
            Badge.SUBJECTS -> reach(runs.filter { it.s.subjectId != null }.distinctBy { it.s.subjectId }.map { it.day to 1L }, b.target.toLong())
            Badge.JUGGLER -> peak(perDay.map { (d, l) -> d to l.mapNotNull { it.s.subjectId }.distinct().size.toLong() }, b.target.toLong())
            Badge.SPECIALIST -> {
                val each = runs.filter { it.s.subjectId != null }.groupBy { it.s.subjectId }.map { (_, l) -> reach(l.map { it.day to it.ms }, b.target * hourMs) }
                (each.maxOfOrNull { it.first } ?: 0L) / hourMs to each.mapNotNull { it.second }.minOrNull()
            }
            Badge.SESSIONS5 -> peak(perDay.map { (d, l) -> d to l.size.toLong() }, b.target.toLong())

            Badge.STREAK3, Badge.STREAK7, Badge.STREAK21, Badge.STREAK50 -> series(b.target)
            Badge.DAYS100 -> reach(dayMs.map { it.first to 1L }, b.target.toLong())
            Badge.GOAL10 -> reach(dayMs.filter { it.second >= goalMinutes(settings) * 60_000L }.map { it.first to 1L }, b.target.toLong())
            Badge.EARLY -> firstRun { it.start.hour in 4..7 }
            Badge.NIGHT -> firstRun { it.start.hour >= 22 || it.start.hour < 4 }
            Badge.LONGDAY -> perDay.entries.firstOrNull { (_, l) -> l.any { it.start.hour in 4..8 } && l.any { it.end.toLocalDate() > it.day || it.end.hour >= 20 } }?.key.let { (if (it == null) 0L else 1L) to it }
            Badge.WEEKEND -> perDay.keys.firstOrNull { it.dayOfWeek == DayOfWeek.SUNDAY && it.minusDays(1) in perDay }.let { (if (it == null) 0L else 1L) to it }
            Badge.HOLIDAY -> firstRun { Schedule.holidayOn(it.day, schedule) != null }
            Badge.COMEBACK -> perDay.keys.zipWithNext().firstOrNull { (a, c) -> a.plusDays(14) < c }?.second.let { (if (it == null) 0L else 1L) to it }

            Badge.TASKS10 -> {
                val week = 7 * 24 * hourMs
                val at = done.map { it.t.doneAt!! }
                val i = at.indices.firstOrNull { it >= b.target - 1 && at[it] - at[it - b.target + 1] <= week }
                at.count { it >= nowMs - week }.toLong() to i?.let { done[it].day }
            }
            Badge.TASKS50, Badge.TASKS200 -> reach(done.map { it.day to 1L }, b.target.toLong())
            Badge.CLEAN -> {
                val hit = done.firstOrNull { d ->
                    val t = d.t.doneAt!!
                    tasks.none { it.createdAt <= t && (!it.done || (it.doneAt ?: 0L) > t) }
                }
                (if (hit == null) 0L else 1L) to hit?.day
            }
            Badge.CLEANUP -> peak(done.groupBy { it.day }.map { (d, l) -> d to l.size.toLong() }, b.target.toLong())
            Badge.AHEAD -> peak(done.filter { it.t.dueDate != null }.map { it.day to (it.t.dueDate!! - it.day.toEpochDay()).coerceAtLeast(0) }, b.target.toLong())
            Badge.PUNCTUAL -> {
                var n = 0L
                val row = done.filter { it.t.dueDate != null }.map { d ->
                    n = if (d.day.toEpochDay() <= d.t.dueDate!!) n + 1 else 0
                    d.day to n
                }
                n to peak(row, b.target.toLong()).second
            }

            Badge.EXAM3, Badge.EXAM10 -> reach(written.map { day(it.date) to 1L }, b.target.toLong())
            Badge.TRIPLE -> {
                val weeks = written.groupBy { Schedule.mondayOf(day(it.date)) }.map { (_, l) -> reach(l.map { day(it.date) to 1L }, b.target.toLong()) }
                (weeks.maxOfOrNull { it.first } ?: 0L) to weeks.mapNotNull { it.second }.minOrNull()
            }
            Badge.PREPARED -> {
                val each = exams.map { e ->
                    val d = day(e.date)
                    reach(runs.filter { it.s.subjectId == e.subjectId && it.day < d && it.day >= d.minusDays(7) }.map { it.day to it.ms }, b.target * hourMs)
                }
                (each.maxOfOrNull { it.first } ?: 0L) / hourMs to each.mapNotNull { it.second }.minOrNull()
            }
            Badge.GRADE13, Badge.GRADE15 -> bestMark(b.target)
            Badge.COLLECTOR -> marks(13, b.target)
            Badge.RISE -> peak(
                marks.groupBy { it.subjectId }.values.flatMap { l ->
                    l.zipWithNext().filter { (x, y) -> y.date > x.date }.map { (x, y) -> day(y.date) to (y.points - x.points).coerceAtLeast(0).toLong() }
                },
                b.target.toLong(),
            )
            Badge.ALLROUND10 -> reach(marks.filter { it.points >= 10 }.distinctBy { it.subjectId }.map { day(it.date) to 1L }, b.target.toLong())

            Badge.MIDNIGHT -> firstRun { it.start.hour == 0 || it.end.toLocalDate() > it.day }
            Badge.ANSWER42 -> firstRun { it.s.finished && it.ms / 60_000 == 42L }
            Badge.FRIDAY13 -> firstRun { it.day.dayOfMonth == 13 && it.day.dayOfWeek == DayOfWeek.FRIDAY }
            Badge.XMAS -> firstRun { it.day.monthValue == 12 && it.day.dayOfMonth in 24..26 }
            Badge.NEWYEAR -> firstRun { it.day.dayOfYear == 1 }
            Badge.LASTMIN -> done.firstOrNull { it.t.dueDate == it.day.toEpochDay() && it.at.hour in 4..7 }.let { (if (it == null) 0L else 1L) to it?.day }
        }
        return Badge.entries.map { b ->
            val (v, on) = compute(b)
            val saved = settings[BADGE_PREFIX + b.id]?.toLongOrNull()?.let { LocalDate.ofEpochDay(it) }
            BadgeState(b, v.toInt(), listOfNotNull(on, saved).minOrNull())
        }
    }

    /** Neu verdiente, noch nicht gespeicherte Abzeichen. */
    fun unsaved(list: List<BadgeState>, settings: Map<String, String>): List<BadgeState> =
        list.filter { it.earned && settings[BADGE_PREFIX + it.badge.id].isNullOrBlank() }

    /** Schon gefeierte Abzeichen, bei denen ein späterer Tag gespeichert ist als der wirkliche. */
    fun misdated(list: List<BadgeState>, settings: Map<String, String>): List<BadgeState> =
        list.filter { s -> s.earnedOn != null && settings[BADGE_PREFIX + s.badge.id]?.toLongOrNull()?.let { it > s.earnedOn.toEpochDay() } == true }
}
