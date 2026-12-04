package africa.jopen.wayfar;

import africa.jopen.wayfar.profile.ProfileStore;
import africa.jopen.wayfar.profile.SecretService;
import africa.jopen.wayfar.session.KnownHostsStore;
import africa.jopen.wayfar.settings.AppSettings;
import africa.jopen.wayfar.ui.LoginWindow;
import africa.jopen.wayfar.ui.ThemeManager;
import africa.jopen.wayfar.tray.TrayManager;
import com.dustinredmond.fxtrayicon.FXTrayIcon;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Application runtime that assembles the core services and opens the login window.
 * This is the actual shell referenced by WayfarApp.
 */
public final class WayfarRuntime {
    private static final Logger LOG = LoggerFactory.getLogger(WayfarRuntime.class);

    private final AppSettings settings;
    private final ProfileStore profileStore;
    private final KnownHostsStore knownHosts;
    private final SecretService secrets;
    private final ThemeManager themeManager;
    private TrayManager trayManager;
    private LoginWindow loginWindow;

    public WayfarRuntime() {
        // Load app-level settings
        this.settings = AppSettings.load();
        
        // Initialize profile store
        Path profilesPath = AppPaths.profilesDir();
        try {
            Files.createDirectories(profilesPath);
        } catch (Exception e) {
            LOG.warn("Could not create profiles directory: {}", profilesPath, e);
        }
        this.profileStore = new ProfileStore(profilesPath);
        
        // Initialize known hosts store
        this.knownHosts = new KnownHostsStore(AppPaths.knownHostsFile());
        
        // Initialize secret service
        this.secrets = SecretService.create(AppPaths.vaultFile());
        
        // Theme manager
        this.themeManager = new ThemeManager(settings);
    }

    public void start(Stage primaryStage) {
        // Apply theme
        themeManager.apply();
        
        // Setup global exception handler
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            LOG.error("Uncaught exception in thread {}", thread.getName(), throwable);
            Platform.runLater(() -> {
                // Show friendly error dialog
                var details = throwable.getClass().getName() + ": " + throwable.getMessage();
                africa.jopen.wayfar.ui.Dialogs.error(
                    "Unexpected Error",
                    "Something went wrong. The application will try to continue.",
                    details
                );
            });
        });
        
        // Create and show login window
        loginWindow = new LoginWindow(
            primaryStage,
            profileStore,
            knownHosts,
            secrets,
            settings,
            this
        );
        loginWindow.show();
        
        // Initialize tray icon if enabled
        if (settings.enableTray) {
            try {
                trayManager = new TrayManager(this, loginWindow);
                trayManager.show();
            } catch (Exception e) {
                LOG.warn("Could not initialize system tray", e);
            }
        }
        
        LOG.info("Wayfar started");
    }

    public void shutdown() {
        LOG.info("Shutting down Wayfar");
        
        // Close active sessions
        if (loginWindow != null) {
            loginWindow.shutdown();
        }
        
        // Remove tray
        if (trayManager != null) {
            trayManager.hide();
        }
        
        // Save settings
        try {
            settings.save();
        } catch (Exception e) {
            LOG.error("Could not save settings", e);
        }
        
        Platform.exit();
    }

    public AppSettings settings() {
        return settings;
    }

    public ProfileStore profileStore() {
        return profileStore;
    }

    public ThemeManager themeManager() {
        return themeManager;
    }
}
