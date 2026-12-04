package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.profile.ProfileStore;
import africa.jopen.wayfar.profile.SecretService;
import africa.jopen.wayfar.settings.AppSettings;
import africa.jopen.wayfar.settings.ThemeMode;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;

/** Global application settings dialog. */
public final class SettingsDialog {
    private SettingsDialog() {
    }

    public static boolean show(Window owner, AppSettings settings, AppSettings.Store store,
                               AppPaths paths, SecretService secrets, ProfileStore profiles) {
        Dialog<Boolean> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Application Settings");
        dialog.setHeaderText("Configure global Wayfar behavior, theme, security and paths");
        ButtonType saveBtn = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, saveBtn);

        ComboBox<ThemeMode> themeBox = new ComboBox<>();
        themeBox.getItems().setAll(ThemeMode.values());
        themeBox.setValue(settings.theme == null ? ThemeMode.SYSTEM : settings.theme);

        CheckBox trayCheck = new CheckBox("Window close button hides Wayfar to the system tray");
        trayCheck.setSelected(settings.closeToTray);

        CheckBox startMinCheck = new CheckBox("Start minimized to tray");
        startMinCheck.setSelected(settings.startMinimized);

        CheckBox notifyCheck = new CheckBox("Show desktop notifications for transfers & disconnects");
        notifyCheck.setSelected(settings.notifications);

        CheckBox confirmExitCheck = new CheckBox("Confirm before exiting while connected");
        confirmExitCheck.setSelected(settings.confirmExit);

        CheckBox reduceMotionCheck = new CheckBox("Reduce UI animations");
        reduceMotionCheck.setSelected(settings.reduceMotion);

        CheckBox keychainCheck = new CheckBox("Prefer OS Keychain when supported (" + secrets.storeName() + ")");
        keychainCheck.setSelected(settings.useKeychain);

        TextField editorField = new TextField(settings.editorCommand == null ? "" : settings.editorCommand);
        editorField.setPromptText("Leave empty for system default (or e.g. code --wait)");
        Button browseEditor = new Button("Browse...");
        browseEditor.setOnAction(e -> {
            File f = new FileChooser().showOpenDialog(dialog.getDialogPane().getScene().getWindow());
            if (f != null) {
                editorField.setText(f.getAbsolutePath());
            }
        });

        TextField tempField = new TextField(settings.tempDir == null ? "" : settings.tempDir);
        tempField.setPromptText(paths.tempDir().toString());
        Button browseTemp = new Button("Browse...");
        browseTemp.setOnAction(e -> {
            DirectoryChooser dc = new DirectoryChooser();
            File f = dc.showDialog(dialog.getDialogPane().getScene().getWindow());
            if (f != null) {
                tempField.setText(f.getAbsolutePath());
            }
        });

        ComboBox<String> logLevelBox = new ComboBox<>();
        logLevelBox.getItems().setAll("INFO", "DEBUG", "WARN", "ERROR");
        logLevelBox.setValue(settings.logLevel == null ? "INFO" : settings.logLevel);

        Button lockVaultBtn = Icons.labelled(Icons.LOCK, "Lock credential vault");
        lockVaultBtn.setOnAction(e -> {
            secrets.lock();
            Dialogs.info(dialog.getDialogPane().getScene().getWindow(),
                    "Vault locked", "Encrypted credential vault locked.");
        });

        Button copyDiagBtn = Icons.labelled(Icons.COPY, "Copy diagnostics");
        copyDiagBtn.setOnAction(e -> {
            String diag = buildDiagnostics(settings, paths, secrets, profiles);
            ClipboardContent cc = new ClipboardContent();
            cc.putString(diag);
            Clipboard.getSystemClipboard().setContent(cc);
            Dialogs.info(dialog.getDialogPane().getScene().getWindow(),
                    "Diagnostics copied", "Non-sensitive environment diagnostics copied to clipboard.");
        });

        Button resetBtn = Icons.labelled(Icons.RELOAD, "Reset defaults");
        resetBtn.setOnAction(e -> {
            if (Dialogs.confirm(dialog.getDialogPane().getScene().getWindow(),
                    "Reset settings?", "Reset global Wayfar settings to defaults?")) {
                themeBox.setValue(ThemeMode.SYSTEM);
                trayCheck.setSelected(true);
                startMinCheck.setSelected(false);
                notifyCheck.setSelected(true);
                confirmExitCheck.setSelected(true);
                reduceMotionCheck.setSelected(false);
                keychainCheck.setSelected(true);
                editorField.clear();
                tempField.clear();
                logLevelBox.setValue("INFO");
            }
        });

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(10));
        int r = 0;
        grid.add(new Label("Theme:"), 0, r);
        grid.add(themeBox, 1, r++);
        grid.add(trayCheck, 1, r++);
        grid.add(startMinCheck, 1, r++);
        grid.add(notifyCheck, 1, r++);
        grid.add(confirmExitCheck, 1, r++);
        grid.add(reduceMotionCheck, 1, r++);
        grid.add(keychainCheck, 1, r++);
        grid.add(new Separator(), 0, r++, 2, 1);

        HBox edRow = new HBox(6, editorField, browseEditor);
        HBox.setHgrow(editorField, Priority.ALWAYS);
        grid.add(new Label("External editor:"), 0, r);
        grid.add(edRow, 1, r++);

        HBox tmpRow = new HBox(6, tempField, browseTemp);
        HBox.setHgrow(tempField, Priority.ALWAYS);
        grid.add(new Label("Edit temp folder:"), 0, r);
        grid.add(tmpRow, 1, r++);

        grid.add(new Label("Log level:"), 0, r);
        grid.add(logLevelBox, 1, r++);

        grid.add(new Label("App data folder:"), 0, r);
        Label pathLbl = new Label(paths.describe());
        pathLbl.getStyleClass().add("muted");
        grid.add(pathLbl, 1, r++);

        HBox tools = new HBox(8, lockVaultBtn, copyDiagBtn, resetBtn);
        grid.add(tools, 1, r);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setMinWidth(560);

        dialog.setResultConverter(bt -> {
            if (bt != saveBtn) {
                return false;
            }
            settings.theme = themeBox.getValue();
            settings.closeToTray = trayCheck.isSelected();
            settings.startMinimized = startMinCheck.isSelected();
            settings.notifications = notifyCheck.isSelected();
            settings.confirmExit = confirmExitCheck.isSelected();
            settings.reduceMotion = reduceMotionCheck.isSelected();
            settings.useKeychain = keychainCheck.isSelected();
            settings.editorCommand = editorField.getText().trim();
            settings.tempDir = tempField.getText().trim();
            settings.logLevel = logLevelBox.getValue();
            ThemeManager.apply(settings);
            try {
                store.save(settings);
            } catch (Exception ex) {
                Dialogs.error(owner, "Save failed", "Could not save application settings.", ex);
            }
            return true;
        });

        return dialog.showAndWait().orElse(false);
    }

    public static String buildDiagnostics(AppSettings settings, AppPaths paths,
                                          SecretService secrets, ProfileStore profiles) {
        return "Wayfar 1.0.0\n"
                + "Java: " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")\n"
                + "JavaFX: " + System.getProperty("javafx.runtime.version", "27") + "\n"
                + "OS: " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")\n"
                + "AppData: " + paths.describe() + "\n"
                + "SecretStore: " + secrets.storeName() + "\n"
                + "Profiles: " + profiles.profiles().size() + "\n"
                + "Theme: " + settings.theme + "\n"
                + "CloseToTray: " + settings.closeToTray + "\n";
    }
}
