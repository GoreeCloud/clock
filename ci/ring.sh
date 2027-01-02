#!/bin/bash
# SPDX-License-Identifier: Apache-2.0
# Rings real alarms on the connected emulator, once for each test, and then restarts it before an alarm is due.
# Usage: ring.sh FOLDER_WITH_BOTH_APKS [TEST ...]   (SERIAL chooses the emulator when several are connected)
set -eu
adb=(adb); [ -n "${SERIAL:-}" ] && adb=(adb -s "$SERIAL")
case "$("${adb[@]}" shell getprop ro.hardware | tr -d '\r')" in
  ranchu*) ;;
  *) echo "This is not an emulator. Stopped before touching it."; exit 1 ;;
esac
folder=$1; shift
tests=("$@")
[ $# -gt 0 ] || tests=(onTimeWhileThePhoneSleeps theBackupRingsWhenTheFirstIsSilent aLostBackupIsReplaced aMissingSoundFileIsReplaced snoozeRingsAgain nobodyAnswers
  volumeAtZeroIsRaisedAndPutBack totalSilenceIsNotCalledRinging twoAlarmsAtOnceAndADeletedOne theChecksFindNothingWrong killed restart)
app=com.goreecloud.clock
"${adb[@]}" install -r "$(find "$folder" -name 'app-debug.apk' | head -1)" >/dev/null
"${adb[@]}" install -r "$(find "$folder" -name 'app-debug-androidTest.apk' | head -1)" >/dev/null
# A slow test phone can say that its own system is late. That question would cover everything.
"${adb[@]}" shell settings put global hide_error_dialogs 1
api=$("${adb[@]}" shell getprop ro.build.version.sdk | tr -d '\r')
# Android 17: also take away the exemption that alarm clocks have, so this passes under the strictest rules.
if [ "$api" -ge 37 ]; then "${adb[@]}" shell cmd audio set-enable-hardening enable || true; fi
mkdir -p logs; bad=0
# An emulator that has just started still sets up dozens of apps. The tests measure Clock, not that.
"${adb[@]}" shell 'n=0; while [ $n -lt 36 ]; do read a b < /proc/loadavg; [ ${a%.*} -lt 3 ] && break; n=$((n+1)); sleep 5; done; echo "    load before the tests: $a after $((n*5)) seconds"'

run() { # test, extra arguments
  "${adb[@]}" shell pm clear $app >/dev/null
  if [ "$api" -ge 33 ]; then "${adb[@]}" shell pm grant $app android.permission.POST_NOTIFICATIONS; fi
  "${adb[@]}" logcat -c || true
  "${adb[@]}" shell am instrument -w "${@:2}" -e class "$app.EngineTest#$1" $app.test/androidx.test.runner.AndroidJUnitRunner > "logs/$1.txt" 2>&1 || true
  "${adb[@]}" logcat -d > "logs/$1.log" 2>/dev/null || true
  grep -E 'ClockTest' "logs/$1.log" | sed 's/^.*ClockTest *: /    /' || true
  grep -q '^OK (' "logs/$1.txt" && grep -q "finished $1" "logs/$1.log"
}

# The saved state, read as the emulator's own administrator. Waiting happens on the emulator: Android 10 answers each call slowly.
state=/data/user_de/0/$app/files/engine/state
saved() { "${adb[@]}" shell su 0 cat $state 2>/dev/null | tr -d '\r'; }
wait_for_sound() { # seconds
  "${adb[@]}" shell "n=0; while [ \$n -lt $1 ]; do su 0 grep -q SOUNDED $state 2>/dev/null && break; n=\$((n+1)); sleep 1; done"
}

# Kills the app the moment it starts to ring, before it can confirm anything. It has to sound all the same.
killed() {
  run setForLater -e seconds 20 || return 1
  "${adb[@]}" shell "su 0 sh -c 'n=0; while [ \$n -lt 900 ]; do p=\$(pidof $app); if [ -n \"\$p\" ]; then kill -9 \$p && echo \"    killed while starting\"; break; fi; n=\$((n+1)); sleep 0.05; done'" | tee logs/killed.txt
  wait_for_sound 90
  saved | grep '^entry' | sed 's/^/    /'
  "${adb[@]}" logcat -d > logs/killed.log || true
  grep -q killed logs/killed.txt && saved | grep -q SOUNDED
}

restart() {
  "${adb[@]}" shell locksettings set-pin 1234 >/dev/null
  run setForLater -e seconds 180 || return 1
  # Android writes down only after about ten seconds that an app was opened, and starts no app after a restart that never was.
  sleep 20
  "${adb[@]}" reboot; "${adb[@]}" wait-for-device
  for _ in $(seq 1 100); do [ "$("${adb[@]}" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
  wait_for_sound 260
  "${adb[@]}" shell dumpsys user | grep -m1 -E 'State: ' | sed 's/^ */    phone after the restart: /'
  saved | grep '^entry' | sed 's/^/    /'
  "${adb[@]}" logcat -d > logs/restart.log || true
  local locked=0
  "${adb[@]}" shell dumpsys user | grep -q 'RUNNING_LOCKED' && locked=1
  "${adb[@]}" shell am force-stop $app; "${adb[@]}" shell locksettings clear --old 1234 >/dev/null || true
  [ $locked = 1 ] || { echo "    The phone was not locked, so this proved nothing"; return 1; }
  grep -q "is sounding" logs/restart.log && ! grep -q 'BLOCKED_BY_ANDROID' logs/restart.log
}

for test in "${tests[@]}"; do
  if [ "$test" = restart ] || [ "$test" = killed ]; then ok=0; "$test" || ok=1; else ok=0; run "$test" || ok=1; fi
  if [ $ok = 0 ]; then echo "PASSED  $test"; else echo "FAILED  $test"; bad=1; tail -25 "logs/$test.txt" 2>/dev/null || true; fi
done
exit $bad
