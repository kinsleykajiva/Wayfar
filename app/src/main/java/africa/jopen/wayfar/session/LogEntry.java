package africa.jopen.wayfar.session;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** One line in the connection log. */
public record LogEntry(Instant time, Level level, String message) {
    public enum Level {
        INFO, SUCCESS, WARN, ERROR
    }

    public LocalDateTime timestamp() {
        return LocalDateTime.ofInstant(time, ZoneId.systemDefault());
    }
}
