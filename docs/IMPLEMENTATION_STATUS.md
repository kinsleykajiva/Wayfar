# Wayfar Implementation Status

## Project Overview
Wayfar is a modern JavaFX-based SSH and SFTP client, modeled after Bitvise SSH Client, with a focus on speed, usability, and professional features.

## Current Status: Milestone 1 (M1) - Foundation Complete

### ✅ Completed Components

#### Core Infrastructure
- **WayfarApp**: Main application entry point
- **WayfarRuntime**: Application runtime that manages services and lifecycle
- **AppPaths**: Platform-specific paths for config, data, and cache
- **Json**: JSON serialization with atomic writes
- **Fx**: JavaFX thread helper utilities

#### Profile Management
- **Profile**: Data model for connection profiles with all settings
- **ProfileStore**: Persistence layer for profiles with atomic saves
- **AuthMethod**: Enum for authentication methods (PASSWORD, PUBLIC_KEY, KEYBOARD_INTERACTIVE, AGENT)
- **ProxyConfig**: Proxy settings (HTTP CONNECT, SOCKS5)
- **TerminalPrefs**: Terminal customization settings
- **SftpPrefs**: SFTP preferences
- **SecretService**: Secure storage using OS keychain or encrypted vault
- **KeychainSecretStore**: macOS Keychain / Windows Credential Manager integration
- **EncryptedVault**: AES-256-GCM encrypted vault with PBKDF2 key derivation

#### Session Management
- **SessionManager**: Manages single SSH connection per profile with multiplexed channels
- **ConnectionLog**: Observable, bounded connection log
- **KnownHostsStore**: Host key verification storage
- **HostKeyPrompter**: Interactive host key verification
- **SessionState**: Connection state machine (DISCONNECTED, CONNECTING, AUTHENTICATING, CONNECTED, RECONNECTING, OFFLINE, ERROR)
- **ProxyTunnel**: HTTP CONNECT and SOCKS5 proxy support
- **OpenSshAgentFactory**: SSH agent integration

#### UI Components
- **LoginWindow**: Main profile/login window matching Bitvise layout with:
  - Profile picker and switcher
  - Profile header with name and color
  - Sidebar with large icon buttons (Save, Save As, New Terminal, New SFTP)
  - Tab pane (Login, Options, Terminal, SFTP, Notes, About)
  - Server and Authentication groups in Login tab
  - Connection log at bottom
  - Login/Logout button
- **ThemeManager**: AtlantaFX Primer Light/Dark theme management
- **Icons**: Material Design 2 icon constants and button helpers
- **Dialogs**: Consistent alert/confirm/input dialogs with error details
- **FxPrompts**: Host key and authentication prompts
- **Toasts**: Non-blocking toast notifications
- **TrayManager**: System tray icon

#### Settings
- **AppSettings**: Global application settings
- **WindowBounds**: Window position/size persistence
- **ThemeMode**: Light/Dark/System theme selection

#### Utilities
- **Permissions**: SFTP permission parsing (rwx ↔ octal)
- **ConflictPolicy**: File overwrite policy (ASK, OVERWRITE, SKIP, RENAME, RESUME, OVERWRITE_IF_NEWER)
- **TransferMode**: BINARY or TEXT

### 🚧 In Progress

#### Login Window UI
- ✅ Structure and layout complete
- ✅ Profile switcher
- ✅ Login/logout flow
- ✅ Connection log display
- ⏳ Private key file picker
- ⏳ Proxy dialog integration
- ⏳ Host/Client key manager dialogs
- ⏳ Full Options/Terminal/SFTP tab implementations

### ❌ Not Started

#### M2: Connection & Session
- Profile switching with confirm dialog when connected
- Auto-open terminal/SFTP after login
- Session recovery after network loss
- Reconnect with exponential backoff

#### M3: SSH Terminal Window
- Terminal window class
- JediTerm integration
- PTY shell with resize
- Copy/paste (Ctrl+Shift+C/V)
- Scrollback and search
- Multiple tabs per session
- Color schemes

#### M4: SFTP Dual-Pane Window
- SftpWindow class matching Bitvise layout
- Dual panes (Local + Remote)
- File/folder listing with TableView
- Navigation (back, forward, up, refresh, home)
- Path combo box with history
- Filter box
- Drag and drop (OS → remote, pane → pane)
- Upload/Download with queue
- Transfer progress, pause, resume, cancel
- Overwrite policy prompts
- New folder, rename, delete, chmod dialogs
- Properties panel
- Copy path functionality

#### M5: Path Memory
- PathMemory persistence per profile
- Recent folders history
- Bookmarks (local and remote)
- Folder-pair workspaces
- Restore last visited folders

#### M6: Edit-in-Place
- File watcher for temp files
- Auto-upload on save
- Conflict detection (remote mtime changed)
- External editor launch
- Built-in simple text editor fallback
- Temp file cleanup

#### M7: Reliability & Health
- Connection health monitor with keepalive
- Auto-reconnect logic
- Network availability listener
- Reset session / Restart SFTP channel
- Crash recovery (save state, restore on restart)
- Desktop notifications
- Transfer resume after reconnect

#### M8: Polish & Packaging
- Startup optimization (AppCDS, lazy loading)
- Server actions panel
- Command snippets
- Performance measurement (cold start < 1s)
- Memory profiling
- jlink custom runtime
- jpackage installers (DMG, MSI, DEB)
- Gap analysis document

## Build Instructions

### Prerequisites
- JDK 27+ (Liberica Full JDK recommended)
- Maven 3.9+

### Build
```bash
export JAVA_HOME=/Users/xuser/Library/Java/JavaVirtualMachines/liberica-full-27.0.1.1
./mvnw clean package -DskipTests
```

### Run
```bash
./mvnw javafx:run
```

## Architecture Decisions

1. **Modular Java (JPMS)**: Full module-info.java for strong encapsulation
2. **Apache MINA SSHD**: Shaded into a single automatic module to work around split-package issues
3. **AtlantaFX**: Modern theme framework over JavaFX
4. **Virtual Threads**: Used for all background I/O operations
5. **Single SSH Connection**: One ClientSession per profile, shared by all windows via multiplexed channels
6. **Secure by Default**: OS keychain preferred, AES-256-GCM vault fallback, never plaintext secrets
7. **Never Block UI**: All network, disk, and crypto ops run off FX thread with timeouts

## Next Steps

1. **Build the project** to verify compilation (sshd-bundle must be packaged first)
2. **Run the app** to verify LoginWindow displays correctly
3. **Implement Terminal Window** (M3)
4. **Implement SFTP Window** (M4)
5. **Add Path Memory** (M5)
6. **Add Edit-in-Place** (M6)
7. **Add Reliability Features** (M7)
8. **Polish and Package** (M8)

## Known Issues

1. The sshd-bundle must be packaged before the app module can compile (automatic module dependency)
2. Some dialogs (Proxy, Host Key Manager, Client Key Manager) are stubbed out
3. Terminal and SFTP prefs tabs in LoginWindow are placeholders

## Testing Strategy

- Unit tests for: ProfileStore, PathMemory, SecretService, Permissions, transfer queue logic
- Integration tests: Testcontainers with OpenSSH server for connect, auth, SFTP ops, reconnect
- UI smoke tests: TestFX for main flows
- Manual testing on macOS, Windows, Linux

---

**Current milestone**: M1 foundation complete, ready to build and verify.
