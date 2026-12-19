# PRyx multi-agent workflow

One main agent (the orchestrator) runs every task and controls five specialist subagents.
The goal is to finish work with the fewest tokens: the expensive model plans and decides, and cheap models read, build and report.

```
                        ┌──────────────────────────┐
           user  ─────► │  ORCHESTRATOR (main)     │  Opus: plans, briefs,
                        │  CLAUDE.md = its rules   │  integrates, decides
                        └───┬────┬────┬────┬────┬──┘
                            │    │    │    │    │
          ┌─────────────────┘    │    │    │    └──────────────┐
          ▼                      ▼    ▼    ▼                   ▼
     ┌─────────┐         ┌────────────┐ ┌─────────┐ ┌──────────┐ ┌─────────────┐
     │ scout   │         │implementer │ │ builder │ │ reviewer │ │ docs-writer │
     │ haiku   │         │  sonnet    │ │ haiku   │ │  sonnet  │ │   haiku     │
     │ read    │         │  edit      │ │ gradle  │ │  diff    │ │  markdown   │
     └─────────┘         └────────────┘ └─────────┘ └──────────┘ └─────────────┘
```

Agent definitions live in `.claude/agents/`. The orchestrator's standing rules live in `CLAUDE.md`, which loads every session.

## 1. Roles

| Agent | Model | Tools | Input | Output cap |
|---|---|---|---|---|
| Orchestrator | Opus (session model) | all | user request | user-facing answer |
| scout | Haiku | Read, Grep, Glob | one question | 25 lines: answer + `file:line` pointers |
| implementer | Sonnet | Read, Edit, Write, Grep, Glob | brief with files, ranges, criteria | 15 lines: status + changed files |
| builder | Haiku | Bash, Read, Grep | `compile` / `assemble` / `test` / `lint` | 20 lines: pass/fail + errors |
| reviewer | Sonnet | Bash, Read, Grep | uncommitted diff | 10 findings max |
| docs-writer | Haiku | Read, Edit, Grep | summary of the change | 8 lines |

Why these splits:
- **Reading is the biggest cost.** `LiftLogRoot.kt` alone is ~1650 lines (~20k tokens). A Haiku scout reads it, and the orchestrator gets back 25 lines.
- **Gradle output is noise.** The builder filters it to compiler errors before anything reaches the orchestrator.
- **Edits need judgment, not the top model.** Sonnet implements from a precise brief, so Opus only writes the brief and checks the result.
- **Fixed output formats** stop subagents from returning essays, and make results easy to act on.

## 2. The standard loop

```
1. TRIAGE      Orchestrator classifies the request (section 3).
2. LOCATE      Parallel scouts answer "where/how" questions.        ── skip if the code map is enough
3. PLAN        Orchestrator splits work into steps by file set.
4. IMPLEMENT   One implementer per file set; parallel only if file sets don't overlap.
5. COMPILE     Builder `compile` after each implementer step.
               fail → SendMessage the SAME implementer with the builder's error lines (max 2 retries,
               then the orchestrator looks itself).
6. VERIFY      Builder `test` (+ `lint` for UI/resource changes) and reviewer, in parallel.
               reviewer `fix-first` → back to step 4 with only the high/medium findings.
6b. DEVICE     Builder device runs on leased emulators (`smoke`, + `device-test` if androidTest has tests);
               up to 2 in parallel. A crash goes back to step 4 with the logcat lines.
7. DOCUMENT    docs-writer, only if user-visible behavior or stored data changed.
8. REPORT      Orchestrator reads `git diff --stat`, answers the user. No commit unless asked.
```

## 2a. How agents communicate

Claude Code subagents can't message each other directly; each reports only to the orchestrator. Two channels connect them:

1. **Relay through the orchestrator.** It copies the lines that matter from one agent's result into the next agent's brief. Example: builder error lines go to the implementer that made the change, via SendMessage, so that agent fixes them with its context still warm.
2. **The shared board** `.claude/run/board.md` (git-ignored). It's one line per event, `HH:MM:SS | agent | action | result`, reset at the start of each task.
   - Builder and reviewer append their own lines. The orchestrator appends lines for scout, implementer and docs-writer, since they have no shell.
   - Implementer, builder and reviewer read the board before starting, so each knows what the others did, which files are taken, and who holds which device.
   - It costs a few hundred tokens per read, which is cheaper than briefing every agent on everything.

```
10:02:11 | scout-1 | locate | PrDialog opened at LiftLogRoot.kt:812
10:04:40 | implementer-A | edit | PR.kt, PRStorage.kt (rpe field, old files still load)
10:05:30 | builder-1 | compile | pass
10:07:02 | builder-1 | device | acquired emulator-5554
10:07:03 | builder-2 | device | acquired emulator-5556
10:08:15 | builder-1 | smoke | pass no crash on launch
10:08:16 | builder-1 | device | released emulator-5554
10:08:40 | reviewer | review | ship 0 findings
```

## 2b. Device pool: emulators and the phone

Device runs go to a pool managed by `.claude/scripts/device.sh`. Each device has its own lock (`.claude/run/devices/<serial>.lock`, atomic `mkdir`, owner + timestamp, stale after 15 min), so several builders can run device checks at once.

| Device | Serial | Notes |
|---|---|---|
| `pryx_emu_1` | `emulator-5554` | Pixel 6 profile, Android 15 (API 35, Google APIs, x86_64), 2 GB RAM, 2 cores |
| `pryx_emu_2` | `emulator-5556` | same |
| `pryx_emu_3` | `emulator-5558` | same; not booted by default (RAM) |
| Galaxy S20 FE 5G | `RFCR50B5G0B` | Android 13 / API 33, USB. Only when the brief asks for `phone` |

- **Boot before device work:** `bash .claude/scripts/device.sh boot 2` (headless, ~1.5 min cold; add `--window` to watch them). The orchestrator does this once per session; emulators stay up between tasks. `device.sh stop` shuts them down.
- **Lease, use, release:** `device.sh acquire <agent> [emu|phone|any]` prints `ACQUIRED <serial>`; every `adb` call then uses `-s <serial>`; `device.sh release <agent> <serial>`. If all devices are held, `acquire` waits up to 10 min, then returns `BUSY`.
- **Parallel limit:** this PC has 15 GB RAM; two emulators leave about 1.5 GB free, so the pool is capped at 2 (`MAX_EMUS` in `device.sh`). Run at most two device-mode builders at once. Host-only work (compile, unit tests, lint, review) still runs alongside.
- **Install the APK with adb, not Gradle:** build once with `assembleDebug`, then `adb -s <serial> install -r`. `./gradlew installDebug` installs on every connected device, and two Gradle runs in one checkout block each other. `connectedDebugAndroidTest` is scoped with `ANDROID_SERIAL=<serial>`.
- `phone.sh` still works for the phone alone and shares its lock with `device.sh`.
- Device modes: `install`, `smoke` (install, launch, scan logcat for `FATAL EXCEPTION`), `screenshot`, `device-test`.
- **Your real data is protected.** Debug builds use the app ID `com.amadeusk.liftlog.debug`, so on the phone they install next to the Play Store app. Agents never uninstall or clear `com.amadeusk.liftlog`.
- `device.sh status` shows every online device and who holds it.

## 3. Triage: how much machinery a task gets

| Task size | Example | Agents used | Rough cost |
|---|---|---|---|
| Trivial | Fix a string, change a color in `Color.kt` | none: orchestrator edits, builder `compile` | lowest |
| Small | Add a field to `PrDialog.kt` | scout? → implementer → builder | low |
| Feature | New chart range filter across `UiUtils.kt`, `LineChart.kt`, `LiftLogRoot.kt` | full loop | medium |
| Investigation | "Why does the streak reset?" | 1–3 parallel scouts, orchestrator concludes | low |
| Release | Bump version, release notes, final check | builder `assemble` + `lint`, docs-writer | low |

Rule of thumb: if the orchestrator already knows the file and the change is under ~30 lines, it does it directly. Every subagent spawn re-reads its own context from scratch, so delegation only pays when it saves more reading than it costs.

## 4. Writing briefs

A good brief is the main lever on token use. Template:

```
GOAL: <one sentence>
FILES: app/src/main/java/com/amadeusk/liftlog/ui/components/PrDialog.kt (lines 40-120)
CONTEXT: <only the facts the agent needs, e.g. "weight unit comes from UserSettings.unit">
DO: <the concrete change>
DON'T: <scope limits, e.g. "don't change PRStorage format">
DONE WHEN: <acceptance criteria>
```

Bad: "Add RPE support to the app."
Good: "Add an optional `rpe: Int?` field to the PR dialog (PrDialog.kt 40-120) and pass it to `onSave`. Don't touch storage; a second implementer handles `data/PR.kt` after you."

## 5. Token-saving rules (enforced in CLAUDE.md)

1. **Pointers, not files.** Subagents return `file:line` ranges; agents read only those ranges.
2. **Code map in CLAUDE.md.** Saves a scout run for most "where is X" questions.
3. **Parallel reads, serial writes.** Scouts fan out in one message. Never two writers on the same file.
4. **Reuse warm agents.** Fixes go to the implementer that made the change (SendMessage), which already has the context.
5. **Cheapest capable model.** Haiku for reading/building/docs, Sonnet for editing/review, Opus only for orchestration.
6. **Compressed results.** Fixed output formats with line caps; no pasted code back to the orchestrator.
7. **Diff stats, not diffs.** The orchestrator reads `git diff --stat`; the reviewer reads the full diff.
8. **Bounded retries.** Two compile-fix rounds per step, then escalate to the orchestrator.
9. **Short CLAUDE.md.** It loads every turn; long material lives here instead.

## 6. Worked example: "Add RPE to PR entries"

1. **Triage:** feature touching data, dialog, list item and maybe charts.
2. **Locate (2 scouts in parallel):**
   - "How are PRs serialized in PRStorage.kt, and how is an unknown/missing field handled on load?"
   - "Where in LiftLogRoot.kt is PrDialog opened and its result saved?"
3. **Plan:** step A `data/PR.kt` + `data/PRStorage.kt` (backward-compatible field); step B `PrDialog.kt` + `ListItems.kt`; step C call site in `LiftLogRoot.kt`.
4. **Implement:** A, then B and C (B and C touch different files, so they can run in parallel once A is in).
5. **Compile** after each step.
6. **Verify:** builder `test` + reviewer in parallel; reviewer checks old saved PRs still load.
7. **Document:** docs-writer adds RPE to the README's PR Tracking section.
8. **Report** to the user with `git diff --stat`.

## 7. Prerequisites

- **Builder needs a local Android toolchain:** JDK 17 (installed) and the Android SDK at `%LOCALAPPDATA%\Android\Sdk`, with `local.properties` pointing at it (created, git-ignored). Without them the builder returns `env-error` and stops.
- **Phone:** USB debugging on, this PC authorized, `adb` on PATH (installed via winget). Check with `bash .claude/scripts/phone.sh status`.
- **Emulators:** Android Emulator + `system-images;android-35;google_apis;x86_64` installed via sdkmanager, AVDs `pryx_emu_1..3` in `~/.android/avd`, accelerated by WHPX (Windows Hypervisor Platform). Check with `emulator -accel-check`.
- Haiku and Sonnet subagents must be available on your plan. If not, remove the `model:` line from an agent file and it will use the session model.
- Agents are project-scoped (`.claude/agents/`), so they're shared with anyone who clones the repo if you commit the folder.

## 8. Extending

- Add an agent: a new `.claude/agents/<name>.md` with `name`, `description`, `tools`, `model`, and a strict output format. Add a row to the table in `CLAUDE.md`.
- Good candidates later: `ui-tester` (Compose UI tests in `androidTest/`), `release-manager` (version bump + Play Console notes).
