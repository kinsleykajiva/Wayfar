package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.profile.ProxyConfig;
import africa.jopen.wayfar.profile.SecretService;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

/** Proxy configuration dialog (HTTP CONNECT and SOCKS5). */
public final class ProxyDialog {
    private ProxyDialog() {
    }

    public static boolean show(Window owner, Profile profile, SecretService secrets) {
        ProxyConfig proxy = profile.proxy == null ? new ProxyConfig() : profile.proxy;
        Dialog<Boolean> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Proxy Settings — " + profile.name);
        dialog.setHeaderText("Configure an optional HTTP CONNECT or SOCKS5 proxy for this profile.");

        ButtonType saveBtn = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, saveBtn);

        ComboBox<ProxyConfig.Type> typeBox = new ComboBox<>();
        typeBox.getItems().setAll(ProxyConfig.Type.values());
        typeBox.setValue(proxy.type == null ? ProxyConfig.Type.NONE : proxy.type);
        typeBox.setMaxWidth(Double.MAX_VALUE);

        TextField hostField = new TextField(proxy.host == null ? "" : proxy.host);
        hostField.setPromptText("proxy.example.com");

        Spinner<Integer> portSpinner = new Spinner<>(1, 65535, proxy.port > 0 ? proxy.port : 1080);
        portSpinner.setEditable(true);

        CheckBox authCheck = new CheckBox("Proxy requires authentication");
        authCheck.setSelected(proxy.useAuthentication);

        TextField userField = new TextField(proxy.username == null ? "" : proxy.username);
        PasswordField passField = new PasswordField();
        if (proxy.password != null && !proxy.password.isEmpty()) {
            passField.setText(proxy.password);
        } else if (secrets != null) {
            try {
                String saved = secrets.getSecret(secrets.proxyPasswordKey(profile));
                if (saved != null) {
                    passField.setText(saved);
                }
            } catch (Exception ignored) {
            }
        }

        Runnable updateDisable = () -> {
            boolean enabled = typeBox.getValue() != ProxyConfig.Type.NONE;
            hostField.setDisable(!enabled);
            portSpinner.setDisable(!enabled);
            authCheck.setDisable(!enabled);
            boolean authEnabled = enabled && authCheck.isSelected();
            userField.setDisable(!authEnabled);
            passField.setDisable(!authEnabled);
        };
        typeBox.valueProperty().addListener((o, a, b) -> updateDisable.run());
        authCheck.selectedProperty().addListener((o, a, b) -> updateDisable.run());
        updateDisable.run();

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(8));
        grid.add(new Label("Proxy type:"), 0, 0);
        grid.add(typeBox, 1, 0);
        grid.add(new Label("Proxy host:"), 0, 1);
        grid.add(hostField, 1, 1);
        grid.add(new Label("Proxy port:"), 0, 2);
        grid.add(portSpinner, 1, 2);
        grid.add(authCheck, 1, 3);
        grid.add(new Label("Username:"), 0, 4);
        grid.add(userField, 1, 4);
        grid.add(new Label("Password:"), 0, 5);
        grid.add(passField, 1, 5);
        GridPane.setHgrow(hostField, Priority.ALWAYS);
        GridPane.setHgrow(userField, Priority.ALWAYS);
        GridPane.setHgrow(passField, Priority.ALWAYS);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setMinWidth(440);

        dialog.setResultConverter(bt -> {
            if (bt != saveBtn) {
                return false;
            }
            proxy.type = typeBox.getValue();
            proxy.host = hostField.getText().trim();
            proxy.port = portSpinner.getValue();
            proxy.useAuthentication = authCheck.isSelected();
            proxy.username = userField.getText().trim();
            proxy.password = passField.getText();
            profile.proxy = proxy;
            if (secrets != null) {
                try {
                    if (proxy.useAuthentication && !proxy.password.isEmpty()) {
                        secrets.putSecret(secrets.proxyPasswordKey(profile), proxy.password);
                    } else {
                        secrets.removeSecret(secrets.proxyPasswordKey(profile));
                    }
                } catch (Exception ignored) {
                }
            }
            return true;
        });

        return dialog.showAndWait().orElse(false);
    }
}
