package africa.jopen.wayfar;

import javafx.application.Application;
import javafx.stage.Stage;

/** Application entry point. The real shell is assembled by {@link WayfarRuntime}. */
public final class WayfarApp extends Application {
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
