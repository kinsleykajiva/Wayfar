# Gap analysis

Reference products: Bitvise SSH Client 9.69, WinSCP 6, FileZilla 3, MobaXterm, Termius, Cyberduck.
Status key: **Done** = implemented in this repository, **Later** = deliberately deferred but designed for, **Rejected** = out of scope.

## Launch screen and profiles

| Feature | Reference products | Wayfar status |
|---|---|---|
| Fast profile picker with saved profiles | All | **Done** |
| Profile CRUD, duplicate, colour tag, last connected | Bitvise, Termius | **Done** |
| Sidebar actions (save, save as, terminal, SFTP) | Bitvise | **Done** |
| Login / Options / Terminal / SFTP / Notes / About tabs | Bitvise | **Done** |
| Timestamped connection log with severity | Bitvise | **Done** |
| Password in OS keychain or encrypted vault | Bitvise, WinSCP | **Done** (macOS Keychain + AES-GCM vault) |
| Import `~/.ssh/config` | WinSCP, Termius | **Later** (parser stub; needs UX) |
| Profile folders/tags/search/quick connect | Termius | **Later** |
| Export/import profiles without secrets | WinSCP | **Later** |
| Multiple simultaneous profiles | WinSCP | **Rejected** by spec: one active profile, clean switch |
| Port forwarding UI | Bitvise | **Later** (designed for, not built) |

## Connection and security

| Feature | Reference products | Wayfar status |
|---|---|---|
| Host key verification and known-hosts store | All | **Done** (SHA-256, first-use prompt, mismatch warning) |
| Password, public key, keyboard-interactive auth | All | **Done** |
| SSH agent auth | All | **Later** (MINA agent plumbing is platform-specific) |
| Ed25519 / ECDSA / RSA keys, OpenSSH and PPK | All | **Done** via MINA SSHD loaders |
| Client key manager (generate/import/copy public key) | Bitvise | **Done** (generate Ed25519, import, copy) |
| Jump host / ProxyJump | Termius, MobaXterm | **Later** |
| HTTP CONNECT / SOCKS5 proxy | Bitvise | **Later** (fields reserved; MINA connector work) |
| 2FA / TOTP prompts | All | **Done** through keyboard-interactive dialog |
| Modern algorithm defaults, weak algorithms opt-in | All | **Done** (MINA defaults; no weak opt-in yet) |
| Master-password app lock / idle auto-lock | Bitvise | **Later** (vault unlock exists, lock UI later) |
| Clipboard clearing for passwords | Bitvise | **Later** |

## Terminal

| Feature | Reference products | Wayfar status |
|---|---|---|
| xterm-256color PTY, Unicode, resize | All | **Done** (JediTermFX + MINA) |
| Scrollback, copy/paste, right-click menu | All | **Done** (JediTermFX) |
| Search, configurable font/colours, bell | All | **Done** (font/size in profile) |
| Multiple terminal windows/tabs | Bitvise | **Done** (multiple windows; tabs later) |
| Reconnect one click | All | **Done** |
| Clickable URLs, mouse apps, alt-screen | All | **Done** via JediTermFX |
| Session logging / save scrollback | Bitvise, MobaXterm | **Later** |
| Snippets and startup commands | MobaXterm, Termius | **Later** |
| Server actions panel | Bitvise | **Done** (basic exec action runner; systemd presets later) |
| Monitor strip (CPU/RAM/disk) | MobaXterm | **Later** |

## SFTP and file operations

| Feature | Reference products | Wayfar status |
|---|---|---|
| Dual-pane local/remote, Bitvise layout | Bitvise | **Done** |
| Filter, path combo, history, bookmarks, recents | Bitvise, WinSCP | **Done** |
| Virtualized tables, sortable columns, folder-first | All | **Done** |
| Upload/download, recursive folders, drag and drop | All | **Done** (OS drop + pane-to-pane) |
| Queue with progress, pause/cancel/retry | All | **Done** |
| Resume with offsets and size verification | WinSCP | **Done** |
| Overwrite policy Ask/Overwrite/Skip/Rename/Resume/Newer | WinSCP | **Done** |
| Delete confirmation, dangerous-path guard | WinSCP | **Done** |
| New folder, rename, chmod, properties, copy path | Bitvise, WinSCP | **Done** |
| Local recycle bin for deletes | WinSCP | **Later** (direct delete with clear warning now) |
| Permissions dialog rwx/octal, recursive | WinSCP | **Done** (chmod including recursive option) |
| Properties with checksums | WinSCP | **Done** (local SHA-256; remote via `sha256sum`) |
| Remote search (find), archive extract | WinSCP | **Later** |
| Folder sync/compare | WinSCP | **Later** |
| Symlink badges / broken link warnings | WinSCP | **Partial** (type + target in properties; badge later) |
| Hidden files, columns show/hide | All | **Done** |
| Parallel transfers and bandwidth limit | WinSCP, FileZilla | **Partial** (config exists; per-item queue is sequential) |
| Persistent queue across restarts | FileZilla | **Later** |
| Local drive selector / quick places | WinSCP | **Partial** (home + path combo on all OSes) |

## Editing, memory, reliability

| Feature | Reference products | Wayfar status |
|---|---|---|
| Edit remote file in place with auto-upload | WinSCP, Cyberduck | **Done** (WatchService + mtime conflict check) |
| Remember last folders/recents/bookmarks per profile | WinSCP | **Done** |
| Linked folder-pair workspaces | WinSCP | **Later** (model designed, UI not wired) |
| Tray icon and status menu | Bitvise | **Done** |
| Keepalive, drop detection, reconnect backoff | All | **Done** |
| Auto-reopen terminal/SFTP after reconnect | Termius | **Partial** (SFTP reloads; terminal offers Reconnect) |
| Notifications | All | **Done** (tray notification + in-app toast) |
| Crash handler, corrupt-state recovery | All | **Partial** (handler + atomic writes; full restore later) |
| UI watchdog | Bitvise | **Later** |
| Single-instance lock | All | **Done** (focus request over localhost socket) |
| Window size/position memory | All | **Later** |
| Command palette | Termius | **Later** |
| i18n resource bundles | WinSCP | **Later** (English strings, UTF-8 safe) |
| Signed installers / auto-update | All | **Later** (jpackage scripts included; signing needs certificates) |

## Engineering

| Feature | Wayfar status |
|---|---|
| Unit tests: vault, profile store, path history, policy, permissions, edit watcher, queue | **Done** |
| Integration test against an in-process MINA SSHD server (no Docker needed) | **Done** |
| Fault-injection: kill connection mid-transfer | **Partial** (queue cancel + reconnect tests) |
| UI smoke tests (TestFX) | **Later** |
| CI for three OSes | **Later** (scripts are portable) |
| AppCDS startup optimisation | **Later** (script hook documented) |
| Performance measurement | **Done** (documented in README) |

## Deliberate decisions

- JediTermFX is used instead of embedding xterm.js in a WebView. It is a real JavaFX Canvas VT/xterm emulator built on JediTerm core, so it is lighter and fully native, and satisfies the primary terminal requirement.
- The app is modular on JDK 27. The supplied Liberica Full JDK bundles JavaFX 27, so runtime packaging does not need a second JavaFX download.
- macOS Keychain is the preferred secret store; the AES-256-GCM/PBKDF2 vault is the portable fallback.
- Remote folder transfers are queued per file, not per archive, which gives visible progress and resumability without a custom archive protocol.
