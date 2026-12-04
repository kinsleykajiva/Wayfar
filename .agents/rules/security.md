# Security rules

- Profile JSON never contains passwords or proxy secrets.
- Preferred store: OS keychain. Fallback: AES-256-GCM with PBKDF2-HMAC-SHA256 (310k iterations,
  random 16-byte salt, 12-byte IV per record).
- Master password and decrypted secrets stay in memory only; never write them to logs.
- Redact `password`, `passphrase`, `secret` and key blobs from error text before display.
- Host key mismatch is a loud, explicit warning with Abort as the default action.
- File permission changes that grant world-write are warned about.
