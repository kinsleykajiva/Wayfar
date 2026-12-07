package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.session.FtpSessionManager;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.Ikon;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Dual-pane FTP file manager. Network and filesystem work runs on virtual threads. */
public final class FtpWindow {
    private static final DataFormat REMOTE_PATHS = new DataFormat("application/x-wayfar-ftp-paths");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private record Row(String name, boolean directory, long size, String modified) { }

    private FtpWindow() { }

    public static Stage open(FtpSessionManager manager, Profile profile) {
        Stage stage = new Stage();
        // Independent top-level window so the main window stays clickable.
        ThemeManager.applyIcon(stage);
        stage.setTitle("FTP — " + profile.target());
        stage.setMinWidth(820);
        stage.setMinHeight(480);

        String localStart = profile.sftp.defaultLocalDir == null || profile.sftp.defaultLocalDir.isBlank()
                ? System.getProperty("user.home") : profile.sftp.defaultLocalDir;
        String remoteStart = profile.sftp.defaultRemoteDir == null || profile.sftp.defaultRemoteDir.isBlank()
                ? "/" : profile.sftp.defaultRemoteDir;
        TextField localPath = new TextField(localStart);
        TextField remotePath = new TextField(remoteStart);
        TableView<Row> localTable = createTable();
        TableView<Row> remoteTable = createTable();
        Label status = new Label("Ready");
        ProgressIndicator busy = new ProgressIndicator();
        busy.setMaxSize(18, 18);
        busy.setVisible(false);
        busy.setManaged(false);
        AtomicBoolean operationRunning = new AtomicBoolean();

        Runnable refreshLocal = () -> loadLocal(stage, localPath, localTable, status, busy, operationRunning);
        Runnable refreshRemote = () -> loadRemote(stage, manager, remotePath, remoteTable, status, busy, operationRunning);

        Button refresh = new Button("Refresh", Icons.icon(Icons.REFRESH, 15));
        refresh.setTooltip(new Tooltip("Reload both folders"));
        refresh.setOnAction(e -> { refreshLocal.run(); refreshRemote.run(); });
        Button upload = new Button("Upload", Icons.icon(Icons.UPLOAD, 15));
        upload.setTooltip(new Tooltip("Upload selected local files"));
        Button download = new Button("Download", Icons.icon(Icons.DOWNLOAD, 15));
        download.setTooltip(new Tooltip("Download selected FTP files"));
        Button newFolder = new Button("New folder", Icons.icon(Icons.PLUS, 15));
        Button rename = new Button("Rename", Icons.icon(Icons.EDIT, 15));
        Button delete = new Button("Delete", Icons.icon(Icons.DELETE, 15));
        Button cancel = new Button("Cancel transfer", Icons.icon(Icons.CLOSE, 15));
        cancel.setTooltip(new Tooltip("Cancel the current FTP transfer"));
        upload.setOnAction(e -> uploadSelection(stage, manager, localPath, remotePath, localTable, remoteTable,
                status, busy, operationRunning, refreshLocal, refreshRemote));
        download.setOnAction(e -> downloadSelection(stage, manager, localPath, remotePath, localTable, remoteTable,
                status, busy, operationRunning, refreshLocal, refreshRemote));
        newFolder.setOnAction(e -> Dialogs.text(stage, "Create FTP folder", "Folder name:", "")
                .ifPresent(name -> runRemote(stage, manager, status, busy, operationRunning, "Creating folder…", () -> {
                    manager.makeDirectory(join(remotePath.getText(), name));
                }, refreshRemote)));
        rename.setOnAction(e -> renameSelection(stage, manager, remotePath, remoteTable,
                status, busy, operationRunning, refreshRemote));
        delete.setOnAction(e -> deleteSelection(stage, manager, remotePath, remoteTable,
                status, busy, operationRunning, refreshRemote));
        cancel.setOnAction(e -> {
            manager.cancelTransfer();
            status.setText("Cancelling transfer…");
        });

        HBox localHeader = new HBox(8, new Label("LOCAL"), localPath);
        HBox remoteHeader = new HBox(8, new Label("FTP SERVER"), remotePath);
        localHeader.setAlignment(Pos.CENTER_LEFT);
        remoteHeader.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(localPath, Priority.ALWAYS);
        HBox.setHgrow(remotePath, Priority.ALWAYS);
        VBox left = new VBox(8, localHeader, localTable);
        VBox right = new VBox(8, remoteHeader, remoteTable);
        left.getStyleClass().add("sftp-pane");
        right.getStyleClass().add("sftp-pane");
        VBox.setVgrow(localTable, Priority.ALWAYS);
        VBox.setVgrow(remoteTable, Priority.ALWAYS);
        SplitPane panes = new SplitPane(left, right);
        panes.setDividerPositions(.5);

        HBox toolbar = new HBox(7, refresh, upload, download, newFolder, rename, delete, busy, cancel, status);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(8));
        HBox.setHgrow(status, Priority.ALWAYS);
        BorderPane root = new BorderPane(panes);
        root.setBottom(toolbar);
        root.setPadding(new Insets(10));
        Scene scene = new Scene(root, 1100, 650);
        ThemeManager.styleScene(scene);
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> manager.cancelTransfer());

        localTable.setRowFactory(table -> {
            TableRow<Row> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && row.getItem() != null && row.getItem().directory()) {
                    Path path = Path.of(localPath.getText());
                    localPath.setText(row.getItem().name().equals("..")
                            ? (path.getParent() == null ? path.toString() : path.getParent().toString())
                            : path.resolve(row.getItem().name()).toString());
                    refreshLocal.run();
                }
            });
            return row;
        });
        remoteTable.setRowFactory(table -> {
            TableRow<Row> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && row.getItem() != null && row.getItem().directory()) {
                    String path = row.getItem().name().equals("..")
                            ? parent(remotePath.getText()) : join(remotePath.getText(), row.getItem().name());
                    remotePath.setText(path);
                    refreshRemote.run();
                }
            });
            return row;
        });
        installDragDrop(localTable, remoteTable, stage, manager, localPath, remotePath,
                status, busy, operationRunning, refreshLocal, refreshRemote);
        localPath.setOnAction(e -> refreshLocal.run());
        remotePath.setOnAction(e -> refreshRemote.run());
        stage.show();
        stage.toFront();
        refreshLocal.run();
        refreshRemote.run();
        return stage;
    }

    private static TableView<Row> createTable() {
        TableView<Row> table = new TableView<>();
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        TableColumn<Row, Row> name = new TableColumn<>("Name");
        name.setCellValueFactory(value -> new javafx.beans.property.ReadOnlyObjectWrapper<>(value.getValue()));
        name.setCellFactory(column -> new TableCell<>() {
            @Override protected void updateItem(Row item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                Ikon glyph = fileTypeIcon(item);
                var icon = Icons.icon(glyph, 17);
                icon.getStyleClass().add(item.directory() ? "ftp-entry-icon-folder" : "ftp-entry-icon-file");
                StackPane badge = new StackPane(icon);
                badge.getStyleClass().add("ftp-entry-icon-badge");
                Label label = new Label(item.name());
                label.getStyleClass().add("ftp-entry-name");
                HBox content = new HBox(9, badge, label);
                content.setAlignment(Pos.CENTER_LEFT);
                setGraphic(content);
                setText(null);
            }
        });
        name.setPrefWidth(280);
        TableColumn<Row, String> size = new TableColumn<>("Size");
        size.setCellValueFactory(value -> new javafx.beans.property.SimpleStringProperty(
                value.getValue().directory() ? "—" : humanSize(value.getValue().size())));
        size.setPrefWidth(90);
        TableColumn<Row, String> modified = new TableColumn<>("Modified");
        modified.setCellValueFactory(value -> new javafx.beans.property.SimpleStringProperty(value.getValue().modified()));
        modified.setPrefWidth(140);
        table.getColumns().setAll(name, size, modified);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        return table;
    }

    private static Ikon fileTypeIcon(Row row) {
        if (row.directory()) return Icons.FOLDER;
        String name = row.name();
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
        if (java.util.Set.of("png", "jpg", "jpeg", "gif", "svg", "webp", "bmp", "heic", "tif", "tiff").contains(extension))
            return Icons.IMAGE;
        if (java.util.Set.of("java", "kt", "js", "ts", "py", "c", "h", "cpp", "go", "rs", "sh",
                "xml", "json", "yaml", "yml", "toml", "md", "txt", "html", "css").contains(extension))
            return Icons.CODE;
        if (java.util.Set.of("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "rtf", "odt", "csv").contains(extension))
            return Icons.DOCUMENT;
        return Icons.FILE;
    }

    private static void loadLocal(Stage stage, TextField directory, TableView<Row> table, Label status,
                                  ProgressIndicator busy, AtomicBoolean running) {
        if (running.get()) return;
        String path = directory.getText();
        runIo(stage, status, busy, running, "Reading local folder…", () -> {
            Path base = Path.of(path).toAbsolutePath().normalize();
            if (!Files.isDirectory(base)) throw new IOException("Local folder does not exist: " + base);
            List<Row> rows = new ArrayList<>();
            if (base.getParent() != null) rows.add(new Row("..", true, 0, ""));
            try (var entries = Files.list(base)) {
                for (Path item : entries.toList()) {
                    rows.add(new Row(item.getFileName().toString(), Files.isDirectory(item),
                            Files.isRegularFile(item) ? Files.size(item) : 0,
                            Files.getLastModifiedTime(item).toInstant().atZone(ZoneId.systemDefault())
                                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))));
                }
            }
            rows.sort(java.util.Comparator.comparing(Row::directory).reversed()
                    .thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER));
            Platform.runLater(() -> table.setItems(FXCollections.observableArrayList(rows)));
        });
    }

    private static void loadRemote(Stage stage, FtpSessionManager manager, TextField directory,
                                   TableView<Row> table, Label status, ProgressIndicator busy,
                                   AtomicBoolean running) {
        if (running.get()) return;
        String path = directory.getText();
        runIo(stage, status, busy, running, "Reading FTP folder…", () -> {
            List<Row> rows = new ArrayList<>();
            String parent = parent(path);
            if (!path.equals("/") && !parent.equals(path)) rows.add(new Row("..", true, 0, ""));
            for (FtpSessionManager.Entry entry : manager.list(path)) {
                rows.add(new Row(entry.name(), entry.directory(), entry.size(), entry.modified() == null
                        ? "" : TIME.format(entry.modified())));
            }
            Platform.runLater(() -> table.setItems(FXCollections.observableArrayList(rows)));
        });
    }

    private static void uploadSelection(Stage stage, FtpSessionManager manager, TextField localPath,
                                       TextField remotePath, TableView<Row> localTable, TableView<Row> remoteTable,
                                       Label status, ProgressIndicator busy, AtomicBoolean running,
                                       Runnable refreshLocal, Runnable refreshRemote) {
        List<Row> selected = List.copyOf(localTable.getSelectionModel().getSelectedItems());
        if (selected.isEmpty() || selected.stream().anyMatch(Row::directory)) {
            Dialogs.warn(stage, "Select files to upload", "Select one or more files. Folder transfers are not available in this FTP view yet.");
            return;
        }
        String targets = selected.stream().map(row -> join(remotePath.getText(), row.name()))
                .collect(java.util.stream.Collectors.joining("\n"));
        if (!Dialogs.confirm(stage, "Confirm FTP upload", "Upload these local files to the FTP server? Existing remote files will be overwritten.\n\n" + targets)) return;
        runIo(stage, status, busy, running, "Uploading files…", () -> {
            for (Row row : selected) manager.upload(Path.of(localPath.getText()).resolve(row.name()), join(remotePath.getText(), row.name()));
        }, manager, refreshRemote);
    }

    private static void downloadSelection(Stage stage, FtpSessionManager manager, TextField localPath,
                                         TextField remotePath, TableView<Row> localTable, TableView<Row> remoteTable,
                                         Label status, ProgressIndicator busy, AtomicBoolean running,
                                         Runnable refreshLocal, Runnable refreshRemote) {
        List<Row> selected = List.copyOf(remoteTable.getSelectionModel().getSelectedItems());
        if (selected.isEmpty() || selected.stream().anyMatch(Row::directory)) {
            Dialogs.warn(stage, "Select files to download", "Select one or more files. Folder transfers are not available in this FTP view yet.");
            return;
        }
        String targets = selected.stream().map(row -> Path.of(localPath.getText()).resolve(row.name()).toString())
                .collect(java.util.stream.Collectors.joining("\n"));
        if (!Dialogs.confirm(stage, "Confirm FTP download", "Download these FTP files? Existing local files will be overwritten.\n\n" + targets)) return;
        runIo(stage, status, busy, running, "Downloading files…", () -> {
            for (Row row : selected) manager.download(join(remotePath.getText(), row.name()), Path.of(localPath.getText()).resolve(row.name()));
        }, manager, refreshLocal);
    }

    private static void renameSelection(Stage stage, FtpSessionManager manager, TextField remotePath,
                                       TableView<Row> remoteTable, Label status, ProgressIndicator busy,
                                       AtomicBoolean running, Runnable refreshRemote) {
        if (remoteTable.getSelectionModel().getSelectedItems().size() != 1) {
            Dialogs.warn(stage, "Select one FTP item", "Select exactly one remote item to rename.");
            return;
        }
        Row selected = remoteTable.getSelectionModel().getSelectedItem();
        Dialogs.text(stage, "Rename FTP item", "New name:", selected.name()).ifPresent(name -> {
            String source = join(remotePath.getText(), selected.name());
            String destination = join(remotePath.getText(), name);
            if (!Dialogs.confirm(stage, "Confirm rename", "Rename " + source + " to " + destination + "?")) return;
            runRemote(stage, manager, status, busy, running, "Renaming…", () -> {
                if (manager.exists(destination)) throw new IOException("The destination already exists: " + destination);
                manager.rename(source, destination);
            }, refreshRemote);
        });
    }

    private static void deleteSelection(Stage stage, FtpSessionManager manager, TextField remotePath,
                                        TableView<Row> remoteTable, Label status, ProgressIndicator busy,
                                        AtomicBoolean running, Runnable refreshRemote) {
        List<Row> selected = List.copyOf(remoteTable.getSelectionModel().getSelectedItems());
        if (selected.isEmpty() || selected.stream().anyMatch(row -> row.name().equals(".."))) return;
        String paths = selected.stream().map(row -> join(remotePath.getText(), row.name()))
                .collect(java.util.stream.Collectors.joining("\n"));
        if (!Dialogs.confirmDanger(stage, "Delete FTP item(s)?", "Delete these remote paths? This cannot be undone:\n" + paths, "Delete")) return;
        runRemote(stage, manager, status, busy, running, "Deleting…", () -> {
            for (Row row : selected) manager.delete(join(remotePath.getText(), row.name()));
        }, refreshRemote);
    }

    private static void installDragDrop(TableView<Row> localTable, TableView<Row> remoteTable, Stage stage,
                                        FtpSessionManager manager, TextField localPath, TextField remotePath,
                                        Label status, ProgressIndicator busy, AtomicBoolean running,
                                        Runnable refreshLocal, Runnable refreshRemote) {
        localTable.setOnDragDetected(event -> {
            List<File> files = localTable.getSelectionModel().getSelectedItems().stream()
                    .filter(row -> !row.directory()).map(row -> Path.of(localPath.getText()).resolve(row.name()).toFile()).toList();
            if (files.isEmpty()) return;
            Dragboard dragboard = localTable.startDragAndDrop(TransferMode.COPY);
            ClipboardContent content = new ClipboardContent();
            content.putFiles(files);
            dragboard.setContent(content);
            event.consume();
        });
        remoteTable.setOnDragOver(event -> {
            if (event.getDragboard().hasFiles()) event.acceptTransferModes(TransferMode.COPY);
            event.consume();
        });
        remoteTable.setOnDragDropped(event -> {
            List<File> files = event.getDragboard().getFiles();
            boolean accepted = !files.isEmpty() && files.stream().allMatch(File::isFile);
            if (accepted && Dialogs.confirm(stage, "Confirm FTP upload", "Upload dropped files to " + remotePath.getText() + "? Existing remote files may be overwritten.")) {
                runIo(stage, status, busy, running, "Uploading dropped files…", () -> {
                    for (File file : files) manager.upload(file.toPath(), join(remotePath.getText(), file.getName()));
                }, manager, refreshRemote);
            }
            event.setDropCompleted(accepted);
            event.consume();
        });
        remoteTable.setOnDragDetected(event -> {
            List<String> paths = remoteTable.getSelectionModel().getSelectedItems().stream()
                    .filter(row -> !row.directory()).map(row -> join(remotePath.getText(), row.name())).toList();
            if (paths.isEmpty()) return;
            Dragboard dragboard = remoteTable.startDragAndDrop(TransferMode.COPY);
            ClipboardContent content = new ClipboardContent();
            content.put(REMOTE_PATHS, paths);
            dragboard.setContent(content);
            event.consume();
        });
        localTable.setOnDragOver(event -> {
            if (event.getDragboard().hasContent(REMOTE_PATHS)) event.acceptTransferModes(TransferMode.COPY);
            event.consume();
        });
        localTable.setOnDragDropped(event -> {
            Object value = event.getDragboard().getContent(REMOTE_PATHS);
            if (!(value instanceof List<?> raw)) { event.setDropCompleted(false); return; }
            List<String> paths = raw.stream().filter(String.class::isInstance).map(String.class::cast).toList();
            if (paths.isEmpty()) { event.setDropCompleted(false); return; }
            String targets = paths.stream().map(remote -> Path.of(localPath.getText()).resolve(name(remote)).toString())
                    .collect(java.util.stream.Collectors.joining("\n"));
            if (Dialogs.confirm(stage, "Confirm FTP download", "Download the selected FTP files? Existing local files may be overwritten.\n\n" + targets)) {
                runIo(stage, status, busy, running, "Downloading dropped files…", () -> {
                    for (String remote : paths) manager.download(remote, Path.of(localPath.getText()).resolve(name(remote)));
                }, manager, refreshLocal);
            }
            event.setDropCompleted(true);
            event.consume();
        });
    }

    private static void runRemote(Stage stage, FtpSessionManager manager, Label status, ProgressIndicator busy,
                                 AtomicBoolean running, String message, IoAction action, Runnable afterSuccess) {
        runIo(stage, status, busy, running, message, action, manager, afterSuccess);
    }

    private static void runIo(Stage stage, Label status, ProgressIndicator busy, AtomicBoolean running,
                              String message, IoAction action) {
        runIo(stage, status, busy, running, message, action, null, null);
    }

    private static void runIo(Stage stage, Label status, ProgressIndicator busy, AtomicBoolean running,
                              String message, IoAction action, FtpSessionManager manager, Runnable afterSuccess) {
        if (!running.compareAndSet(false, true)) return;
        busy.setVisible(true);
        busy.setManaged(true);
        status.setText(message);
        Thread.ofVirtual().name("ftp-file-operation").start(() -> {
            String failureMessage = null;
            Exception failure = null;
            try {
                action.run();
            } catch (java.util.concurrent.CancellationException cancelled) {
                failureMessage = "Transfer cancelled";
            } catch (Exception error) {
                failureMessage = "Operation failed";
                failure = error;
            }
            String finalFailureMessage = failureMessage;
            Exception finalFailure = failure;
            Platform.runLater(() -> {
                busy.setVisible(false);
                busy.setManaged(false);
                running.set(false);
                if (finalFailure == null && finalFailureMessage == null) {
                    status.setText("Ready");
                    if (afterSuccess != null) afterSuccess.run();
                } else {
                    status.setText(finalFailureMessage);
                }
                if (finalFailure != null && stage.isShowing()) {
                    Dialogs.error(stage, "FTP operation failed",
                            "Wayfar could not complete the FTP operation. Check the server, permissions, and network, then retry.", finalFailure);
                }
            });
        });
    }

    private static String join(String parent, String child) {
        String base = parent == null || parent.isBlank() ? "/" : parent;
        return base.endsWith("/") ? base + child : base + "/" + child;
    }

    private static String parent(String path) {
        if (path == null || path.isBlank() || path.equals("/")) return "/";
        int slash = path.lastIndexOf('/');
        return slash <= 0 ? "/" : path.substring(0, slash);
    }

    private static String name(String remotePath) {
        int slash = remotePath.lastIndexOf('/');
        return slash < 0 ? remotePath : remotePath.substring(slash + 1);
    }

    private static String humanSize(long size) {
        if (size < 0) return "—";
        if (size < 1024) return size + " B";
        if (size < 1024 * 1024) return String.format("%.1f KB", size / 1024.0);
        if (size < 1024L * 1024L * 1024L) return String.format("%.1f MB", size / (1024.0 * 1024.0));
        return String.format("%.1f GB", size / (1024.0 * 1024.0 * 1024.0));
    }

    @FunctionalInterface
    private interface IoAction { void run() throws Exception; }
}
