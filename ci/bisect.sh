#!/bin/bash
OUT="$2"; mkdir -p "$OUT"; P=de.schulplaner
adb root; sleep 4; timeout 60 adb wait-for-device
(timeout 170 adb logcat -v time > "$OUT/logcat.txt" 2>&1 &)
adb shell date -u 121609002026.00
adb install -r "$1"; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell am broadcast -f 32 -n $P/.demo.DemoReceiver --ez seed true --es theme light --es season standard
sleep 8; adb shell am force-stop $P; sleep 1
for a in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $a 1; done
timeout 30 adb shell am start -f 0x10008000 -n $P/.MainActivity --es route tab/0
for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
  sleep 4
  echo "t$i: $(free -m | awk '/Mem/{print "belegt "$3" frei "$7}') emu=$(ps -eo rss,comm | awk '/qemu/{print int($1/1024)}' | head -1)MB app=$(timeout 5 adb shell dumpsys meminfo $P 2>&1 | grep -E 'TOTAL PSS|Graphics:' | tr -s ' ' | tr '\n' ' ') $(timeout 5 adb get-state 2>&1)"
done
timeout 10 adb exec-out screencap -p > "$OUT/bild.png"; ls -l "$OUT/bild.png"
timeout 10 adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky|90th" 
grep -E "schulplaner|AndroidRuntime|ANR|FATAL" "$OUT/logcat.txt" | tail -25 | cut -c1-220
echo ENDE
