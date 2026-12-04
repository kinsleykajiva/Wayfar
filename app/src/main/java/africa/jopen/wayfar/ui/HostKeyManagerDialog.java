package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.session.KnownHostRecord;
import africa.jopen.wayfar.session.KnownHostsStore;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Manages trusted SSH host keys in Wayfar's known-hosts store. */
public final class HostKeyManagerDialog {
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private HostKeyManagerDialog() {
    }

    public static void show(Window owner, KnownHostsStore store) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Host Key Manager");
        dialog.setHeaderText("Trusted SSH host keys (" + store.file() + ")");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        ObservableList<KnownHostRecord> rows = FXCollections.observableArrayList(store.all());

        TextField filterField = new TextField();
        filterField.setPromptText("Filter by host or fingerprint...");

        TableView<KnownHostRecord> table = new TableView<>(rows);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No host keys saved yet."));

        TableColumn<KnownHostRecord, String> hostCol = new TableColumn<>("Host");
        hostCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().host));

        TableColumn<KnownHostRecord, String> portCol = new TableColumn<>("Port");
        portCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().port)));
        portCol.setMaxWidth(90);

        TableColumn<KnownHostRecord, String> typeCol = new TableColumn<>("Algorithm");
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().keyType));
        typeCol.setMaxWidth(130);

        TableColumn<KnownHostRecord, String> fpCol = new TableColumn<>("Fingerprint");
        fpCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().fingerprint));

        TableColumn<KnownHostRecord, String> dateCol = new TableColumn<>("Trusted On");
        dateCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().firstSeen() == null ? "" : DATE_FMT.format(c.getValue().firstSeen())));
        dateCol.setMaxWidth(150);

        table.getColumns().addAll(hostCol, portCol, typeCol, fpCol, dateCol);
        VBox.setVgrow(table, Priority.ALWAYS);

        Runnable refresh = () -> {
            String q = filterField.getText() == null ? "" : filterField.getText().trim().toLowerCase();
            rows.setAll(store.all().stream()
                    .filter(r -> q.isEmpty()
                            || (r.host != null && r.host.toLowerCase().contains(q))
                            || (r.fingerprint != null && r.fingerprint.toLowerCase().contains(q)))
                    .toList());
        };
        filterField.textProperty().addListener((o, a, b) -> refresh.run());

        Button removeBtn = Icons.labelled(Icons.DELETE, "Remove");
        removeBtn.setOnAction(e -> {
            KnownHostRecord selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) {
                store.remove(selected);
                refresh.run();
            }
        });

        Button importBtn = Icons.labelled(Icons.DOWNLOAD, "Import OpenSSH known_hosts");
        importBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Import OpenSSH known_hosts");
            Path sshDir = Path.of(System.getProperty("user.home"), ".ssh");
            if (java.nio.file.Files.isDirectory(sshDir)) {
                fc.setInitialDirectory(sshDir.toFile());
            }
            File chosen = fc.showOpenDialog(dialog.getDialogPane().getScene().getWindow());
            if (chosen != null) {
                try {
                    int n = store.importOpenSsh(chosen.toPath());
                    refresh.run();
                    Dialogs.info(dialog.getDialogPane().getScene().getWindow(),
                            "Known hosts imported", "Imported " + n + " host key entry(ies).");
                } catch (Exception ex) {
                    Dialogs.error(dialog.getDialogPane().getScene().getWindow(),
                            "Import failed", "Could not import OpenSSH known_hosts.", ex);
                }
            }
        });

        Button clearBtn = Icons.labelled(Icons.TRASH, "Clear all");
        clearBtn.setOnAction(e -> {
            if (Dialogs.confirmDanger(dialog.getDialogPane().getScene().getWindow(),
                    "Clear all known hosts?",
                    "You will be prompted to verify every server fingerprint on the next connection.",
                    "Clear All")) {
                store.clear();
                refresh.run();
            }
        });

        HBox actions = new HBox(8, removeBtn, importBtn, clearBtn);
        VBox box = new VBox(10, filterField, table, actions);
        box.setPadding(new Insets(8));
        box.setPrefSize(720, 420);

        dialog.getDialogPane().setContent(box);
        dialog.showAndWait();
    }
}
