#!/bin/bash
# Macht Bilder von allen wichtigen Seiten (mit Beispieldaten, nur Test-Version) zum Prüfen des Aussehens.
APK="$1"
OUT="$2"
# Welcher Teil: hell, fenster, dunkel, saison, story (leer = alles)
TEIL="${3:-alles}"
PKG=de.schulplaner
mkdir -p "$OUT"
# Hängt oder stirbt der Emulator, sofort aufhören statt auf ihn zu warten.
adb() { timeout 60 "$(type -P adb)" "$@"; }
alive() { [ "$(adb get-state 2>/dev/null)" = device ] || { echo "ABBRUCH: Emulator weg"; exit 0; }; }
HERE="$(cd "$(dirname "$0")" && pwd)"

shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "Bild $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb exec-out cat /sdcard/ui.xml > "$OUT/ui.xml" 2>/dev/null; }
anim() { for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k "$1"; done; }
demo() { adb shell am broadcast -f 32 -n $PKG/.demo.DemoReceiver "$@" > /dev/null; sleep 1; }
# Seite frisch öffnen: open <route> [Wartezeit]
open() { alive; adb shell am start -W -f 0x10008000 -n $PKG/.MainActivity --es route "$1" > /dev/null; sleep "${2:-$WAIT}"; }
swipe() { adb shell input swipe $((W / 2)) $((H * 78 / 100)) $((W / 2)) $((H * ${1:-22} / 100)) 500; sleep 1.2; }
# Element nach Text/Beschreibung antippen: tapon text|desc <Wert>
tapon() {
  dump
  if grep -q "Close app" "$OUT/ui.xml"; then
    adb shell input tap $(python3 "$HERE/find.py" "$OUT/ui.xml" text "Close app" | cut -d' ' -f1,2); sleep 1.5; dump
  fi
  local p
  p=$(python3 "$HERE/find.py" "$OUT/ui.xml" "$1" "$2")
  if [ -z "$p" ]; then echo "NICHT GEFUNDEN: $2"; return 1; fi
  set -- $p
  adb shell input tap "$1" "$2"
  sleep 1.5
}
teil() { [ "$TEIL" = "$1" ] || [ "$TEIL" = alles ]; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1; }

adb root; sleep 4; adb wait-for-device
adb shell settings put global auto_time 0
# Meldungen des Emulators ("Pixel Launcher reagiert nicht") nicht über die App legen.
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure show_first_crash_dialog 0
adb shell settings put secure anr_show_background 0
adb shell setprop persist.sys.timezone Europe/Berlin
# Mittwoch, 16. Dezember 2026, 10:00 Uhr – mitten in der Doppelstunde.
settime() { adb shell date -u "$1" > /dev/null; adb shell am broadcast -a android.intent.action.TIME_SET > /dev/null 2>&1; }
settime 121609002026.00

adb install -r "$APK"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1)
W=${SIZE%x*}; H=${SIZE#*x}
# Tablet liegt quer: Breite und Höhe wie auf dem Bild.
read -r W H < <(adb exec-out screencap -p | python3 -c "import sys,struct;d=sys.stdin.buffer.read(24);print(*struct.unpack('>II',d[16:24]))")
echo "Bildschirm ${W}x${H}"
# Das Tablet zeichnet im Emulator langsamer.
WAIT=3.5; [ "$W" -gt "$H" ] && WAIT=6

# Hängt der Startbildschirm noch vom Hochfahren, liegt seine Meldung über allem: beenden.
adb shell am force-stop com.google.android.apps.nexuslauncher
demo --ez seed true --es theme light --es season standard
sleep 8
adb shell am force-stop $PKG
sleep 1

if teil hell; then
# --- Hell, Standard ---
anim 1
open tab/0 9; shot a01_heute; swipe; shot a02_heute_unten; swipe; shot a03_heute_ende
open tab/1 6; shot a04_plan
open tab/2; shot a05_aufgaben
open tab/3; shot a06_klausuren
open tab/4; shot a07_noten; swipe; shot a08_noten_unten
open tab/5; shot a09_einstellungen
open exam/e1; shot a10_klausur
open grades/s_ma/term_Q1; shot a11_fach
open study; shot a12_lernzeit; swipe; shot a13_lernzeit_unten
open brief; shot a14_brief
open wrapped; shot a15_rueckblick
fi

if teil fenster; then
# --- Antippen: Fenster und Unterseiten ---
anim 0
open tab/2; tapon text "Referat Zellatmung" && { shot b01_aufgabe; swipe 30; shot b02_aufgabe_unten; }
open tab/2; tapon desc "Aufgabe hinzufügen" || tapon text "Neue Aufgabe"; shot b03_neue_aufgabe
open tab/1; tapon text "Monat"; shot b04_monat
open tab/3; tapon desc "Klausur hinzufügen"; shot b05_neue_klausur
open tab/5; tapon text "Darstellung"; shot b06_darstellung
open tab/5; tapon text "Benachrichtigungen"; shot b07_mitteilungen
open tab/5; tapon text "Schule"; shot b08_schule
open settings/subjects; shot b09_faecher
open progress 4; shot b10_fortschritt; swipe; shot b11_fortschritt_unten; swipe; shot b12_abzeichen; swipe; shot b13_abzeichen_2; swipe; shot b14_abzeichen_3
open progress 4; swipe; tapon text "Punktesammler" || { swipe; tapon text "Punktesammler"; }; shot b15_abzeichen_fenster
fi

if teil dunkel; then
# --- Dunkel ---
anim 1
demo --es theme dark
open tab/0 9; shot c01_heute; swipe; shot c02_heute_unten
open tab/1; shot c03_plan
open tab/2; shot c04_aufgaben
open tab/4; shot c05_noten
open study; shot c06_lernzeit
open progress 4; shot c07_fortschritt; swipe; swipe; shot c08_abzeichen
fi

if teil saison; then
# --- Winter & Weihnachten mit vollem Schnee ---
demo --es theme light --es season winter --ef snow 1
open tab/0 9; shot d01_winter; swipe 55; shot d08_winter_mitte; swipe; swipe; shot d02_winter_unten
open tab/2; shot d03_winter_aufgaben
demo --es season weihnachten
open tab/0; shot d04_xmas
open tab/1; shot d05_xmas_plan
demo --es theme dark
open tab/0; shot d06_xmas_dunkel; swipe 50; shot d07_xmas_dunkel_mitte
demo --es theme light
for s in fruehling sommer herbst; do demo --es season $s; open tab/0; shot "e_$s"; done
demo --es season standard
for a in tuerkis orange violett; do demo --es accent $a; open tab/0; shot "h_$a"; done
demo --es accent auto
fi

if teil story; then
# --- Rückblick als Story ---
anim 1
demo --es wrapped YEAR
open wrapped 6; shot f01_story
for i in 02 03 04 05 06 07 08 09 10 11 12 13 14; do adb shell input tap $((W * 85 / 100)) $((H / 2)); sleep 2.5; shot "f${i}_story"; done

# --- Neuigkeiten und Abend ---
demo --ei changelog 2
open tab/0; shot g01_neuigkeiten
settime 121619302026.00
open tab/0; back; shot g02_abend
settime 122207002026.00
open tab/0; shot g03_ferien
fi

rm -f "$OUT/ui.xml"
adb logcat -d -b crash | tail -60 | tee "$OUT/crash_$TEIL.txt"
echo "===== FERTIG ====="
