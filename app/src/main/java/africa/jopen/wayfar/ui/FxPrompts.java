package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.Fx;
import africa.jopen.wayfar.profile.SecretService;
import africa.jopen.wayfar.session.HostKeyPrompter;
import africa.jopen.wayfar.session.SessionManager;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Bridges background SSH prompts (host keys, 2FA/passphrase, master password) onto the FX thread. */
public final class FxPrompts {
    private FxPrompts() {
    }

    public static HostKeyPrompter.Decision confirmHostKey(String host, String fingerprint) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Verify Host Key");
        alert.setHeaderText("The authenticity of host '" + host + "' cannot be established.");
        alert.setContentText("SHA-256 fingerprint: " + fingerprint + "\n\nDo you trust this host key?");
        
        ButtonType abort = new ButtonType("Abort", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType once = new ButtonType("Accept Once", ButtonBar.ButtonData.OTHER);
        ButtonType save = new ButtonType("Accept & Save", ButtonBar.ButtonData.OK_DONE);
        alert.getButtonTypes().setAll(abort, once, save);
        
        ButtonType chosen = alert.showAndWait().orElse(abort);
        if (chosen == save) {
            return HostKeyPrompter.Decision.ACCEPT_AND_SAVE;
        } else if (chosen == once) {
            return HostKeyPrompter.Decision.ACCEPT_ONCE;
        } else {
            return HostKeyPrompter.Decision.ABORT;
        }
    }

    public static String prompt(String title, String message, boolean secret) {
        if (secret) {
            return Dialogs.password(null, title, message, null)
                .map(chars -> {
                    String s = new String(chars);
                    java.util.Arrays.fill(chars, '\0');
                    return s;
                })
                .orElse(null);
        } else {
            return Dialogs.text(null, title, message, "").orElse(null);
        }
    }

    public static String textInput(String title, String header, String initialValue) {
        return Dialogs.text(null, title, header, initialValue).orElse(null);
    }

    public static HostKeyPrompter hostKeyPrompter(Supplier<Window> ownerSupplier) {
        return context -> {
            CompletableFuture<HostKeyPrompter.Decision> future = new CompletableFuture<>();
            Fx.run(() -> {
                Window owner = ownerSupplier.get();
                Alert alert = new Alert(context.changed() ? Alert.AlertType.ERROR : Alert.AlertType.CONFIRMATION);
                if (owner != null) {
                    alert.initOwner(owner);
                }
                alert.setTitle(context.changed() ? "HOST KEY CHANGED — SECURITY WARNING" : "Verify Unknown Host Key");
                alert.setHeaderText(context.changed()
                        ? "WARNING: Remote host identification has changed for " + context.host() + ":" + context.port()
                        : "The authenticity of host '" + context.host() + ":" + context.port() + "' cannot be established.");

                StringBuilder msg = new StringBuilder();
                if (context.changed()) {
                    msg.append("This could mean a man-in-the-middle attack or a reinstalled server.\n\n");
                    if (context.stored() != null) {
                        msg.append("Previous fingerprint: ").append(context.stored().fingerprint).append("\n");
                    }
                }
                msg.append("Key algorithm: ").append(context.keyType()).append("\n");
                msg.append("SHA-256 fingerprint: ").append(context.fingerprint()).append("\n\n");
                msg.append("Do you trust this host key?");

                Label body = new Label(msg.toString());
                body.setWrapText(true);
                VBox box = new VBox(8, body);
                box.setPadding(new Insets(4));
                alert.getDialogPane().setContent(box);
                alert.getDialogPane().setMinWidth(520);

                ButtonType abort = new ButtonType("Abort Connection", ButtonBar.ButtonData.CANCEL_CLOSE);
                ButtonType once = new ButtonType("Accept Once", ButtonBar.ButtonData.OTHER);
                ButtonType save = new ButtonType("Accept & Save", ButtonBar.ButtonData.OK_DONE);
                alert.getButtonTypes().setAll(abort, once, save);

                Button abortBtn = (Button) alert.getDialogPane().lookupButton(abort);
                Button saveBtn = (Button) alert.getDialogPane().lookupButton(save);
                if (context.changed()) {
                    abortBtn.setDefaultButton(true);
                    saveBtn.setDefaultButton(false);
                }

                ButtonType chosen = alert.showAndWait().orElse(abort);
                if (chosen == save) {
                    future.complete(HostKeyPrompter.Decision.ACCEPT_AND_SAVE);
                } else if (chosen == once) {
                    future.complete(HostKeyPrompter.Decision.ACCEPT_ONCE);
                } else {
                    future.complete(HostKeyPrompter.Decision.ABORT);
                }
            });
            try {
                return future.get();
            } catch (Exception e) {
                return HostKeyPrompter.Decision.ABORT;
            }
        };
    }

    public static SessionManager.InteractivePrompt interactivePrompt(Supplier<Window> ownerSupplier, String username) {
        return (title, message, secret) -> {
            CompletableFuture<String> future = new CompletableFuture<>();
            Fx.run(() -> {
                Window owner = ownerSupplier.get();
                if (secret) {
                    Optional<char[]> res = Dialogs.password(owner, title, message, username);
                    if (res.isPresent()) {
                        char[] chars = res.get();
                        String s = new String(chars);
                        java.util.Arrays.fill(chars, '\0');
                        future.complete(s);
                    } else {
                        future.complete(null);
                    }
                } else {
                    Optional<String> res = Dialogs.text(owner, title, message, "");
                    future.complete(res.orElse(null));
                }
            });
            try {
                return future.get();
            } catch (Exception e) {
                return null;
            }
        };
    }

    public static SecretService.MasterPasswordProvider masterPasswordProvider(Supplier<Window> ownerSupplier) {
        return creating -> {
            CompletableFuture<char[]> future = new CompletableFuture<>();
            Fx.run(() -> {
                Optional<String> res = Dialogs.masterPassword(ownerSupplier.get(), creating);
                future.complete(res.map(String::toCharArray).orElse(null));
            });
            try {
                return future.get();
            } catch (Exception e) {
                return null;
            }
        };
    }
}
