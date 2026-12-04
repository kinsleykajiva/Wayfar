# Reliability rules

- The UI thread must never block. Timeouts on connect, auth and every remote call.
- Recovery is always one click away: Reconnect, Reset session, Restart app.
- Keepalive detects half-open connections; reconnect uses exponential backoff with jitter.
- Logs and scrollback are bounded ring buffers.
- State files are written atomically. A corrupt file is moved aside, never silently lost.
- Shut down executors, channels, watchers and temp files cleanly.
