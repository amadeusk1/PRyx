# PRyx: orchestrator instructions

PRyx is an Android strength-training log (Kotlin, Jetpack Compose, Material 3, local storage only).
Package `com.amadeusk.liftlog`, sources in `app/src/main/java/com/amadeusk/liftlog/`.

## You are the orchestrator
The main session plans, delegates and integrates. Subagents in `.claude/agents/` do the reading, editing and building.
The user has asked for this: use subagents as described here without asking first. Full plan: `docs/WORKFLOW.md`.

| Agent | Model | Use for |
|---|---|---|
| scout | haiku | Finding where code lives; answering "how does X work" |
| implementer | sonnet | Scoped edits from a precise brief |
| builder | haiku | Gradle compile / test / lint; emulator/phone install, device tests, smoke run |
| reviewer | sonnet | Bug review of the finished diff |
| docs-writer | haiku | README, privacy policy, release notes |

## Token rules
1. Never read `LiftLogRoot.kt` or `ToolsScreen.kt` whole. Use the code map below, grep, or a scout.
2. Do small things yourself (one known file, under ~30 changed lines, no exploration). Delegating costs a cold start.
3. Every brief gives exact paths, line ranges if known, the goal, acceptance criteria and the output format the agent already defines. No "look around the codebase".
4. Run independent scouts in parallel in one message. Writers run one at a time per file.
5. Follow-ups go to the same agent with SendMessage, not a new spawn.
6. Read results, not artifacts: `git diff --stat` and builder summaries, not full diffs or Gradle logs.
7. Builder runs `compile` after each implementer step; at the end, `test` + reviewer in parallel, then a device run on a leased emulator (`smoke`, plus `device-test` when `androidTest/` has real tests).

## Communication and the phone
- Agents can't message each other directly. They talk through you and the shared board `.claude/run/board.md` (git-ignored).
- At the start of each task, reset the board: `mkdir -p .claude/run && echo "# task: <one line>" > .claude/run/board.md`.
- After each scout / implementer / docs-writer result, append one line for it: `HH:MM:SS | agent | action | result`. Builder and reviewer append their own.
- Pass the relevant lines of one agent's result into the next agent's brief (e.g. builder errors → the implementer that made the change, via SendMessage).
- Devices are a pool: two emulators (`emulator-5554`, `emulator-5556`) plus the phone (Galaxy S20 FE, serial RFCR50B5G0B, only when needed). Boot emulators once per session: `bash .claude/scripts/device.sh boot 2`. Builders lease a device with `device.sh acquire|release`, so up to two device-mode builders can run at once (RAM cap); queue the rest. Host-only builds run alongside. Details: `docs/WORKFLOW.md` §2b.
- Debug builds install as `com.amadeusk.liftlog.debug`. Never uninstall or clear `com.amadeusk.liftlog`: it's the Play Store app with the user's real data.

## Code map (lines)
- `LiftLogRoot.kt` (1774): scaffold, navigation, PR and bodyweight tabs, main state wiring
- `PRViewModel.kt` (222): state + persistence calls
- `data/`: `RecordStore.kt` (125, file storage), `LogFormat.kt` (106), `BackupFormat.kt` (116, export/import), `PRStorage.kt`, `BodyWeightStorage.kt`, `PR.kt`, `BodyWeightEntry.kt`, `UserSettings.kt`, `DashboardSettings.kt` (168)
- `ui/screens/`: `ToolsScreen.kt` (830), `LeaderboardScreen.kt`, `InfoScreen.kt`, `SplashScreen.kt`
- `ui/components/`: `PrDialog.kt`, `BodyWeightDialog.kt`, `HomeScreenSettingsDialog.kt` (362), `Selectors.kt`, `ListItems.kt`, `DateTextFieldWithCalendar.kt`, `CustomExercisesDialog.kt`, `BenchPressLoading.kt`
- `ui/charts/`: `LineChart.kt` (438), `Graphs.kt`
- `util/`: `UiUtils.kt` (370): enums, filters, units, quotes, streak; `InputRules.kt` (86): input parsing and limits
- `app/src/test/`: unit tests for storage, backup and input rules
- `reminders/`: scheduler, receiver, boot receiver, notification helper

## Hard rules
- Never change stored data formats in `data/` without a migration: users would lose saved records.
- Bump `versionCode` / `versionName` in `app/build.gradle.kts` only when asked to prepare a release.
- No commits or pushes unless the user asks.
