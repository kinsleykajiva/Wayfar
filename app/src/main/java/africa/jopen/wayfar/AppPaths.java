package africa.jopen.wayfar;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Well-known application data locations. Instance methods work on a chosen base dir;
 *  static helpers delegate to the process-wide default instance. */
public final class AppPaths {
    private static final AppPaths INSTANCE = forDataDir(resolveDefaultDataDir());

    private final Path dataDir;
    private final Path configDir;
    private final Path cacheDir;

    private AppPaths(Path dataDir, Path configDir, Path cacheDir) {
        this.dataDir = dataDir;
        this.configDir = configDir;
        this.cacheDir = cacheDir;
    }

    // ── Static factory ────────────────────────────────────────────────────────

    public static AppPaths defaultPaths() {
        return INSTANCE;
    }

    public static AppPaths forDataDir(Path dataDir) {
        return new AppPaths(dataDir, dataDir.resolve("config"), dataDir.resolve("cache"));
    }

    // ── Static convenience shortcuts to the default instance ─────────────────

    public static Path defaultProfilesDir() {
        return INSTANCE.configDir.resolve("profiles");
    }

    public static Path defaultSettingsFile() {
        return INSTANCE.configDir.resolve("settings.json");
    }

    public static Path defaultKnownHostsFile() {
        return INSTANCE.configDir.resolve("known_hosts.json");
    }

    public static Path defaultVaultFile() {
        return INSTANCE.configDir.resolve("vault.json");
    }

    public static Path defaultPathMemoryDir() {
        return INSTANCE.configDir.resolve("paths");
    }

    public static Path defaultTempDir() {
        return INSTANCE.cacheDir.resolve("edit");
    }

    // ── Instance methods ──────────────────────────────────────────────────────

    public Path dataDir()   { return dataDir; }
    public Path configDir() { return configDir; }
    public Path cacheDir()  { return cacheDir; }

    public Path profilesFile()   { return configDir.resolve("profiles.json"); }
    public Path settingsFile()   { return configDir.resolve("settings.json"); }
    public Path knownHostsFile() { return configDir.resolve("known_hosts.json"); }
    public Path vaultFile()      { return configDir.resolve("vault.json"); }
    public Path pathMemoryDir()  { return configDir.resolve("paths"); }
    public Path windowsFile()    { return configDir.resolve("windows.json"); }
    public Path logsDir()        { return dataDir.resolve("logs"); }
    public Path tempDir()        { return cacheDir.resolve("edit"); }
    public Path keysDir()        { return configDir.resolve("keys"); }
    public Path profileFilesDir(){ return dataDir.resolve("profiles"); }
    public Path instanceFile()   { return dataDir.resolve("instance.lock"); }

    public void ensureDirectories() throws IOException {
        Files.createDirectories(configDir);
        Files.createDirectories(cacheDir);
        Files.createDirectories(pathMemoryDir());
        Files.createDirectories(logsDir());
        Files.createDirectories(tempDir());
        Files.createDirectories(keysDir());
        Files.createDirectories(profileFilesDir());
    }

    public String describe() {
        return dataDir.toString();
    }

    // ── OS-specific data dir ──────────────────────────────────────────────────

    private static Path resolveDefaultDataDir() {
        String os   = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String home = System.getProperty("user.home");
        if (os.contains("mac")) {
            return Path.of(home, "Library", "Application Support", "Wayfar");
        }
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            return Path.of(appData == null || appData.isBlank() ? home : appData, "Wayfar");
        }
        String xdg = System.getenv("XDG_DATA_HOME");
        return Path.of(xdg == null || xdg.isBlank()
                ? Path.of(home, ".local", "share").toString()
                : xdg, "wayfar");
    }
}
