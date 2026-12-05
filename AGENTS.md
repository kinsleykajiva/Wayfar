# SSHFX: JavaFX SSH + SFTP client (Bitvise-style)

Cross-platform desktop app: SSH terminal + dual-pane SFTP, modelled on Bitvise SSH Client 9.69 but modern, light and fast.
This file is read by **OpenCode** and **Google Antigravity** (and any other AGENTS.md-aware tool). Keep it short; details live in `.agents/rules/` and `docs/SPEC.md`.

## Read first
1. `docs/SPEC.md` is the full product spec and milestone list. Read it before planning.
2. `.agents/rules/*.md` hold the detailed engineering rules (architecture, UI, SSH/SFTP, security, reliability).
3. Reference screenshots of Bitvise live in `docs/reference/` if present. Match their layout and workflow, not their dated look.

## Stack (verify latest stable versions before starting; do not use early-access builds)
- Java: latest LTS JDK. JavaFX: latest stable OpenJFX. Modular project (`module-info.java`).
- Build: Maven. SSH/SFTP: Apache MINA SSHD (never shell out to `ssh`/`sftp`).
- UI: AtlantaFX theme (light/dark), Ikonli icons, small custom CSS. Tray: FXTrayIcon.
- Terminal: JediTerm core + JavaFX Canvas renderer (fallback: xterm.js in WebView, lazy-loaded).
- Storage: JSON in the OS app-data folder (Jackson). No heavy DB.
- Packaging: jlink + jpackage, AppCDS for startup.
- jdk- /Users/xuser/Library/Java/JavaVirtualMachines/liberica-full-27.0.1.1
## Commands
- Run: `./mvnw -pl app javafx:run` (requires JDK 27 via `JAVA_HOME`)
- Test: `./mvnw verify` (requires JDK 27 via `JAVA_HOME`)
- Package preparation: `./mvnw -Ppackage clean verify`. Native `jlink`/`jpackage` packaging is not configured yet.
If the real commands differ, fix this section immediately.

## Non-negotiables
- UI thread never blocks. All network and disk I/O on background threads (virtual threads ok) with timeouts and Cancel.
- Cold start to the main window in under 1 second. Lazy-load terminal and SFTP views.
- One SSH connection per profile, shared by all its windows (multiplexed channels).
- Every overwrite, delete and permission change asks for confirmation with details. Default policy is Ask.
- Secrets: OS keychain or master-password vault. Never plaintext, never in logs.
- The app must never get stuck: Reconnect, Reset session and Restart app are always one click away.
- Do not add dependencies without stating why. Prefer the JDK and already-chosen libraries.

## Layout
`ui`, `session`, `sftp`, `terminal`, `profile`, `paths`, `edit`, `tray`, `settings`. MVVM with JavaFX properties; no business logic in controllers; interfaces around SSH and keychain for mocking.

## How to work
- Work in milestones M1 to M8 (see `docs/SPEC.md`). Finish, run and test one before starting the next.
- Before coding: write a gap analysis (features of Bitvise, WinSCP, FileZilla, MobaXterm, Termius vs this spec) into `docs/GAP_ANALYSIS.md`; mark each item Done, Later or Rejected.
- Run the app and the tests after each change. Never claim something works without running it.
- Ask the user only when truly blocked; otherwise choose, and record the decision in `docs/DECISIONS.md`.
- Keep commits small. Update `README.md` as features land.

## Definition of done (per feature)
Works on Windows, macOS and Linux; has tests; handles errors with a friendly message and a Details expander; no UI freeze; icons and tooltips present; keyboard accessible; documented.


Lets make use  of java fx concurrency package tied to the ui to keep it reactive.
Always keep the ui reactive using javafx bindings
