#!/bin/bash
# Vergleicht, wie viel Arbeit ein Bild macht: messen.sh <name=apk> … (gleiche Beispieldaten, Weihnachten mit vollem Schnee).
PKG=de.schulplaner
adb() { timeout 60 "$(type -P adb)" "$@"; }
demo() { adb shell am broadcast -f 32 -n $PKG/.demo.DemoReceiver "$@" > /dev/null; sleep 1; }
werte() { adb shell dumpsys gfxinfo $PKG | grep -E "Total frames|Janky frames:|50th|90th|95th|99th" | tr -s ' ' | tr '\n' ';'; echo; }
adb root; sleep 4; adb wait-for-device
adb shell settings put global hide_error_dialogs 1
for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k 1; done
read -r W H < <(adb exec-out screencap -p | python3 -c "import sys,struct;d=sys.stdin.buffer.read(24);print(*struct.unpack('>II',d[16:24]))")
for runde in 1 2; do
for paar in "$@"; do
  name=${paar%%=*}; apk=${paar#*=}
  adb uninstall $PKG > /dev/null 2>&1
  adb install -r "$apk" > /dev/null
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
  adb shell am force-stop com.google.android.apps.nexuslauncher
  demo --ez seed true --es theme light --es season weihnachten --ef snow 1 --ei changelog 99
  sleep 8; adb shell am force-stop $PKG; sleep 1
  demo --ef snow 1
  adb shell am start -W -f 0x10008000 -n $PKG/.MainActivity --es route tab/0 > /dev/null; sleep 15
  adb shell dumpsys gfxinfo $PKG reset > /dev/null; sleep 8
  echo "MESSUNG $name Runde $runde ruhig: $(werte)"
  adb shell dumpsys gfxinfo $PKG reset > /dev/null
  for i in 1 2 3 4; do
    adb shell input swipe $((W / 2)) $((H * 78 / 100)) $((W / 2)) $((H * 25 / 100)) 400
    adb shell input swipe $((W / 2)) $((H * 25 / 100)) $((W / 2)) $((H * 78 / 100)) 400
  done
  echo "MESSUNG $name Runde $runde scrollen: $(werte)"
done
done
adb logcat -d -b crash | tail -20
