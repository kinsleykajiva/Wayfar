package africa.jopen.wayfar;

import africa.jopen.wayfar.profile.ProfileStore;
import africa.jopen.wayfar.profile.SecretService;
import africa.jopen.wayfar.session.KnownHostsStore;
import africa.jopen.wayfar.settings.AppSettings;
import africa.jopen.wayfar.ui.LoginWindow;
import africa.jopen.wayfar.ui.ThemeManager;
import africa.jopen.wayfar.update.UpdateChecker;
import africa.jopen.wayfar.tray.TrayManager;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.concurrent.atomic.AtomicBoolean;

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
    private final AtomicBoolean shuttingDown=new AtomicBoolean();

    public WayfarRuntime() {
        this.settings = AppSettings.load();

        // Ensure directories exist
        try {
            AppPaths.defaultPaths().ensureDirectories();
        } catch (Exception e) {
            LOG.warn("Could not create app directories", e);
        }

        this.profileStore = new ProfileStore(AppPaths.defaultProfilesDir());
        this.knownHosts  = new KnownHostsStore(AppPaths.defaultKnownHostsFile());
        this.secrets     = SecretService.create(AppPaths.defaultVaultFile());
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
        if (settings.checkUpdates) {
            UpdateChecker.check(loginWindow.stage(), WayfarApp.class.getPackage().getImplementationVersion() == null
                    ? "1.0.0-SNAPSHOT" : WayfarApp.class.getPackage().getImplementationVersion(), false);
        }
        
        // Initialize tray icon if enabled
        if (settings.enableTray) {
            try {
                trayManager = new TrayManager(this, loginWindow);
                trayManager.show();
                if(trayManager.isAvailable())Platform.setImplicitExit(false);
            } catch (Exception e) {
                LOG.warn("Could not initialize system tray", e);
            }
        }
        if(settings.startMinimized&&trayManager!=null&&trayManager.isAvailable())
            loginWindow.stage().hide();
        
        LOG.info("Wayfar started");
    }

    public void shutdown() {
        if(!shuttingDown.compareAndSet(false,true))return;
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

    public boolean canMinimizeToTray() {
        return settings.enableTray&&trayManager!=null&&trayManager.isAvailable();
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
