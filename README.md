# Wayfar

**Modern SSH and SFTP client for desktop**

A fast, lightweight, cross-platform SSH and SFTP client built with JavaFX, inspired by Bitvise SSH Client. Wayfar combines professional-grade SSH features with a clean, modern UI.

## Features

### Implemented foundation (not yet release-complete)
- Profile persistence and secret-store implementations
- SSH connection, host-key verification, and HTTP CONNECT/SOCKS proxy support
- Actionable login errors for rejected credentials, host keys, network failures, and key-file problems, with expandable diagnostics
- AtlantaFX Primer, Nord, Cupertino and Dracula light/dark theme variations, Ikonli icons, system tray integration, and connection log
- Settings, profile import from `~/.ssh/config`, and path-memory data model
- Interactive JediTermFX terminal windows backed by multiplexed SSH shell channels, profile font/scrollback/behavior preferences, copy/paste, and font sizing
- Dual-pane local/remote SFTP browser with navigation, hidden files, queued/cancellable recursive transfers, per-file size verification, remote mkdir/rename/delete, and overwrite/delete prompts. The SFTP browser is reused per profile and transfers run in a strict first-in, first-out queue.
- Terminal, SFTP and FTP windows are independent windows that can be switched from the main window's **Windows** menu or with `Cmd/Ctrl+\``; the main window is never blocked by an open session window.
- Named `.wayfar` profile files encrypted with AES-GCM; the encryption key is protected by the OS keychain or the encrypted credential vault. SFTP local/remote path history is saved separately per profile.
- Multiple file selection and recursive, confirmed remote deletion; recent local and remote directories are available from path-history dropdowns.
- Pane-specific right-click menus, a clear active-pane focus treatment, local and remote rename/delete/create actions, and confirmed remote POSIX permission editing.
- Remote **Edit…** downloads a private Wayfar temp working copy, opens the configured editor or OS-associated app, watches for saves, and offers verified upload-back with a remote-change conflict check. **Open with…** lets you specify another editor command.
- Local and remote rows use bundled, platform-independent icons for common folders, images, audio, video, archives, packages, databases, code, configuration, and document types across SFTP and FTP. Disconnect discards active remote-edit caches.
- The SFTP remote pane can open a fresh SSH terminal at its current folder from either the toolbar button or the right-click menu.
- Drag-and-drop copies local items locally, queues uploads from local files (including external drops), and queues downloads by dropping remote selections into the local pane. Dropping another folder while a transfer is running appends it to the queue; it never cancels the running transfer.
- The close-window button hides Wayfar to its system tray while keeping sessions alive. Tray click/**Open Wayfar** restores the main window; **Exit Wayfar** closes all windows and sessions.
- Saved profiles show their connection type (**SSH + SFTP** or **FTP only**) in the profile picker and login screen. FTP-only profiles never fall back to SSH.
- FTP-only profiles connect directly to an FTP server and open a dual-pane file window with file upload/download buttons and drag-and-drop. Standard FTP warns that credentials and files are unencrypted; folder transfers are not supported in this first FTP iteration.

### Remaining milestones
- Terminal: selectable terminal color schemes and end-to-end UI tests
- SFTP: richer per-file conflict choices, metadata preservation, symbolic-link transfer, and end-to-end UI tests
- FTP folder transfers, FTPS, and richer FTP conflict/transfer queue support
- Edit remote files in place with save monitoring and conflict-aware upload
- Path memory, bookmarks, and folder-pair workspaces
- Auto-reconnect with exponential backoff
- Server actions panel for one-click commands

## Requirements

- **Java**: JDK 27 or newer; the project targets Java 27
- **Maven**: 3.9+ (wrapper included)
- **OS**: macOS, Windows, or Linux

## Build

### 1. Set JAVA_HOME

```bash
export JAVA_HOME=/Users/xuser/Library/Java/JavaVirtualMachines/liberica-full-27.0.1.1
export PATH="$JAVA_HOME/bin:$PATH"
java -version
./mvnw -version
```

### 2. Build the project

```bash
./mvnw clean verify
```

The active Maven build has one module, `app`; Apache MINA SSHD dependencies are declared
directly in that module. Keep the wrapper and JDK on the same supported Java version.

### 3. Run the application

```bash
./mvnw -pl app javafx:run
```

## Project Structure

```
wayfar/
├── app/                          # Main application module
│   ├── src/main/java/
│   │   ├── module-info.java
│   │   └── africa/jopen/wayfar/
│   │       ├── WayfarApp.java           # Entry point
│   │       ├── WayfarRuntime.java       # App lifecycle
│   │       ├── profile/                 # Profile & secrets
│   │       ├── session/                 # SSH session management
│   │       ├── ui/                      # JavaFX UI
│   │       ├── settings/                # App settings
│   │       ├── tray/                    # System tray
│   │       └── ...
│   └── src/main/resources/
│       └── africa/jopen/wayfar/ui/
│           ├── wayfar.css               # Custom styles
│           └── app-icon.png            # Shared app-window and system-tray icon
├── docs/
│   ├── SPEC.md                   # Product specification
│   ├── ORIGINAL_PROMPT.md        # Full original requirements
│   └── GAP_ANALYSIS.md           # Current implementation status
├── .agents/                      # AI agent rules
│   └── rules/
│       ├── architecture.md
│       ├── ui.md
│       ├── ssh-sftp.md
│       ├── security.md
│       └── reliability.md
├── pom.xml                       # Parent POM
└── README.md
```

## Architecture

Wayfar follows a clean, layered architecture:

- **UI Layer**: JavaFX controllers and views
- **Session Layer**: SSH connection management, multiplexed channels
- **Profile Layer**: Profile storage, secrets vault
- **Settings Layer**: App configuration
- **Utilities**: JSON, FX threading, paths

### Key Design Principles

1. **Never block the UI thread**: All network, disk, and crypto operations run on background threads (virtual threads)
2. **One SSH connection per profile**: All windows (terminal, SFTP) share a single multiplexed SSH session
3. **Secure by default**: Credentials stored in OS keychain (macOS Keychain, Windows Credential Manager) or AES-256-GCM encrypted vault
4. **Fail-safe**: Atomic config saves, bounded logs, reconnect logic, crash recovery
5. **Fast startup**: Target < 1 second to main window (lazy-load terminal and SFTP)

## Keyboard Shortcuts

| Action | Shortcut |
|--------|----------|
| Save profile | `Cmd+S` / `Ctrl+S` |
| New terminal | `Cmd+T` / `Ctrl+T` |
| New SFTP window | `Cmd+Shift+F` / `Ctrl+Shift+F` |
| Switch between main, terminal and file windows | `Cmd+\`` / `Ctrl+\`` or the **Windows** menu |
| Settings | `Cmd+,` / `Ctrl+,` |
| Terminal window: open another / close current | `Cmd+T` / `Ctrl+T`; `Cmd+W` / `Ctrl+W` |
| Terminal: copy selection / paste clipboard | `Cmd+C` / `Ctrl+C` copies only when text is selected; `Cmd+V` / `Ctrl+V` pastes (multi-line warning enabled by default) |
| Terminal: decrease / increase font | `A−` / `A+` toolbar buttons |
| SFTP: open selected folder / rename / delete | Double-click; use the Rename/Delete actions |
| SFTP: select multiple items / resume transfer | `Ctrl`/`Cmd`-click or `Shift`-click; use Resume Upload/Download |

## Configuration

### Application Data Locations

- **macOS**: `~/Library/Application Support/Wayfar/`
- **Windows**: `%APPDATA%\Wayfar\`
- **Linux**: `~/.local/share/wayfar/`

### Files

- `config/profiles.json` - Saved profiles (no secrets)
- `config/settings.json` - App settings
- `config/known_hosts.json` - SSH host keys
- `config/vault.json` - Encrypted secrets vault (if not using OS keychain)
- `cache/edit/` - Temporary files for edit-in-place

## Development

### IDE Setup

Import as a Maven project. Make sure your IDE uses JDK 27 and recognizes the module-info.java.

### Build and test verification

```bash
./mvnw verify
```

### Code Style

- Follow existing code style (4 spaces, no tabs)
- Keep classes focused and single-purpose
- Document public APIs with Javadoc
- Prefer composition over inheritance
- Use Java records for immutable data classes

### Adding Dependencies

Avoid adding dependencies without justification. Prefer JDK built-ins and existing libraries. Document *why* a new dependency is needed in `docs/DECISIONS.md`.

## Packaging

### Create self-contained installers

Installers must be built on their target OS and architecture with JDK 27 and the native
`jpackage` tools available. The generated installer includes a reduced runtime image; end users
do not need a separate JDK/JRE installed. macOS package signing/notarization and Windows code
signing require maintainer certificates and are not performed by these local scripts.

```bash
# macOS
./scripts/package.sh dmg

# Linux
./scripts/package.sh deb       # or rpm

# Windows PowerShell
./scripts/package.ps1 exe      # or msi
```

The installer is written to `dist/`. Build each CPU architecture on a matching runner (Apple
Silicon vs Intel, Windows x64 vs ARM64, Linux x64 vs ARM64); cross-building native JavaFX packages
is not supported by these scripts.

The SSH/SFTP transfer implementation streams files with a fixed-size buffer instead of loading a
whole remote file into memory. Directory listings still require metadata for the current directory;
very large single directories can therefore use additional memory while displayed.


## Milestones

- **M1**: Project skeleton, theme, profile manager, secure storage (incomplete; see gap analysis)
- **M2**: Connection, host key check, session launcher, profile switching (incomplete; see gap analysis)
- **M3**: SSH terminal with copy/paste and resize
- **M4**: SFTP dual pane, drag and drop, transfer queue
- **M5**: Path memory, bookmarks, workspaces
- **M6**: Edit-in-place with auto-upload
- **M7**: Tray, health monitor, auto-reconnect, notifications
- **M8**: Polish, startup optimization, packaging

## Contributing

1. Read `docs/SPEC.md` and `.agents/rules/*.md`
2. Check `docs/GAP_ANALYSIS.md` for current progress
3. Work in milestone order
4. Run the app after each change
5. Write tests for new features
6. Update documentation

## License

TBD

## Credits

- **AtlantaFX** - Modern JavaFX theme
- **Apache MINA SSHD** - SSH/SFTP protocol library
- **Ikonli** - Material Design icons
- **JediTermFX** - Terminal emulator
- **FXTrayIcon** - System tray integration

---

Built with ❤️ using Java and JavaFX.
