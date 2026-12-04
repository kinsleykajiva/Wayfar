package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.settings.AppSettings;
import africa.jopen.wayfar.settings.ThemeMode;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import atlantafx.base.theme.NordDark;
import atlantafx.base.theme.NordLight;
import atlantafx.base.theme.CupertinoDark;
import atlantafx.base.theme.CupertinoLight;
import atlantafx.base.theme.Dracula;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.net.URL;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Applies AtlantaFX light/dark themes and the Wayfar stylesheet. */
public final class ThemeManager {
    private static volatile Image appIcon;
    
    private final AppSettings settings;

    public ThemeManager(AppSettings settings) {
        this.settings = settings;
    }

    public void apply() {
        apply(settings);
    }

    public static void styleScene(Scene scene) {
        if (scene == null) {
            return;
        }
        URL css = ThemeManager.class.getResource("/africa/jopen/wayfar/ui/wayfar.css");
        if (css != null) {
            String url = css.toExternalForm();
            if (!scene.getStylesheets().contains(url)) {
                scene.getStylesheets().add(url);
            }
        }
    }

    public static void applyIcon(Stage stage) {
        if (stage == null) {
            return;
        }
        Image icon = appIcon();
        if (icon != null && stage.getIcons().isEmpty()) {
            stage.getIcons().add(icon);
        }
    }

    public static Image appIcon() {
        if (appIcon == null) {
            URL url = ThemeManager.class.getResource("/africa/jopen/wayfar/ui/app-icon.png");
            if (url != null) {
                appIcon = new Image(url.toExternalForm());
            }
        }
        return appIcon;
    }

    public static void apply(AppSettings settings) {
        ThemeMode mode = settings.theme == null ? ThemeMode.SYSTEM : settings.theme;
        Application.setUserAgentStylesheet(switch (mode) {
            case SYSTEM -> (isOsDark() ? new PrimerDark() : new PrimerLight()).getUserAgentStylesheet();
            case LIGHT -> new PrimerLight().getUserAgentStylesheet();
            case DARK -> new PrimerDark().getUserAgentStylesheet();
            case NORD_LIGHT -> new NordLight().getUserAgentStylesheet();
            case NORD_DARK -> new NordDark().getUserAgentStylesheet();
            case CUPERTINO_LIGHT -> new CupertinoLight().getUserAgentStylesheet();
            case CUPERTINO_DARK -> new CupertinoDark().getUserAgentStylesheet();
            case DRACULA -> new Dracula().getUserAgentStylesheet();
        });
    }

    public static void applyDark(boolean dark) {
        Application.setUserAgentStylesheet(dark
                ? new PrimerDark().getUserAgentStylesheet()
                : new PrimerLight().getUserAgentStylesheet());
    }

    public static boolean isDarkApplied() {
        String ua = Application.getUserAgentStylesheet();
        return ua != null && ua.toLowerCase(Locale.ROOT).contains("dark");
    }

    public static boolean isOsDark() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            if (os.contains("mac")) {
                Process p = new ProcessBuilder("defaults", "read", "-g", "AppleInterfaceStyle").redirectErrorStream(true).start();
                String out = new String(p.getInputStream().readAllBytes()).trim();
                p.waitFor();
                return out.toLowerCase(Locale.ROOT).contains("dark");
            }
            if (os.contains("win")) {
                Process p = new ProcessBuilder("reg", "query",
                        "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                        "/v", "AppsUseLightTheme").redirectErrorStream(true).start();
                String out = new String(p.getInputStream().readAllBytes());
                p.waitFor();
                return out.contains("0x0");
            }
        } catch (Exception ignored) {
            // fall through to light
        }
        return false;
    }

    /** Detect the OS theme off the FX thread and re-apply if the user follows the system. */
    public static void followSystem(AppSettings settings) {
        if (settings.theme != ThemeMode.SYSTEM) {
            return;
        }
        CompletableFuture.supplyAsync(ThemeManager::isOsDark).thenAccept(dark ->
                Platform.runLater(() -> applyDark(dark)));
    }
}
