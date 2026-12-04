package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.profile.AuthMethod;
import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.session.SessionManager;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.apache.sshd.common.config.keys.FilePasswordProvider;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.config.keys.PublicKeyEntry;
import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyEncryptionContext;
import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyPairResourceWriter;
import org.apache.sshd.common.keyprovider.FileKeyPairProvider;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** Client SSH keypair manager: list, generate, import, export, copy public key, install on server. */
public final class ClientKeyManagerDialog {
    public record KeyEntry(String name, String location, String algorithm, String fingerprint, Path path) {
    }

    private ClientKeyManagerDialog() {
    }

    public static void show(Window owner, AppPaths paths, Profile activeProfile,
                            SessionManager sessionManager, Consumer<Path> onUseKey) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Client Key Manager");
        dialog.setHeaderText("Manage client SSH private/public keys");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        ObservableList<KeyEntry> items = FXCollections.observableArrayList();
        TableView<KeyEntry> table = new TableView<>(items);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No SSH key files found in ~/.ssh or Wayfar keys directory."));

        TableColumn<KeyEntry, String> nameCol = new TableColumn<>("Name");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name()));
        TableColumn<KeyEntry, String> locCol = new TableColumn<>("Source");
        locCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().location()));
        locCol.setMaxWidth(120);
        TableColumn<KeyEntry, String> algoCol = new TableColumn<>("Type");
        algoCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().algorithm()));
        algoCol.setMaxWidth(110);
        TableColumn<KeyEntry, String> fpCol = new TableColumn<>("Public Key / Fingerprint");
        fpCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().fingerprint()));
        table.getColumns().addAll(nameCol, locCol, algoCol, fpCol);
        VBox.setVgrow(table, Priority.ALWAYS);

        Runnable reload = () -> items.setAll(scanKeys(paths));
        reload.run();

        Button generateBtn = Icons.labelled(Icons.PLUS, "Generate Key");
        generateBtn.setOnAction(e -> {
            if (showGenerateDialog(dialog.getDialogPane().getScene().getWindow(), paths)) {
                reload.run();
            }
        });

        Button importBtn = Icons.labelled(Icons.DOWNLOAD, "Import Key");
        importBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Import Private Key");
            File file = fc.showOpenDialog(dialog.getDialogPane().getScene().getWindow());
            if (file != null) {
                try {
                    Files.createDirectories(paths.keysDir());
                    Path dest = paths.keysDir().resolve(file.getName());
                    Files.copy(file.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
                    restrictPermissions(dest);
                    Path pubSrc = Path.of(file.getAbsolutePath() + ".pub");
                    if (Files.exists(pubSrc)) {
                        Files.copy(pubSrc, Path.of(dest + ".pub"), StandardCopyOption.REPLACE_EXISTING);
                    }
                    reload.run();
                } catch (Exception ex) {
                    Dialogs.error(dialog.getDialogPane().getScene().getWindow(),
                            "Import failed", "Could not copy key into Wayfar keys folder.", ex);
                }
            }
        });

        Button copyPubBtn = Icons.labelled(Icons.COPY, "Copy Public Key");
        copyPubBtn.setOnAction(e -> {
            KeyEntry sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) {
                return;
            }
            try {
                String pub = readOrDerivePublicKey(sel.path(), dialog.getDialogPane().getScene().getWindow());
                ClipboardContent content = new ClipboardContent();
                content.putString(pub);
                Clipboard.getSystemClipboard().setContent(content);
                Dialogs.info(dialog.getDialogPane().getScene().getWindow(),
                        "Copied", "Public key copied to clipboard.");
            } catch (Exception ex) {
                Dialogs.error(dialog.getDialogPane().getScene().getWindow(),
                        "Could not read public key", "Failed to read or derive the public key.", ex);
            }
        });

        Button exportPubBtn = Icons.labelled(Icons.UPLOAD, "Export .pub");
        exportPubBtn.setOnAction(e -> {
            KeyEntry sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) {
                return;
            }
            try {
                String pub = readOrDerivePublicKey(sel.path(), dialog.getDialogPane().getScene().getWindow());
                FileChooser fc = new FileChooser();
                fc.setInitialFileName(sel.name() + ".pub");
                File out = fc.showSaveDialog(dialog.getDialogPane().getScene().getWindow());
                if (out != null) {
                    Files.writeString(out.toPath(), pub + System.lineSeparator(), StandardCharsets.UTF_8);
                }
            } catch (Exception ex) {
                Dialogs.error(dialog.getDialogPane().getScene().getWindow(),
                        "Export failed", "Could not export public key.", ex);
            }
        });

        Button useBtn = Icons.labelled(Icons.CHECK, "Use in Profile");
        useBtn.setOnAction(e -> {
            KeyEntry sel = table.getSelectionModel().getSelectedItem();
            if (sel != null) {
                if (activeProfile != null) {
                    activeProfile.authMethod = AuthMethod.PUBLIC_KEY;
                    activeProfile.privateKeyPath = sel.path().toString();
                }
                if (onUseKey != null) {
                    onUseKey.accept(sel.path());
                }
                dialog.close();
            }
        });

        Button installBtn = Icons.labelled(Icons.SERVER, "Install on Server");
        installBtn.setDisable(sessionManager == null || !sessionManager.isConnected());
        installBtn.setOnAction(e -> {
            KeyEntry sel = table.getSelectionModel().getSelectedItem();
            if (sel == null || sessionManager == null || !sessionManager.isConnected()) {
                return;
            }
            try {
                String pub = readOrDerivePublicKey(sel.path(), dialog.getDialogPane().getScene().getWindow()).trim();
                String escaped = pub.replace("'", "'\"'\"'");
                String cmd = "mkdir -p ~/.ssh && chmod 700 ~/.ssh && touch ~/.ssh/authorized_keys "
                        + "&& chmod 600 ~/.ssh/authorized_keys "
                        + "&& grep -qxF '" + escaped + "' ~/.ssh/authorized_keys "
                        + "|| echo '" + escaped + "' >> ~/.ssh/authorized_keys";
                Thread.ofVirtual().start(() -> {
                    try {
                        sessionManager.execute(cmd, Duration.ofSeconds(15));
                        africa.jopen.wayfar.Fx.run(() -> Dialogs.info(
                                dialog.getDialogPane().getScene().getWindow(),
                                "Key installed",
                                "Public key added to ~/.ssh/authorized_keys on " + activeProfile.host));
                    } catch (Exception ex) {
                        africa.jopen.wayfar.Fx.run(() -> Dialogs.error(
                                dialog.getDialogPane().getScene().getWindow(),
                                "Install failed", "Could not append key to authorized_keys.", ex));
                    }
                });
            } catch (Exception ex) {
                Dialogs.error(dialog.getDialogPane().getScene().getWindow(),
                        "Could not read public key", "Failed to read or derive the public key.", ex);
            }
        });

        HBox bar = new HBox(8, generateBtn, importBtn, copyPubBtn, exportPubBtn, useBtn, installBtn);
        VBox root = new VBox(10, table, bar);
        root.setPadding(new Insets(8));
        root.setPrefSize(760, 420);

        dialog.getDialogPane().setContent(root);
        dialog.showAndWait();
    }

    private static boolean showGenerateDialog(Window owner, AppPaths paths) {
        Dialog<Boolean> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle("Generate SSH Key Pair");
        d.setHeaderText("Create an OpenSSH private and public key pair");
        ButtonType genBtn = new ButtonType("Generate", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, genBtn);

        TextField nameField = new TextField("id_ed25519_wayfar");
        ComboBox<String> algoBox = new ComboBox<>(FXCollections.observableArrayList("Ed25519", "RSA-4096", "ECDSA-256"));
        algoBox.setValue("Ed25519");
        TextField commentField = new TextField(System.getProperty("user.name", "user") + "@wayfar");
        PasswordField passField = new PasswordField();
        passField.setPromptText("Optional passphrase");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(8));
        grid.add(new Label("File name:"), 0, 0);
        grid.add(nameField, 1, 0);
        grid.add(new Label("Algorithm:"), 0, 1);
        grid.add(algoBox, 1, 1);
        grid.add(new Label("Comment:"), 0, 2);
        grid.add(commentField, 1, 2);
        grid.add(new Label("Passphrase:"), 0, 3);
        grid.add(passField, 1, 3);
        GridPane.setHgrow(nameField, Priority.ALWAYS);
        d.getDialogPane().setContent(grid);

        d.setResultConverter(bt -> {
            if (bt != genBtn) {
                return false;
            }
            String filename = nameField.getText().trim().replaceAll("[^a-zA-Z0-9._-]", "_");
            if (filename.isEmpty()) {
                return false;
            }
            try {
                Files.createDirectories(paths.keysDir());
                Path priv = paths.keysDir().resolve(filename);
                Path pub = paths.keysDir().resolve(filename + ".pub");

                KeyPair kp = switch (algoBox.getValue()) {
                    case "RSA-4096" -> {
                        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
                        g.initialize(4096);
                        yield g.generateKeyPair();
                    }
                    case "ECDSA-256" -> {
                        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
                        g.initialize(256);
                        yield g.generateKeyPair();
                    }
                    default -> KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
                };

                String pass = passField.getText();
                OpenSSHKeyEncryptionContext enc = null;
                if (pass != null && !pass.isEmpty()) {
                    enc = new OpenSSHKeyEncryptionContext();
                    enc.setCipherName("AES");
                    enc.setCipherMode("CTR");
                    enc.setCipherType("256");
                    enc.setPassword(pass);
                }

                try (OutputStream out = Files.newOutputStream(priv)) {
                    OpenSSHKeyPairResourceWriter.INSTANCE.writePrivateKey(kp, commentField.getText().trim(), enc, out);
                }
                restrictPermissions(priv);
                try (OutputStream out = Files.newOutputStream(pub)) {
                    OpenSSHKeyPairResourceWriter.INSTANCE.writePublicKey(kp.getPublic(), commentField.getText().trim(), out);
                }
                return true;
            } catch (Exception ex) {
                Dialogs.error(owner, "Generation failed", "Could not generate SSH key pair.", ex);
                return false;
            }
        });
        return d.showAndWait().orElse(false);
    }

    private static List<KeyEntry> scanKeys(AppPaths paths) {
        List<KeyEntry> list = new ArrayList<>();
        scanDir(Path.of(System.getProperty("user.home"), ".ssh"), "~/.ssh", list);
        scanDir(paths.keysDir(), "Wayfar", list);
        return list;
    }

    private static void scanDir(Path dir, String label, List<KeyEntry> out) {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (var stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile).forEach(p -> {
                String name = p.getFileName().toString();
                if (name.endsWith(".pub") || name.equals("known_hosts") || name.equals("known_hosts.old")
                        || name.equals("config") || name.equals("authorized_keys") || name.startsWith(".")) {
                    return;
                }
                Path pub = Path.of(p + ".pub");
                String fp = "";
                String algo = "Key";
                if (Files.exists(pub)) {
                    try {
                        String line = Files.readString(pub).trim();
                        String[] parts = line.split("\\s+");
                        if (parts.length >= 2) {
                            algo = parts[0];
                            fp = line;
                        }
                    } catch (Exception ignored) {
                    }
                }
                out.add(new KeyEntry(name, label, algo, fp, p));
            });
        } catch (Exception ignored) {
        }
    }

    private static String readOrDerivePublicKey(Path privateKey, Window owner) throws Exception {
        Path pubFile = Path.of(privateKey + ".pub");
        if (Files.exists(pubFile)) {
            return Files.readString(pubFile).trim();
        }
        FileKeyPairProvider provider = new FileKeyPairProvider(privateKey);
        provider.setPasswordFinder((session, resourceKey, retryIndex) -> {
            Optional<char[]> p = Dialogs.password(owner, "Key Passphrase",
                    "Enter passphrase for " + privateKey.getFileName(), "");
            return p.map(String::new).orElse(null);
        });
        for (KeyPair kp : provider.loadKeys(null)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            OpenSSHKeyPairResourceWriter.INSTANCE.writePublicKey(kp.getPublic(),
                    privateKey.getFileName().toString(), out);
            return out.toString(StandardCharsets.UTF_8).trim()
                    + " (" + KeyUtils.getFingerPrint(kp.getPublic()) + ")";
        }
        throw new IllegalStateException("No key pair found in " + privateKey);
    }

    private static void restrictPermissions(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (Exception ignored) {
        }
    }
}
