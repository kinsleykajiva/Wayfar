package africa.jopen.wayfar.session;

import africa.jopen.wayfar.Fx;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Bounded, thread-safe connection log. */
public final class ConnectionLog {
    private static final int MAX_ENTRIES = 2000;
    private final ObservableList<LogEntry> entries = FXCollections.observableArrayList();

    public ObservableList<LogEntry> entries() {
        return entries;
    }

    public void info(String message) {
        add(LogEntry.Level.INFO, message);
    }

    public void success(String message) {
        add(LogEntry.Level.SUCCESS, message);
    }

    public void warn(String message) {
        add(LogEntry.Level.WARN, message);
    }

    public void error(String message) {
        add(LogEntry.Level.ERROR, message);
    }

    public void add(LogEntry.Level level, String message) {
        LogEntry entry = new LogEntry(Instant.now(), level, redact(message));
        Fx.run(() -> {
            entries.add(entry);
            while (entries.size() > MAX_ENTRIES) {
                entries.removeFirst();
            }
        });
    }

    public void clear() {
        Fx.run(entries::clear);
    }

    public String asText() {
        List<String> lines = new ArrayList<>();
        for (LogEntry e : entries) {
            lines.add(e.time() + "  " + e.level() + "  " + e.message());
        }
        return String.join(System.lineSeparator(), lines);
    }

    public static String redact(String text) {
        if (text == null) {
            return "";
        }
        return text.replaceAll("(?i)(password|passphrase|secret)\\s*[=:]\\s*\\S+", "$1=***");
    }
}
