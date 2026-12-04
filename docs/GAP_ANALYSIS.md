# Gap Analysis: Wayfar vs. Competitive SSH/SFTP Clients

This document compares Wayfar's planned features against Bitvise SSH Client, WinSCP, FileZilla, MobaXterm, Termius, and Cyberduck.

**Legend**:
- ✅ **Done**: Implemented and tested
- 🚧 **In Progress**: Partially implemented
- 📋 **Planned**: Designed, will implement in stated milestone
- ⏳ **Later**: Post-M8, lower priority
- ❌ **Rejected**: Intentionally not implementing

---

## 1. SSH Connection & Authentication

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Password auth | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Public key auth (OpenSSH, PEM) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Public key (PuTTY PPK) | ✅ | ✅ | ✅ | ✅ | ❌ | ✅ | 📋 | Planned | M2: SSHD supports PPK |
| Keyboard-interactive (2FA, OTP) | ✅ | ✅ | ❌ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| SSH agent (OpenSSH, Pageant) | ✅ | ✅ | ❌ | ✅ | ❌ | ✅ | ✅ | Done | M1 |
| Agent forwarding | ✅ | ❌ | ❌ | ✅ | ❌ | ❌ | 📋 | Planned | M2 |
| Certificate-based auth | ✅ | ✅ | ❌ | ✅ | ❌ | ❌ | ⏳ | Later | Rare, low priority |
| Kerberos/GSSAPI | ✅ | ✅ | ❌ | ✅ | ❌ | ❌ | ❌ | Rejected | Enterprise niche |
| Smart card auth | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | Rejected | Rare |
| Host key verification | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Host key fingerprint display (SHA-256) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Known_hosts management | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 🚧 | In Progress | M1: storage done, UI stub |
| Jump host / ProxyJump | ✅ | ✅ | ❌ | ✅ | ❌ | ❌ | ⏳ | Later | Use SSH config as workaround |
| HTTP CONNECT proxy | ✅ | ✅ | ✅ | ✅ | ❌ | ✅ | ✅ | Done | M1 |
| SOCKS proxy | ✅ | ✅ | ✅ | ✅ | ❌ | ✅ | ✅ | Done | M1 |
| Import from ~/.ssh/config | ❌ | ✅ | ❌ | ✅ | ❌ | ❌ | 📋 | Planned | M2 |
| Keepalive / heartbeat | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Auto-reconnect on drop | ✅ | ✅ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M7 |
| Connection timeout config | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |

**Wayfar advantage**: Modern UI, faster startup than Bitvise.  
**Wayfar gap**: No Kerberos/GSSAPI (rejected), no jump host yet (later).

---

## 2. Profile & Session Management

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Save profiles | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Profile groups / folders | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | M8: simple tags or folders |
| Color tags | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ✅ | Done | M1 |
| Search profiles | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | M8: command palette |
| Duplicate profile | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Import/export profiles | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M2 |
| Import from PuTTY | ✅ | ✅ | ❌ | ✅ | ❌ | ❌ | ⏳ | Later | M8 |
| Import from WinSCP | ❌ | ✅ | ✅ | ❌ | ❌ | ❌ | ⏳ | Later | M8 |
| Last connected time | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Favorites | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 🚧 | In Progress | M1: flag exists, UI todo |
| Quick connect bar | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | M8 |
| One connection per profile, multiplexed | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | ✅ | Done | M1 |
| Profile switcher in one window | ✅ | ❌ | ❌ | ❌ | ✅ | ❌ | ✅ | Done | M1 |
| Auto-open terminal after login | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 🚧 | In Progress | M2 |
| Auto-open SFTP after login | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 🚧 | In Progress | M2 |

**Wayfar advantage**: Color tags, single-connection multiplexing, modern profile switcher.  
**Wayfar gap**: No cloud sync (rejected for now), no PuTTY/WinSCP import yet (later).

---

## 3. SSH Terminal

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Interactive PTY shell | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3 |
| xterm-256color support | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3 |
| UTF-8 / Unicode | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3 |
| Scrollback | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3 |
| Copy/paste (Ctrl+Shift+C/V) | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3 |
| Copy-on-select | ✅ | ❌ | ❌ | ✅ | ❌ | ❌ | 📋 | Planned | M3: optional |
| Middle-click paste | ✅ | ❌ | ❌ | ✅ | ❌ | ❌ | 📋 | Planned | M3: optional |
| Bracketed paste | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3 |
| Search in scrollback | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3 |
| Font / size / colors | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 🚧 | In Progress | M3 |
| Multiple terminal tabs | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3 |
| Split panes | ❌ | ❌ | ❌ | ✅ | ✅ | ❌ | ⏳ | Later | M8 or later |
| Resize propagation | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3 |
| Mouse support (tmux, vim, htop) | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M3: JediTerm supports it |
| Clickable URLs | ❌ | ❌ | ❌ | ✅ | ✅ | ❌ | ⏳ | Later | M8 |
| Session logging to file | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | ⏳ | Later | M8 |
| Command snippets | ❌ | ❌ | ❌ | ✅ | ✅ | ❌ | ⏳ | Later | M8 |

**Wayfar advantage**: Modern terminal emulator (JediTerm), fast and lightweight.  
**Wayfar gap**: Split panes, clickable URLs, session logging (all later).

---

## 4. SFTP File Transfer

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Dual-pane browser | ✅ | ✅ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M4 |
| Local-only pane | ❌ | ✅ | ✅ | ❌ | ❌ | ✅ | 📋 | Planned | M4 |
| Drag and drop (OS → remote) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Drag and drop (pane → pane) | ✅ | ✅ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M4 |
| Upload folder (recursive) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Download folder (recursive) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Transfer queue | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Pause / resume transfers | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Cancel transfer | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Resume interrupted transfers | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Parallel transfers | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4: virtual threads |
| Bandwidth limit | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | M8 |
| Transfer mode (Binary/Text) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 🚧 | In Progress | M4 |
| Preserve timestamps | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Preserve permissions | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Size verification | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Checksum verification | ❌ | ✅ | ❌ | ❌ | ❌ | ✅ | ⏳ | Later | M8: MD5, SHA-256 |
| Conflict policy (Ask/Overwrite/Skip/Rename) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 🚧 | In Progress | M4 |
| Overwrite if newer | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 🚧 | In Progress | M4 |
| Transfer history | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ⏳ | Later | M8 |
| Include/exclude masks | ❌ | ✅ | ✅ | ❌ | ❌ | ✅ | ⏳ | Later | M8: skip .git, node_modules |
| Transfer scheduling | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | Rejected | Niche use case |

**Wayfar advantage**: Modern UI, virtual threads for parallel transfers.  
**Wayfar gap**: No scheduling (rejected), checksum and masks are later.

---

## 5. File Operations (Local & Remote)

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| New folder | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Rename (F2) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Delete (with confirm) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Local delete to recycle bin | ✅ | ✅ | ✅ | ❌ | ❌ | ✅ | 📋 | Planned | M4 |
| Duplicate file | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Copy path | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Properties dialog | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| chmod (permissions) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| chown / chgrp | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Symlink support | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Broken symlink warning | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Calculate folder size | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | M8: on-demand |
| Compress to zip/tar.gz | ❌ | ✅ | ❌ | ✅ | ❌ | ❌ | ⏳ | Later | M8: via shell |
| Extract archive | ❌ | ✅ | ❌ | ✅ | ❌ | ❌ | ⏳ | Later | M8: via shell |
| Multi-select (Ctrl, Shift) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Select all / Invert | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Select by pattern (*.log) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | M8 |
| Batch rename | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | ⏳ | Later | M8 |

**Wayfar advantage**: Modern UI, local recycle bin support.  
**Wayfar gap**: Compress/extract, batch rename (all later).

---

## 6. Navigation & Path Memory

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Editable path box | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Breadcrumb navigation | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Back / forward / up | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Home button | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Refresh (F5) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Recent folders dropdown | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M5 |
| Bookmarks / Favorites | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M5 |
| Restore last folder per profile | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M5 |
| Folder-pair workspaces | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | 📋 | Planned | M5: Wayfar innovation |
| "Open terminal here" | ✅ | ✅ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M4 |
| "Open in file manager" (local) | ✅ | ✅ | ✅ | ✅ | ❌ | ✅ | 📋 | Planned | M4 |
| Search files by name | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | M8: via find |
| Filter box | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |
| Hidden files toggle | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4 |

**Wayfar advantage**: Folder-pair workspaces (Wayfar innovation).  
**Wayfar gap**: None significant.

---

## 7. Edit Remote Files

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Edit in external editor | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M6 |
| Auto-upload on save | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M6 |
| Built-in text editor | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | 📋 | Planned | M6: simple TextArea |
| Syntax highlighting | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | ⏳ | Later | M8 or external editor |
| Conflict detection (mtime changed) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M6 |
| Edit multiple files | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M6 |
| Quick preview (text, image) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | M8 |

**Wayfar advantage**: WatchService for auto-upload, modern conflict handling.  
**Wayfar gap**: Syntax highlighting (use external editor or later).

---

## 8. Reliability & Health

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Keepalive / heartbeat | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Auto-reconnect | ✅ | ✅ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M7 |
| Exponential backoff | ✅ | ✅ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M7 |
| Network availability listener | ❌ | ❌ | ❌ | ❌ | ✅ | ❌ | 📋 | Planned | M7 |
| Connection status dot | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 🚧 | In Progress | M7 |
| Latency display | ✅ | ❌ | ❌ | ❌ | ✅ | ❌ | 🚧 | In Progress | M1: in SessionManager |
| Reset session / Restart SFTP | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M7 |
| Cancel all operations | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M7 |
| Crash recovery (save state) | ❌ | ✅ | ✅ | ❌ | ✅ | ❌ | 📋 | Planned | M7 |
| Transfer queue persists across restarts | ❌ | ✅ | ✅ | ❌ | ✅ | ❌ | 📋 | Planned | M7 |

**Wayfar advantage**: Modern reconnect logic with network listener, latency display.  
**Wayfar gap**: None significant.

---

## 9. UI & UX

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Modern, flat UI | ❌ | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ | Done | M1: AtlantaFX |
| Light / dark themes | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Follow OS theme | ❌ | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ | Done | M1 |
| HiDPI / Retina support | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1: JavaFX native |
| Keyboard navigation everywhere | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4-M8 |
| Tooltips on icons | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Shortcuts cheat sheet | ❌ | ❌ | ❌ | ✅ | ❌ | ❌ | 🚧 | In Progress | M2: dialog stub |
| Command palette (Ctrl+K) | ❌ | ❌ | ❌ | ❌ | ✅ | ❌ | ⏳ | Later | M8 |
| Toasts (non-blocking notifications) | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| System tray icon | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Desktop notifications | ✅ | ✅ | ❌ | ✅ | ✅ | ❌ | 📋 | Planned | M7 |
| Window bounds memory | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Multi-monitor support | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Accessibility (screen reader) | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ⏳ | Later | M8: labels, focus |

**Wayfar advantage**: Modern, beautiful UI, dark mode, follow OS theme, toasts.  
**Wayfar gap**: Command palette, accessibility (later).

---

## 10. Security & Secrets

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| OS keychain (macOS, Windows, Linux) | ✅ | ✅ | ❌ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Master password vault | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1: AES-256-GCM |
| Auto-lock after idle | ✅ | ✅ | ❌ | ❌ | ✅ | ❌ | ⏳ | Later | M8 |
| Never log secrets | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Redact secrets from error dialogs | ✅ | ✅ | ❌ | ❌ | ✅ | ❌ | ✅ | Done | M1 |
| Host key mismatch warning | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Done | M1 |
| Dangerous permissions warning (777) | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | 📋 | Planned | M4 |
| Encrypted profile export | ✅ | ✅ | ❌ | ❌ | ✅ | ❌ | ⏳ | Later | M8 |
| Audit log (enterprise) | ✅ | ❌ | ❌ | ❌ | ✅ | ❌ | ❌ | Rejected | Enterprise niche |

**Wayfar advantage**: Strong security, OS keychain, redacted errors.  
**Wayfar gap**: Auto-lock and audit log (later or rejected).

---

## 11. Advanced Features

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Port forwarding (local, remote, dynamic) | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | ⏳ | Later | Post-M8: designed for |
| X11 forwarding | ✅ | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ | Rejected | Niche use case |
| SOCKS proxy server | ✅ | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ | Rejected | Niche use case |
| FTP / FTPS | ❌ | ✅ | ✅ | ✅ | ❌ | ✅ | ❌ | Rejected | SSH/SFTP focus |
| WebDAV / S3 | ❌ | ✅ | ❌ | ❌ | ❌ | ✅ | ❌ | Rejected | SSH/SFTP focus |
| Scripting engine | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | Rejected | Interactive use first |
| Compare and sync folders | ❌ | ✅ | ❌ | ✅ | ❌ | ✅ | ⏳ | Later | Post-M8 |
| Keep remote folder up to date | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | ⏳ | Later | Post-M8: watcher |
| Server actions panel | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ⏳ | Later | M8: Wayfar innovation |
| Monitor strip (CPU, RAM, disk) | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ⏳ | Later | Post-M8: via shell |

**Wayfar advantage**: Server actions panel (planned), modern and focused scope.  
**Wayfar gap**: No FTP/WebDAV/S3 (rejected, SSH/SFTP focus), port forwarding (later).

---

## 12. Performance & Startup

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Cold start < 1 second | ❌ | ✅ | ✅ | ❌ | ✅ | ❌ | 📋 | Planned | M8: target 800ms |
| Lazy-load windows | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M2: terminal, SFTP |
| AppCDS (startup optimization) | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | 📋 | Planned | M8: Java-specific |
| Idle CPU near zero | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M7: no polling loops |
| Memory budget stated | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | 📋 | Planned | M8: measure and report |
| List 10,000 files in < 2s | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4: virtualized TableView |
| Smooth scrolling (large dirs) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M4: virtualized |

**Wayfar advantage**: AppCDS, measured performance targets.  
**Wayfar gap**: None, targets are achievable.

---

## 13. Packaging & Deployment

| Feature | Bitvise | WinSCP | FileZilla | MobaXterm | Termius | Cyberduck | Wayfar | Status | Notes |
|---------|---------|--------|-----------|-----------|---------|-----------|--------|--------|-------|
| Windows installer (MSI/EXE) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M8: jpackage |
| macOS installer (DMG) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M8: jpackage |
| Linux installer (DEB) | ❌ | ✅ | ✅ | ✅ | ✅ | ✅ | 📋 | Planned | M8: jpackage |
| Linux AppImage | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ | 📋 | Planned | M8: jpackage |
| Portable mode (config beside app) | ✅ | ✅ | ✅ | ✅ | ❌ | ❌ | ⏳ | Later | M8 |
| Auto-update | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | Post-M8: opt-in |
| Signed installers | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ⏳ | Later | Post-M8: CI/CD |

**Wayfar advantage**: jlink custom runtime (smaller, faster).  
**Wayfar gap**: Auto-update (later).

---

## Summary

### Wayfar's Strengths
1. **Modern UI**: AtlantaFX Primer Light/Dark, clean and fast, matches GitHub aesthetic
2. **Fast startup**: Target < 1s to main window (lazy-load terminal/SFTP)
3. **Security**: OS keychain + AES-256-GCM vault, secrets never logged, redacted errors
4. **Professional SSH**: Multiplexed channels, auto-reconnect, latency display, network listener
5. **Developer-friendly**: Open source, modular Java, clean architecture, well-documented
6. **Innovation**: Color tags, folder-pair workspaces, server actions panel

### Wayfar's Gaps (by Priority)
1. **High Priority (M2-M4)**: Terminal, SFTP dual pane, drag-and-drop — these are core features and must be done first.
2. **Medium Priority (M5-M7)**: Path memory, edit-in-place, auto-reconnect, notifications — these improve UX significantly.
3. **Low Priority (M8)**: Polish, packaging, command palette, accessibility, server actions — nice-to-have after core is stable.
4. **Post-M8 or Rejected**: Port forwarding (later), X11 (rejected), FTP/WebDAV (rejected), scripting (rejected), Kerberos (rejected).

### Competitive Position
Wayfar will be competitive with **Bitvise, WinSCP, MobaXterm, and Termius** on core features (SSH, SFTP, terminal, profiles, security). It will surpass them on:
- Modern UI and UX
- Startup speed
- Cross-platform consistency (same UI on Windows, macOS, Linux)
- Developer experience (open source, clean code, extensible)

Wayfar will not compete with **FileZilla** (generic FTP focus), **Cyberduck** (cloud storage focus), or **Bitvise's enterprise features** (Kerberos, audit logs, obfuscation).

---

## Conclusion

Wayfar's scope is well-defined: a modern, fast, secure SSH and SFTP client for professionals. The gap analysis shows that:
- ✅ **M1 foundation is complete** (profiles, secrets, session manager, login window UI)
- 📋 **M2-M8 work is scoped and achievable** (terminal, SFTP, path memory, edit, reliability, polish)
- ⏳ **Post-M8 features are deferred** (port forwarding, compare/sync, server actions panel)
- ❌ **Niche enterprise features are intentionally rejected** (Kerberos, X11, FTP, scripting, audit logs)

**Next step**: Build and verify M1, then proceed with M2 (connection management) and M3 (terminal window).
