package africa.jopen.wayfar;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.stage.Stage;

import java.awt.Taskbar;
import java.util.logging.Logger;

/** Application entry point. The real shell is assembled by {@link WayfarRuntime}. */
public final class WayfarApp extends Application {
    private static final Logger LOG = Logger.getLogger(WayfarApp.class.getName());

    public static String version() {
        String version = WayfarApp.class.getPackage().getImplementationVersion();
        return version == null ? "development" : version;
    }

    static {
        // SSHD's split packages are loaded in the unnamed module. Add the read edge here so
        // IDE launches and packaged launches work even when they do not inherit Maven VM options.
        try {
            Class<?> sshClient = Class.forName(
                    "org.apache.sshd.client.SshClient", false, WayfarApp.class.getClassLoader());
            WayfarApp.class.getModule().addReads(sshClient.getModule());
        } catch (ClassNotFoundException e) {
            throw new ExceptionInInitializerError("Apache MINA SSHD is missing from the runtime classpath: " + e);
        }
    }

    private WayfarRuntime runtime;
    private SingleInstance singleInstance;
    private Stage primaryStage;

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        singleInstance = SingleInstance.acquire(this::activateExistingWindow);
        if (singleInstance == null) {
            Platform.exit();
            return;
        }
        applyNativeApplicationIcon();
        runtime = new WayfarRuntime();
        runtime.start(stage);
    }

    private void activateExistingWindow() {
        if (primaryStage == null) return;
        if (primaryStage.isIconified()) primaryStage.setIconified(false);
        primaryStage.show();
        primaryStage.toFront();
        primaryStage.requestFocus();
    }

    private static void applyNativeApplicationIcon() {
        try {
            if (Taskbar.isTaskbarSupported()
                    && Taskbar.getTaskbar().isSupported(Taskbar.Feature.ICON_IMAGE)) {
                var iconUrl = WayfarApp.class.getResource("/africa/jopen/wayfar/ui/app-icon.png");
                if (iconUrl != null) {
                    var image = javax.imageio.ImageIO.read(iconUrl);
                    if (image != null) Taskbar.getTaskbar().setIconImage(image);
                }
            }
        } catch (Exception e) {
            LOG.fine("Native taskbar icon is unavailable: " + e.getMessage());
        }
    }

    @Override
    public void stop() throws Exception {
        if (runtime != null) {
            runtime.shutdown();
        }
        if (singleInstance != null) singleInstance.close();
        super.stop();
    }

    static void main(String[] args) {
        launch(args);
    }
}
