package africa.jopen.wayfar.ui;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

import java.util.ArrayDeque;
import java.util.Deque;

/** Small non-blocking toasts anchored to the bottom of a pane. */
public final class Toasts {
    private static final Deque<Label> ACTIVE = new ArrayDeque<>();
    private static StackPane defaultHost;

    private Toasts() {
    }

    public static void setDefaultHost(StackPane host) {
        defaultHost = host;
    }

    public static void show(String message) {
        if (defaultHost != null) {
            show(defaultHost, message, false);
        } else {
            System.out.println("[Toast] " + message);
        }
    }

    public static void show(StackPane host, String message) {
        show(host, message, false);
    }

    public static void show(StackPane host, String message, boolean error) {
        if (host == null) {
            return;
        }
        Label label = new Label(message);
        label.getStyleClass().addAll("toast", error ? "toast-error" : "toast-ok");
        label.setMaxWidth(520);
        StackPane.setAlignment(label, Pos.BOTTOM_CENTER);
        StackPane.setMargin(label, new javafx.geometry.Insets(0, 0, 28, 0));
        host.getChildren().add(label);
        ACTIVE.add(label);
        FadeTransition in = new FadeTransition(Duration.millis(120), label);
        in.setFromValue(0);
        in.setToValue(1);
        in.play();
        PauseTransition wait = new PauseTransition(Duration.seconds(error ? 5 : 3));
        wait.setOnFinished(e -> {
            FadeTransition out = new FadeTransition(Duration.millis(220), label);
            out.setFromValue(1);
            out.setToValue(0);
            out.setOnFinished(x -> {
                host.getChildren().remove(label);
                ACTIVE.remove(label);
            });
            out.play();
        });
        wait.play();
    }
}
