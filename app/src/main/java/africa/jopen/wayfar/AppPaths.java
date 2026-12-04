package africa.jopen.wayfar;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Well-known application data locations. */
public final class AppPaths {
    private static final AppPaths INSTANCE = forDataDir(defaultDataDir());

    private final Path dataDir;
    private final Path configDir;
    private final Path cacheDir;

    private AppPaths(Path dataDir, Path configDir, Path cacheDir) {
        this.dataDir = dataDir;
        this.configDir = configDir;
        this.cacheDir = cacheDir;
    }

    public static AppPaths defaultPaths() {
        return INSTANCE;
    }

    public static AppPaths forDataDir(Path dataDir) {
        Path config = dataDir.resolve("config");
        Path cache = dataDir.resolve("cache");
        return new AppPaths(dataDir, config, cache);
    }

    // Convenience static accessors for the default instance
    public static Path profilesDir() {
        return INSTANCE.configDir().resolve("profiles");
    }

    public static Path settingsFile() {
        return INSTANCE.settingsFile();
    }

    public static Path knownHostsFile() {
        return INSTANCE.knownHostsFile();
    }

    public static Path vaultFile() {
        return INSTANCE.vaultFile();
    }

    public static Path pathMemoryDir() {
        return INSTANCE.pathMemoryDir();
    }

    public static Path tempDir() {
        return INSTANCE.tempDir();
    }

    private static Path defaultDataDir() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String home = System.getProperty("user.home");
        if (os.contains("mac")) {
            return Path.of(home, "Library", "Application Support", "Wayfar");
        }
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            return Path.of(appData == null || appData.isBlank() ? home : appData, "Wayfar");
        }
        String xdg = System.getenv("XDG_DATA_HOME");
        return Path.of(xdg == null || xdg.isBlank() ? Path.of(home, ".local", "share").toString() : xdg, "wayfar");
    }

    public Path dataDir() {
        return dataDir;
    }

    public Path configDir() {
        return configDir;
    }

    public Path cacheDir() {
        return cacheDir;
    }

    public Path profilesFile() {
        return configDir.resolve("profiles.json");
    }

    public Path settingsFile() {
        return configDir.resolve("settings.json");
    }

    public Path knownHostsFile() {
        return configDir.resolve("known_hosts.json");
    }

    public Path vaultFile() {
        return configDir.resolve("vault.json");
    }

    public Path pathMemoryDir() {
        return configDir.resolve("paths");
    }

    public Path windowsFile() {
        return configDir.resolve("windows.json");
    }

    public Path logsDir() {
        return dataDir.resolve("logs");
    }

    public Path tempDir() {
        return cacheDir.resolve("edit");
    }

    public Path keysDir() {
        return configDir.resolve("keys");
    }

    public Path instanceFile() {
        return dataDir.resolve("instance.lock");
    }

    public void ensureDirectories() throws IOException {
        Files.createDirectories(configDir);
        Files.createDirectories(cacheDir);
        Files.createDirectories(pathMemoryDir());
        Files.createDirectories(logsDir());
        Files.createDirectories(tempDir());
        Files.createDirectories(keysDir());
    }

    public String describe() {
        return dataDir.toString();
    }
}
