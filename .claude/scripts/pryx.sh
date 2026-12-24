#!/usr/bin/env bash
# One entry point for any orchestrator (Claude, Grok, a person). From Windows shells use pryx.cmd.
#   pryx status                          git state, devices, last board lines
#   pryx task "<one line>"               start a task: resets the shared board
#   pryx log <agent> <action> <result>   add a board line
#   pryx compile | assemble | test | lint
#   pryx boot [n] | devices | stop       emulators
#   pryx smoke <agent>                   assemble, lease an emulator, install, launch, check for crashes
# Prints RESULT: pass|fail|device-busy|env-error. Full Gradle logs: .claude/run/gradle-<mode>.log
set -u
cd "$(dirname "${BASH_SOURCE[0]}")/../.." || exit 3
RUN=".claude/run"; BOARD="$RUN/board.md"; DEV=".claude/scripts/device.sh"
APP="com.amadeusk.liftlog.debug"
mkdir -p "$RUN"

board() { echo "$(date '+%H:%M:%S') | $1 | $2 | $3" >> "$BOARD"; }
finish() { echo "RESULT: $1"; [ "$1" = pass ]; exit $?; }

gradle() {  # $1 mode, $2 task
  local log="$RUN/gradle-$1.log"
  ./gradlew "$2" --console=plain -q > "$log" 2>&1 && return 0
  grep -E "^e: |error:|: Error: |FAILED|INSTALL_FAILED|What went wrong|SDK location|JAVA_HOME" -A1 "$log" | head -40
  echo "LOG: $log"
  return 1
}

mode="${1:-help}"; [ $# -gt 0 ] && shift
case "$mode" in
  status)
    git status -sb; echo "--- devices"; bash "$DEV" status
    echo "--- board"; tail -10 "$BOARD" 2>/dev/null || echo "(empty)" ;;
  task) echo "# task: ${*:?task description required}" > "$BOARD"; echo "board reset" ;;
  log)  board "${1:?agent}" "${2:?action}" "${*:3}" ;;
  compile)  gradle compile :app:compileDebugKotlin && finish pass; finish fail ;;
  assemble) gradle assemble :app:assembleDebug && finish pass; finish fail ;;
  test)     gradle test :app:testDebugUnitTest && finish pass; finish fail ;;
  lint)     gradle lint :app:lintDebug && finish pass; finish fail ;;
  boot)    bash "$DEV" boot "$@" ;;
  devices) bash "$DEV" status ;;
  stop)    bash "$DEV" stop ;;
  smoke)
    who="${1:?agent name required}"
    gradle assemble :app:assembleDebug || finish fail
    out="$(bash "$DEV" acquire "$who" emu)"; rc=$?
    S="$(echo "$out" | sed -n 's/^ACQUIRED //p')"
    if [ -z "$S" ]; then echo "$out"; [ "$rc" = 2 ] && finish device-busy; finish env-error; fi
    trap 'bash "$DEV" release "$who" "$S" >/dev/null' EXIT
    echo "DEVICE: $S"
    if ! inst="$(adb -s "$S" install -r app/build/outputs/apk/debug/app-debug.apk 2>&1)"; then
      echo "$inst" | tail -3; board "$who" smoke "fail install $S"; finish fail
    fi
    adb -s "$S" shell am force-stop "$APP"
    adb -s "$S" logcat -c
    adb -s "$S" shell am start -n "$APP/com.amadeusk.liftlog.MainActivity" >/dev/null
    sleep 8
    crash="$(adb -s "$S" logcat -d -s AndroidRuntime:E | grep -A12 'FATAL EXCEPTION' | head -30)"
    pid="$(adb -s "$S" shell pidof "$APP" | tr -d '\r')"
    adb -s "$S" exec-out screencap -p > "$RUN/$who.png"
    echo "SCREENSHOT: $RUN/$who.png"
    if [ -n "$crash" ] || [ -z "$pid" ]; then
      echo "${crash:-app is not running after launch}"; board "$who" smoke "fail $S"; finish fail
    fi
    board "$who" smoke "pass $S"; finish pass ;;
  *) sed -n '2,11p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//' ; [ "$mode" = help ] ;;
esac
