# Architecture and Design Decisions

## Technical Stack

### Decision: Use bundled vector icons for file types in every pane
**When**: File browser polish, 2026-12-07
**Rationale**: Ikonli Material Design icons already ship with Wayfar, scale on HiDPI displays, and render consistently for local, SFTP, and FTP entries on every supported desktop OS. Remote files cannot rely on the user's local file associations.
**Alternatives considered**: Query native file associations (inconsistent and local-only); bundle third-party raster icons (adds assets, license tracking, and platform variants).
**Implementation notes**: Shared extension classification maps common formats to the existing Ikonli pack; unknown formats use the generic file glyph. No new dependency or downloaded icon asset is needed.

### Decision: Single running desktop process via loopback activation handoff
**When**: Startup behavior, 2026-12-07
**Rationale**: A loopback server bound in the app's process gives subsequent launches a way to activate the first window without writing stale PID files.
**Trade-offs**: The implementation reserves one fixed local port; if unavailable or an unrelated process owns it, the second launch exits without activation. OS-specific single-instance APIs may be needed for a hardened packaged deployment.
**Implementation notes**: Later launches send a fixed activation token; the primary JavaFX process restores and focuses its main stage.

### Decision: Open terminal and SFTP as independent stages on shared SSH session
**When**: M3/M4 initial UI implementation, 2026-12-04
**Rationale**: Keep the main login window responsive and preserve the existing one-session-per-profile design. Terminal and transfer tasks use separate SSH channels and virtual threads.
**Trade-offs**: The first SFTP iteration focuses on common single-file operations; queues, recursive transfers, cancellation, and resume remain future work.

### Decision: Add dependencies only for an active implementation need
**When**: Dependency review, 2026-12-04
**Rationale**:
- AtlantaFX Base 3.0.0 is already used for the Primer theme; no duplicate dependency is needed.
- StagePro is for custom JavaFX stage/window behavior. Current windows use standard JavaFX stages,
  and no stage behavior requires it yet.
- ANSI4J parses ANSI control text. JediTermFX is the selected terminal emulator and owns terminal
  escape-sequence handling; adding a second parser before a concrete integration need risks
  duplicated behavior and module/startup complexity.
- Maven Compiler Plugin 3.16.0 replaces 3.14.1 because the latter fails on JDK 27 class files.

**Deferred**: Revisit StagePro for custom window chrome and ANSI4J only if terminal integration
requires parsing ANSI text outside JediTermFX.

### Decision: Java 27 with JavaFX 27
**When**: Project inception  
**Rationale**:
- Java LTS releases provide stability for desktop apps
- JavaFX 27 matches Java 27 and provides latest features
- Modular Java (JPMS) for clean architecture and smaller runtime images
- Virtual threads (Project Loom) for efficient background I/O

**Alternatives considered**:
- Electron: Rejected due to memory footprint and lack of native feel
- Qt/C++: Rejected due to complexity and slower development
- Kotlin + TornadoFX: Rejected to stay with mainstream Java ecosystem

### Decision: Apache MINA SSHD
**When**: Project inception  
**Rationale**:
- Pure Java implementation, no external binaries needed
- Well-maintained and mature (used by Apache Karaf, Eclipse, etc.)
- Full SFTP, PTY, agent forwarding, and tunneling support
- Better error handling than shelling out to `ssh`/`sftp`

**Trade-off**: SSHD 2.x has split-package issues with JPMS. SSHD libraries remain on the classpath
as the unnamed module. The compiler receives an explicit read edge, and `WayfarApp` adds that edge
at startup so IDE and packaged launches do not depend on custom VM options. Revisit this packaging
arrangement before producing a jlink runtime.

**Alternatives considered**:
- JSch: Outdated, abandoned
- SSHJ: Good but less feature-complete than MINA
- Shell out to system SSH: Rejected for Windows compatibility and error handling

### Decision: AtlantaFX for Theming
**When**: UI design phase  
**Rationale**:
- Modern, flat theme that looks good on all platforms
- Primer Light/Dark match GitHub's design system
- Well-documented CSS variables for customization
- Active development and community

**Alternatives considered**:
- JMetro: Good but less community support
- Custom CSS from scratch: Too much work, hard to maintain
- Material Design (JFoenix): Heavy, abandoned

### Decision: Ikonli Material Design 2
**When**: UI design phase  
**Rationale**:
- Comprehensive icon set (5000+ icons)
- Vector icons scale perfectly on HiDPI displays
- Easy integration with JavaFX
- Familiar icon language

### Decision: JediTermFX for Terminal
**When**: Terminal implementation planning  
**Rationale**:
- Pure JavaFX terminal emulator
- Good VT100/xterm compatibility
- Actively maintained
- Lightweight

**Fallback**: xterm.js in WebView if JediTerm proves insufficient (lazy-loaded to keep startup fast).

### Decision: Jackson for JSON
**When**: Project inception  
**Rationale**:
- Fast, battle-tested
- Excellent Java 8+ time API support
- Annotation-free for simple POJOs
- Atomic writes with temp-file-then-rename pattern for safety

**Alternatives considered**:
- Gson: Slower, less feature-complete
- JSON-B: Too new, smaller ecosystem

### Decision: FXTrayIcon for System Tray
**When**: Tray integration  
**Rationale**:
- Avoids AWT/Swing mixing issues
- Simple API
- Cross-platform

**Trade-off**: Adds a small dependency, but the alternative (AWT TrayIcon) causes JavaFX threading issues.

## Architecture Patterns

### Decision: Store connection type on each profile and show it throughout the login UI
**When**: 2026-12-06
**Rationale**: FTP-only profiles must be distinguishable from SSH profiles and must never be sent through the SSH connector.
**Alternatives considered**: Infer FTP from port number; use a separate profile list.
**Trade-offs**: Existing profiles default to SSH; FTP profiles use a separate session and do not share SSH-only features.
**Implementation notes**: `ConnectionType` is persisted by Jackson; FTP-only profiles connect through `FtpSessionManager`, never `SessionManager`.

### Decision: Use Apache Commons Net for FTP
**When**: 2026-12-06
**Rationale**: The built-in JDK has no FTP client, and Apache Commons Net provides a maintained FTP implementation compatible with the Java runtime.
**Alternatives considered**: Implement the FTP protocol in Wayfar; use external command-line transfer programs.
**Trade-offs**: Adds one runtime dependency. Standard FTP is unencrypted, so the UI warns before connecting; FTPS remains future work.
**Implementation notes**: FTP sessions use passive mode, bounded control/data timeouts, binary streaming, transfer cancellation, and size verification.

### Decision: One SSH Connection Per Profile
**When**: Session management design  
**Rationale**:
- SSH supports multiplexed channels (RFC 4254)
- Logging in once and reusing the connection is faster and more user-friendly
- Avoids port exhaustion and reduces server load
- Matches Bitvise, WinSCP, and MobaXterm behavior

**Implementation**: `SessionManager` owns the `ClientSession`. Windows (terminal, SFTP) request channels from it.

**Trade-off**: If the connection drops, all windows are affected. We mitigate this with auto-reconnect and manual "Reset session" / "Restart SFTP channel" actions.

### Decision: Session windows are independent stages with a Windows switcher
**When**: 2026-12-07
**Rationale**: An owned stage always stacks above its owner on macOS and Windows, so an open
terminal or SFTP window made the main window unreachable. Session windows now have no owner,
the main window exposes a **Windows** menu listing every open terminal/file browser, and
`Cmd/Ctrl+\`` cycles through them. The SFTP/FTP browser is reused per profile so clicking the
button again raises the existing window instead of opening a second transfer queue.
**Trade-offs**: Session windows no longer minimize automatically with the main window. They are
tracked explicitly and closed on logout/exit.
**Implementation notes**: `TerminalWindow`, `SftpWindow`, and `FtpWindow` do not call
`initOwner`. `LoginWindow.registerSessionWindow`, `raiseWindow`, `cycleSessionWindows`, and
`rebuildWindowsMenu` manage switching and lifecycle.

### Decision: FIFO transfer queue independent of the UI
**When**: 2026-12-07
**Rationale**: Dropping another folder must never cancel an upload or download that is already
running. `sftp.TransferQueue` is a Java-only FIFO queue with one running job, per-job
cancellation, and cancellation cleanup hooks. The SFTP window binds to it through a listener and
applies updates on the FX thread.
**Alternatives considered**: One thread per drop (unordered, easy to exhaust channels); JavaFX
`Task` per job (harder to test without a toolkit and unnecessary because the queue is already
thread-safe).
**Trade-offs**: One transfer at a time per SFTP window, which matches the expected drag-and-drop
order. A future "parallel transfers" setting can add more workers without changing the UI contract.
**Implementation notes**: `SftpWindow` registers an `onCancel` hook that closes the job's SFTP
channel, confirms before closing a window with active transfers, and shows each job's queued,
running, completed, failed, or cancelled state. `TransferQueueTest` verifies FIFO order,
per-job cancellation, and that enqueueing does not cancel the running job.

### Decision: MVVM with JavaFX Properties
**When**: UI architecture design  
**Rationale**:
- Clean separation: views bind to properties, services update them
- No business logic in controllers
- Testable: mock services, verify property changes
- Standard JavaFX pattern

**Example**: `SessionManager.stateProperty()` → `LoginWindow` binds to it → button text updates automatically.

### Decision: Virtual Threads for All Background I/O
**When**: Concurrency model design  
**Rationale**:
- Virtual threads are cheap (create millions if needed)
- No manual ExecutorService management
- Scales naturally to hundreds of parallel SFTP transfers
- Blocking code (SSH calls) is now ergonomic and readable

**Usage**: `Thread.ofVirtual().start(() -> { /* network or disk I/O */ })`

**Trade-off**: Requires JDK 21+. We chose JDK 27 to get this feature.

### Decision: Secure Secrets with OS Keychain or AES-256-GCM Vault
**When**: Security design  
**Rationale**:
- **OS keychain** (macOS Keychain, Windows Credential Manager, Linux libsecret) is the most secure option: encrypted at rest, OS-managed access control, no master password needed.
- **Encrypted vault** as fallback for Linux without libsecret or for portable installs: AES-256-GCM with PBKDF2-HMAC-SHA256 (310,000 iterations), random salt and IV per record. Master password is never stored.

**Never store plaintext secrets**, not even temporarily.

**Implementation**: `SecretService` abstracts the choice. `KeychainSecretStore` and `EncryptedVault` are pluggable backends.

**Decision: No Telemetry, No Auto-Update by Default**
**When**: Privacy and trust design  
**Rationale**:
- SSH clients handle sensitive credentials. Users must trust the app.
- Opt-in telemetry and updates only, clearly documented.
- Open source and auditable code.

## Performance

### Decision: Cold Start < 1 Second to Main Window
**When**: Performance targets  
**Strategy**:
1. Lazy-load terminal and SFTP windows (don't load JediTerm or SFTP TableView until needed)
2. Load profiles and settings synchronously (they're small and local)
3. Connect SSH asynchronously after showing the UI
4. Use AppCDS (Application Class-Data Sharing) to pre-compile classes
5. jlink custom runtime to reduce startup classpath scanning

**Target**: 800ms on a typical laptop.

### Decision: Bounded Logs and Scrollback
**When**: Reliability design  
**Rationale**:
- Unbounded logs can consume gigabytes over long-running sessions
- Scrollback: cap at 10,000 lines (configurable)
- Connection log: cap at 2,000 entries
- Ring buffer: drop oldest when full

**Implementation**: `ConnectionLog` uses `ObservableList` with size checks.

### Decision: Virtualized TableView for Large Directories
**When**: SFTP performance planning  
**Rationale**:
- `node_modules` and large directories can have 50,000+ files
- JavaFX TableView virtualizes rows by default (only visible rows are rendered)
- Load directory listings on background threads, update TableView incrementally

**Target**: List 10,000 files in < 2 seconds, scroll smoothly.

## UI/UX

### Decision: Match Bitvise Layout, Not Its Dated Look
**When**: UI design  
**Rationale**:
- Bitvise is functionally excellent but visually dated (Windows XP era)
- Reproduce its layout and information density (sidebar buttons, tabs, dual panes, action bars) but modernize the look with AtlantaFX, rounded corners, hover states, and icons

**Example**: Bitvise's left sidebar has text-only buttons. Wayfar uses icon+text buttons with hover effects.

### Decision: Keyboard-First, Mouse-Second
**When**: UX design  
**Rationale**:
- Power users use SSH terminals and SFTP constantly
- Every action has a keyboard shortcut
- Tab navigation works everywhere
- Context menus and toolbar icons as fallbacks for discoverability

**Examples**:
- F2: Rename
- Delete: Delete (with confirm)
- Ctrl+L: Focus path box
- Ctrl+Shift+C/V: Terminal copy/paste

### Decision: Default Policy is "Ask" for Destructive Actions
**When**: Safety design  
**Rationale**:
- Overwriting, deleting, or chmod-ing the wrong file can be catastrophic on a production server
- Always confirm with details: source/target names, sizes, dates, which is newer
- "Apply to all" checkbox for batch operations
- User can change the default policy in settings (Ask, Overwrite, Skip, Rename, Overwrite if newer)

**Implementation**: `ConflictPolicy` enum, `OverwriteDialog` with side-by-side comparison.

### Decision: Status Indicators Everywhere
**When**: Reliability UX design  
**Rationale**:
- Users must always know the connection state
- Colored dots: green (connected), amber (reconnecting), grey (offline), red (error)
- Display in: window title, status bar, tray tooltip, every terminal/SFTP window

**Implementation**: `SessionManager.stateProperty()` binds to UI elements.

## Testing

### Decision: Testcontainers for Integration Tests
**When**: Testing strategy  
**Rationale**:
- Real OpenSSH server in Docker for realistic tests
- Test connect, auth (password, key, keyboard-interactive), SFTP ops, reconnect after server restart
- Deterministic, no flaky tests from public servers

**Trade-off**: Requires Docker. CI runs tests, local devs can skip them.

### Decision: TestFX for UI Smoke Tests
**When**: Testing strategy  
**Rationale**:
- Verify main flows: open app, select profile, connect, open terminal, open SFTP
- Catch regressions in layout and navigation
- Keep tests coarse-grained (UI tests are brittle)

**Trade-off**: Headless CI needs Xvfb or similar. We'll run UI tests only on PRs, not every commit.

## Decisions Deferred

- **Port forwarding UI**: Designed for but not implemented in M1-M8. Add after core features are stable.
- **Scripting engine**: Later. Focus on interactive use first.
- **Cloud profile sync**: Later. Local-first for now.
- **Jump hosts/bastion**: Planned but not in first release. Use ProxyJump SSH config as a workaround.

## Rejected Ideas

### Rejected: Electron for Cross-Platform Desktop
**Why**: 300MB+ memory footprint, slow startup, non-native feel, overkill for a tool that SSH pros use daily.

### Rejected: Embedded Monaco Editor for Remote File Editing
**Why**: 10MB+ payload, slow to initialize. Use external editor or a simple built-in TextArea for quick edits.

### Rejected: SQLite for Profile Storage
**Why**: JSON files are simpler, human-readable, easier to debug, and sufficient for < 1000 profiles. SQLite adds dependency and complexity.

### Rejected: Reactive Streams (RxJava, Reactor)
**Why**: JavaFX properties and virtual threads cover 95% of use cases. Reactive streams add cognitive overhead for marginal benefit here.

### Rejected: Native Builds with GraalVM
**Why**: GraalVM native-image has poor JavaFX support, and reflection/dynamic loading (SSH algorithms, Jackson) is fragile. jlink + jpackage produces fast, small installers without native-image pain.

---

## Decision Log Template

When making a new decision, add it here:

**Decision**: [Short title]  
**When**: [Date or milestone]  
**Rationale**: [Why this choice]  
**Alternatives considered**: [What else was evaluated]  
**Trade-offs**: [What we gave up, what we gained]  
**Implementation notes**: [How it's done in code]
