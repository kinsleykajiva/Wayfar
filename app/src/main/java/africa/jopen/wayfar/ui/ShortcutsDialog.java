package africa.jopen.wayfar.ui;

import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

/** Keyboard shortcuts cheat sheet & quick help dialog. */
public final class ShortcutsDialog {
    private ShortcutsDialog() {
    }

    public static void show(Window owner) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Help & Keyboard Shortcuts");
        dialog.setHeaderText("Wayfar SSH & SFTP Shortcuts");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        GridPane grid = new GridPane();
        grid.setHgap(18);
        grid.setVgap(8);
        grid.setPadding(new Insets(10));

        String[][] rows = {
                {"Global / Login Window", ""},
                {"Ctrl/Cmd + K", "Open Command Palette"},
                {"Ctrl/Cmd + S", "Save active profile"},
                {"Ctrl/Cmd + Enter", "Login / Disconnect"},
                {"Ctrl/Cmd + T", "Open new Terminal window (when connected)"},
                {"Ctrl/Cmd + E", "Open new SFTP window (when connected)"},
                {"F1", "Show this Shortcuts Help dialog"},
                {"", ""},
                {"Terminal Window", ""},
                {"Ctrl+Shift+C / Cmd+C", "Copy selection"},
                {"Ctrl+Shift+V / Cmd+V", "Paste (with multi-line safety check)"},
                {"Ctrl+Shift+F / Cmd+F", "Search scrollback"},
                {"Ctrl/Cmd + T", "New terminal tab"},
                {"Ctrl/Cmd + W", "Close current terminal tab"},
                {"Ctrl + Plus / Minus", "Zoom terminal font size"},
                {"", ""},
                {"SFTP Dual-Pane Window", ""},
                {"Ctrl/Cmd + L", "Focus path box (selects path for quick replace)"},
                {"F5", "Transfer selected items (Upload or Download)"},
                {"Ctrl/Cmd + R", "Refresh active pane"},
                {"F2", "Rename selected file or folder"},
                {"Delete", "Delete selected item(s) with safety confirm"},
                {"Backspace", "Go to parent folder"},
                {"Enter", "Open folder or edit/open file"},
                {"Ctrl/Cmd + F", "Focus pane filter box"}
        };

        for (int i = 0; i < rows.length; i++) {
            String key = rows[i][0];
            String desc = rows[i][1];
            Label k = new Label(key);
            if (desc.isEmpty()) {
                k.getStyleClass().add("section-title");
                grid.add(k, 0, i, 2, 1);
            } else {
                k.setStyle("-fx-font-family: monospace; -fx-font-weight: bold;");
                grid.add(k, 0, i);
                grid.add(new Label(desc), 1, i);
            }
        }

        ScrollPane sp = new ScrollPane(grid);
        sp.setFitToWidth(true);
        sp.setPrefSize(520, 440);
        dialog.getDialogPane().setContent(sp);
        dialog.showAndWait();
    }
}
