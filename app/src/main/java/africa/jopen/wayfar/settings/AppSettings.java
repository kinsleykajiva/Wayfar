package africa.jopen.wayfar.settings;

import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.Json;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Global application settings. */
public class AppSettings {
    public ThemeMode theme = ThemeMode.SYSTEM;
    public boolean closeToTray = true;
    public boolean enableTray = true;
    public boolean startMinimized = false;
    public boolean notifications = true;
    public boolean confirmExit = true;
    public boolean reduceMotion = false;
    public String editorCommand = "";
    public String tempDir = "";
    public String logLevel = "INFO";
    public String lastProfileId = "";
    public boolean useKeychain = true;
    public boolean checkUpdates = false;
    public Map<String, String> windowBounds = new LinkedHashMap<>();
    public WindowBoundsData mainWindowBounds;

    private static final Path SETTINGS_FILE = AppPaths.defaultSettingsFile();

    public static AppSettings load() {
        AppSettings s = Json.read(SETTINGS_FILE, AppSettings.class, null);
        if (s == null) {
            return new AppSettings();
        }
        if (s.theme == null) {
            s.theme = ThemeMode.SYSTEM;
        }
        if (s.windowBounds == null) {
            s.windowBounds = new LinkedHashMap<>();
        }
        return s;
    }

    public void save() {
        try {
            Json.write(SETTINGS_FILE, this);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save settings", e);
        }
    }

    public static final class Store {
        private final Path file;

        public Store() {
            this(AppPaths.defaultPaths().settingsFile());
        }

        public Store(Path file) {
            this.file = file;
        }

        public AppSettings load() {
            AppSettings s = Json.read(file, AppSettings.class, null);
            if (s == null) {
                return new AppSettings();
            }
            if (s.theme == null) {
                s.theme = ThemeMode.SYSTEM;
            }
            if (s.windowBounds == null) {
                s.windowBounds = new LinkedHashMap<>();
            }
            return s;
        }

        public void save(AppSettings settings) throws IOException {
            Json.write(file, settings);
        }
    }
}
