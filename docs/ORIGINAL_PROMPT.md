AI Agent Prompt: JavaFX SSH/SFTP Client (Bitvise-style)
Copy everything below the line into your local AI agent.
ROLE
You are a senior Java desktop engineer. Build a complete, production-quality, cross-platform SSH + SFTP client in JavaFX, inspired by Bitvise SSH Client (spelled B-i-t-v-i-s-e). It must be lightweight, start fast, and be pleasant to use. Work autonomously, in milestones, and run the app and its tests as you go.
UI REFERENCE: MATCH THESE BITVISE SCREENS
I am attaching two screenshots of Bitvise SSH Client 9.69: the Login/profile window and the SFTP window. They are the functional blueprint. Reproduce their layout, workflow and information density, but give them a modern look (AtlantaFX theme, Ikonli icons, better spacing, dark mode). Study the screenshots first and list what you see before coding.
• Screenshot 1, Login window: title bar shows profile - user@host:port - SSH Client; a bold "Profile: name" header; "Popup settings" and "App settings" links at top right; a tab strip (Login, Options, Terminal, SFTP, Notes, About); a left sidebar of large icon buttons (Save profile, Save profile as, New terminal console, New SFTP window); a Server group (Host, Port); an Authentication group (Username, Initial method dropdown, "Store encrypted password in profile" checkbox, masked Password, "Enable password over keyboard-interactive fallback" checkbox); links for Proxy settings, Host key manager, Client key manager, Help; a timestamped connection log with an info icon on each line; and Log out and Exit buttons at the bottom.
• Screenshot 2, SFTP window: title bar shows profile - user@host:port - SFTP; a menu bar (Window, Local, Remote, Upload queue, Download queue, Log); a toolbar of toggle buttons (Browse, Upload queue, Download queue, Log); two panes side by side, Local files on the left and Remote files on the right, each with a Filter box, navigation buttons, an editable path combo box and a file table; an action bar under each pane; a status line at the bottom.
• Skip these Bitvise parts: Kerberos/GSSAPI, obfuscation, RDP, remote desktop, Server Control Panel. SSH port forwarding (the C2S/S2C tabs) is a later phase: design for it, but do not build it first.
TECH STACK (verify current versions first)
• Java: latest LTS JDK (JDK 25 or newer). Check before starting.
• JavaFX: the latest stable OpenJFX release (JavaFX 26 was released in March 2026, and a newer 27 line may be out). Look up the newest GA version on openjfx.io or Maven Central and use it. Do not use an early-access build.
• Build: Maven or Gradle with the JavaFX plugin, fully modular (module-info.java).
• SSH/SFTP library: Apache MINA SSHD (client + SFTP subsystem, PTY shell, keepalive, key auth, agent). Do not shell out to ssh or sftp binaries.
• Theme: AtlantaFX (use a Primer or Nord light/dark pair) plus a small custom CSS file for polish.
• Icons: Ikonli with the Material Design 2 or Feather pack. Use proper icons for every action (connect, disconnect, upload, download, folder, file, refresh, bookmark, edit, terminal, settings, status dot). No text-only toolbars.
• Tray icon: FXTrayIcon library (avoids AWT/JavaFX conflicts).
• Terminal emulation: use a real VT100/xterm-compatible emulator (JediTerm core) with a custom JavaFX Canvas renderer. If that proves unworkable, fall back to xterm.js in a WebView, loaded lazily only when the SSH window opens.
• Persistence: plain JSON files (Jackson or Gson) in the OS app-data folder. No heavy database.
• Packaging: jlink custom runtime plus jpackage installers (Windows MSI/EXE, macOS DMG, Linux DEB/AppImage). Enable AppCDS to cut startup time.
PERFORMANCE REQUIREMENTS
• Cold start to the profile picker in under 1 second on a normal laptop. Show the picker first and load everything else lazily.
• Idle memory as low as practical; no polling loops on the FX thread.
• All network and file I/O on background threads (virtual threads are fine). The UI must never freeze. Use Platform.runLater correctly.
• Lazy-load the terminal and SFTP views only when opened.
• Large directory listings use virtualized TableView/TreeTableView.
CORE FEATURES

Main Window: Profile and Login (launch screen)
• The launch window is modelled on Bitvise's Login window (Screenshot 1). It opens instantly and holds everything needed to pick a profile and connect.
• Profile switcher at the top (dropdown or collapsible left list with search) showing the bold "Profile: name" header, a color tag and last-connected time. Add, rename, duplicate and delete profiles.
• Left sidebar of large icon buttons: Save profile, Save profile as, New terminal console, New SFTP window. The last two stay disabled until a login succeeds.
• Tabs: Login, Options, Terminal, SFTP, Notes, About.
◦ Login: Server group (Host, Port, default 22) and Authentication group (Username; Initial method: password, private key, keyboard-interactive, SSH agent; masked Password; "Store encrypted password in profile" checkbox; "Enable password over keyboard-interactive fallback" checkbox; optional Elevation dropdown such as None or sudo). Links below the form: Proxy settings (HTTP CONNECT and SOCKS5), Host key manager, Client key manager (generate, import, export keys), Help.
◦ Options: Auto-open terminal after login, Auto-open SFTP after login, auto-reconnect, keepalive interval, start minimized to tray.
◦ Terminal: font, size, colors, scrollback, copy/paste behavior, bell.
◦ SFTP: default local folder, default remote folder, external editor path, transfer defaults, whether to restore last folders.
◦ Notes (free text per profile) and About.
• "Popup settings" and "App settings" links at the top right open global settings.
• Connection log pane at the bottom of the window, like Bitvise: timestamped lines, each with an info icon, covering connecting, connection established, server version, key exchange and cipher, host key fingerprint, authentication completed, SFTP channel opened, terminal channel opened or closed. Color errors and warnings. Provide copy and clear.
• Buttons: Login (becomes Log out once connected) and Exit.
• Credentials are stored securely: OS keychain (Windows Credential Manager, macOS Keychain, libsecret) where available, otherwise AES-256-GCM with a key derived from a master password (Argon2id or PBKDF2). Never store plaintext secrets.
• Import hosts from ~/.ssh/config (optional); export and import profiles with secrets excluded unless the user opts in.
Sessions and Windows (per profile)
After a successful login, the sidebar buttons New terminal console and New SFTP window become active. Each opens in its own separate, resizable window, and the user can open several of each. All windows of a profile share one underlying SSH connection (multiplexed channels), so the user logs in once. If Auto-open terminal or Auto-open SFTP is enabled in the profile's Options tab, those windows open automatically right after login, so SSH in can also open SFTP with no extra step.
Profile switching: if the user picks a different profile, close all windows and connections of the current profile (with a confirm prompt if transfers are active), then start the new profile's session.
SSH Terminal Window
• Full interactive PTY shell, xterm-256color, correct resize propagation, Unicode, scrollback (configurable).
• Copy and paste: Ctrl+Shift+C / Ctrl+Shift+V, Cmd+C / Cmd+V on macOS, right-click context menu, optional copy-on-select and middle-click paste, bracketed paste support.
• Text selection with mouse, search in scrollback (Ctrl+Shift+F), font and size settings, color schemes.
• Multiple terminal tabs per session, optional.
• Clean handling of disconnects with a one-click Reconnect.
SFTP Window (dual-pane, like Bitvise/WinSCP)
• Follow Screenshot 2 closely. Title bar: profile - user@host:port - SFTP. Menu bar: Window, Local, Remote, Upload queue, Download queue, Log. Toolbar toggle buttons with icons: Browse, Upload queue, Download queue, Log (show live counts on the queue buttons).
• Two panes side by side with a draggable splitter: Local files (left) and Remote files (right). Each pane has:
◦ a Filter box at the top right of the pane;
◦ a navigation toolbar: back, forward, up, stop, refresh, home, new folder, bookmarks;
◦ an editable path combo box with autocomplete and a history dropdown (the remote path text is fully selected when focused so it can be replaced quickly);
◦ a view-options menu (show hidden files, columns, details).
• Local table columns: Name, Size, Type, Date Modified, Attributes. Remote table columns: Name, Size, Type, Date Modified, Permissions, Owner, Group. Folders listed first, then files; sortable, resizable, reorderable and hideable columns; sort arrow in the header; file-type icons (folder, JS, JSON, MD, TS, env, image and so on); multi-select with Ctrl and Shift; keyboard navigation; right-click context menu; F2 rename, Delete, F5 transfer, Enter to open a folder.
• Action bar under each pane, as in Bitvise: an Upload button (local pane) or Download button (remote pane) that transfers the selection; an Enqueue paused toggle; a transfer mode dropdown (Binary or Text); an "If file exists" policy dropdown (Ask, Overwrite, Skip, Rename, Resume, Overwrite if newer); a Pause button.
• Status lines at the bottom of each pane, for example "Upload status: 552 items transferred" and "Local selection: 4 folders" (selection counts, total size).
• Drag and drop:
◦ From the OS file manager onto the remote pane = upload.
◦ Local pane to remote pane = upload; remote pane to local pane = download.
◦ Folders transfer recursively.
◦ Show a drop highlight and a copy cursor.
• Upload queue and Download queue views: per-item progress, speed, ETA, status; pause, resume, cancel, retry; resume interrupted transfers; conflict prompts with an "apply to all" option; clear completed.
• Log view: timestamped SFTP operations and errors.
• Remote operations: new folder, rename, delete (with confirm), chmod dialog, properties, copy path, refresh.
• Large folders: directories with thousands of entries (for example node_modules) must list quickly and scroll smoothly: virtualized table, listing on a background thread, incremental display.
• Verify size after each transfer; use SFTP write offsets for resume.
Remembered Paths and Navigation Memory
• Per profile, persist: last visited local and remote folders (restored on next open), a recent folders history (both sides, capped, with frequency/recency ranking), and user bookmarks/favorites (both sides).
• Path bar dropdown shows recents and bookmarks; a sidebar or popover lists them with icons. One click jumps there.
• Optional linked folder pairs (a local folder + remote folder saved together as a named "workspace" that restores both panes in one click).
• Everything is saved automatically on navigation and survives restarts.
Edit Remote Files In Place
• Double-click (or context menu Edit) on a remote file: download to a per-session temp folder, open it in the configured editor (system default, or a custom editor path such as VS Code, Notepad++, Sublime) or in a built-in simple text editor.
• Watch the temp file with WatchService. On each save, automatically upload it back to its original remote path. Show a small toast: "Uploaded config.yml".
• Safety: remember the remote mtime at download time; if the remote file changed meanwhile, prompt (overwrite / save as copy / cancel). Keep a list of files currently being edited with a way to stop watching. Clean up temp files on session close (with option to keep).
Background Operation and Connection Health
• Minimize to the system tray; the app keeps running with a tray menu (open profiles, status, quit).
• Connection monitor: SSH keepalive, detect dropped connections and internet loss, show a colored status dot (connected / reconnecting / offline) in every window and the tray.
• Auto-reconnect with exponential backoff; on reconnect, re-open the SFTP channel and resume queued transfers. Listen for network availability changes.
• Desktop notifications for completed transfers and lost connections (configurable).
Security
• Host key verification with a known_hosts store: prompt on first connect, show the fingerprint, hard warning on mismatch.
• Support Ed25519, ECDSA, RSA keys, OpenSSH and PEM/PPK formats where feasible, passphrase prompts, keyboard-interactive auth (for 2FA).
• Keep secrets out of logs. Zero sensitive buffers when possible.
• Optional app lock with the master password.
Windowing and UX
• Every window supports maximize, minimize, resize, and remembers its size, position, and monitor per profile.
• Dark and light themes, following the OS setting by default.
• Keyboard shortcuts for everything common, with a shortcuts cheat sheet.
• Clear, non-technical error messages with a "Details" expander. A status bar in each window.
• Settings dialog: theme, fonts, editor path, tray behavior, notifications, temp folder, scrollback, default transfer behavior.
• Polished look: consistent spacing, rounded buttons, hover/focus states, icon-led toolbars, tooltips, subtle animations that do not cost performance. Make it look like a modern app, not a default JavaFX demo.
NOT IN SCOPE (unless time remains)
SOCKS/port forwarding UI, X11 forwarding, scripting engine, cloud sync of profiles.
ARCHITECTURE GUIDANCE
• Clean layering: ui (views, controllers, FXML or code-built), session (connection, channel multiplexing, reconnect), sftp, terminal, profile (model, store, vault), paths (history, bookmarks), edit (temp-file watcher), tray, settings.
• One SessionManager per active profile owning the single SSH connection; windows request channels from it.
• MVVM-style view models with JavaFX properties; services expose Task/CompletableFuture; no business logic in controllers.
• Interfaces around SSH and keychain so they can be mocked in tests.
WORKFLOW
First confirm current versions (JDK, JavaFX, MINA SSHD, AtlantaFX, Ikonli) and state what you chose.
Build in milestones, running the app after each:
◦ M1: project skeleton, theme, icons, profile manager UI, secure storage.
◦ M2: connection, host key check, session launcher, profile switching.
◦ M3: SSH terminal with copy/paste and resize.
◦ M4: SFTP dual pane, drag and drop, transfer queue.
◦ M5: path memory, bookmarks, workspaces.
◦ M6: edit-in-place with auto-upload.
◦ M7: tray, health monitor, auto-reconnect, notifications.
◦ M8: polish, startup optimization (AppCDS, lazy loading), packaging with jlink/jpackage.
Write unit tests for profile storage, path history, transfer queue, and the edit watcher; integration-test SFTP against a Dockerized OpenSSH server (Testcontainers) if available.
Measure and report cold-start time and idle memory.
COMPLETENESS: THINK LIKE A COMMERCIAL PRODUCT
The features above are the baseline, not the limit. The goal is a competitive, enterprise-grade app that holds up against Bitvise, WinSCP, FileZilla, MobaXterm, Termius and Cyberduck. Before coding, write a short gap analysis: list the standard features those products offer, compare them with this prompt, and implement every missing feature that a professional user would reasonably expect. Anything below marked (later) can ship after the core is stable, but must be designed for.
A. File operations: safe, fast, convenient (local and remote)
• Overwrite protection everywhere (uploads, downloads, local and remote copy, move, rename, edit-in-place save-back). Before replacing anything, show a warning dialog comparing source and target (name, size, modified date, which is newer) with buttons: Overwrite, Overwrite if newer, Skip, Rename (keep both), Resume (if partial), Cancel; plus "Apply to all" and a settings default (Ask, Skip, Overwrite, Rename, Overwrite if newer). Default is Ask.
• Delete safety: confirm with the item count and names; for folders say they are deleted recursively; extra confirmation (type the folder name) for large deletes or dangerous paths such as /, /etc, /home, a drive root. Local deletes go to the OS recycle bin when possible. Show progress and allow cancel for recursive deletes.
• Rename: inline edit with F2 or slow double-click, plus context menu; validate illegal characters and name conflicts (warn before replacing); batch rename with patterns (later).
• Create: New folder, New empty file, with name prompt and conflict check. Duplicate, copy, cut and paste inside a pane and between panes. Remote copy and move use server-side cp/mv over an exec channel when allowed, with a download/upload fallback.
• Permissions: chmod dialog with rwx checkboxes for owner, group and others, an octal field kept in sync, setuid/setgid/sticky bits, and "apply recursively" (all, files only, folders only). Also chown and chgrp when the user is allowed. Works on multi-selection. Show permissions as drwxr-xr-x and octal. Warn before risky changes such as 777 or recursive changes.
• Properties dialog: full path, size (calculate folder size on demand, with progress), created/modified/accessed times, owner, group, permissions, symlink target, MIME type, and checksums (MD5, SHA-256; remote via sha256sum when available, else computed on transfer).
• Folder navigation that never loses context: double-click or Enter opens a folder; the full path stays visible and editable in the path box; clickable breadcrumb segments; back, forward, up, home, root; refresh (F5); Ctrl+L focuses the path box. Backspace goes up.
• Copy path (context menu and shortcut): full path, parent path, file name only, and user@host:/path form; Paste path into the path box; "Open terminal here" opens an SSH window already cd'd to the current remote folder; "Open in file manager" for local folders.
• Selection tools: select all, invert, select by pattern (*.log), shift-click ranges, rubber-band selection.
• Symlinks: arrow badge, show target, follow or not, broken-link warning.
• Hidden files toggle; recursive search by name on the remote (via find) and locally, with results list and "go to folder".
• Local pane niceties: drive selector on Windows (C:, D:, network drives), quick-access places (Desktop, Documents, Downloads, Home).
• Drag and drop also works inside a pane: drop onto a folder row to move into it (with the overwrite and delete safety above). Drop highlight and copy/move cursor.
• Preview and open: quick preview for text and images; Open (system default app); Open with; Edit in place (auto-upload on save, already specified). Also allow editing several files at once.
• Transfers, professional grade: configurable parallel transfers, bandwidth limit, resume, checksum verification, preserve timestamps and permissions (option), include/exclude masks for folder transfers (for example skip .git and node_modules), queue that persists across restarts, per-item retry with clear error reasons, transfer history, and optional scheduling (later).
• Compare and sync (later): compare two folders with differences highlighted, one-way sync and mirror with a preview/dry-run; "keep remote folder up to date" watcher.
• Archives: compress to zip/tar.gz and extract on the remote through the shell when available; local too.
• Edge cases to handle: Unicode and emoji names, spaces and quotes, very long paths, case-sensitivity differences, Windows reserved names, permission-denied (offer skip, retry, run as another user (later)), disk full, file locked, symlink loops, huge directories, files changing during transfer.
B. SSH terminal and server actions
• Tabs and split panes, duplicate session, rename tab, drag tabs out into a new window. Clear, reset, find in scrollback, zoom with Ctrl+scroll or Ctrl +/-.
• Safe paste: warn before pasting multi-line text (with an option to turn that off); bracketed paste; Ctrl+C sends interrupt when nothing is selected. Copy-on-select and right-click paste as options. Clickable URLs. Mouse support for tmux, vim and htop. Function keys and alt-screen apps work.
• Session logging to a file (timestamped, optional) and "save scrollback".
• Snippets and quick commands: saved commands per profile and global, one click to run, with variables.
• Startup actions: run commands or cd to a folder after login, per profile.
• Server actions panel (restart services): a configurable panel of one-click actions with a confirmation and live output, for example sudo systemctl restart nginx, pm2 restart all, docker restart <name>. Built-in helpers: list systemd services with status, start/stop/restart/enable/disable, and view recent logs (journalctl -u); list Docker containers with restart and logs (later). Each action shows exit code and output, and can be cancelled. Offer a one-click Reboot server with a strong confirmation.
• Monitor strip (optional): remote CPU, memory, disk and uptime via periodic lightweight commands (later).
C. Reliability: the app must never get stuck
• Nothing blocks the UI thread. Every network, disk and listing operation runs on a background thread with a timeout (connect, auth, channel open, each SFTP call) and a visible, cancellable progress indicator. No operation may leave the app unresponsive.
• Recovery controls, always one click away (Window menu, tray menu, status bar): Reconnect, Restart SFTP channel, Restart terminal channel, Reset session (tear down and rebuild the SSH connection while keeping windows, tabs, paths and queue), Cancel all operations, and Restart application (relaunches and restores profile, windows, tabs, folders and the transfer queue).
• Watchdog: detect a stalled UI thread or a hung channel and offer "Restart this window / Reset session" instead of freezing. Detect half-open connections with keepalives and surface them within seconds.
• Auto-reconnect with exponential backoff and jitter, a retry limit, and a manual Retry. Handle sleep and wake, VPN switches, Wi-Fi changes and server reboots. After reconnect, restore the terminal (new shell, same folder when possible), reopen SFTP at the same paths and resume queued transfers.
• Crash safety: global uncaught-exception handler, friendly error dialog with "Copy details" and "Restart", and automatic state recovery on next launch (open windows, tabs, queue, unsaved edit-in-place files).
• Bounded resources: ring buffers for logs and scrollback, virtualized lists, no unbounded caches, clean shutdown that closes channels and deletes temp files, no leaked threads.
• Single-instance lock: a second launch focuses the running app. Support command-line options such as --profile <name> and an optional ssh://user@host:port/path link.
D. Security and authentication
• Host key verification with a known_hosts store, fingerprint display on first connect (SHA-256), loud warning on mismatch, and a Host key manager screen (view, remove, import).
• Key types: Ed25519, ECDSA, RSA; OpenSSH, PEM and PuTTY PPK formats; encrypted keys with passphrase prompt and optional per-session caching; Client key manager to generate, import, export and copy the public key to a server ("install key on server", like ssh-copy-id).
• SSH agent support (OpenSSH agent, Pageant, ssh-agent) and optional agent forwarding; keyboard-interactive and 2FA/TOTP prompts shown in a clean dialog.
• Jump host / ProxyJump (bastion) and proxy support (HTTP CONNECT, SOCKS5).
• Secure defaults: modern ciphers, MACs and key exchange only; weak algorithms off unless the user opts in per profile; algorithm settings visible per connection.
• Secrets: OS keychain or master-password vault, memory cleared after use, auto-lock after idle, clipboard cleared after copying a password, secrets redacted from logs, encrypted profile export.
• Optional enterprise features (later): audit log of connections and file actions, read-only profile mode, restricted-settings policy file.
E. Product polish and usability
• Profiles: folders or groups, tags, favorites, drag-to-reorder, search, duplicate, color tag, last-used sorting, Quick connect bar (user@host:port), recent connections, import from ~/.ssh/config, PuTTY and WinSCP.
• Command palette (Ctrl+K) to jump to any action, profile, bookmark or setting.
• Window management: Window menu listing all open windows, maximize, minimize, resize, full screen, always-on-top option, remember size and position per profile and per monitor (fall back safely if a monitor is gone).
• Status bar everywhere: connection state dot, host, latency (ms), cipher, bytes in and out, active transfers count.
• Notifications and toasts for finished transfers, saved edits, errors, with an undo toast for rename, move and (recycle-bin) delete where possible.
• Context menus on every list, tab and path box; tooltips on every icon button; consistent keyboard shortcuts with a cheat sheet (F2 rename, F5 refresh, Del delete, Ctrl+L path, Ctrl+K palette, Ctrl+Shift+C/V terminal copy/paste).
• Error messages in plain language with a likely cause, a suggested fix and a "Details" expander. Good empty states and first-run onboarding.
• Accessibility and display: full keyboard navigation, screen-reader labels, HiDPI scaling, light, dark and high-contrast themes, font scaling.
• Internationalization-ready: all strings in resource bundles; correct handling of non-Latin text and right-to-left filenames.
• Settings: import and export, portable mode (config stored beside the app), reset to defaults, and a "Copy diagnostics" button (versions, OS, settings without secrets) for support.
• Logs: in-app log viewer with filter, copy and export; configurable log level; rotating log files.
• Updates: check for updates (signed releases), release notes, optional auto-update.
F. Engineering quality
• Unit tests for the profile vault, path history, transfer queue, overwrite-policy logic, permission (octal/rwx) conversion and the edit watcher. Integration tests against a Dockerized OpenSSH server (Testcontainers) covering connect, shell, SFTP list, upload, download, resume, rename, chmod, delete and reconnect after the server restarts. UI smoke tests (TestFX) for the main flows.
• Fault-injection tests: kill the connection mid-transfer, add latency, drop packets, fill the disk.
• Performance targets: cold start under 1 second to the main window; listing 10,000 files in under 2 seconds; smooth scrolling; idle CPU near zero; memory budget stated and measured.
• CI build for Windows, macOS and Linux; signed installers; dependency and license audit; no telemetry unless the user opts in.
Definition of done for this section
• Every overwrite, delete and permission change asks for confirmation with clear details, and the user can configure the defaults.
• Rename, new folder, delete, chmod and copy-path work from context menus, keyboard shortcuts and toolbars, on both panes.
• Entering a folder never hides the path; the path can always be edited and copied.
• Pulling the network cable, sleeping the laptop or rebooting the server never leaves the app stuck: the user sees status and can reconnect, reset the session or restart the app in one click.
• The agent has delivered the gap analysis and marked each item Done, Later or Rejected with a reason.
ACCEPTANCE CHECKLIST
[ ] App shows the profile picker in under 1 second.
[ ] The main window matches the Bitvise Login screen (sidebar buttons, tabs, connection log). After login, New terminal console and New SFTP window each open a separate, resizable window sharing one connection. The SFTP window matches the Bitvise SFTP screenshot: dual panes, filter boxes, path combos, action bars, status lines.
[ ] Auto-SFTP option works.
[ ] Switching profile closes the old session's windows and connection.
[ ] Terminal supports copy/paste, resize, scrollback, and colors correctly (test with vim, htop, less).
[ ] Drag and drop uploads from the OS into the remote pane; folders work.
[ ] Recent folders and bookmarks persist per profile; panes reopen where I left off.
[ ] Editing a remote file and saving uploads it back automatically, with conflict protection.
[ ] Tray icon, status indicator, and auto-reconnect work after a network drop.
[ ] Secrets are encrypted or in the OS keychain; host keys are verified.
[ ] Installers build for my OS with jpackage.
OUTPUT
Deliver the full source, build files, a README (build, run, package instructions, architecture overview, shortcuts), and a short list of any decisions or trade-offs you made. Ask me only if something is truly blocking; otherwise make a reasonable choice and note it. /Users/xuser/Library/Java/JavaVirtualMachines/liberica-full-27.0.1.1