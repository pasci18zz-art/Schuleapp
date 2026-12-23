package de.schulplaner.ui

import de.schulplaner.ui.components.PrimaryButton
import de.schulplaner.ui.components.IconChip
import de.schulplaner.ui.components.Ic
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.schulplaner.ui.components.colors
import de.schulplaner.ui.theme.T

/** Eine Version mit ihren Neuerungen. [id] zählt einfach hoch. */
data class ChangeEntry(val id: Int, val title: String, val items: List<String>)

/**
 * Neuigkeiten: Beim ersten Start nach einem Update werden alle Einträge gezeigt,
 * die seit der zuletzt installierten Version dazugekommen sind. Neue Einträge immer unten anhängen.
 */
object Changelog {
    val entries = listOf(
        ChangeEntry(
            1, "Lernzeit-Kachel",
            listOf("Lernzeit über die Schnelleinstellungen starten: Bereich und Fach wählen, Uhr läuft"),
        ),
        ChangeEntry(
            2, "Termine",
            listOf(
                "Termine im Stundenplan mit Farbe, Uhrzeit, Raum und Stunden – ersetzen dort den Unterricht",
                "Abends Erinnerung an Termine für morgen",
            ),
        ),
        ChangeEntry(
            3, "Elternbrief, Stunden ersetzen & mehr",
            listOf(
                "Elternbrief über das Plus eintragen (Aufgaben-Tab oder Schnell-Kachel → „Elternbrief“)",
                "Offener Elternbrief: roter Punkt bei „Heute“ und roter Hinweis oben zum Abhaken",
                "Eltern-Geräte (Ansichtsmodus) bekommen eine Mitteilung bei neuem Elternbrief und neuer Note",
                "Stundenplan: „Stunden ersetzen“ – Stunden antippen, auch über mehrere Tage, dann durch eine Veranstaltung ersetzen",
                "Neuigkeiten wie diese erscheinen jetzt einmal nach jedem Update",
            ),
        ),
        ChangeEntry(
            4, "Fragen zur Klausur",
            listOf("Neuer Reiter „Fragen“ in der Klausur und im Lernzettel – dieselbe Liste, abhaken, wenn geklärt"),
        ),
        ChangeEntry(
            5, "Now Bar",
            listOf("Einstellungen › Benachrichtigungen: zeigt, ob die Lernzeit in die Now Bar darf, mit Knopf zum Einschalten"),
        ),
        ChangeEntry(
            6, "Winter & Rückblick",
            listOf(
                "Im Winter-/Weihnachtsdesign sammelt sich Schnee auf Kacheln und der Leiste, mit Eiszapfen, Raureif und Schneehügeln",
                "Rückblick wie Wrapped: Woche, Monat und Jahr als Story – Lernzeit, Top-Fächer, Lerntyp, Aufgaben, Unterricht, Noten, Monster",
                "Startseite zeigt den Rückblick an, wenn er dran ist; sonst unter Einstellungen › Rückblick. Am Ende lässt er sich als Bild teilen",
            ),
        ),
        ChangeEntry(
            7, "Fluffiger Schnee & Schneemänner",
            listOf(
                "Schnee auf den Kacheln jetzt weich und rund, mit Glitzern, rutschenden Schneebröckchen und tropfenden Eiszapfen",
                "Schneemänner neben der Leiste – sie blinzeln, winken und der Schal weht",
                "Lange Unterpunkte: Haken oben bei der ersten Zeile, Zeilen abwechselnd hinterlegt",
            ),
        ),
        ChangeEntry(
            8, "Alles neu gemacht",
            listOf(
                "Frischer Look: klarere Kacheln, bunte Symbole, weichere Farben und Verläufe auf allen Seiten",
                "Farbe der App selbst wählen: Einstellungen › Darstellung › Farbe",
                "Neue Kachel „Dein Tag“: drei Ringe für Unterricht, Aufgaben und Lernzeit, dazu deine Lernserie",
                "Fortschritt mit Level, Lernkalender und 16 Abzeichen zum Freischalten",
                "Nächste Klausur groß mit Countdown, Stundenplan zeigt mit einer Linie, wo du gerade bist",
                "Schnee liegt jetzt richtig auf den Kacheln",
                "Rückblick füllt jetzt den ganzen Bildschirm",
            ),
        ),
        ChangeEntry(
            9, "Flüssiger, mehr Abzeichen, mehr Rückblick",
            listOf(
                "Viel weniger Rechenarbeit beim Scrollen, vor allem auf dem Tablet",
                "Neue Schneedecke unten: Kacheln verschwinden beim Scrollen dahinter. Die Schneemänner sind weg",
                "47 Abzeichen in Bronze, Silber, Gold und Kristall, sechs davon geheim",
                "Bei jedem Abzeichen steht der Tag, an dem du es wirklich verdient hast, auch rückblickend",
                "Rückblick: Durchschnitte, Rekordtag, Lernuhr, Verlauf, lustige Vergleiche und Unterricht in Schul- und Zeitstunden",
                "Der Kreis bei „Dein Tag“ ist neu gezeichnet und zeigt, wie viel vom Tag geschafft ist",
            ),
        ),
    )

    /** Stand vor Einführung der Neuigkeiten (Build 41): Wer von dort aktualisiert, sieht alles danach. */
    private const val BEFORE_CHANGELOG = 2
    private const val PREFS = "neuigkeiten"
    private const val KEY = "gesehen"

    fun unseen(context: Context): List<ChangeEntry> {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = if (sp.contains(KEY)) {
            sp.getInt(KEY, 0)
        } else {
            // Frisch installiert: keine Neuigkeiten zeigen. Aktualisiert: alles seit der letzten Version.
            val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            val fresh = info == null || info.firstInstallTime == info.lastUpdateTime
            if (fresh) entries.maxOf { it.id } else BEFORE_CHANGELOG
        }
        return entries.filter { it.id > seen }
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, entries.maxOf { it.id }).apply()
    }
}

/** Zeigt die Neuigkeiten einmal nach einem Update. */
@Composable
fun ChangelogDialog() {
    val ctx = LocalContext.current
    val c = colors
    var list by remember { mutableStateOf(Changelog.unseen(ctx)) }
    if (list.isEmpty()) {
        // Auch bei frischer Installation merken, damit spätere Updates richtig zählen.
        remember { Changelog.markSeen(ctx) }
        return
    }
    val close = {
        Changelog.markSeen(ctx)
        list = emptyList()
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = close) {
        val shape = RoundedCornerShape(30.dp)
        val tints = listOf(0xFFF07B3F, 0xFF3E7BFA, 0xFF18A974, 0xFFB14FD8, 0xFFE5566D, 0xFFF29A2E)
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(shape).background(c.sheet)) {
            Column(
                Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(c.heroStart, c.heroEnd))).padding(horizontal = 22.dp, vertical = 22.dp),
            ) {
                Icon(Ic.Sparkle, null, tint = Color.White, modifier = Modifier.size(30.dp))
                Text("Neu in der App", style = T.title.copy(fontSize = 26.sp), color = Color.White, modifier = Modifier.padding(top = 8.dp))
            }
            Column(
                Modifier
                    .heightIn(max = 400.dp)
                    // Unten weich auslaufen lassen: zeigt, dass es weitergeht.
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - 26.dp.toPx(), endY = size.height),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                    }
                    .verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                var n = 0
                list.asReversed().forEach { e ->
                    Text(e.title, style = T.section, color = c.text)
                    e.items.forEach { item ->
                        val tint = Color(tints[n++ % tints.size])
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.padding(top = 1.dp)) { IconChip(Ic.Check, tint, size = 22.dp, solid = true) }
                            Text(item, style = T.bodyRegular.copy(lineHeight = 20.sp), color = c.text, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            PrimaryButton("Alles klar", close, Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 20.dp))
        }
    }
}
