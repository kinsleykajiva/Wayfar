# Wayfar Quick Start Guide

## For Developers Building the Project

### 1. Prerequisites Check

```bash
# Verify Java version (need JDK 27+)
export JAVA_HOME=/path/to/your/jdk-27
$JAVA_HOME/bin/java --version
# Should show: openjdk version "27.x.x" or similar

# Verify Maven (wrapper included, but check)
./mvnw --version
```

### 2. Build the Project

The project has two modules:
- `sshd-bundle`: Shades Apache MINA SSHD into a single JAR (automatic module)
- `app`: The Wayfar application

Build both:

```bash
./mvnw clean package -DskipTests
```

This will:
1. Compile `sshd-bundle` and shade SSHD dependencies
2. Compile `app` module (depends on sshd-bundle)
3. Create `app/target/wayfar-1.0.0-SNAPSHOT.jar`

**Expected build time**: 30-60 seconds (first time downloads dependencies)

### 3. Run the Application

```bash
./mvnw javafx:run
```

Or, to run only the app module:

```bash
./mvnw -pl app javafx:run
```

**Expected startup time**: 2-3 seconds (cold start), target is < 1s after M8 optimization.

### 4. What You Should See

1. **Login Window** opens with:
   - Profile picker at top
   - Sidebar with 4 large buttons: Save profile, Save profile as, New terminal, New SFTP
   - Tabs: Login, Options, Terminal, SFTP, Notes, About
   - Connection log at bottom
   - Login and Exit buttons

2. **Login tab** shows:
   - Server group: Host, Port
   - Authentication group: Username, Initial method, Password, checkboxes
   - Links: Proxy settings, Host key manager, Client key manager, Help

3. **Currently working**:
   - Profile management (create, save, duplicate, switch)
   - Login/logout flow
   - Connection log display
   - Theme switching (light/dark)
   - System tray icon

4. **Not yet working** (in development):
   - Actual SSH connection (SessionManager is implemented but not fully wired)
   - Terminal window (M3)
   - SFTP window (M4)

### 5. First-Time Setup

On first launch, Wayfar creates:
- **macOS**: `~/Library/Application Support/Wayfar/`
- **Windows**: `%APPDATA%\Wayfar\`
- **Linux**: `~/.local/share/wayfar/`

Inside:
```
Wayfar/
├── config/
│   ├── profiles.json       # Your profiles (no secrets)
│   ├── settings.json       # App settings
│   ├── known_hosts.json    # SSH host keys
│   └── vault.json          # Encrypted secrets (if not using OS keychain)
├── cache/
│   └── edit/               # Temp files for edit-in-place
└── logs/                   # Application logs
```

### 6. Create Your First Profile

1. Click the profile picker dropdown → select "Default"
2. Fill in:
   - **Host**: `example.com` (or your server)
   - **Port**: `22`
   - **Username**: `youruser`
   - **Initial method**: Password
   - **Password**: (your password)
   - Optionally: check "Store encrypted password in profile"
3. Click **Save profile** (left sidebar)
4. Click **Login**

**Expected behavior** (once M2 is complete):
- Connection log shows: "Connecting to youruser@example.com:22..."
- If host key is new: Prompt to verify fingerprint
- If auth succeeds: "Authentication completed"
- Sidebar buttons (New terminal, New SFTP) become enabled

**Current behavior** (M1):
- Login button may not fully connect yet (SessionManager is wired but UI integration is partial)

### 7. Troubleshooting

#### "module not found: org.apache.sshd.all"
**Problem**: The sshd-bundle was not packaged.  
**Solution**: Build the whole project: `./mvnw clean package -DskipTests`

#### "Could not find or load main class"
**Problem**: JAVA_HOME not set or wrong version.  
**Solution**:
```bash
export JAVA_HOME=/path/to/jdk-27
./mvnw clean compile
./mvnw javafx:run
```

#### "Application window doesn't open"
**Problem**: JavaFX native libraries not found.  
**Solution**: Use a JDK with JavaFX bundled (like Liberica Full JDK or Azul Zulu FX) or add OpenJFX dependencies.

#### "Theme looks wrong"
**Problem**: CSS not loaded.  
**Solution**: Check `app/src/main/resources/africa/jopen/wayfar/ui/wayfar.css` exists. Rebuild: `./mvnw clean package`

### 8. Next Steps for Developers

#### Implement M2: Connection Management
- Wire up auto-open terminal/SFTP after login
- Profile switching with confirm dialog
- SessionManager state bindings to UI

#### Implement M3: Terminal Window
- Create `TerminalWindow.java`
- Integrate JediTermFX
- Wire to SessionManager.openShell()
- Copy/paste, resize, scrollback

#### Implement M4: SFTP Window
- Create `SftpWindow.java`
- Dual-pane layout (Local + Remote)
- TableView with file listings
- Drag-and-drop, transfer queue
- File operations: new folder, rename, delete, chmod

See `docs/IMPLEMENTATION_STATUS.md` for full checklist.

---

## For End Users (Post-M8, with installers)

### Installation

#### macOS
1. Download `Wayfar-1.0.0.dmg`
2. Open the DMG
3. Drag Wayfar to Applications
4. Launch Wayfar from Applications or Spotlight

**First run**: macOS may warn "Wayfar is from an unidentified developer." Right-click → Open to bypass.

#### Windows
1. Download `Wayfar-1.0.0.msi` or `Wayfar-1.0.0.exe`
2. Run the installer
3. Follow the wizard
4. Launch Wayfar from Start Menu

**First run**: Windows Defender SmartScreen may warn. Click "More info" → "Run anyway."

#### Linux (Debian/Ubuntu)
```bash
sudo dpkg -i wayfar_1.0.0_amd64.deb
wayfar
```

#### Linux (AppImage)
```bash
chmod +x Wayfar-1.0.0-x86_64.AppImage
./Wayfar-1.0.0-x86_64.AppImage
```

### Quick Tour

1. **Create a profile**: Fill in host, port, username, password. Click "Save profile."
2. **Connect**: Click "Login." Verify host key on first connect.
3. **Open terminal**: Click "New terminal console" in the sidebar.
4. **Open SFTP**: Click "New SFTP window."
5. **Transfer files**: Drag files from your OS into the remote pane, or use Upload/Download buttons.

### Tips

- **F2**: Rename
- **Delete**: Delete with confirm
- **Ctrl+L**: Focus path box
- **Ctrl+Shift+C/V**: Terminal copy/paste
- **Ctrl+K**: Command palette (search profiles, actions)

### Getting Help

- **Docs**: `docs/` folder in the repository
- **Issues**: Report bugs on GitHub (link TBD)
- **Community**: Discord/Slack/Forum (link TBD)

---

## Common Questions

### Q: Where are my credentials stored?
**A**: Wayfar uses your OS keychain (macOS Keychain, Windows Credential Manager, Linux libsecret) if available. Otherwise, an AES-256-GCM encrypted vault with a master password. Secrets are never stored in plaintext.

### Q: Can I import profiles from PuTTY / WinSCP?
**A**: Not yet. Planned for M8. For now, manually re-create profiles or import from `~/.ssh/config`.

### Q: Does Wayfar support FTP or cloud storage (S3, Google Drive)?
**A**: No. Wayfar is focused on SSH and SFTP. Use FileZilla or Cyberduck for FTP/cloud.

### Q: Can I use Wayfar to manage Docker containers or Kubernetes?
**A**: Wayfar is an SSH client, not a container manager. You can SSH into Docker hosts or Kubernetes nodes, but use `kubectl` or `docker` CLI for orchestration.

### Q: Is Wayfar free and open source?
**A**: Yes. MIT or Apache 2.0 license (TBD). Source code is on GitHub.

### Q: Does Wayfar collect telemetry?
**A**: No, unless you opt in. All telemetry is optional and clearly documented.

---

Happy SSH-ing! 🚀
