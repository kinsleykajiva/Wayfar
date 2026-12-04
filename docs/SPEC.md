# Product spec

The original product prompt is recorded in [`docs/ORIGINAL_PROMPT.md`](ORIGINAL_PROMPT.md).
The milestone order and acceptance criteria there remain the product requirements; this file
tracks the implementation sequence below. Feature status is recorded in `GAP_ANALYSIS.md` and
must reflect the repository rather than the target specification.

## Milestones

- **M1** Project skeleton, theme, icons, main window (profile switcher, Login tab, sidebar, log pane), secure profile storage.
- **M2** Connection, host key check, session management, auto-open options, profile switching.
- **M3** SSH terminal: copy/paste, resize, scrollback, colors, tabs.
- **M4** SFTP dual pane, drag and drop, transfer queue, overwrite/delete/rename/chmod/new folder, copy path.
- **M5** Path memory, recents, bookmarks, folder-pair workspaces.
- **M6** Edit remote file in place with auto-upload and conflict check.
- **M7** Tray, connection health, auto-reconnect, Reset session, Restart app, crash recovery, notifications.
- **M8** Server actions panel, polish, startup optimization, packaging, and gap analysis closed.

Work one milestone at a time. A milestone is complete only when its acceptance checks are
implemented, tested, documented, and the app can be launched successfully.
