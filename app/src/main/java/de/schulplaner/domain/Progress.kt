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
    enum class Badge(val id: String, val title: String, val about: String, val target: Int) {
        FIRST("start", "Erster Schritt", "Zum ersten Mal die Lernuhr benutzt", 1),
        STREAK3("serie3", "Warmgelaufen", "3 Lerntage in Folge", 3),
        STREAK7("serie7", "In Flammen", "7 Lerntage in Folge", 7),
        STREAK21("serie21", "Unaufhaltsam", "21 Lerntage in Folge", 21),
        HOURS10("std10", "Zehn Stunden", "10 Stunden gelernt", 10),
        HOURS50("std50", "Fünfzig Stunden", "50 Stunden gelernt", 50),
        HOURS100("std100", "Hundert Stunden", "100 Stunden gelernt", 100),
        MARATHON("marathon", "Marathon", "90 Minuten am Stück gelernt", 90),
        EARLY("frueh", "Frühaufsteher", "Vor 8 Uhr gelernt", 1),
        NIGHT("nacht", "Nachteule", "Nach 22 Uhr gelernt", 1),
        SUBJECTS("vielfalt", "Allrounder", "Für 6 verschiedene Fächer gelernt", 6),
        TASKS10("auf10", "Abräumer", "10 Aufgaben in 7 Tagen erledigt", 10),
        CLEAN("leer", "Blitzblank", "Alle Aufgaben erledigt", 1),
        EXAM3("klausur3", "Klausurprofi", "3 Klausuren geschrieben", 3),
        GRADE13("note13", "Bestnote", "Eine Note mit 13 Punkten oder mehr", 13),
        GRADE15("note15", "Perfekt", "15 Punkte geholt", 15),
    }

    data class BadgeState(val badge: Badge, val value: Int, val earnedOn: LocalDate?) {
        val earned: Boolean get() = earnedOn != null
        val part: Float get() = if (earned) 1f else (value.toFloat() / badge.target).coerceIn(0f, 1f)
    }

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
        val days = perDay(sessions, nowMs)
        val streak = streak(days, today, schedule)
        val hours = (sessions.sumOf { it.totalMs(nowMs) } / 3_600_000L).toInt()
        val longest = ((sessions.maxOfOrNull { it.totalMs(nowMs) } ?: 0L) / 60_000L).toInt()
        val zone = ZoneId.systemDefault()
        val real = sessions.filter { it.totalMs(nowMs) >= 60_000L }
        val startHours = real.map { Instant.ofEpochMilli(it.startedAt).atZone(zone).hour }
        val weekAgo = nowMs - 7L * 24 * 3_600_000
        val best = grades.maxOfOrNull { it.points } ?: 0
        fun value(b: Badge): Int = when (b) {
            Badge.FIRST -> if (real.isNotEmpty()) 1 else 0
            Badge.STREAK3, Badge.STREAK7, Badge.STREAK21 -> streak
            Badge.HOURS10, Badge.HOURS50, Badge.HOURS100 -> hours
            Badge.MARATHON -> longest
            Badge.EARLY -> if (startHours.any { it in 4..7 }) 1 else 0
            Badge.NIGHT -> if (startHours.any { it >= 22 || it < 4 }) 1 else 0
            Badge.SUBJECTS -> real.mapNotNull { it.subjectId }.distinct().size
            Badge.TASKS10 -> tasks.count { it.done && (it.doneAt ?: 0L) >= weekAgo }
            Badge.CLEAN -> if (tasks.any { it.done } && tasks.none { !it.done }) 1 else 0
            Badge.EXAM3 -> exams.count { Timing.examOver(it, now, schedule) }
            Badge.GRADE13, Badge.GRADE15 -> best
        }
        return Badge.entries.map { b ->
            val v = value(b)
            val saved = settings[BADGE_PREFIX + b.id]?.toLongOrNull()?.let { LocalDate.ofEpochDay(it) }
            BadgeState(b, v, saved ?: if (v >= b.target) today else null)
        }
    }

    /** Neu verdiente, noch nicht gespeicherte Abzeichen. */
    fun unsaved(list: List<BadgeState>, settings: Map<String, String>): List<BadgeState> =
        list.filter { it.earned && settings[BADGE_PREFIX + it.badge.id] == null }

}
