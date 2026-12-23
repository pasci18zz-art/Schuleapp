package de.schulplaner.ui.settings

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.schulplaner.R
import de.schulplaner.app
import de.schulplaner.data.Holiday
import de.schulplaner.data.TaskKind
import de.schulplaner.ui.components.HolidayLook
import de.schulplaner.ui.components.KindIcons
import de.schulplaner.ui.components.SubjectIcons
import de.schulplaner.ui.components.Sym
import de.schulplaner.data.HolidayKind
import de.schulplaner.reminders.Reminders
import de.schulplaner.ui.components.ColorRow
import de.schulplaner.ui.components.FormGroup
import de.schulplaner.ui.components.FormRow
import de.schulplaner.ui.components.FormTextRow
import de.schulplaner.ui.components.FormValueRow
import de.schulplaner.ui.components.MiniSegmented
import de.schulplaner.ui.components.MoreSection
import androidx.compose.foundation.layout.width
import de.schulplaner.data.PeriodTime
import de.schulplaner.data.SettingKeys
import de.schulplaner.data.Subject
import de.schulplaner.data.Term
import de.schulplaner.domain.Fmt
import de.schulplaner.domain.Schedule
import de.schulplaner.quick.QuickHaTileService
import de.schulplaner.ui.LocalNavigator
import de.schulplaner.ui.Tabs
import de.schulplaner.ui.Routes
import de.schulplaner.ui.components.AppSheet
import de.schulplaner.ui.components.ConfirmDialog
import de.schulplaner.ui.components.DateDialog
import de.schulplaner.ui.components.EmptyHint
import de.schulplaner.ui.components.Field
import de.schulplaner.ui.components.FormLabel
import de.schulplaner.ui.components.GlassCard
import de.schulplaner.ui.components.SecondaryButton
import de.schulplaner.ui.components.GlassIconButton
import de.schulplaner.ui.components.Ic
import de.schulplaner.ui.components.Pill
import de.schulplaner.ui.components.PickerRow
import de.schulplaner.ui.components.ScreenHeader
import de.schulplaner.ui.components.Segmented
import de.schulplaner.ui.components.SheetHeader
import de.schulplaner.ui.components.SoftIconButton
import de.schulplaner.ui.components.SubjectDot
import de.schulplaner.ui.components.TimeDialog
import de.schulplaner.ui.components.colors
import de.schulplaner.ui.components.screenPadding
import de.schulplaner.ui.components.subjectColor
import de.schulplaner.ui.theme.SubjectPalette
import de.schulplaner.ui.theme.T
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
private fun SettingsPage(
    title: String,
    root: Boolean = false,
    action: (@Composable () -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val nav = LocalNavigator.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(screenPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (root) {
            ScreenHeader(title = title)
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Ic.ChevronLeft, "Zurück", { if (onBack != null) onBack() else nav.back() })
                Box(Modifier.weight(1f))
                action?.invoke()
            }
            ScreenHeader(title = title, top = 2.dp)
        }
        content()
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, tint: Color? = null, onClick: () -> Unit) {
    val c = colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        de.schulplaner.ui.components.IconChip(icon, tint ?: c.accent, size = 42.dp, solid = tint != null)
        Column(Modifier.weight(1f)) {
            Text(title, style = T.body, color = c.text)
            Text(subtitle, style = T.small, color = c.sub)
        }
        Icon(Ic.ChevronRight, null, tint = c.sub, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun SettingsScreen() {
    val nav = LocalNavigator.current
    val c = colors
    val ctx = LocalContext.current
    val repo = ctx.app.repo
    val prefs = ctx.app.prefs
    val scope = rememberCoroutineScope()
    val subjects by repo.subjects.collectAsStateWithLifecycle()
    val terms by repo.terms.collectAsStateWithLifecycle()
    val periods by repo.periods.collectAsStateWithLifecycle()
    val holidays by repo.holidays.collectAsStateWithLifecycle()
    val kinds by repo.taskKinds.collectAsStateWithLifecycle()
    val schedule by repo.scheduleData.collectAsStateWithLifecycle()
    val theme by prefs.theme.collectAsStateWithLifecycle("system")
    val reminderOn by prefs.reminderOn.collectAsStateWithLifecycle(true)
    val reminderMinute by prefs.reminderMinute.collectAsStateWithLifecycle(18 * 60)
    var pickTime by remember { mutableStateOf(false) }
    var pickBriefTime by remember { mutableStateOf(false) }
    val season by prefs.season.collectAsStateWithLifecycle("standard")
    val accent by prefs.accent.collectAsStateWithLifecycle("auto")
    val briefOn by prefs.briefOn.collectAsStateWithLifecycle(true)
    val briefMinute by prefs.briefMinute.collectAsStateWithLifecycle(6 * 60 + 30)
    val today = LocalDate.now()
    val readOnly by prefs.readOnly.collectAsStateWithLifecycle()
    val settingsMap by repo.settings.collectAsStateWithLifecycle()
    var confirmReadOnly by remember { mutableStateOf<Boolean?>(null) }
    // Untermenü ("" = Übersicht).
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    androidx.activity.compose.BackHandler(enabled = page.isNotEmpty()) { page = "" }

    SettingsPage(
        when (page) {
            "schule" -> "Schule"
            "darstellung" -> "Darstellung"
            "mitteilungen" -> "Benachrichtigungen"
            "geraet" -> "Gerät & Sync"
            else -> "Einstellungen"
        },
        root = page.isEmpty(),
        onBack = { page = "" },
    ) {
        if (page.isEmpty()) {
            GlassCard(padding = PaddingValues(6.dp)) {
                if (!readOnly) NavRow(Ic.Book, "Schule", "Fächer, Halbjahre, Stundenzeiten, Ferien, A/B-Wochen, Aufgabenarten", Color(0xFF4C7DF0)) { page = "schule" }
                NavRow(Ic.Sun, "Darstellung", "Farben, Hell/Dunkel, Jahreszeiten, Startseite", Color(0xFFF29A2E)) { page = "darstellung" }
                NavRow(Ic.Clock, "Benachrichtigungen", "Morgenbrief, Erinnerung am Vorabend, Schnell-HA", Color(0xFFE5566D)) { page = "mitteilungen" }
                NavRow(Ic.User, "Gerät & Sync", "Ansichtsmodus, Anmeldung und Abgleich", Color(0xFF6B7688)) { page = "geraet" }
                NavRow(Ic.Trophy, "Fortschritt", "Level, Lernserie und Abzeichen", Color(0xFF21A67A)) { nav.open(Routes.PROGRESS) }
                NavRow(Ic.Sparkle, "Rückblick", "Wrapped für Woche, Monat und Jahr", Color(0xFFB14FD8)) { nav.open(Routes.WRAPPED) }
            }
        }
        if (page == "schule") {
            if (!readOnly) GlassCard(padding = PaddingValues(6.dp)) {
                NavRow(Ic.Book, "Fächer", "${subjects.size} Fächer · Farben, Lehrer, Räume", Color(0xFF4C7DF0)) { nav.open(Routes.SET_SUBJECTS) }
                NavRow(Ic.Layers, "Halbjahre", terms.joinToString(", ") { it.name }.ifBlank { "Keine" }, Color(0xFF8A5CE0)) { nav.open(Routes.SET_TERMS) }
                NavRow(Ic.Clock, "Stundenzeiten", "${periods.size} Stunden", Color(0xFF18A974)) { nav.open(Routes.SET_PERIODS) }
                NavRow(Ic.Palm, "Ferien & freie Tage", "${holidays.size} eingetragen", Color(0xFFF29A2E)) { nav.open(Routes.SET_HOLIDAYS) }
                NavRow(Sym.House, "Aufgabenarten", kinds.joinToString(", ") { it.name }, Color(0xFFE5566D)) { nav.open(Routes.SET_KINDS) }
            }

            if (!readOnly) LernzettelCard(settingsMap, kinds)

            if (!readOnly) GlassCard(padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    de.schulplaner.ui.components.IconChip(Ic.Swap, c.accent, solid = true)
                    Text("A/B-Wochen", style = T.section, color = c.text, modifier = Modifier.weight(1f))
                    Segmented(listOf(true to "An", false to "Aus"), schedule.abEnabled, {
                        repo.setSetting(SettingKeys.AB_ENABLED, it.toString())
                    }, Modifier.size(width = 130.dp, height = 46.dp))
                }
                if (schedule.abEnabled) {
                    val current = Schedule.weekTypeOf(today, schedule)
                    Text("Diese Woche ist:", style = T.small, color = c.sub, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                    val monday = Schedule.mondayOf(today).toEpochDay()
                    Segmented(listOf("A" to "A-Woche", "B" to "B-Woche"), current ?: "A", { picked ->
                        val ref = if (picked == "A") monday else monday - 7
                        repo.setSetting(SettingKeys.AB_REFERENCE, ref.toString())
                    })
                }
            }

        }
        if (page == "darstellung") {
            GlassCard(padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    de.schulplaner.ui.components.IconChip(Ic.Sun, c.accent, solid = true)
                    Text("Darstellung", style = T.section, color = c.text)
                }
                Segmented(
                    listOf("system" to "System", "light" to "Hell", "dark" to "Dunkel"),
                    theme,
                    { v -> scope.launch { prefs.setTheme(v) } },
                    Modifier.padding(top = 12.dp),
                )
                Text("Farbe", style = T.label, color = c.sub, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                AccentPicker(accent) { scope.launch { prefs.setAccent(it) } }
                Text("Design-Thema", style = T.label, color = c.sub, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                val auto = de.schulplaner.ui.theme.Season.forDate(today)
                val options = listOf("standard" to "Standard", de.schulplaner.ui.theme.Season.AUTO to "Saisonal · ${auto.label}") +
                    de.schulplaner.ui.theme.Season.entries.filter { it != de.schulplaner.ui.theme.Season.STANDARD }.map { it.key to it.label }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { (key, label) ->
                        val look = de.schulplaner.ui.theme.Season.resolve(key, today)
                        de.schulplaner.ui.components.ChoiceChip(label, season == key, { scope.launch { prefs.setSeason(key) } }, leading = {
                            SeasonDot(look)
                        })
                    }
                }
                Text(
                    "Saisonal wechselt von selbst: Herbstblätter, Schnee, Weihnachten, Frühlingsblüten, Sommerfunkeln.",
                    style = T.small,
                    color = c.sub,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            GlassCard(padding = PaddingValues(6.dp)) {
                NavRow(Ic.Grid, "Startseite anpassen", "Kacheln verschieben, Größe ändern, ausblenden", Color(0xFF4C7DF0)) {
                    de.schulplaner.ui.today.HomeLayoutStore.editing = true
                    nav.tab(Tabs.TODAY)
                }
            }

            GlassCard(padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    de.schulplaner.ui.components.IconChip(Ic.Palm, c.accent, solid = true)
                    Text("Ferien-Countdown", style = T.section, color = c.text)
                }
                de.schulplaner.ui.today.HomePrefs.load(ctx)
                Segmented(
                    listOf(
                        de.schulplaner.ui.today.HomePrefs.FERIEN_DAYS to "Tage",
                        de.schulplaner.ui.today.HomePrefs.FERIEN_SCHOOL to "Schultage",
                        de.schulplaner.ui.today.HomePrefs.FERIEN_BOTH to "Beides",
                    ),
                    de.schulplaner.ui.today.HomePrefs.ferienMode,
                    { de.schulplaner.ui.today.HomePrefs.setFerienMode(ctx, it) },
                    Modifier.padding(top = 12.dp),
                )
                Text("Schultage: Mo–Fr ohne Ferien und Feiertage. Gilt nur für dieses Gerät.", style = T.small, color = c.sub, modifier = Modifier.padding(top = 8.dp))
            }

        }
        if (page == "mitteilungen") {
            if (!readOnly) NowBarCard()
            if (!readOnly) GlassCard(padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    de.schulplaner.ui.components.IconChip(Ic.Sun, c.accent, solid = true)
                    Text("Morgenbrief", style = T.section, color = c.text, modifier = Modifier.weight(1f))
                    MiniSegmented(listOf(true to "An", false to "Aus"), briefOn, { on ->
                        scope.launch {
                            prefs.setBrief(on, briefMinute)
                            de.schulplaner.brief.MorningBrief.scheduleFromPrefs(ctx)
                        }
                    }, Modifier.width(110.dp))
                }
                if (briefOn) {
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Uhrzeit", style = T.body, color = c.sub, modifier = Modifier.weight(1f))
                        Text(
                            Fmt.minutes(briefMinute) + " Uhr",
                            style = T.body,
                            color = c.text,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.line).clickable { pickBriefTime = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    Text(
                        "Tagesüberblick als Live-Mitteilung (Now Bar): Stunden, wichtigste Aufgaben, Klausuren, Besonderes. " +
                            "Am Wochenende und in den Ferien nur, wenn noch Aufgaben offen sind. Verschwindet zu Unterrichtsbeginn.",
                        style = T.small,
                        color = c.sub,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    de.schulplaner.ui.components.ChoiceChip("Ansehen", false, { nav.open(Routes.BRIEF) })
                    de.schulplaner.ui.components.ChoiceChip("Testen", false, {
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) { de.schulplaner.brief.MorningBrief.fire(ctx, force = true) }
                    })
                }
            }

            GlassCard(padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    de.schulplaner.ui.components.IconChip(Ic.Clock, c.accent, solid = true)
                    Text("Erinnerung am Vorabend", style = T.section, color = c.text, modifier = Modifier.weight(1f))
                    MiniSegmented(listOf(true to "An", false to "Aus"), reminderOn, { on ->
                        scope.launch {
                            prefs.setReminder(on, reminderMinute)
                            Reminders.scheduleFromPrefs(ctx, replace = true)
                        }
                    }, Modifier.width(110.dp))
                }
                if (reminderOn) {
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Uhrzeit", style = T.body, color = c.sub, modifier = Modifier.weight(1f))
                        Text(
                            Fmt.minutes(reminderMinute) + " Uhr",
                            style = T.body,
                            color = c.text,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.line).clickable { pickTime = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    Text("Erinnert an offene HA und Klausuren für den nächsten Tag.", style = T.small, color = c.sub, modifier = Modifier.padding(top = 8.dp))
                }
            }

            if (!readOnly) GlassCard(padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    de.schulplaner.ui.components.IconChip(Ic.Bookmark, c.accent, solid = true)
                    Text("Schnell-HA", style = T.section, color = c.text)
                }
                Text(
                    "Leg dir die Kachel „HA eintragen“ in die Schnelleinstellungen (oben runterziehen). " +
                        "Sie wählt automatisch das Fach der aktuellen Stunde und die nächste Stunde als Termin.",
                    style = T.small,
                    color = c.sub,
                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                )
                if (Build.VERSION.SDK_INT >= 33) {
                    de.schulplaner.ui.components.PrimaryButton("Kachel hinzufügen", {
                        val sbm = ctx.getSystemService(StatusBarManager::class.java)
                        sbm?.requestAddTileService(
                            ComponentName(ctx, QuickHaTileService::class.java),
                            ctx.getString(R.string.tile_label),
                            AndroidIcon.createWithResource(ctx, R.drawable.ic_tile_ha),
                            ctx.mainExecutor,
                        ) { result ->
                            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                                Toast.makeText(ctx, "Die Kachel ist schon da", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }, Modifier.fillMaxWidth(), icon = Ic.Plus)
                } else {
                    Text("Schnelleinstellungen bearbeiten → „HA eintragen“ hineinziehen.", style = T.small, color = c.sub)
                }
                // Zweite Kachel: Lernzeit direkt starten (Bereich und Fach wählen), ohne die App zu öffnen.
                Text(
                    "Die Kachel „Lernzeit“ startet die Stoppuhr: antippen, Bereich und Fach wählen, fertig. Läuft schon eine, steuerst du sie damit.",
                    style = T.small,
                    color = c.sub,
                    modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
                )
                if (Build.VERSION.SDK_INT >= 33) {
                    de.schulplaner.ui.components.PrimaryButton("Lernzeit-Kachel hinzufügen", {
                        val sbm = ctx.getSystemService(StatusBarManager::class.java)
                        sbm?.requestAddTileService(
                            ComponentName(ctx, de.schulplaner.quick.QuickStudyTileService::class.java),
                            ctx.getString(R.string.tile_study_label),
                            AndroidIcon.createWithResource(ctx, R.drawable.ic_stat_study),
                            ctx.mainExecutor,
                        ) { result ->
                            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                                Toast.makeText(ctx, "Die Kachel ist schon da", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }, Modifier.fillMaxWidth(), icon = Ic.Plus)
                } else {
                    Text("Schnelleinstellungen bearbeiten → „Lernzeit“ hineinziehen.", style = T.small, color = c.sub)
                }
            }

        }
        if (page == "geraet") {
            // Ansichtsmodus: nur auf diesem Gerät, z. B. für Eltern – alles sehen, nichts ändern.
            GlassCard(padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    de.schulplaner.ui.components.IconChip(Ic.User, c.accent, solid = true)
                    Text("Ansichtsmodus", style = T.section, color = c.text, modifier = Modifier.weight(1f))
                    MiniSegmented(listOf(true to "An", false to "Aus"), readOnly, { on ->
                        if (on != readOnly) confirmReadOnly = on
                    }, Modifier.width(110.dp))
                }
                Text(
                    if (readOnly) {
                        "Dieses Gerät kann nur anschauen: keine Aufgaben anlegen, abhaken oder ändern. Daten kommen weiter per Sync."
                    } else {
                        "Zum Mitlesen, z. B. für Eltern: Auf diesem Gerät ist dann alles sichtbar, aber nichts änderbar. Gilt nur für dieses Gerät."
                    },
                    style = T.small,
                    color = c.sub,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            SyncCard()
        }
    }
    confirmReadOnly?.let { on ->
        if (on) {
            ConfirmDialog(
                "Ansichtsmodus einschalten?",
                "Auf diesem Gerät kann dann nichts mehr geändert werden. Zum Ausschalten braucht man den Code.",
                confirm = "Einschalten",
                onDismiss = { confirmReadOnly = null },
            ) {
                prefs.setReadOnly(true)
                repo.purgePrivateLocal()
            }
        } else {
            // Ausschalten nur mit Code.
            UnlockDialog(onDismiss = { confirmReadOnly = null }) {
                prefs.setReadOnly(false)
                ctx.app.sync.fullResync()
            }
        }
    }
    if (pickTime) {
        TimeDialog(reminderMinute, onDismiss = { pickTime = false }) { m ->
            scope.launch {
                prefs.setReminder(true, m)
                Reminders.scheduleFromPrefs(ctx, replace = true)
            }
        }
    }
    if (pickBriefTime) {
        TimeDialog(briefMinute, onDismiss = { pickBriefTime = false }) { m ->
            scope.launch {
                prefs.setBrief(true, m)
                de.schulplaner.brief.MorningBrief.scheduleFromPrefs(ctx)
            }
        }
    }
}

/** Code, mit dem der Ansichtsmodus ausgeschaltet wird. */
private const val UNLOCK_CODE = "250509"

@Composable
private fun UnlockDialog(onDismiss: () -> Unit, onUnlock: () -> Unit) {
    val c = colors
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    fun check() {
        if (code == UNLOCK_CODE) {
            onUnlock()
            onDismiss()
        } else {
            wrong = true
            code = ""
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ansichtsmodus ausschalten") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Code eingeben:", style = T.body, color = c.sub)
                androidx.compose.material3.OutlinedTextField(
                    value = code,
                    onValueChange = { v ->
                        code = v.filter { it.isDigit() }.take(8)
                        wrong = false
                    },
                    singleLine = true,
                    isError = wrong,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { check() }),
                    shape = RoundedCornerShape(14.dp),
                )
                if (wrong) Text("Falscher Code", style = T.small, color = c.warn)
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { check() }) { Text("Ausschalten") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Lernzettel-Aufgabe automatisch zu jeder neuen Klausur. */
@Composable
private fun LernzettelCard(settings: Map<String, String>, kinds: List<TaskKind>) {
    val c = colors
    val ctx = LocalContext.current
    val repo = ctx.app.repo
    val on = true
    val kind = settings[SettingKeys.LZ_KIND] ?: de.schulplaner.data.TaskType.EXTRA
    GlassCard(padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            de.schulplaner.ui.components.IconChip(Sym.Pen, c.accent, solid = true)
            Text("Lernzettel zu Klausuren", style = T.section, color = c.text, modifier = Modifier.weight(1f))
        }
        Text(
            "In der Klausur per Knopf „Lernzettel erstellen“: Aufgabe im selben Fach, fällig am Tag davor. Die Themen der Klausur werden dort zu Unterpunkten und bleiben automatisch aktuell.",
            style = T.small,
            color = c.sub,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (on) {
            Text("Als Aufgabenart", style = T.label, color = c.sub, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                kinds.forEach { k ->
                    val selected = k.id == kind
                    de.schulplaner.ui.components.ChoiceChip(k.name, selected, { repo.setSetting(SettingKeys.LZ_KIND, k.id) }, leading = {
                        Icon(KindIcons.of(k.icon), null, tint = if (selected) c.accent else c.sub, modifier = Modifier.size(16.dp))
                    })
                }
            }
            Text(
                "Für kommende Klausuren anlegen",
                style = T.label,
                color = c.accent,
                modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).clickable {
                    repo.createMissingLernzettel()
                    Toast.makeText(ctx, "Lernzettel angelegt", Toast.LENGTH_SHORT).show()
                }.padding(vertical = 6.dp),
            )
        }
    }
}

// ---------------- Fächer ----------------

@Composable
fun SubjectsScreen() {
    val c = colors
    val repo = LocalContext.current.app.repo
    val subjects by repo.subjects.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf<Pair<Subject, Boolean>?>(null) }

    SettingsPage("Fächer", action = {
        GlassIconButton(Ic.Plus, "Fach hinzufügen", {
            val used = subjects.map { it.color }.toSet()
            edit = Subject(color = SubjectPalette.firstOrNull { it !in used } ?: SubjectPalette.first(), sortOrder = subjects.size) to true
        }, filled = true)
    }) {
        if (subjects.isEmpty()) {
            GlassCard { EmptyHint(Ic.Book, "Noch keine Fächer. Tippe oben auf +.") }
        } else {
            GlassCard(padding = PaddingValues(6.dp)) {
                subjects.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { edit = s to false }.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(subjectColor(s.color).copy(alpha = c.tint)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val icon = SubjectIcons.of(s)
                            if (icon != null) {
                                Icon(icon, null, tint = subjectColor(s.color), modifier = Modifier.size(21.dp))
                            } else {
                                Text(s.shortName.ifBlank { s.name.take(2) }, style = T.smallBold, color = c.text, maxLines = 1)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(s.name, style = T.body, color = c.text)
                                if (s.isLk) Pill("LK")
                            }
                            val sub = listOf(s.teacher, s.room.takeIf { it.isNotBlank() }?.let { "R $it" }).filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotBlank()) Text(sub, style = T.small, color = c.sub)
                        }
                    }
                }
            }
        }
    }

    edit?.let { (s, isNew) -> SubjectEditSheet(s, isNew, onDismiss = { edit = null }) }
}

@Composable
private fun SubjectEditSheet(initial: Subject, isNew: Boolean, onDismiss: () -> Unit) {
    val c = colors
    val repo = LocalContext.current.app.repo
    var s by remember { mutableStateOf(initial) }
    var confirm by remember { mutableStateOf(false) }
    val initialSubject = remember { initial }
    AppSheet(onDismiss = onDismiss, confirmDiscard = s != initialSubject) { close ->
        SheetHeader(
            if (isNew) "Neues Fach" else "Fach",
            onSave = if (s.name.isNotBlank()) {
                {
                    repo.saveSubject(s.copy(name = s.name.trim(), shortName = s.shortName.trim()))
                    close()
                }
            } else {
                null
            },
        )
        FormGroup {
            FormTextRow("Name", s.name, { s = s.copy(name = it) }, placeholder = "z. B. Mathematik", capitalization = KeyboardCapitalization.Words)
            FormTextRow("Kürzel", s.shortName, { s = s.copy(shortName = it.take(5)) }, placeholder = "z. B. M", capitalization = KeyboardCapitalization.Characters)
            FormRow("Kurs") {
                MiniSegmented(listOf(false to "GK", true to "LK"), s.isLk, { s = s.copy(isLk = it) }, Modifier.weight(1f))
            }
            FormRow("Farbe", divider = false) {
                ColorRow(s.color) { s = s.copy(color = it) }
            }
        }
        // Für den Notenziel-Rechner: wie viele Noten es pro Halbjahr gibt (später pro Halbjahr änderbar).
        FormGroup {
            FormRow("Klausuren") {
                Text("pro Halbjahr", style = T.small, color = c.sub, modifier = Modifier.weight(1f))
                de.schulplaner.ui.components.Stepper(
                    "${s.plannedExams}",
                    onMinus = { s = s.copy(plannedExams = (s.plannedExams - 1).coerceAtLeast(0)) },
                    onPlus = { s = s.copy(plannedExams = (s.plannedExams + 1).coerceAtMost(20)) },
                )
            }
            FormRow("Mündlich", divider = false) {
                Text("Noten pro Halbjahr", style = T.small, color = c.sub, modifier = Modifier.weight(1f))
                de.schulplaner.ui.components.Stepper(
                    "${s.plannedOral}",
                    onMinus = { s = s.copy(plannedOral = (s.plannedOral - 1).coerceAtLeast(0)) },
                    onPlus = { s = s.copy(plannedOral = (s.plannedOral + 1).coerceAtMost(20)) },
                )
            }
        }
        FormLabel("Symbol")
        IconGrid(
            options = SubjectIcons.all,
            selected = SubjectIcons.keyFor(s),
            tint = subjectColor(s.color),
            onSelect = { s = s.copy(icon = it) },
        )
        MoreSection(initiallyOpen = !isNew && (s.teacher.isNotBlank() || s.room.isNotBlank())) {
            FormGroup {
                FormTextRow("Lehrer/in", s.teacher, { s = s.copy(teacher = it) }, placeholder = "optional", capitalization = KeyboardCapitalization.Words)
                FormTextRow("Raum", s.room, { s = s.copy(room = it) }, placeholder = "optional", divider = false)
            }
        }
        if (!isNew) {
            Text(
                "Fach löschen",
                style = T.label.copy(fontSize = T.body.fontSize * 0.93f),
                color = c.warn,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { confirm = true }.padding(12.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
    if (confirm) {
        ConfirmDialog("Fach löschen?", "\"${s.name}\" wird aus Stundenplan und Listen entfernt.", onDismiss = { confirm = false }) {
            repo.deleteSubject(s)
            onDismiss()
        }
    }
}

/** Auswahl aus Symbolen (8 pro Zeile). */
@Composable
fun IconGrid(options: List<Pair<String, ImageVector>>, selected: String?, tint: Color, onSelect: (String) -> Unit) {
    val c = colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(8).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (key, icon) ->
                    val active = key == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) tint.copy(alpha = 0.18f) else c.card)
                            .border(if (active) 2.dp else 1.dp, if (active) tint else c.cardBorder, RoundedCornerShape(12.dp))
                            .clickable { onSelect(key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, key, tint = if (active) tint else c.sub, modifier = Modifier.size(20.dp))
                    }
                }
                repeat(8 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------------- Aufgabenarten ----------------

@Composable
fun TaskKindsScreen() {
    val c = colors
    val repo = LocalContext.current.app.repo
    val kinds by repo.taskKinds.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf<Pair<TaskKind, Boolean>?>(null) }

    SettingsPage("Aufgabenarten", action = {
        GlassIconButton(Ic.Plus, "Art hinzufügen", { edit = TaskKind(name = "", icon = "star") to true }, filled = true)
    }) {
        Text(
            "Die Arten erscheinen beim Eintragen, als Filter und als Symbol rechts in jeder Aufgabe.",
            style = T.small,
            color = c.sub,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        GlassCard(padding = PaddingValues(6.dp)) {
            kinds.forEach { k ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { edit = k to false }.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
                        Icon(KindIcons.of(k.icon), null, tint = c.accent, modifier = Modifier.size(20.dp))
                    }
                    Text(k.name, style = T.body, color = c.text, modifier = Modifier.weight(1f))
                    Icon(Ic.ChevronRight, null, tint = c.sub, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    edit?.let { (k, isNew) ->
        TaskKindSheet(k, isNew, canDelete = kinds.size > 1, onDismiss = { edit = null }) { result, delete ->
            val list = when {
                delete -> kinds.filter { it.id != k.id }
                isNew -> kinds + result
                else -> kinds.map { if (it.id == k.id) result else it }
            }
            repo.saveTaskKinds(list)
        }
    }
}

@Composable
private fun TaskKindSheet(initial: TaskKind, isNew: Boolean, canDelete: Boolean, onDismiss: () -> Unit, onDone: (TaskKind, Boolean) -> Unit) {
    val c = colors
    var k by remember { mutableStateOf(initial) }
    AppSheet(onDismiss = onDismiss) { close ->
        SheetHeader(
            if (isNew) "Neue Art" else "Aufgabenart",
            onSave = if (k.name.isNotBlank()) {
                {
                    onDone(k.copy(name = k.name.trim()), false)
                    close()
                }
            } else {
                null
            },
            onDelete = if (!isNew && canDelete) {
                {
                    onDone(k, true)
                    close()
                }
            } else {
                null
            },
        )
        FormGroup {
            FormTextRow("Name", k.name, { k = k.copy(name = it) }, placeholder = "z. B. Referat", capitalization = KeyboardCapitalization.Sentences, divider = false)
        }
        FormLabel("Symbol")
        IconGrid(KindIcons.all, k.icon, c.accent) { k = k.copy(icon = it) }
    }
}

// ---------------- Halbjahre ----------------

@Composable
fun TermsScreen() {
    val c = colors
    val repo = LocalContext.current.app.repo
    val terms by repo.terms.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf<Pair<Term, Boolean>?>(null) }
    val current = repo.currentTerm(terms)

    SettingsPage("Halbjahre", action = {
        GlassIconButton(Ic.Plus, "Halbjahr hinzufügen", {
            val last = terms.maxByOrNull { it.endDate }
            val start = last?.let { LocalDate.ofEpochDay(it.endDate).plusDays(1) } ?: LocalDate.now()
            edit = Term(
                name = "",
                startDate = start.toEpochDay(),
                endDate = start.plusMonths(6).minusDays(1).toEpochDay(),
                sortOrder = (terms.maxOfOrNull { it.sortOrder } ?: 0) + 1,
            ) to true
        }, filled = true)
    }) {
        GlassCard(padding = PaddingValues(6.dp)) {
            terms.forEach { t ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { edit = t to false }.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t.name, style = T.section, color = c.text, modifier = Modifier.weight(1f))
                    if (t.id == current?.id) Pill("aktuell", modifier = Modifier.padding(end = 10.dp))
                    Text("${Fmt.dateShort(LocalDate.ofEpochDay(t.startDate))}${LocalDate.ofEpochDay(t.startDate).year % 100} – ${Fmt.dateShort(LocalDate.ofEpochDay(t.endDate))}${LocalDate.ofEpochDay(t.endDate).year % 100}", style = T.small, color = c.sub)
                }
            }
        }
        Text("Noten werden über das Datum dem passenden Halbjahr zugeordnet.", style = T.small, color = c.sub, modifier = Modifier.padding(horizontal = 8.dp))
    }

    edit?.let { (t, isNew) -> TermEditSheet(t, isNew, onDismiss = { edit = null }) }
}

@Composable
private fun TermEditSheet(initial: Term, isNew: Boolean, onDismiss: () -> Unit) {
    val repo = LocalContext.current.app.repo
    var t by remember { mutableStateOf(initial) }
    var pick by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    AppSheet(onDismiss = onDismiss) { close ->
        SheetHeader(
            if (isNew) "Neues Halbjahr" else "Halbjahr",
            onSave = if (t.name.isNotBlank() && t.endDate >= t.startDate) {
                {
                    repo.saveTerm(t.copy(name = t.name.trim()))
                    close()
                }
            } else {
                null
            },
            onDelete = if (!isNew) {
                { confirm = true }
            } else {
                null
            },
        )
        Field(t.name, { t = t.copy(name = it) }, "Name (z. B. Q2)", capitalization = KeyboardCapitalization.Characters)
        PickerRow(Ic.CalendarPlain, "Beginn", Fmt.dayDate(LocalDate.ofEpochDay(t.startDate)) + LocalDate.ofEpochDay(t.startDate).year, { pick = "start" })
        PickerRow(Ic.CalendarPlain, "Ende", Fmt.dayDate(LocalDate.ofEpochDay(t.endDate)) + LocalDate.ofEpochDay(t.endDate).year, { pick = "end" })
    }
    pick?.let { which ->
        DateDialog(LocalDate.ofEpochDay(if (which == "start") t.startDate else t.endDate), onDismiss = { pick = null }) { d ->
            t = if (which == "start") t.copy(startDate = d.toEpochDay()) else t.copy(endDate = d.toEpochDay())
        }
    }
    if (confirm) {
        ConfirmDialog("Halbjahr löschen?", "Die Noten bleiben gespeichert, sind aber nicht mehr sichtbar.", onDismiss = { confirm = false }) {
            repo.deleteTerm(t)
            onDismiss()
        }
    }
}

// ---------------- Stundenzeiten ----------------

@Composable
fun PeriodsScreen() {
    val c = colors
    val repo = LocalContext.current.app.repo
    val periods by repo.periods.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Pair<PeriodTime, Boolean>?>(null) }

    SettingsPage("Stundenzeiten", action = {
        GlassIconButton(Ic.Plus, "Stunde hinzufügen", {
            val last = periods.maxByOrNull { it.number }
            val n = (last?.number ?: 0) + 1
            val start = last?.endMinute ?: (8 * 60)
            repo.savePeriod(PeriodTime(PeriodTime.idFor(n), n, start, start + 45))
        }, filled = true)
    }) {
        GlassCard(padding = PaddingValues(6.dp)) {
            periods.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("${p.number}.", style = T.section, color = c.text, modifier = Modifier.size(width = 34.dp, height = 24.dp))
                    TimeChip(Fmt.minutes(p.startMinute)) { editing = p to true }
                    Text("–", style = T.body, color = c.sub)
                    TimeChip(Fmt.minutes(p.endMinute)) { editing = p to false }
                    Box(Modifier.weight(1f))
                    if (p.number == periods.maxOf { it.number }) {
                        SoftIconButton(Ic.Trash, "Letzte Stunde entfernen", { repo.deletePeriod(p) }, tint = c.warn, background = c.warnSoft)
                    }
                }
            }
        }
        Text("Tipp: Doppelstunden trägst du im Stundenplan als „Doppel“ ein.", style = T.small, color = c.sub, modifier = Modifier.padding(horizontal = 8.dp))
    }

    editing?.let { (p, isStart) ->
        TimeDialog(if (isStart) p.startMinute else p.endMinute, onDismiss = { editing = null }) { m ->
            if (isStart) {
                repo.savePeriod(p.copy(startMinute = m, endMinute = if (p.endMinute <= m) m + 45 else p.endMinute))
            } else {
                repo.savePeriod(p.copy(endMinute = m))
            }
        }
    }
}

@Composable
private fun TimeChip(text: String, onClick: () -> Unit) {
    val c = colors
    Text(
        text,
        style = T.body,
        color = c.text,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.line).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

// ---------------- Ferien ----------------

@Composable
fun HolidaysScreen() {
    val c = colors
    val repo = LocalContext.current.app.repo
    val holidays by repo.holidays.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf<Pair<Holiday, Boolean>?>(null) }

    SettingsPage("Ferien", action = {
        GlassIconButton(Ic.Swap, "Hessen-Ferien neu laden", { repo.reloadHessenHolidays() })
        Box(Modifier.width(8.dp))
        GlassIconButton(Ic.Plus, "Ferien hinzufügen", {
            val d = LocalDate.now().toEpochDay()
            edit = Holiday(startDate = d, endDate = d) to true
        }, filled = true)
    }) {
        if (holidays.isEmpty()) {
            GlassCard { EmptyHint(Ic.Palm, "Trag Ferien und freie Tage ein – dann zeigt der Stundenplan dort nichts an.") }
        } else {
            Text("Hessische Ferien und Feiertage sind schon eingetragen. Bewegliche Ferientage deiner Schule kannst du mit + ergänzen.", style = T.small, color = c.sub, modifier = Modifier.padding(horizontal = 8.dp))
            GlassCard(padding = PaddingValues(6.dp)) {
                holidays.filter { it.endDate >= LocalDate.now().minusMonths(2).toEpochDay() }.forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { edit = h to false }.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(HolidayLook.icon(h), null, tint = HolidayLook.color(h), modifier = Modifier.size(20.dp))
                        Text(h.name.ifBlank { "Frei" }, style = T.body, color = c.text, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        val s = LocalDate.ofEpochDay(h.startDate)
                        val e = LocalDate.ofEpochDay(h.endDate)
                        Text(if (s == e) Fmt.dayDate(s) else "${Fmt.dateShort(s)} – ${Fmt.dateShort(e)}", style = T.small, color = c.sub)
                    }
                }
            }
        }
    }

    edit?.let { (h, isNew) -> HolidayEditSheet(h, isNew, onDismiss = { edit = null }) }
}

@Composable
private fun HolidayEditSheet(initial: Holiday, isNew: Boolean, onDismiss: () -> Unit) {
    val repo = LocalContext.current.app.repo
    var h by remember { mutableStateOf(initial) }
    var pick by remember { mutableStateOf<String?>(null) }
    AppSheet(onDismiss = onDismiss) { close ->
        SheetHeader(
            if (isNew) "Ferien / frei" else "Ferien",
            onSave = if (h.endDate >= h.startDate) {
                {
                    repo.saveHoliday(h.copy(name = h.name.trim()))
                    close()
                }
            } else {
                null
            },
            onDelete = if (!isNew) {
                {
                    repo.deleteHoliday(h)
                    close()
                }
            } else {
                null
            },
        )
        Field(h.name, { h = h.copy(name = it) }, "Name (z. B. Herbstferien)", capitalization = KeyboardCapitalization.Words)
        PickerRow(Ic.CalendarPlain, "Von", Fmt.dayDate(LocalDate.ofEpochDay(h.startDate)), { pick = "start" })
        PickerRow(Ic.CalendarPlain, "Bis", Fmt.dayDate(LocalDate.ofEpochDay(h.endDate)), { pick = "end" })
    }
    pick?.let { which ->
        DateDialog(LocalDate.ofEpochDay(if (which == "start") h.startDate else h.endDate), onDismiss = { pick = null }) { d ->
            h = if (which == "start") {
                h.copy(startDate = d.toEpochDay(), endDate = maxOf(h.endDate, d.toEpochDay()))
            } else {
                h.copy(endDate = d.toEpochDay())
            }
        }
    }
}


/** Konto & Sync: anmelden, Status, jetzt abgleichen, abmelden. */
@Composable
private fun ServerEditor(sync: de.schulplaner.sync.SyncEngine, onDone: () -> Unit) {
    val c = colors
    var url by remember { mutableStateOf(sync.urlOverride) }
    var key by remember { mutableStateOf(sync.keyOverride) }
    FormGroup {
        FormTextRow("Adresse", url, { url = it }, placeholder = "https://xxxx.supabase.co", keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, capitalization = KeyboardCapitalization.None)
        FormTextRow("Schlüssel", key, { key = it }, placeholder = "nur falls nötig", divider = false, capitalization = KeyboardCapitalization.None)
    }
    if (url.isNotBlank()) {
        Text("Wird zu: ${de.schulplaner.sync.normalizeUrl(url).removePrefix("https://")}", style = T.small, color = c.sub, modifier = Modifier.padding(top = 6.dp))
    }
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        de.schulplaner.ui.components.PrimaryButton("Speichern", { sync.setServer(url, key); onDone() }, Modifier.weight(1f))
    }
}

@Composable
private fun SyncCard() {
    val c = colors
    val ctx = LocalContext.current
    val sync = ctx.app.sync
    val scope = rememberCoroutineScope()
    val account by sync.account.collectAsStateWithLifecycle()
    val status by sync.status.collectAsStateWithLifecycle()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var rev by remember { mutableStateOf(0) }
    var editServer by remember { mutableStateOf(false) }
    val configured = remember(rev, account) { sync.configured }
    val host = remember(rev, account) { sync.host }

    GlassCard(padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            de.schulplaner.ui.components.IconChip(Ic.Cloud, c.accent, solid = true)
            Text("Konto & Sync", style = T.section, color = c.text, modifier = Modifier.weight(1f))
            when {
                !configured -> Pill("nicht eingerichtet", c.warnSoft, c.warn)
                account == null -> Pill("abgemeldet", c.line, c.sub)
                status.running -> Pill("gleicht ab …")
                status.error != null -> Pill("Fehler", c.warnSoft, c.warn)
                else -> Pill("verbunden", Color(0x2234C759), c.good)
            }
        }
        when {
            !configured || editServer -> {
                Text(
                    if (!configured) "Server-Adresse fehlt oder ist unvollständig (gerade: $host).\nIn Supabase: Project Settings → Data API → Project URL kopieren und hier einfügen."
                    else "Adresse aus Supabase (Project Settings → Data API → Project URL). Leer lassen = Wert aus GitHub.",
                    style = T.small,
                    color = c.sub,
                    modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
                )
                ServerEditor(sync) { editServer = false; rev++ }
            }
            account == null -> {
                Text(
                    "Auf beiden Geräten mit demselben Konto anmelden – dann wird alles automatisch abgeglichen.\nServer: $host",
                    style = T.small,
                    color = c.sub,
                    modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
                )
                FormGroup {
                    FormTextRow("E-Mail", email, { email = it }, placeholder = "name@beispiel.de", keyboardType = androidx.compose.ui.text.input.KeyboardType.Email, capitalization = KeyboardCapitalization.None)
                    FormRow("Passwort", divider = false) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = password,
                            onValueChange = { password = it },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            textStyle = T.body.copy(color = c.text),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                            decorationBox = { inner ->
                                Box {
                                    if (password.isEmpty()) Text("mind. 6 Zeichen", style = T.bodyRegular, color = c.sub.copy(alpha = 0.7f))
                                    inner()
                                }
                            },
                        )
                    }
                }
                error?.let { Text(it, style = T.small, color = c.warn, modifier = Modifier.padding(top = 8.dp)) }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    fun go(create: Boolean) {
                        if (busy) return
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                sync.signIn(email, password, create)
                                password = ""
                            } catch (e: Exception) {
                                error = e.message ?: "Anmeldung fehlgeschlagen"
                            } finally {
                                busy = false
                            }
                        }
                    }
                    de.schulplaner.ui.components.PrimaryButton(if (busy) "…" else "Anmelden", { go(false) }, Modifier.weight(1f), enabled = email.isNotBlank() && password.length >= 6)
                    de.schulplaner.ui.components.PrimaryButton("Konto erstellen", { go(true) }, Modifier.weight(1f), enabled = email.isNotBlank() && password.length >= 6)
                }
                Text(
                    "Auf dem ersten Gerät „Konto erstellen“, auf dem zweiten mit denselben Daten „Anmelden“.",
                    style = T.small,
                    color = c.sub,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    "Server ändern",
                    style = T.label,
                    color = c.accent,
                    modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).clickable { editServer = true }.padding(vertical = 6.dp),
                )
            }
            else -> {
                Text(account ?: "", style = T.body, color = c.text, modifier = Modifier.padding(top = 10.dp))
                Text("Server: $host", style = T.small, color = c.sub)
                val last = status.lastSync
                Text(
                    if (last > 0) {
                        val t = java.time.Instant.ofEpochMilli(last).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
                        "Zuletzt abgeglichen: ${Fmt.dayDate(t.toLocalDate())} ${Fmt.time(t.toLocalTime())}"
                    } else {
                        "Noch nicht abgeglichen"
                    },
                    style = T.small,
                    color = c.sub,
                )
                status.error?.let { Text(it, style = T.small, color = c.warn, modifier = Modifier.padding(top = 6.dp)) }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    de.schulplaner.ui.components.PrimaryButton(
                        if (status.running) "Gleicht ab …" else "Jetzt abgleichen",
                        { scope.launch { sync.syncNow() } },
                        Modifier.weight(1f),
                        icon = Ic.Swap,
                        enabled = !status.running,
                    )
                    Text(
                        "Abmelden",
                        style = T.label,
                        color = c.warn,
                        modifier = Modifier.clip(RoundedCornerShape(21.dp)).clickable { sync.signOut() }.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeasonDot(s: de.schulplaner.ui.theme.Season) {
    val colors = when (s) {
        de.schulplaner.ui.theme.Season.STANDARD -> listOf(Color(0xFF7C8DFF), Color(0xFFFFA468))
        de.schulplaner.ui.theme.Season.SPRING -> listOf(Color(0xFFFF9EC7), Color(0xFFA7E07A))
        de.schulplaner.ui.theme.Season.SUMMER -> listOf(Color(0xFFFFC94D), Color(0xFF45D6D0))
        de.schulplaner.ui.theme.Season.AUTUMN -> listOf(Color(0xFFFFA94D), Color(0xFFE0603A))
        de.schulplaner.ui.theme.Season.WINTER -> listOf(Color(0xFF8EC5FF), Color(0xFFB9A6FF))
        de.schulplaner.ui.theme.Season.XMAS -> listOf(Color(0xFFE5484D), Color(0xFF3FAE6B))
    }
    Box(Modifier.size(14.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(colors)))
}

/** Lernzeit in der Now Bar: zeigt, ob Live-Mitteilungen erlaubt sind, und führt zur passenden Einstellung. */
@Composable
private fun NowBarCard() {
    val c = colors
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    // Nach dem Zurückkommen aus den Einstellungen den Stand neu lesen.
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1500)
            tick++
        }
    }
    val state = remember(tick) { de.schulplaner.study.NowBar.state(ctx) }
    val promoted = remember(tick) { de.schulplaner.study.NowBar.studyPromoted(ctx, de.schulplaner.study.StudyNotifier.ID) }
    val low = remember(tick) { de.schulplaner.study.NowBar.channelTooLow(ctx, de.schulplaner.study.StudyNotifier.CHANNEL) }
    GlassCard(padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            de.schulplaner.ui.components.IconChip(Ic.Clock, c.accent, solid = true)
            Text("Lernzeit in der Now Bar", style = T.section, color = c.text, modifier = Modifier.weight(1f))
            val (label, color) = when {
                state == de.schulplaner.study.NowBar.State.UNSUPPORTED -> "nicht verfügbar" to c.sub
                state == de.schulplaner.study.NowBar.State.BLOCKED || low -> "aus" to c.warn
                promoted == true -> "aktiv" to c.good
                else -> "erlaubt" to c.good
            }
            Text(label, style = T.smallBold, color = color)
        }
        Text(
            when {
                state == de.schulplaner.study.NowBar.State.UNSUPPORTED ->
                    "Dieses Android kennt noch keine Live-Mitteilungen (ab Android 16)."
                state == de.schulplaner.study.NowBar.State.BLOCKED ->
                    "Live-Mitteilungen sind für den Schulplaner ausgeschaltet. Tippe unten und schalte „Live-Benachrichtigungen“ bzw. „Live-Updates“ ein."
                low -> "Die Mitteilungsart „Lernzeit“ ist auf „Minimiert“ gestellt – stell sie auf „Standard“, sonst kommt sie nicht in die Now Bar."
                promoted == false ->
                    "Die laufende Lernzeit wird gerade nicht als Live-Mitteilung gezeigt. Prüfe auch unter Einstellungen › Sperrbildschirm und AOD › Now Bar, ob Live-Benachrichtigungen dort an sind."
                promoted == true -> "Läuft: Die Lernzeit steht in der Now Bar und als Chip in der Statusleiste."
                else -> "Starte eine Lernzeit, dann erscheint sie in der Now Bar. Falls nicht: unter Einstellungen › Sperrbildschirm und AOD › Now Bar Live-Benachrichtigungen einschalten."
            },
            style = T.small,
            color = c.sub,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (state != de.schulplaner.study.NowBar.State.UNSUPPORTED) {
            SecondaryButton("Live-Mitteilungen einstellen", { de.schulplaner.study.NowBar.openSettings(ctx) }, Modifier.padding(top = 10.dp).fillMaxWidth())
        }
    }
}

/** Farbwelt der App: bunte Kreise, "Auto" passt sich dem Design-Thema an. */
@Composable
private fun AccentPicker(selected: String, onSelect: (String) -> Unit) {
    val c = colors
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable
        fun swatch(key: String, label: String, cols: List<Color>) {
            val on = selected == key
            Column(
                Modifier.width(62.dp).clip(RoundedCornerShape(16.dp)).clickable { onSelect(key) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .border(2.5.dp, if (on) c.accent else Color.Transparent, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(cols)),
                    contentAlignment = Alignment.Center,
                ) { if (on) Icon(Ic.Check, "Ausgewählt", tint = Color.White, modifier = Modifier.size(18.dp)) }
                Text(label, style = T.small, color = if (on) c.accent else c.sub, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            }
        }
        swatch(de.schulplaner.ui.theme.Accent.AUTO, "Auto", listOf(Color(0xFFFF8A65), Color(0xFF4F5BD5), Color(0xFF2FB67C)))
        de.schulplaner.ui.theme.Accent.entries.forEach { swatch(it.key, it.label, listOf(Color(it.heroA), Color(it.heroB))) }
    }
}
