package africa.jopen.wayfar;

import javafx.application.Application;
import javafx.stage.Stage;

/** Application entry point. The real shell is assembled by {@link WayfarRuntime}. */
public final class WayfarApp extends Application {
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

    @Override
    public void start(Stage stage) {
        runtime = new WayfarRuntime();
        runtime.start(stage);
    }

    @Override
    public void stop() throws Exception {
        if (runtime != null) {
            runtime.shutdown();
        }
        super.stop();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
