package africa.jopen.wayfar.ui;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Optional;

/** Consistent dialogs with details expanders. */
public final class Dialogs {
    private Dialogs() {
    }

    public static void info(String title, String message) {
        info(null, title, message);
    }

    /** Warn with no owner window; details is shown in a text expander if non-blank. */
    public static void warnText(String title, String message, String details) {
        Alert a = alert(Alert.AlertType.WARNING, null, title, message);
        if (details != null && !details.isBlank()) {
            TextArea ta = new TextArea(details);
            ta.setEditable(false); ta.setWrapText(false);
            ta.setMaxWidth(Double.MAX_VALUE); ta.setMaxHeight(Double.MAX_VALUE);
            GridPane.setVgrow(ta, Priority.ALWAYS); GridPane.setHgrow(ta, Priority.ALWAYS);
            GridPane pane = new GridPane(); pane.setMaxWidth(Double.MAX_VALUE);
            pane.add(new Label("Details:"), 0, 0); pane.add(ta, 0, 1);
            a.getDialogPane().setExpandableContent(pane);
        }
        a.showAndWait();
    }

    public static void error(String title, String message, String details) {
        error(null, title, message, details != null && !details.isBlank() ? new Exception(details) : null);
    }

    public static boolean confirm(String title, String message) {
        return confirm(null, title, message);
    }

    public static void info(Window owner, String title, String message) {
        Alert a = alert(Alert.AlertType.INFORMATION, owner, title, message);
        a.showAndWait();
    }

    public static void warn(Window owner, String title, String message) {
        Alert a = alert(Alert.AlertType.WARNING, owner, title, message);
        a.showAndWait();
    }

    public static void error(Window owner, String title, String message, Throwable error) {
        Alert a = alert(Alert.AlertType.ERROR, owner, title, message);
        if (error != null) {
            StringWriter sw = new StringWriter();
            error.printStackTrace(new PrintWriter(sw));
            TextArea details = new TextArea(sw.toString());
            details.setEditable(false);
            details.setWrapText(false);
            details.setMaxWidth(Double.MAX_VALUE);
            details.setMaxHeight(Double.MAX_VALUE);
            GridPane.setVgrow(details, Priority.ALWAYS);
            GridPane.setHgrow(details, Priority.ALWAYS);
            GridPane pane = new GridPane();
            pane.setMaxWidth(Double.MAX_VALUE);
            pane.add(new Label("Details:"), 0, 0);
            pane.add(details, 0, 1);
            a.getDialogPane().setExpandableContent(pane);
        }
        a.showAndWait();
    }

    public static boolean confirm(Window owner, String title, String message) {
        Alert a = alert(Alert.AlertType.CONFIRMATION, owner, title, message);
        a.getButtonTypes().setAll(ButtonType.CANCEL, ButtonType.OK);
        ((javafx.scene.control.Button) a.getDialogPane().lookupButton(ButtonType.OK)).setDefaultButton(false);
        return a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    public static boolean confirmDanger(Window owner, String title, String message, String okText) {
        ButtonType ok = new ButtonType(okText, ButtonBar.ButtonData.OK_DONE);
        Alert a = alert(Alert.AlertType.WARNING, owner, title, message);
        a.getButtonTypes().setAll(ButtonType.CANCEL, ok);
        return a.showAndWait().orElse(ButtonType.CANCEL) == ok;
    }

    public static Optional<String> text(Window owner, String title, String header, String initial) {
        TextInputDialog d = new TextInputDialog(initial);
        d.initOwner(owner);
        d.setTitle(title);
        d.setHeaderText(header);
        return d.showAndWait().map(String::trim).filter(s -> !s.isEmpty());
    }

    public static Optional<char[]> password(Window owner, String title, String header, String user) {
        Dialog<char[]> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle(title);
        d.setHeaderText(header);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        PasswordField password = new PasswordField();
        password.setPromptText("Password");
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.add(new Label("User:"), 0, 0);
        grid.add(new Label(user == null ? "" : user), 1, 0);
        grid.add(new Label("Password:"), 0, 1);
        grid.add(password, 1, 1);
        d.getDialogPane().setContent(grid);
        d.setResultConverter(bt -> bt == ButtonType.OK ? password.getText().toCharArray() : null);
        javafx.application.Platform.runLater(password::requestFocus);
        return d.showAndWait();
    }

    public static Optional<String> masterPassword(Window owner, boolean creating) {
        Dialog<String> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle(creating ? "Create master password" : "Unlock Wayfar");
        d.setHeaderText(creating
                ? "Protect saved passwords with a master password."
                : "Enter your master password to unlock saved credentials.");
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        PasswordField first = new PasswordField();
        first.setPromptText("Master password");
        PasswordField second = new PasswordField();
        second.setPromptText("Repeat password");
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.add(new Label("Password:"), 0, 0);
        grid.add(first, 1, 0);
        if (creating) {
            grid.add(new Label("Repeat:"), 0, 1);
            grid.add(second, 1, 1);
        }
        Label hint = new Label("At least 8 characters. It cannot be recovered.");
        hint.getStyleClass().add("muted");
        grid.add(hint, 0, 2, 2, 1);
        d.getDialogPane().setContent(grid);
        d.setResultConverter(bt -> {
            if (bt != ButtonType.OK) {
                return null;
            }
            String value = first.getText();
            if (creating && (value.length() < 8 || !value.equals(second.getText()))) {
                Dialogs.warn(owner, "Password too short or mismatched",
                        "Use at least 8 characters and enter the same password twice.");
                return null;
            }
            return value;
        });
        javafx.application.Platform.runLater(first::requestFocus);
        return d.showAndWait();
    }

    private static Alert alert(Alert.AlertType type, Window owner, String title, String message) {
        Alert a = new Alert(type);
        if (owner != null) {
            a.initOwner(owner);
        }
        a.setTitle(title);
        a.setHeaderText(title);
        a.setContentText(message);
        a.getDialogPane().setMinWidth(460);
        return a;
    }
}
