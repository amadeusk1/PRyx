#!/usr/bin/env bash
# Device pool for PRyx agents: emulators on this PC plus (optionally) the real phone.
# Each device has its own lock, so several builders can run device checks at once.
#
#   device.sh boot [n] [--window]   start emulators pryx_emu_1..n (default 2), wait until booted
#   device.sh acquire <agent> [phone|emu|any]
#                                   lease a free device (default emu); prints  ACQUIRED <serial>
#   device.sh release <agent> <serial>
#   device.sh status                devices, who holds what
#   device.sh stop                  shut down all pryx emulators
#
# Emulator N listens on port 5552+2N -> serial emulator-5554, emulator-5556, emulator-5558.
# Locks are directories (mkdir is atomic) in .claude/run/devices/. Locks older than 15 min are stale.
set -u
ROOT="$(git rev-parse --show-toplevel 2>/dev/null || pwd)"
RUN="$ROOT/.claude/run"
LOCKS="$RUN/devices"
BOARD="$RUN/board.md"
PHONE="RFCR50B5G0B"
MAX_EMUS=2   # 15 GB RAM: two emulators leave ~1.5 GB free; a third would swap
STALE_SECS=900
WAIT_SECS=600
SDK="${ANDROID_HOME:-${LOCALAPPDATA:-$HOME/AppData/Local}/Android/Sdk}"
SDK="$(cygpath -u "$SDK" 2>/dev/null || echo "$SDK")"
EMU="$SDK/emulator/emulator.exe"
mkdir -p "$LOCKS"

now() { date +%s; }
log() { echo "$(date '+%H:%M:%S') | $1 | device | $2" >> "$BOARD"; }
lockdir() { echo "$LOCKS/$1.lock"; }
owner() { cat "$(lockdir "$1")/owner" 2>/dev/null || echo "?"; }
age() { echo $(( $(now) - $(cat "$(lockdir "$1")/since" 2>/dev/null || now) )); }
online() { adb devices | awk 'NR>1 && $2=="device" {print $1}'; }
booted() { [ "$(adb -s "$1" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; }

candidates() {  # serials of online devices matching the kind, emulators first
  local kind="$1"
  for s in $(online); do
    case "$s" in
      emulator-*) [ "$kind" != phone ] && booted "$s" && echo "$s" ;;
      "$PHONE")   [ "$kind" != emu ] && echo "$s" ;;
    esac
  done
}

try_lock() {  # $1 serial, $2 agent
  local d; d="$(lockdir "$1")"
  if [ -d "$d" ] && [ "$(age "$1")" -gt "$STALE_SECS" ]; then
    log "$2" "broke stale lock on $1 held by $(owner "$1")"; rm -rf "$d"
  fi
  mkdir "$d" 2>/dev/null || return 1
  echo "$2" > "$d/owner"; now > "$d/since"
}

case "${1:-status}" in
  boot)
    n="${2:-2}"; win=""; [ "${3:-}" = "--window" ] || [ "${2:-}" = "--window" ] && win=1
    [[ "$n" =~ ^[0-9]+$ ]] || n=2
    [ "$n" -gt "$MAX_EMUS" ] && { echo "capped at $MAX_EMUS (RAM)"; n=$MAX_EMUS; }
    [ -x "$EMU" ] || { echo "ENV-ERROR: emulator not found at $EMU"; exit 3; }
    for i in $(seq 1 "$n"); do
      port=$((5552 + 2 * i)); serial="emulator-$port"
      if online | grep -qx "$serial"; then echo "$serial already running"; continue; fi
      args="-avd pryx_emu_$i -port $port -no-audio -no-boot-anim -no-snapshot-save -gpu swiftshader_indirect"
      [ -z "$win" ] && args="$args -no-window"
      powershell -NoProfile -Command "Start-Process -WindowStyle Hidden -FilePath '$(cygpath -w "$EMU")' -ArgumentList '$args'" >/dev/null
      echo "starting $serial (pryx_emu_$i)"
    done
    for i in $(seq 1 "$n"); do
      serial="emulator-$((5552 + 2 * i))"; t=0
      until booted "$serial"; do
        sleep 3; t=$((t + 3))
        [ "$t" -ge 240 ] && { echo "TIMEOUT: $serial did not boot in 4 min"; continue 2; }
      done
      adb -s "$serial" shell settings put global window_animation_scale 0 >/dev/null 2>&1
      adb -s "$serial" shell settings put global transition_animation_scale 0 >/dev/null 2>&1
      adb -s "$serial" shell settings put global animator_duration_scale 0 >/dev/null 2>&1
      echo "BOOTED $serial"
    done
    ;;
  acquire)
    who="${2:?agent name required}"; kind="${3:-emu}"; waited=0
    while :; do
      list="$(candidates "$kind")"
      [ -z "$list" ] && { echo "NO-DEVICE: no online $kind device (run: device.sh boot)"; exit 3; }
      for s in $list; do
        if try_lock "$s" "$who"; then log "$who" "acquired $s"; echo "ACQUIRED $s"; exit 0; fi
      done
      [ "$waited" -ge "$WAIT_SECS" ] && { echo "BUSY: all $kind devices held"; exit 2; }
      [ "$waited" -eq 0 ] && { echo "WAITING: all $kind devices held"; log "$who" "waiting for a $kind device"; }
      sleep 5; waited=$((waited + 5))
    done
    ;;
  release)
    who="${2:?agent name required}"; s="${3:?serial required}"; d="$(lockdir "$s")"
    if [ -d "$d" ] && [ "$(owner "$s")" = "$who" ]; then rm -rf "$d"; log "$who" "released $s"; echo "RELEASED $s"
    else echo "NOT-OWNER: $s held by $(owner "$s")"; exit 1; fi
    ;;
  status)
    for s in $(online); do
      if [ -d "$(lockdir "$s")" ]; then echo "$s  HELD by $(owner "$s") for $(age "$s")s"
      elif [[ "$s" == emulator-* ]] && ! booted "$s"; then echo "$s  booting"
      else echo "$s  FREE"; fi
    done
    online | grep -q . || echo "no devices online"
    ;;
  stop)
    for s in $(online | grep '^emulator-'); do adb -s "$s" emu kill >/dev/null 2>&1 && echo "stopped $s"; rm -rf "$(lockdir "$s")"; done
    ;;
  *) echo "usage: device.sh boot [n] [--window] | acquire <agent> [phone|emu|any] | release <agent> <serial> | status | stop"; exit 1 ;;
esac
