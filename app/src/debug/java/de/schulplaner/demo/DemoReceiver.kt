package de.schulplaner.demo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.schulplaner.app
import de.schulplaner.data.AppDatabase
import de.schulplaner.data.CategoryKind
import de.schulplaner.data.DailyPin
import de.schulplaner.data.Event
import de.schulplaner.data.Exam
import de.schulplaner.data.ExamTopic
import de.schulplaner.data.Grade
import de.schulplaner.data.GradeCategory
import de.schulplaner.data.LessonOverride
import de.schulplaner.data.LessonSlot
import de.schulplaner.data.Letter
import de.schulplaner.data.Mood
import de.schulplaner.data.Setting
import de.schulplaner.data.SettingKeys
import de.schulplaner.data.StudyKind
import de.schulplaner.data.StudySession
import de.schulplaner.data.Subject
import de.schulplaner.data.Task
import de.schulplaner.data.TaskType
import de.schulplaner.ui.theme.SnowFall
import de.schulplaner.ui.wrapped.WrapKind
import de.schulplaner.ui.wrapped.WrappedLaunch
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/**
 * Nur für Screenshots in der Test-Version: füllt die App mit Beispieldaten und stellt Design, Thema und Schneehöhe ein.
 * adb shell am broadcast -n de.schulplaner/.demo.DemoReceiver --ez seed true --es theme dark --es season winter --ef snow 1
 */
class DemoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.app
        val result = goAsync()
        app.appScope.launch {
            try {
                intent.getStringExtra("theme")?.let { app.prefs.setTheme(it) }
                intent.getStringExtra("season")?.let { app.prefs.setSeason(it) }
                intent.getStringExtra("accent")?.let { app.prefs.setAccent(it) }
                if (intent.hasExtra("snow")) SnowFall.reached = intent.getFloatExtra("snow", 1f)
                intent.getStringExtra("wrapped")?.let { WrappedLaunch.pending = WrapKind.valueOf(it) to 0 }
                if (intent.hasExtra("changelog")) {
                    context.getSharedPreferences("neuigkeiten", Context.MODE_PRIVATE).edit().putInt("gesehen", intent.getIntExtra("changelog", 0)).commit()
                }
                if (intent.getBooleanExtra("seed", false)) seed(context)
            } finally {
                result.finish()
            }
        }
    }

    private suspend fun seed(context: Context) {
        val app = context.app
        app.repo.seedIfNeeded()
        app.repo.seedHessenHolidays()
        val db = AppDatabase.create(context)
        val dao = db.dao()
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        fun ms(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

        val subjects = listOf(
            Subject("s_ma", "Mathe", "Ma", 0xFF5B7FDB, "Hr. Winter", "204", true, 0),
            Subject("s_en", "Englisch", "En", 0xFFE07A5F, "Fr. Becker", "112", true, 1),
            Subject("s_de", "Deutsch", "De", 0xFFD9A441, "Fr. Sommer", "118", false, 2),
            Subject("s_bi", "Biologie", "Bio", 0xFF6BAF5B, "Hr. Klee", "B12", false, 3),
            Subject("s_ku", "Kunst", "Ku", 0xFFD96B9E, "Fr. Rosen", "K1", false, 4),
            Subject("s_ge", "Geschichte", "Ge", 0xFFB08968, "Hr. Vogt", "207", false, 5),
            Subject("s_sp", "Sport", "Sp", 0xFF3FA7A0, "Fr. Lauf", "Halle", false, 6),
            Subject("s_in", "Informatik", "Inf", 0xFF8E6BD9, "Hr. Bitter", "PC2", false, 7),
        )
        subjects.forEach { dao.upsertSubject(it.copy(updatedAt = now)) }
        val plan = listOf(
            listOf("s_ma" to 1, "s_de" to 3, "s_bi" to 5),
            listOf("s_en" to 1, "s_ge" to 3, "s_sp" to 5, "s_in" to 7),
            listOf("s_de" to 1, "s_ma" to 3, "s_ku" to 5),
            listOf("s_bi" to 1, "s_en" to 3, "s_in" to 5, "s_ge" to 7),
            listOf("s_ma" to 1, "s_sp" to 3, "s_en" to 5),
        )
        plan.forEachIndexed { d, list ->
            list.forEach { (s, p) -> dao.upsertSlot(LessonSlot("sl_${d}_$p", d + 1, p, 2, s, subjects.first { it.id == s }.room, updatedAt = now)) }
        }
        val monday = today.with(DayOfWeek.MONDAY)
        dao.upsertOverride(
            LessonOverride(LessonOverride.idFor("sl_2_5", monday.plusDays(2).toEpochDay()), "sl_2_5", monday.plusDays(2).toEpochDay(), room = "K3", note = "Vertretung Hr. Bitter", updatedAt = now),
        )
        dao.upsertOverride(
            LessonOverride(LessonOverride.idFor("sl_4_3", monday.plusDays(4).toEpochDay()), "sl_4_3", monday.plusDays(4).toEpochDay(), cancelled = true, updatedAt = now),
        )
        dao.upsertEvent(Event("ev1", "Museum mit Kunst", monday.plusDays(3).toEpochDay(), 5, 6, "11:20–12:50", "Städel", "Treffpunkt Haupteingang", 0xFFD96B9E, updatedAt = now))

        fun due(n: Long) = today.plusDays(n).toEpochDay()
        val tasks = listOf(
            Task("t1", "S. 84 Nr. 3a–d, 5", "", "s_ma", TaskType.HOMEWORK, due(0), createdAt = now),
            Task("t2", "Gedichtanalyse fertig schreiben", "Mit Zitaten aus Strophe 2 und 3", "s_de", TaskType.HOMEWORK, due(2), createdAt = now),
            Task("t3", "Workbook p. 42", "", "s_en", TaskType.HOMEWORK, due(1), createdAt = now),
            Task("t4", "Referat Zellatmung", "", "s_bi", TaskType.TALK, due(5), createdAt = now),
            Task("t5", "Farbkreis mischen", "", "s_ku", TaskType.HOMEWORK, due(-1), createdAt = now),
            Task("t6", "Taschenrechner Batterien kaufen", "", null, TaskType.OTHER, null, createdAt = now),
            Task("t7", "Vokabeln Unit 4", "", "s_en", TaskType.HOMEWORK, due(0), done = true, doneAt = now, createdAt = now),
        )
        tasks.forEach { dao.upsertTask(it.copy(updatedAt = now)) }
        // Erledigtes aus den letzten Wochen (für Rückblick und Abzeichen).
        for (i in 0L..27L) {
            val d = today.minusDays(2 + i * 2)
            val s = subjects[(i % 6).toInt()].id
            dao.upsertTask(Task("alt_$i", "Aufgabe $i", "", s, TaskType.HOMEWORK, d.plusDays(i % 7).toEpochDay(), done = true, doneAt = ms(d, 16, 20), createdAt = ms(d.minusDays(2), 12), updatedAt = now))
        }
        // Falscher Tag wie in älteren Versionen: muss rückblickend berichtigt werden.
        dao.upsertSetting(Setting("badge_start", "${today.toEpochDay()}", now))
        listOf(
            "Glykolyse, Citratzyklus und Atmungskette in eigenen Worten zusammenfassen und jeweils sagen, wo in der Zelle das passiert und wie viel ATP dabei herauskommt" to true,
            "Folien bauen" to true,
            "Bilder raussuchen, auf denen man das Mitochondrium mit innerer und äußerer Membran richtig gut erkennen kann" to false,
            "Einmal laut üben" to false,
        ).forEachIndexed { i, (t, d) -> dao.upsertTopic(ExamTopic("tp_t4_$i", "t4", t, d, i, now)) }

        dao.upsertExam(Exam("e1", "s_ma", due(3), 3, "Analysis", updatedAt = now))
        dao.upsertExam(Exam("e2", "s_bi", due(6), 1, "Zellbiologie", updatedAt = now))
        dao.upsertExam(Exam("e3", "s_ge", due(28), 3, "Weimarer Republik", updatedAt = now))
        dao.upsertExam(Exam("e4", "s_en", due(-9), 3, "Text analysis", updatedAt = now))
        listOf("Ableitungsregeln" to true, "Extremwertaufgaben" to true, "Kurvendiskussion" to true, "Integral berechnen" to false, "Flächen zwischen Graphen" to false)
            .forEachIndexed { i, (t, d) -> dao.upsertTopic(ExamTopic("tp_e1_$i", "e1", t, d, i, now)) }
        listOf("Zellaufbau" to true, "Enzyme" to false, "Zellatmung" to false).forEachIndexed { i, (t, d) -> dao.upsertTopic(ExamTopic("tp_e2_$i", "e2", t, d, i, now)) }
        listOf("Kommt die Partialbruchzerlegung dran?" to false, "Dürfen wir die Formelsammlung benutzen?" to true)
            .forEachIndexed { i, (t, d) -> dao.upsertTopic(ExamTopic("tp_q1_$i", "q_e1", t, d, i, now)) }

        val term = app.repo.terms.value.firstOrNull { today.toEpochDay() in it.startDate..it.endDate }?.id ?: "term_Q1"
        val pts = mapOf("s_ma" to listOf(12, 13, 11), "s_en" to listOf(13, 14, 12), "s_de" to listOf(9, 10), "s_bi" to listOf(11, 8), "s_ku" to listOf(14, 13), "s_ge" to listOf(7, 9), "s_sp" to listOf(12, 13), "s_in" to listOf(15, 14))
        pts.forEach { (s, l) ->
            dao.upsertCategory(GradeCategory("c_${s}_w", s, term, "Schriftlich", CategoryKind.WRITTEN, 50.0, 0, now))
            dao.upsertCategory(GradeCategory("c_${s}_o", s, term, "Mündlich", CategoryKind.ORAL, 50.0, 1, now))
            l.forEachIndexed { i, p ->
                dao.upsertGrade(Grade("g_${s}_$i", s, term, if (i == 0) "c_${s}_w" else "c_${s}_o", p, if (i == 0) "Klausur 1" else "Quartal $i", "", today.minusDays(40L - i * 15).toEpochDay(), updatedAt = now))
            }
        }

        val subs = listOf("s_ma", "s_bi", "s_en", "s_ge", "s_ma", "s_de")
        for (back in 0L..45L) {
            if (back % 5 == 3L) continue
            val d = today.minusDays(back)
            val start = ms(d, 15 + (back % 4).toInt(), 10)
            if (start > now) continue
            val len = (25 + (back * 17 % 65)) * 60_000L
            dao.upsertSession(StudySession("st_$back", StudyKind.all[(back % 3).toInt()], subs[(back % 6).toInt()], start, start + len, len, null, true, now))
        }
        for (back in 0L..40L) {
            val n = listOf(1, 0, 2, 1, 0, 1, 3)[(back % 7).toInt()]
            dao.upsertSetting(Setting(SettingKeys.MONSTER_PREFIX + today.minusDays(back).toEpochDay(), "$n", now))
            dao.upsertSetting(Setting(SettingKeys.MOOD_PREFIX + today.minusDays(back).toEpochDay(), Mood(((back * 3) % 5 + 1).toInt(), "").encode(), now))
        }
        val pins = listOf(DailyPin("t2", null, today.toEpochDay()), DailyPin("t4", "tp_t4_2", today.toEpochDay()))
        dao.upsertSetting(Setting(SettingKeys.DAILY_PINS, Json.encodeToString(ListSerializer(DailyPin.serializer()), pins), now))
        dao.upsertLetter(Letter("l1", "Elternbrief", now, updatedAt = now))
        // Eigene Datenbankverbindung: App danach neu starten, damit sie alles sieht.
        db.close()
    }
}
