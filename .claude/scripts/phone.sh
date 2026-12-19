#!/usr/bin/env bash
# Phone lock for PRyx agents: only one agent may run device commands at a time.
# Usage:
#   .claude/scripts/phone.sh acquire <agent-name>   # waits up to 10 min for the phone
#   .claude/scripts/phone.sh release <agent-name>
#   .claude/scripts/phone.sh status
# The lock is a directory (mkdir is atomic). A lock older than 15 minutes is treated as stale.
set -u
ROOT="$(git rev-parse --show-toplevel 2>/dev/null || pwd)"
RUN="$ROOT/.claude/run"
LOCK="$RUN/devices/RFCR50B5G0B.lock"  # same lock device.sh uses
BOARD="$RUN/board.md"
STALE_SECS=900
WAIT_SECS=600
mkdir -p "$RUN/devices"

now() { date +%s; }
log() { echo "$(date '+%H:%M:%S') | $1 | phone | $2" >> "$BOARD"; }
owner() { cat "$LOCK/owner" 2>/dev/null || echo "?"; }
age() { echo $(( $(now) - $(cat "$LOCK/since" 2>/dev/null || now) )); }

case "${1:-status}" in
  acquire)
    who="${2:?agent name required}"
    waited=0
    while ! mkdir "$LOCK" 2>/dev/null; do
      if [ "$(age)" -gt "$STALE_SECS" ]; then
        log "$who" "broke stale lock held by $(owner)"
        rm -rf "$LOCK"; continue
      fi
      [ "$waited" -ge "$WAIT_SECS" ] && { echo "BUSY: phone held by $(owner) for $(age)s"; exit 2; }
      [ "$waited" -eq 0 ] && { echo "WAITING: phone held by $(owner)"; log "$who" "waiting for phone (held by $(owner))"; }
      sleep 5; waited=$((waited + 5))
    done
    echo "$who" > "$LOCK/owner"; now > "$LOCK/since"
    log "$who" "acquired"
    if ! adb get-state >/dev/null 2>&1; then
      echo "NO-DEVICE: phone not connected or not authorized"; rm -rf "$LOCK"; log "$who" "released (no device)"; exit 3
    fi
    echo "ACQUIRED"
    ;;
  release)
    who="${2:?agent name required}"
    if [ -d "$LOCK" ] && [ "$(owner)" = "$who" ]; then rm -rf "$LOCK"; log "$who" "released"; echo "RELEASED"
    else echo "NOT-OWNER: lock held by $(owner)"; exit 1; fi
    ;;
  status)
    if [ -d "$LOCK" ]; then echo "HELD by $(owner) for $(age)s"; else echo "FREE"; fi
    adb devices | sed -n '2,$p' | grep -v '^$' || echo "no devices"
    ;;
  *) echo "usage: phone.sh acquire|release <agent> | status"; exit 1 ;;
esac
