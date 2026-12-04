# Gap Analysis: Wayfar and SSH/SFTP Clients

This is an implementation audit against the original brief in `ORIGINAL_PROMPT.md`, with Bitvise,
WinSCP, FileZilla, MobaXterm, Termius, and Cyberduck as workflow references. The repository contains
an M1/M2 foundation. Maven `verify` passes on the configured JDK 27; there are no automated test
sources yet. For that reason, no user-facing feature is marked Done until implementation and tests
are complete. **Later** includes code that is present but incomplete or unverified.

## Status by product area

| Area | Competitor baseline | Wayfar status | Remaining work |
|---|---|---|---|
| Profiles and login window | Bitvise profile/login tabs; Termius profile library | Later | Finish profile CRUD, favorites, tab settings, log and error flows; add tests |
| SSH authentication and sessions | Broad auth in Bitvise/MobaXterm; reusable sessions in Termius | Later | Verify supported auth methods, multiplexed channels, timeout and reconnect behavior |
| Host keys and secrets | Host-key prompts and protected credential stores | Later | Verify OS keychain availability/fallback, mismatch handling, management UI, and redaction |
| Proxy and SSH config import | Proxy support in major clients; SSH config import in WinSCP/MobaXterm | Later | Exercise proxy types and importer; add user-facing errors and tests |
| SSH terminal | Bitvise, MobaXterm, and Termius provide interactive terminals | Later | JediTermFX window, shared-session PTY, interactive input/output, and resize channel are implemented; add settings integration, tab management, UI tests, and real-server validation |
| Dual-pane SFTP | Bitvise/WinSCP/MobaXterm provide dual-pane file workflows | Later | Local/remote listings, navigation, hidden files, selection, and background I/O are implemented; add keyboard-rich navigation and UI tests |
| Transfers and file operations | WinSCP/FileZilla provide queues and robust file operations | Later | Single-file upload/download and confirmed overwrite/delete plus remote mkdir/rename are implemented; queue/cancel/resume, recursive directories, transfer verification, and UI tests remain |
| Path memory and workspaces | Competitors provide recents/bookmarks; WinSCP has synchronized browsing | Later | Persist recents/bookmarks and folder-pair workspaces per profile |
| Remote file editing | Bitvise/WinSCP support external editing and change checks | Later | Implement watcher, upload, conflict handling, and cleanup |
| Recovery and tray | Bitvise/MobaXterm/Termius provide status and recovery actions | Later | Verify tray lifecycle; add reconnect, reset, cancellation, and crash recovery |
| Server actions | MobaXterm offers remote tools; SSH clients expose shell access | Later | Add configurable, confirmed commands and cancellable output |
| Packaging and performance | All mature clients ship native installers | Later | Implement jlink/jpackage, measure startup, and validate supported operating systems |
| Kerberos/GSSAPI, RDP, obfuscation | Available in selected competitors | Rejected | Explicitly excluded in the original prompt |
| Port forwarding UI | Supported by Bitvise and other advanced clients | Later | Design for it, but keep outside the initial release as requested |
| Cloud profile sync and SQLite | Product-specific | Rejected | Local JSON storage is sufficient; no cloud sync requested |

## Completion rule

Move a row to **Done** only after implementation, automated tests, successful build, and updated
documentation. Move a feature to **Rejected** only when the product brief explicitly excludes it
or a decision is recorded in `DECISIONS.md`.
