# Architecture decisions

## ADR-001 — JDK 27 + JavaFX 27
The development machine provides BellSoft Liberica Full 27.0.1.1, which bundles JavaFX 27.
We target `--release 27`, use JavaFX 27 Maven artifacts for reproducible compilation, and use the
bundled JavaFX modules for local runs and packaging. This keeps the project modular and avoids
needing a separate JavaFX SDK.

## ADR-002 — JediTermFX, not xterm.js
JediTermFX 1.1.0 is a JavaFX Canvas renderer built on JediTerm core. It supports xterm-256color,
scrollback, mouse reporting, alt-screen and selection without a WebView. The app therefore does not
need the `javafx.web` module or a bundled JavaScript runtime.

## ADR-003 — MINA SSHD only
All SSH and SFTP operations go through Apache MINA SSHD 2.18.0. We never invoke `ssh`, `scp` or
`sftp` processes. A single `SessionManager` owns one `ClientSession` per profile; windows request
channels from it. SFTP operations run on virtual threads.

## ADR-004 — JSON profile store, secrets separated
Profiles and settings are plain JSON under the OS app-data directory. Passwords are never serialized
into profiles. On macOS they go to Keychain (`security` CLI, no extra dependency); elsewhere they go
to an AES-256-GCM vault whose key is derived with PBKDF2-HMAC-SHA256 (310,000 iterations). Writes are
atomic (temp file + move).

## ADR-005 — Host keys in app data, not `~/.ssh/known_hosts`
A JSON known-hosts store keeps SHA-256 fingerprints per `host:port`. This avoids surprising edits to
the user's OpenSSH files and lets us show a clean manager screen. The manager can import OpenSSH
known-hosts entries later.

## ADR-006 — Transfer queue model
Each file is a transfer item. Folder transfers expand into items on a background thread. Items expose
observable progress and run on virtual threads. Pause waits between chunks; cancel closes streams;
retry restarts at the remote/local size when the resume policy is chosen. Size is verified after a
completed transfer.

## ADR-007 — UI threading
No blocking calls on the JavaFX application thread. `SessionManager`, listings, transfers, key loading
and file watchers run on virtual threads or daemon schedulers. UI updates go through `Fx.run`, which
falls back to inline execution in headless tests.

## ADR-008 — Theme
AtlantaFX Primer Light/Dark with a small `wayfar.css` for spacing, sidebar tiles, status dots and
log rows. Theme follows the OS by default and can be overridden in App settings.

## ADR-009 — Scope choices
HTTP/SOCKS proxies, SSH agent, jump hosts, folder sync, archives and persistent queue are designed
for but deferred; they are marked Later in `GAP_ANALYSIS.md` rather than half-implemented.
