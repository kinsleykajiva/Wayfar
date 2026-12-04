package africa.jopen.wayfar.tray;

import africa.jopen.wayfar.WayfarRuntime;
import africa.jopen.wayfar.ui.LoginWindow;
import com.dustinredmond.fxtrayicon.FXTrayIcon;
import javafx.application.Platform;
import javafx.stage.Stage;

/**
 * System tray icon manager.
 */
public class TrayManager {
    private final WayfarRuntime runtime;
    private final LoginWindow loginWindow;
    private FXTrayIcon trayIcon;

    public TrayManager(WayfarRuntime runtime, LoginWindow loginWindow) {
        this.runtime = runtime;
        this.loginWindow = loginWindow;
    }

    public void show() {
        Stage stage = loginWindow.stage();
        
        trayIcon = new FXTrayIcon.Builder(stage, getClass().getResource("/africa/jopen/wayfar/ui/tray-icon.png"))
            .menuItem("Show", e -> Platform.runLater(() -> {
                stage.show();
                stage.toFront();
            }))
            .separator()
            .menuItem("Exit", e -> Platform.runLater(() -> runtime.shutdown()))
            .applicationTitle("Wayfar")
            .show()
            .build();
    }

    public void hide() {
        if (trayIcon != null) {
            trayIcon.hide();
        }
    }

    public void showNotification(String title, String message) {
        if (trayIcon != null) {
            trayIcon.showInfoMessage(title, message);
        }
    }
}
