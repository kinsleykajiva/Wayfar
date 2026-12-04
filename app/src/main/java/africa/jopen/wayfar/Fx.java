package africa.jopen.wayfar;

import javafx.application.Platform;

/** Runs UI work on the FX thread, and inline when there is no FX toolkit (tests). */
public final class Fx {
    private Fx() {
    }

    public static void run(Runnable action) {
        try {
            if (Platform.isFxApplicationThread()) {
                action.run();
            } else {
                Platform.runLater(action);
            }
        } catch (IllegalStateException noToolkit) {
            action.run();
        }
    }

    public static void runAndWait(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        try {
            java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            Platform.runLater(() -> {
                try {
                    action.run();
                } finally {
                    latch.countDown();
                }
            });
            latch.await();
        } catch (IllegalStateException noToolkit) {
            action.run();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
