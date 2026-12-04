package africa.jopen.wayfar.settings;

import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.util.List;

/** Window position and size data class */
class WindowBoundsData {
    public double x;
    public double y;
    public double width;
    public double height;
    public boolean maximized;

    public WindowBoundsData() {
    }

    public WindowBoundsData(double x, double y, double width, double height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public boolean isValid() {
        return width > 100 && height > 100 && !Double.isNaN(x) && !Double.isNaN(y);
    }
}

/** Persists and safely restores window bounds across monitors. */
public final class WindowBounds {
    private WindowBounds() {
    }

    public static void restore(Stage stage, AppSettings settings, String key, double defaultW, double defaultH) {
        stage.setWidth(defaultW);
        stage.setHeight(defaultH);
        if (settings == null || settings.windowBounds == null) {
            return;
        }
        String raw = settings.windowBounds.get(key);
        if (raw == null || raw.isBlank()) {
            return;
        }
        String[] parts = raw.split(",");
        if (parts.length < 4) {
            return;
        }
        try {
            double x = Double.parseDouble(parts[0]);
            double y = Double.parseDouble(parts[1]);
            double w = Math.max(480, Double.parseDouble(parts[2]));
            double h = Math.max(360, Double.parseDouble(parts[3]));
            boolean maximized = parts.length > 4 && Boolean.parseBoolean(parts[4]);
            if (isVisibleOnAnyScreen(x, y, w, h)) {
                stage.setX(x);
                stage.setY(y);
                stage.setWidth(w);
                stage.setHeight(h);
                stage.setMaximized(maximized);
            }
        } catch (NumberFormatException ignored) {
            // Fall back to defaults safely.
        }
    }

    public static void save(Stage stage, AppSettings settings, AppSettings.Store store, String key) {
        if (stage == null || settings == null || key == null) {
            return;
        }
        if (Double.isNaN(stage.getWidth()) || Double.isNaN(stage.getHeight())) {
            return;
        }
        String value = String.format(java.util.Locale.ROOT, "%.0f,%.0f,%.0f,%.0f,%s",
                stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight(), stage.isMaximized());
        settings.windowBounds.put(key, value);
        if (store != null) {
            try {
                store.save(settings);
            } catch (Exception ignored) {
                // Non-fatal UI state save.
            }
        }
    }

    public static void bind(Stage stage, AppSettings settings, AppSettings.Store store, String key,
                            double defaultW, double defaultH) {
        restore(stage, settings, key, defaultW, defaultH);
        stage.setOnHidden(e -> save(stage, settings, store, key));
    }

    private static boolean isVisibleOnAnyScreen(double x, double y, double w, double h) {
        List<Screen> screens = Screen.getScreens();
        Rectangle2D rect = new Rectangle2D(x + 20, y + 20, Math.max(40, w - 40), Math.max(40, h - 40));
        for (Screen screen : screens) {
            if (screen.getVisualBounds().intersects(rect)) {
                return true;
            }
        }
        return false;
    }
}
