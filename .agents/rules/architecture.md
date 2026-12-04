# Architecture rules

- Packages: `ui`, `session`, `sftp`, `terminal`, `profile`, `paths`, `edit`, `tray`, `settings`.
- One `SessionManager` per active profile owns the single `ClientSession`. Windows ask it for shell
  channels and SFTP clients. Never create a second SSH connection for a new window.
- Controllers build UI and delegate to services. Services never touch JavaFX nodes.
- Network, disk and key loading run off the FX thread. Use `Fx.run` for UI updates.
- All long operations have a timeout, a cancel path and a friendly error with a Details expander.
- Lazy-load terminal and SFTP windows; the login window starts first.
