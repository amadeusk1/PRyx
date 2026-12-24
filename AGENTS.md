# PRyx: start here (any AI agent)

`CLAUDE.md` holds the project rules, code map and token rules. Read it next; it applies to every orchestrator, whatever its name says. `docs/WORKFLOW.md` has the full loop, read on demand. This file only covers what differs outside Claude Code.

## One orchestrator at a time
Claude and Grok share this checkout, the board and the emulators. Before starting, run `pryx.cmd status`. If there are uncommitted changes you didn't make, or board lines from another orchestrator's unfinished task, stop and ask the user.

## Commands
Run from the repo root in any Windows shell (in PowerShell: `.\pryx.cmd`). `pryx.cmd help` lists them all.

| Command | Does |
|---|---|
| `pryx.cmd status` | Git state, devices, last board lines |
| `pryx.cmd task "<one line>"` | Start a task (resets the board) |
| `pryx.cmd log <agent> <action> <result>` | Add a board line |
| `pryx.cmd compile` / `test` / `lint` / `assemble` | Gradle, errors only |
| `pryx.cmd boot 2` | Start the emulators (about 1.5 min); `stop` shuts them down |
| `pryx.cmd smoke <agent>` | Build, lease an emulator, install, launch, check for crashes, release |

Each check ends with `RESULT: pass`, `fail`, `device-busy` or `env-error`. The phone is never used by these commands; use it only when the user asks, through `.claude/scripts/device.sh acquire <agent> phone`.

## Roles
Role instructions are in `.claude/agents/`: `scout`, `implementer`, `builder`, `reviewer`, `docs-writer`. Outside Claude Code, ignore the `tools:` and `model:` lines at the top and use the body as the worker's instructions. Where they or `CLAUDE.md` mention SendMessage, use whatever messaging you have. For the builder, prefer the commands above.
- If you can start workers (subagents or other bots), give each one its role body plus a brief (`docs/WORKFLOW.md` section 4).
- If you can't, do the roles yourself in order, and do the review as a separate pass over `git diff`.
- Never two writers on the same file, and never two Gradle runs at once in this checkout.

## Editing from a shell
Keep files UTF-8 without BOM. Windows PowerShell 5.1 `Set-Content` and `Out-File` can break that, so use a small Python script or `git apply`. Check `git diff --stat` after each edit: a whole-file diff means the line endings or encoding changed.
