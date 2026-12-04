package africa.jopen.wayfar.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Parses OpenSSH ~/.ssh/config Host blocks into Wayfar profiles. */
public final class SshConfigImporter {
    private SshConfigImporter() {
    }

    public static List<Profile> parseDefault() throws IOException {
        Path config = Path.of(System.getProperty("user.home"), ".ssh", "config");
        if (!Files.exists(config)) {
            return List.of();
        }
        return parse(Files.readAllLines(config));
    }

    public static List<Profile> parse(List<String> lines) {
        List<Profile> result = new ArrayList<>();
        Profile current = null;
        String defaultUser = System.getProperty("user.name", "user");

        for (String raw : lines) {
            String line = stripComments(raw).trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] tokens = line.split("\\s+", 2);
            if (tokens.length < 2) {
                continue;
            }
            String key = tokens[0].toLowerCase(Locale.ROOT);
            String val = unquote(tokens[1].trim());

            if ("host".equals(key)) {
                if (current != null && !isWildcard(current.name)) {
                    finalizeProfile(current, defaultUser);
                    result.add(current);
                }
                String firstPattern = val.split("\\s+")[0];
                if (isWildcard(firstPattern)) {
                    current = null;
                } else {
                    current = Profile.createDefault(firstPattern);
                    current.host = firstPattern;
                    current.username = defaultUser;
                }
                continue;
            }
            if (current == null) {
                continue;
            }
            switch (key) {
                case "hostname" -> current.host = val;
                case "user" -> current.username = val;
                case "port" -> {
                    try {
                        int p = Integer.parseInt(val);
                        if (p > 0 && p <= 65535) {
                            current.port = p;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
                case "identityfile" -> {
                    String expanded = expandHome(val);
                    current.privateKeyPath = expanded;
                    current.authMethod = AuthMethod.PUBLIC_KEY;
                }
                case "proxyjump" -> current.jumpHost = val;
                case "serveraliveinterval" -> {
                    try {
                        current.keepaliveSeconds = Math.max(0, Integer.parseInt(val));
                    } catch (NumberFormatException ignored) {
                    }
                }
                default -> {
                    // Other OpenSSH directives ignored cleanly.
                }
            }
        }
        if (current != null && !isWildcard(current.name)) {
            finalizeProfile(current, defaultUser);
            result.add(current);
        }
        return result;
    }

    private static void finalizeProfile(Profile p, String defaultUser) {
        if (p.host == null || p.host.isBlank()) {
            p.host = p.name;
        }
        if (p.username == null || p.username.isBlank()) {
            p.username = defaultUser;
        }
    }

    private static boolean isWildcard(String s) {
        return s == null || s.isBlank() || s.contains("*") || s.contains("?") || s.startsWith("!");
    }

    private static String stripComments(String line) {
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == '#' && !inQuotes) {
                return line.substring(0, i);
            }
        }
        return line;
    }

    private static String unquote(String s) {
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    private static String expandHome(String path) {
        if (path.startsWith("~/") || path.equals("~")) {
            return System.getProperty("user.home") + path.substring(1);
        }
        return path;
    }
}
