package de.schulplaner.ui.wrapped

import de.schulplaner.data.Exam
import de.schulplaner.data.Grade
import de.schulplaner.data.SettingKeys
import de.schulplaner.data.StudyKind
import de.schulplaner.data.StudySession
import de.schulplaner.data.Subject
import de.schulplaner.data.Task
import de.schulplaner.data.TaskType
import de.schulplaner.domain.Schedule
import de.schulplaner.domain.ScheduleData
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.IsoFields

/** Rückblick: eine Woche, ein Monat oder ein Jahr. */
enum class WrapKind(val label: String) { WEEK("Woche"), MONTH("Monat"), YEAR("Jahr") }

data class WrapPeriod(val kind: WrapKind, val start: LocalDate, val endExcl: LocalDate) {
    /** "Deine Woche", "Dein November", "Dein 2026". */
    val headline: String
        get() = when (kind) {
            WrapKind.WEEK -> "Deine Woche"
            WrapKind.MONTH -> "Dein " + monthNames[start.monthValue - 1]
            WrapKind.YEAR -> "Dein ${start.year}"
        }

    /** "KW 48 · 23.–29. Nov", "November 2026", "2026". */
    val label: String
        get() = when (kind) {
            WrapKind.WEEK -> {
                val end = endExcl.minusDays(1)
                "KW ${start.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)} · ${start.dayOfMonth}.${if (start.month != end.month) " " + monthShort[start.monthValue - 1] else ""}–${end.dayOfMonth}. ${monthShort[end.monthValue - 1]}"
            }
            WrapKind.MONTH -> "${monthNames[start.monthValue - 1]} ${start.year}"
            WrapKind.YEAR -> "${start.year}"
        }

    /** "letzte Woche", "im Oktober", "2025" – für Vergleiche. */
    val previousLabel: String
        get() = when (kind) {
            WrapKind.WEEK -> "der Woche davor"
            WrapKind.MONTH -> monthNames[start.minusMonths(1).monthValue - 1]
            WrapKind.YEAR -> "${start.year - 1}"
        }

    fun previous(): WrapPeriod = of(kind, start, -1)

    val key: String get() = "${kind.name}_${start.toEpochDay()}"

    companion object {
        val monthNames = listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")
        val monthShort = listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")

        /** Zeitraum, der [day] enthält, um [offset] Zeiträume verschoben. */
        fun of(kind: WrapKind, day: LocalDate, offset: Int): WrapPeriod = when (kind) {
            WrapKind.WEEK -> {
                val monday = day.with(DayOfWeek.MONDAY).plusWeeks(offset.toLong())
                WrapPeriod(kind, monday, monday.plusDays(7))
            }
            WrapKind.MONTH -> {
                val m = YearMonth.from(day).plusMonths(offset.toLong())
                WrapPeriod(kind, m.atDay(1), m.plusMonths(1).atDay(1))
            }
            WrapKind.YEAR -> {
                val y = day.year + offset
                WrapPeriod(kind, LocalDate.of(y, 1, 1), LocalDate.of(y + 1, 1, 1))
            }
        }
    }
}

data class SubjectTime(val subject: Subject?, val ms: Long)

data class WrapStats(
    val period: WrapPeriod,
    val studyMs: Long,
    val previousStudyMs: Long,
    val studyDays: Int,
    val sessions: Int,
    val longestSessionMs: Long,
    val longestStreak: Int,
    val topSubjects: List<SubjectTime>,
    val byKind: Map<String, Long>,
    val favouriteWeekday: DayOfWeek?,
    val favouriteHour: Int?,
    val tasksDone: Int,
    val homeworkDone: Int,
    val onTimePercent: Int?,
    val topTaskSubject: Subject?,
    val lessonPeriods: Int,
    val cancelledPeriods: Int,
    val topLessonSubject: Subject?,
    val events: Int,
    val exams: Int,
    val grades: Int,
    val averagePoints: Double?,
    val bestGrade: Pair<Int, Subject?>?,
    val monster: Int,
    val previousMonster: Int,
) {
    val caffeineMg: Int get() = monster * 160

    /** Lerntyp nach Tageszeit. */
    val persona: Pair<String, String>
        get() {
            val h = favouriteHour ?: return "Entspannt" to "Diesmal stand das Lernen nicht im Mittelpunkt – auch Pausen gehören dazu."
            val weekend = favouriteWeekday == DayOfWeek.SATURDAY || favouriteWeekday == DayOfWeek.SUNDAY
            return when {
                weekend && h >= 10 -> "Wochenend-Profi" to "Wenn andere ausschlafen, legst du los."
                h < 9 -> "Frühaufsteher" to "Du lernst, bevor der Tag richtig anfängt."
                h < 13 -> "Vormittags-Ass" to "Freistunden und Vormittage nutzt du konsequent."
                h < 17 -> "Nachmittags-Lerner" to "Schule aus, kurz durchatmen – und dann ran."
                h < 21 -> "Abend-Fokus" to "Am Abend bist du am konzentriertesten."
                else -> "Nachteule" to "Wenn alle schlafen, läuft bei dir die Stoppuhr."
            }
        }

    val isEmpty: Boolean get() = studyMs == 0L && tasksDone == 0 && lessonPeriods == 0 && exams == 0 && grades == 0 && monster == 0

    companion object {
        fun compute(
            period: WrapPeriod,
            today: LocalDate,
            sessions: List<StudySession>,
            tasks: List<Task>,
            exams: List<Exam>,
            grades: List<Grade>,
            subjects: Map<String, Subject>,
            settings: Map<String, String>,
            schedule: ScheduleData,
        ): WrapStats {
            val zone = ZoneId.systemDefault()
            val now = System.currentTimeMillis()
            fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
            fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            val from = ms(period.start)
            val to = ms(period.endExcl)
            val prev = period.previous()

            val inRange = sessions.filter { !it.deleted && it.startedAt in from until to }
            val studyMs = inRange.sumOf { it.totalMs(now) }
            val prevMs = sessions.filter { !it.deleted && it.startedAt in ms(prev.start) until ms(prev.endExcl) }.sumOf { it.totalMs(now) }
            val days = inRange.filter { it.totalMs(now) > 60_000 }.map { day(it.startedAt) }.toSortedSet()
            var streak = 0
            var best = 0
            var last: LocalDate? = null
            for (d in days) {
                streak = if (last != null && last.plusDays(1) == d) streak + 1 else 1
                best = maxOf(best, streak)
                last = d
            }
            val bySubject = inRange.groupBy { it.subjectId }
                .map { (id, l) -> SubjectTime(id?.let { subjects[it] }, l.sumOf { it.totalMs(now) }) }
                .filter { it.ms > 0 }
                .sortedByDescending { it.ms }
            val byKind = inRange.groupBy { it.kind }.mapValues { (_, l) -> l.sumOf { it.totalMs(now) } }
            val weekday = inRange.groupBy { day(it.startedAt).dayOfWeek }.maxByOrNull { (_, l) -> l.sumOf { it.totalMs(now) } }?.key
            val hour = inRange.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).hour }.maxByOrNull { (_, l) -> l.sumOf { it.totalMs(now) } }?.key

            val done = tasks.filter { !it.deleted && it.done && (it.doneAt ?: 0) in from until to }
            val withDue = done.filter { it.dueDate != null && it.doneAt != null }
            val onTime = if (withDue.isEmpty()) null else withDue.count { day(it.doneAt!!).toEpochDay() <= it.dueDate!! } * 100 / withDue.size
            val topTaskSubject = done.mapNotNull { it.subjectId }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key?.let { subjects[it] }

            // Unterricht bis heute zählen (jede Stunde einer Doppelstunde einzeln).
            var held = 0
            var out = 0
            val perSubject = mutableMapOf<String, Int>()
            var d = period.start
            val stop = minOf(period.endExcl, today.plusDays(1))
            while (d.isBefore(stop)) {
                for (l in Schedule.lessonsOn(d, schedule)) {
                    for (p in l.firstPeriod..l.lastPeriod) {
                        if (p in l.replaced) continue
                        if (l.cancelledAt(p)) {
                            out++
                        } else {
                            held++
                            perSubject.merge(l.slot.subjectId, 1, Int::plus)
                        }
                    }
                }
                d = d.plusDays(1)
            }
            val startDay = period.start.toEpochDay()
            val endDay = period.endExcl.toEpochDay()
            val events = schedule.events.count { it.date in startDay until endDay }
            val periodExams = exams.filter { !it.deleted && it.date in startDay until endDay && it.date <= today.toEpochDay() }
            val periodGrades = grades.filter { !it.deleted && it.date in startDay until endDay }
            val avg = if (periodGrades.isEmpty()) null else periodGrades.map { it.points }.average()
            val bestGrade = periodGrades.maxByOrNull { it.points }?.let { it.points to subjects[it.subjectId] }

            fun monsterIn(a: LocalDate, b: LocalDate): Int {
                val s = a.toEpochDay()
                val e = b.toEpochDay()
                return settings.entries.sumOf { (k, v) ->
                    if (!k.startsWith(SettingKeys.MONSTER_PREFIX)) return@sumOf 0
                    val dd = k.removePrefix(SettingKeys.MONSTER_PREFIX).toLongOrNull() ?: return@sumOf 0
                    if (dd in s until e) v.toIntOrNull() ?: 0 else 0
                }
            }

            return WrapStats(
                period = period,
                studyMs = studyMs,
                previousStudyMs = prevMs,
                studyDays = days.size,
                sessions = inRange.size,
                longestSessionMs = inRange.maxOfOrNull { it.totalMs(now) } ?: 0,
                longestStreak = best,
                topSubjects = bySubject.take(5),
                byKind = byKind,
                favouriteWeekday = weekday,
                favouriteHour = hour,
                tasksDone = done.size,
                homeworkDone = done.count { it.type == TaskType.HOMEWORK },
                onTimePercent = onTime,
                topTaskSubject = topTaskSubject,
                lessonPeriods = held,
                cancelledPeriods = out,
                topLessonSubject = perSubject.maxByOrNull { it.value }?.key?.let { subjects[it] },
                events = events,
                exams = periodExams.size,
                grades = periodGrades.size,
                averagePoints = avg,
                bestGrade = bestGrade,
                monster = monsterIn(period.start, period.endExcl),
                previousMonster = monsterIn(prev.start, prev.endExcl),
            )
        }
    }
}

object WrapFmt {
    fun duration(ms: Long): String {
        val min = ms / 60_000
        return when {
            min >= 60 -> "${min / 60} h ${(min % 60).toString().padStart(2, '0')} min"
            else -> "$min min"
        }
    }

    fun weekday(d: DayOfWeek): String = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")[d.value - 1]

    fun weekdayPlural(d: DayOfWeek): String = weekday(d).lowercase() + "s"

    fun studyKind(kind: String) = StudyKind.label(kind)
}
