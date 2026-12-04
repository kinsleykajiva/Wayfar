# SSH and SFTP rules

- Apache MINA SSHD only. No external ssh/sftp processes.
- Always set connect, auth and channel-open timeouts.
- Verify host keys with the app known-hosts store; never auto-accept a mismatch.
- A profile may open many channels on one `ClientSession`.
- PTY: `xterm-256color`, UTF-8, columns/rows propagated on resize.
- SFTP calls may run in parallel across files but each channel handle is not shared concurrently.
- Every destructive operation asks first: overwrite, delete, chmod, rename-replace.
- After upload/download, verify the resulting size. Resume uses explicit offsets.
- Never log passwords, passphrases or private key material.
