package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.paths.PathMemory;
import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.edit.RemoteEditSession;
import africa.jopen.wayfar.session.SessionManager;
import africa.jopen.wayfar.session.SessionState;
import africa.jopen.wayfar.settings.AppSettings;
import africa.jopen.wayfar.sftp.Permissions;
import africa.jopen.wayfar.sftp.TransferQueue;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.Node;
import javafx.scene.layout.*;
import javafx.scene.input.TransferMode;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import org.apache.sshd.sftp.client.SftpClient;

import java.io.InputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.File;
import java.nio.file.*;
import java.util.Comparator;
import java.util.List;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** Practical dual-pane local/remote SFTP browser. Operations run on virtual threads. */
public final class SftpWindow {
    /** Stage property set by the main window when closing for logout/exit without prompting. */
    public static final String FORCE_CLOSE_KEY = "wayfar.sftp.forceClose";
    private static final DataFormat REMOTE_PATHS=new DataFormat("application/x-wayfar-remote-paths");
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());
    private SftpWindow() {}

    public static Stage open(SessionManager manager, Profile profile, AppSettings settings) {
        return open(manager, profile, settings, path -> { });
    }

    public static Stage open(SessionManager manager, Profile profile, AppSettings settings,
                             Consumer<String> openTerminalAtRemotePath) {
        Stage stage = new Stage();
        // Session windows are intentionally independent top-level windows. An owned
        // stage always stacks above its owner on macOS and Windows, which blocks the
        // main window and makes switching between Terminal and SFTP impossible.
        ThemeManager.applyIcon(stage);
        stage.setTitle("SFTP — " + profile.target());
        stage.setMinWidth(850); stage.setMinHeight(480);
        String localStart = profile.sftp.defaultLocalDir == null || profile.sftp.defaultLocalDir.isBlank()
                ? System.getProperty("user.home") : profile.sftp.defaultLocalDir;
        String remoteStart = profile.sftp.defaultRemoteDir == null || profile.sftp.defaultRemoteDir.isBlank()
                ? "." : profile.sftp.defaultRemoteDir;
        PathMemory.Store memoryStore = new PathMemory.Store(AppPaths.defaultPaths());
        PathMemory memory = memoryStore.load(profile.id);
        if (profile.sftp.restoreLastFolders) {
            if (memory.lastLocal != null && !memory.lastLocal.isBlank()) localStart = memory.lastLocal;
            if (memory.lastRemote != null && !memory.lastRemote.isBlank()) remoteStart = memory.lastRemote;
        }
        TextField localPath = new TextField(localStart), remotePath = new TextField(remoteStart);
        ComboBox<String> localHistory = new ComboBox<>(), remoteHistory = new ComboBox<>();
        localHistory.setPromptText("Recent local paths");
        remoteHistory.setPromptText("Recent remote paths");
        localHistory.getItems().setAll(memory.recents(false).stream().map(r -> r.path).toList());
        remoteHistory.getItems().setAll(memory.recents(true).stream().map(r -> r.path).toList());
        TableView<Entry> localTable = table(), remoteTable = table();
        CheckBox hidden = new CheckBox("Hidden files");
        hidden.setSelected(profile.sftp.showHiddenFiles);
        Label status = new Label("Ready");
        ProgressBar transferProgress = new ProgressBar(0);
        transferProgress.setPrefWidth(150);
        transferProgress.setVisible(false);
        ObservableList<String> queueItems = FXCollections.observableArrayList();
        ListView<String> queueView = new ListView<>(queueItems);
        queueView.setPrefHeight(85);
        queueView.setPlaceholder(new Label("Dropped folders and files are queued here in first-in, first-out order."));
        TransferQueue transferQueue = new TransferQueue(new TransferQueue.Listener() {
            @Override public void queueChanged(List<TransferQueue.Job> jobs) {
                List<String> labels = jobs.stream().map(SftpWindow::queueLabel).toList();
                onFx(() -> queueItems.setAll(labels));
            }
            @Override public void jobStateChanged(TransferQueue.Job job) {
                onFx(() -> {
                    switch (job.state()) {
                        case RUNNING -> { status.setText(job.label()); transferProgress.setVisible(true); }
                        case COMPLETED -> status.setText("Completed: " + job.label());
                        case CANCELLED -> status.setText("Cancelled: " + job.label());
                        case FAILED -> {
                            status.setText("Failed: " + job.label());
                            if (job.error() != null && stage.isShowing())
                                Dialogs.error(stage, "Transfer failed",
                                        "The transfer \"" + job.label() + "\" could not be completed. "
                                                + "Any transfers queued after it will continue.", job.error());
                        }
                        case QUEUED -> { }
                    }
                });
            }
            @Override public void jobProgress(TransferQueue.Job job, double value) {
                onFx(() -> {
                    if (job.state() != TransferQueue.State.RUNNING) return;
                    transferProgress.setVisible(true);
                    transferProgress.setProgress(value < 0 ? ProgressBar.INDETERMINATE_PROGRESS : value);
                    status.setText(job.label() + (value < 0 ? " — working…" : " — " + Math.round(value * 100) + "%"));
                });
            }
            @Override public void idle() {
                onFx(() -> {
                    status.setText("Ready");
                    transferProgress.setVisible(false);
                    transferProgress.setProgress(0);
                });
            }
        });
        Button cancelTransfer = new Button("Cancel current");
        cancelTransfer.setTooltip(new Tooltip("Cancel only the transfer that is running now; queued transfers stay queued"));
        cancelTransfer.setOnAction(e -> transferQueue.cancelCurrent());
        Button clearFinished = new Button("Clear finished");
        clearFinished.setTooltip(new Tooltip("Remove completed, failed and cancelled entries from the queue list"));
        clearFinished.setOnAction(e -> transferQueue.clearFinished());
        ProgressIndicator progress = new ProgressIndicator();
        progress.setMaxSize(18, 18); progress.setVisible(false); progress.setManaged(false);
        Runnable refreshLocal = () -> Platform.runLater(() -> {
            String requestedPath=localPath.getText();
            boolean showHidden=hidden.isSelected();
            async(stage, status, progress, () -> {
            Path path = Path.of(requestedPath).toAbsolutePath().normalize();
            List<Entry> entries;
            try (var files = Files.list(path)) {
                entries = files.filter(p -> showHidden || !p.getFileName().toString().startsWith("."))
                        .map(p -> {
                            boolean directory=Files.isDirectory(p), link=Files.isSymbolicLink(p);
                            try {
                                long size = directory ? -1 : Files.size(p);
                                Instant modified = Files.getLastModifiedTime(p).toInstant();
                                return new Entry(p.getFileName().toString(), directory, link, size, modified);
                            } catch (IOException error) {
                                throw new java.io.UncheckedIOException(error);
                            }
                        })
                        .sorted(Comparator.comparing(Entry::directory).reversed().thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER)).toList();
            }
            synchronized (memory) { memory.record(path.toString(), false); memoryStore.save(profile.id, memory); }
            Platform.runLater(() -> { localPath.setText(path.toString()); localTable.getItems().setAll(entries);
                if(!localHistory.getItems().contains(path.toString()))localHistory.getItems().add(0,path.toString()); });
            });
        });
        Runnable refreshRemote = () -> Platform.runLater(() -> {
            String path = normalizeRemote(remotePath.getText());
            boolean showHidden=hidden.isSelected();
            async(stage, status, progress, () -> {
            try (SftpClient sftp = manager.openSftpChannel()) {
                List<Entry> entries = new java.util.ArrayList<>();
                for (SftpClient.DirEntry item : sftp.readDir(path)) {
                    String name = item.getFilename();
                    if (name.equals(".") || name.equals("..") || (!showHidden && name.startsWith("."))) continue;
                    var attr = item.getAttributes();
                    entries.add(new Entry(name, attr.isDirectory(), attr.isSymbolicLink(),
                            attr.getSize(), attr.getModifyTime() == null ? null : attr.getModifyTime().toInstant()));
                }
                entries.sort(Comparator.comparing(Entry::directory).reversed().thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
                synchronized (memory) { memory.record(path, true); memoryStore.save(profile.id, memory); }
                Platform.runLater(() -> { remotePath.setText(path); remoteTable.getItems().setAll(entries);
                    if(!remoteHistory.getItems().contains(path))remoteHistory.getItems().add(0,path); });
            }
            });
        });
        Button localBrowse = new Button("Choose folder…");
        localBrowse.setOnAction(e -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setInitialDirectory(Files.isDirectory(Path.of(localPath.getText())) ? Path.of(localPath.getText()).toFile() : Path.of(System.getProperty("user.home")).toFile());
            var chosen = chooser.showDialog(stage); if (chosen != null) { localPath.setText(chosen.toString()); refreshLocal.run(); }
        });
        Button localUp = new Button("↑"); localUp.setTooltip(new Tooltip("Parent folder"));
        localUp.setOnAction(e -> { Path p=Path.of(localPath.getText()).getParent(); if(p!=null){localPath.setText(p.toString());refreshLocal.run();} });
        Button remoteUp = new Button("↑"); remoteUp.setTooltip(new Tooltip("Parent folder"));
        remoteUp.setOnAction(e -> { remotePath.setText(parentRemote(remotePath.getText())); refreshRemote.run(); });
        Button lrefresh = Icons.button(Icons.REFRESH,"Refresh local",refreshLocal);
        Button rrefresh = Icons.button(Icons.REFRESH,"Refresh remote",refreshRemote);
        Button upload = Icons.labelled(Icons.UPLOAD,"Upload →");
        Button download = Icons.labelled(Icons.DOWNLOAD,"← Download");
        Button resumeUpload = new Button("Resume upload");
        Button resumeDownload = new Button("Resume download");
        upload.setOnAction(e -> transfer(stage, status, progress, transferQueue, localPath, remotePath, localTable, remoteTable, manager, true, false, refreshRemote));
        download.setOnAction(e -> transfer(stage, status, progress, transferQueue, localPath, remotePath, localTable, remoteTable, manager, false, false, refreshLocal));
        resumeUpload.setOnAction(e -> transfer(stage,status,progress,transferQueue,localPath,remotePath,localTable,remoteTable,manager,true,true,refreshRemote));
        resumeDownload.setOnAction(e -> transfer(stage,status,progress,transferQueue,localPath,remotePath,localTable,remoteTable,manager,false,true,refreshLocal));
        Button mkdir = new Button("New folder"); mkdir.setOnAction(e -> {
            Dialogs.text(stage,"New remote folder","Folder name:","").ifPresent(name ->
                    {String base=remotePath.getText();async(stage,status,progress,()->{try(SftpClient s=manager.openSftpChannel()){s.mkdir(joinRemote(base,name));}refreshRemote.run();});});
        });
        Button rename = new Button("Rename"); rename.setOnAction(e -> {
            if(remoteTable.getSelectionModel().getSelectedItems().size()!=1){Dialogs.warn(stage,"Select one item","Select exactly one remote item to rename.");return;}
            Entry selected=remoteTable.getSelectionModel().getSelectedItem(); if(selected==null)return;
            Dialogs.text(stage,"Rename remote item","New name:",selected.name()).ifPresent(name ->
                    {
                        String source=joinRemote(remotePath.getText(),selected.name());
                        String destination=joinRemote(remotePath.getText(),name);
                        if(!Dialogs.confirm(stage,"Confirm rename","Rename "+source+" to "+destination+
                                "? If the destination exists, it may be replaced."))return;
                        async(stage,status,progress,()->{try(SftpClient s=manager.openSftpChannel()){s.rename(source,destination);}refreshRemote.run();});
                    });
        });
        Button delete = new Button("Delete"); delete.setOnAction(e -> {
            List<Entry> selected=List.copyOf(remoteTable.getSelectionModel().getSelectedItems()); if(selected.isEmpty())return;
            String paths=selected.stream().map(item->joinRemote(remotePath.getText(),item.name())).collect(java.util.stream.Collectors.joining("\n"));
            String base=remotePath.getText();
            if(!Dialogs.confirmDanger(stage,"Delete remote item(s)?","Delete these paths? This cannot be undone:\n"+paths,"Delete"))return;
            async(stage,status,progress,()->{try(SftpClient s=manager.openSftpChannel()){for(Entry item:selected)deleteRemoteTree(s,joinRemote(base,item.name()));}refreshRemote.run();});
        });
        Button permissions = new Button("Permissions…");
        permissions.setOnAction(e -> changePermissions(stage,status,progress,remotePath,remoteTable,manager));
        MenuItem editRemote=new MenuItem("Edit remote file…");
        editRemote.setGraphic(Icons.icon(Icons.EDIT,14));
        editRemote.setOnAction(e->editRemoteFile(stage,status,remotePath,remoteTable,manager,profile,settings,null));
        MenuItem openWith=new MenuItem("Open with…");
        openWith.setGraphic(Icons.icon(Icons.FOLDER_OPEN,14));
        openWith.setOnAction(e->{
            Entry selected=remoteTable.getSelectionModel().getSelectedItem();
            if(selected==null||selected.directory()||selected.symlink())return;
            String preferred=profile.sftp.editorCommand==null||profile.sftp.editorCommand.isBlank()
                    ?settings.editorCommand:profile.sftp.editorCommand;
            Dialogs.text(stage,"Open remote copy with","Editor command (use {file} for the path):",preferred)
                    .ifPresent(command->editRemoteFile(stage,status,remotePath,remoteTable,manager,profile,settings,command));
        });
        MenuItem localOpen = new MenuItem("Open folder");
        localOpen.setGraphic(Icons.icon(Icons.FOLDER_OPEN,14));
        localOpen.setOnAction(e -> {
            Entry item=localTable.getSelectionModel().getSelectedItem();
            if(item!=null&&item.directory()){localPath.setText(Path.of(localPath.getText()).resolve(item.name()).toString());refreshLocal.run();}
        });
        MenuItem localCreate = new MenuItem("New folder…");
        localCreate.setGraphic(Icons.icon(Icons.FOLDER_PLUS,14));
        localCreate.setOnAction(e -> Dialogs.text(stage,"Create local folder","Folder name:","").ifPresent(name ->{
                String base=localPath.getText();
                async(stage,status,progress,()->{Files.createDirectory(Path.of(base).resolve(name));refreshLocal.run();});}));
        MenuItem localRename=new MenuItem("Rename…");
        localRename.setGraphic(Icons.icon(Icons.EDIT,14));
        localRename.setOnAction(e->{
            if(localTable.getSelectionModel().getSelectedItems().size()!=1){Dialogs.warn(stage,"Select one item","Select exactly one local item to rename.");return;}
            Entry item=localTable.getSelectionModel().getSelectedItem();
            Path source=Path.of(localPath.getText()).resolve(item.name());
            Dialogs.text(stage,"Rename local item","New name:",item.name()).ifPresent(name->{
                Path target=source.resolveSibling(name);
                if(!Dialogs.confirm(stage,"Confirm rename","Rename "+source+" to "+target+"? If the destination exists, it will be replaced."))return;
                async(stage,status,progress,()->{Files.move(source,target,StandardCopyOption.REPLACE_EXISTING);refreshLocal.run();});
            });
        });
        MenuItem localDelete=new MenuItem("Delete");
        localDelete.setGraphic(Icons.icon(Icons.DELETE,14));
        localDelete.setOnAction(e->{
            List<Entry> selected=List.copyOf(localTable.getSelectionModel().getSelectedItems());if(selected.isEmpty())return;
            String base=localPath.getText();
            String paths=selected.stream().map(item->Path.of(base).resolve(item.name()).toString()).collect(java.util.stream.Collectors.joining("\n"));
            if(!Dialogs.confirmDanger(stage,"Delete local item(s)?","Delete these local paths? This cannot be undone:\n"+paths,"Delete"))return;
            async(stage,status,progress,()->{for(Entry item:selected)deleteLocalTree(Path.of(base).resolve(item.name()));refreshLocal.run();});
        });
        MenuItem localCopyPath = new MenuItem("Copy path");
        localCopyPath.setOnAction(e -> {
            Entry item=localTable.getSelectionModel().getSelectedItem();
            String path=item==null?localPath.getText():Path.of(localPath.getText()).resolve(item.name()).toString();
            ClipboardContent content=new ClipboardContent();content.putString(path);Clipboard.getSystemClipboard().setContent(content);
        });
        MenuItem localUpload=new MenuItem("Upload selected…");localUpload.setOnAction(e->upload.fire());
        localUpload.setGraphic(Icons.icon(Icons.UPLOAD,14));
        MenuItem localRefresh=new MenuItem("Refresh");localRefresh.setOnAction(e->lrefresh.fire());
        ContextMenu localMenu=new ContextMenu(localOpen,new SeparatorMenuItem(),localCreate,localRename,
                localDelete,new SeparatorMenuItem(),localUpload,localCopyPath,new SeparatorMenuItem(),localRefresh);
        localMenu.setOnShowing(e->{
            Entry item=localTable.getSelectionModel().getSelectedItem();
            localOpen.setDisable(item==null||!item.directory());
            localCopyPath.setDisable(item==null);
            localUpload.setDisable(localTable.getSelectionModel().getSelectedItems().isEmpty());
            localRename.setDisable(localTable.getSelectionModel().getSelectedItems().size()!=1);
            localDelete.setDisable(localTable.getSelectionModel().getSelectedItems().isEmpty());
        });
        MenuItem remoteCopyPath=new MenuItem("Copy remote path");
        remoteCopyPath.setOnAction(e->{Entry item=remoteTable.getSelectionModel().getSelectedItem();String p=item==null?remotePath.getText():joinRemote(remotePath.getText(),item.name());ClipboardContent content=new ClipboardContent();content.putString(p);Clipboard.getSystemClipboard().setContent(content);});
        MenuItem remoteTerminal = new MenuItem("Open terminal here");
        remoteTerminal.setGraphic(Icons.icon(Icons.TERMINAL, 14));
        remoteTerminal.setOnAction(e -> openTerminalAtRemotePath.accept(remotePath.getText()));
        MenuItem remoteRefresh=new MenuItem("Refresh");
        remoteRefresh.setOnAction(e->rrefresh.fire());
        MenuItem remoteDownload=new MenuItem("Download…");
        remoteDownload.setOnAction(e->download.fire());
        remoteDownload.setGraphic(Icons.icon(Icons.DOWNLOAD,14));
        MenuItem remoteResume=new MenuItem("Resume download…");
        remoteResume.setOnAction(e->resumeDownload.fire());
        MenuItem remoteNewFolder=new MenuItem("New remote folder…");
        remoteNewFolder.setGraphic(Icons.icon(Icons.FOLDER_PLUS,14));
        MenuItem remoteUpload=new MenuItem("Upload selected local item…");
        remoteUpload.setGraphic(Icons.icon(Icons.UPLOAD,14));
        MenuItem remoteRename=new MenuItem("Rename…");
        remoteRename.setGraphic(Icons.icon(Icons.EDIT,14));
        MenuItem remotePermissions=new MenuItem("Change permissions…");
        remotePermissions.setGraphic(Icons.icon(Icons.LOCK,14));
        MenuItem remoteDelete=new MenuItem("Delete");
        remoteDelete.setGraphic(Icons.icon(Icons.DELETE,14));
        ContextMenu remoteMenu=new ContextMenu(remoteNewFolder,new SeparatorMenuItem(),
                editRemote,openWith,remoteDownload,remoteResume,remoteUpload,
                new SeparatorMenuItem(),remoteTerminal,
                new SeparatorMenuItem(),remoteRename,remotePermissions,remoteDelete,remoteCopyPath,new SeparatorMenuItem(),remoteRefresh);
        remoteNewFolder.setOnAction(e->mkdir.fire());
        remoteUpload.setOnAction(e->upload.fire());
        remoteRename.setOnAction(e->rename.fire());
        remotePermissions.setOnAction(e->permissions.fire());
        remoteDelete.setOnAction(e->delete.fire());
        remoteMenu.setOnShowing(e->{
            boolean selected=!remoteTable.getSelectionModel().getSelectedItems().isEmpty();
            boolean one=remoteTable.getSelectionModel().getSelectedItems().size()==1;
            Entry item=remoteTable.getSelectionModel().getSelectedItem();
            editRemote.setDisable(!one||item==null||item.directory()||item.symlink());
            openWith.setDisable(!one||item==null||item.directory()||item.symlink());
            remoteDownload.setDisable(!selected);remoteResume.setDisable(!selected);
            remoteUpload.setDisable(localTable.getSelectionModel().getSelectedItems().isEmpty());
            remoteRename.setDisable(!one);remotePermissions.setDisable(!selected);
            remoteDelete.setDisable(!selected);remoteCopyPath.setDisable(!one);
        });
        Button remoteTerminalButton = Icons.button(Icons.TERMINAL, "Open a new terminal at this remote folder",
                () -> openTerminalAtRemotePath.accept(remotePath.getText()));
        HBox localToolbar = new HBox(6, localUp,localBrowse,lrefresh,localPath,localHistory);
        HBox remoteToolbar = new HBox(6, remoteUp,rrefresh,remotePath,remoteHistory,remoteTerminalButton,hidden);
        HBox.setHgrow(localPath,Priority.ALWAYS); HBox.setHgrow(remotePath,Priority.ALWAYS);
        HBox localHeading=new HBox(8,new Label("LOCAL"),new Label("This computer"));localHeading.getStyleClass().add("sftp-pane-heading");
        HBox remoteHeading=new HBox(8,new Label("REMOTE"),new Label(manager.profile().target()));remoteHeading.getStyleClass().add("sftp-pane-heading");
        VBox localPane=new VBox(8,localHeading,localToolbar,localTable);localPane.getStyleClass().add("sftp-pane");
        VBox remotePane=new VBox(8,remoteHeading,remoteToolbar,remoteTable);remotePane.getStyleClass().add("sftp-pane");
        localPane.setOnMousePressed(e->focusPane(localPane,remotePane));
        remotePane.setOnMousePressed(e->focusPane(remotePane,localPane));
        localTable.focusedProperty().addListener((o,a,b)->{if(b)focusPane(localPane,remotePane);});
        remoteTable.focusedProperty().addListener((o,a,b)->{if(b)focusPane(remotePane,localPane);});
        localPath.focusedProperty().addListener((o,a,b)->{if(b)focusPane(localPane,remotePane);});
        remotePath.focusedProperty().addListener((o,a,b)->{if(b)focusPane(remotePane,localPane);});
        installContextMenu(localTable,localMenu);
        installContextMenu(remoteTable,remoteMenu);
        VBox.setVgrow(localTable,Priority.ALWAYS); VBox.setVgrow(remoteTable,Priority.ALWAYS);
        VBox left=localPane;
        VBox right=remotePane;
        SplitPane panes=new SplitPane(left,right); panes.setDividerPositions(.5);
        FlowPane actions=new FlowPane(7,5,upload,download,resumeUpload,resumeDownload,mkdir,rename,delete,
                progress,transferProgress,cancelTransfer,clearFinished,status); actions.setPadding(new Insets(8));
        Label queueHint = new Label("Transfer queue — newest drops wait until the current transfer finishes");
        queueHint.getStyleClass().add("muted");
        VBox bottom = new VBox(5, actions, queueHint, queueView);
        BorderPane root=new BorderPane(panes); root.setBottom(bottom); root.setPadding(new Insets(10));
        Scene scene=new Scene(root,1100,650);
        ThemeManager.styleScene(scene);
        stage.setScene(scene);
        javafx.beans.value.ChangeListener<SessionState> sessionListener=(obs,previous,current)->{
            if(current!=SessionState.CONNECTED){
                RemoteEditSession.discardFor(manager);
                Platform.runLater(()->status.setText("Connection lost — discarded remote edit copies."));
            }
        };
        manager.stateProperty().addListener(sessionListener);
        stage.setOnCloseRequest(e -> {
            boolean force = Boolean.TRUE.equals(stage.getProperties().get(FORCE_CLOSE_KEY));
            int active = transferQueue.activeCount();
            if (!force && active > 0 && !Dialogs.confirm(stage, "Transfers are still running",
                    active + " queued or running transfer(s) will be cancelled if this window closes. "
                            + "Close and cancel them?")) {
                e.consume();
                return;
            }
            transferQueue.cancelAll();
            manager.stateProperty().removeListener(sessionListener);
        });
        localTable.setRowFactory(tv->{TableRow<Entry> row=new TableRow<>();row.setOnMouseClicked(e->{if(e.getClickCount()==2&&row.getItem()!=null&&row.getItem().directory()){localPath.setText(Path.of(localPath.getText()).resolve(row.getItem().name()).toString());refreshLocal.run();}});return row;});
        remoteTable.setRowFactory(tv->{TableRow<Entry> row=new TableRow<>();row.setOnMouseClicked(e->{if(e.getClickCount()==2&&row.getItem()!=null&&row.getItem().directory()){remotePath.setText(joinRemote(remotePath.getText(),row.getItem().name()));refreshRemote.run();}});return row;});
        installDragAndDrop(stage,localTable,remoteTable,localPath,remotePath,manager,transferQueue,
                progress,status,refreshLocal,refreshRemote);
        hidden.selectedProperty().addListener((o,a,b)->{profile.sftp.showHiddenFiles=b;refreshLocal.run();refreshRemote.run();});
        localHistory.setOnAction(e->{if(localHistory.getValue()!=null){localPath.setText(localHistory.getValue());refreshLocal.run();}});
        remoteHistory.setOnAction(e->{if(remoteHistory.getValue()!=null){remotePath.setText(remoteHistory.getValue());refreshRemote.run();}});
        localPath.setOnAction(e->refreshLocal.run()); remotePath.setOnAction(e->refreshRemote.run());
        stage.show(); stage.toFront(); focusPane(localPane,remotePane); localTable.requestFocus(); refreshLocal.run(); refreshRemote.run();
        return stage;
    }

    private static void focusPane(Pane focused,Pane other) {
        focused.getStyleClass().remove("sftp-pane-focused");
        focused.getStyleClass().add("sftp-pane-focused");
        other.getStyleClass().remove("sftp-pane-focused");
    }

    private static void installContextMenu(TableView<Entry> table,ContextMenu menu) {
        table.setContextMenu(menu);
        table.addEventHandler(ContextMenuEvent.CONTEXT_MENU_REQUESTED,event->{
            Node node=event.getPickResult().getIntersectedNode();
            while(node!=null&&!(node instanceof TableRow<?>))node=node.getParent();
            if(node instanceof TableRow<?> row&&row.getItem() instanceof Entry item
                    &&!table.getSelectionModel().getSelectedItems().contains(item)) {
                table.getSelectionModel().clearSelection();
                table.getSelectionModel().select(item);
            }
        });
    }

    private static void changePermissions(Stage stage,Label status,ProgressIndicator progress,TextField remotePath,
                                          TableView<Entry> table,SessionManager manager) {
        List<Entry> selected=List.copyOf(table.getSelectionModel().getSelectedItems());
        if(selected.isEmpty())return;
        String base=remotePath.getText();
        Thread.ofVirtual().start(()->{
            try(SftpClient client=manager.openSftpChannel()) {
                String firstPath=joinRemote(base,selected.getFirst().name());
                SftpClient.Attributes first=client.lstat(firstPath);
                Platform.runLater(()->{
                    String paths=selected.stream().map(item->joinRemote(base,item.name()))
                            .collect(java.util.stream.Collectors.joining("\n"));
                    Dialogs.text(stage,"Remote permissions",
                            "Set POSIX mode (octal) for:\n"+paths+"\nOwner / group / everyone",
                            Permissions.octal(first.getPermissions())).ifPresent(value->{
                        final int mode;
                        try{mode=Permissions.parseOctal(value);}
                        catch(IllegalArgumentException invalid){Dialogs.warn(stage,"Invalid permissions",invalid.getMessage());return;}
                        String confirmation=Permissions.isDangerous(mode)
                                ?"Mode "+Permissions.octal(mode)+" grants write access to everyone. "
                                :"Set remote mode to "+Permissions.octal(mode)+". ";
                        confirmation+="Apply to these remote paths?\n"+paths;
                        if(!Dialogs.confirmDanger(stage,Permissions.isDangerous(mode)
                                ?"World-writable permission":"Confirm permission change",confirmation,"Apply permissions"))return;
                        async(stage,status,progress,()->{
                            try(SftpClient s=manager.openSftpChannel()){
                                for(Entry item:selected){
                                     String path=joinRemote(base,item.name());
                                    SftpClient.Attributes attrs=s.lstat(path);
                                    attrs.setPermissions(Permissions.permissionBits(mode));
                                    s.setStat(path,attrs);
                                }
                            }
                        });
                    });
                });
            }catch(Exception error){
                Platform.runLater(()->Dialogs.error(stage,"Could not read permissions",
                        "The selected remote permissions could not be loaded. Check the connection and file access.",error));
            }
        });
    }

    private static void installDragAndDrop(Stage stage,TableView<Entry> localTable,TableView<Entry> remoteTable,
                                           TextField localPath,TextField remotePath,SessionManager manager,
                                           TransferQueue queue,ProgressIndicator progress,Label status,
                                           Runnable refreshLocal,Runnable refreshRemote) {
        localTable.setOnDragDetected(event->{
            List<Entry> selected=List.copyOf(localTable.getSelectionModel().getSelectedItems());
            if(selected.isEmpty())return;
            Dragboard drag=localTable.startDragAndDrop(TransferMode.COPY);
            ClipboardContent content=new ClipboardContent();
            content.putFiles(selected.stream().map(item->Path.of(localPath.getText()).resolve(item.name()).toFile()).toList());
            drag.setContent(content);event.consume();
        });
        remoteTable.setOnDragDetected(event->{
            List<Entry> selected=List.copyOf(remoteTable.getSelectionModel().getSelectedItems());
            if(selected.isEmpty())return;
            Dragboard drag=remoteTable.startDragAndDrop(TransferMode.COPY);
            ClipboardContent content=new ClipboardContent();
            String encoded=selected.stream().map(item->joinRemote(remotePath.getText(),item.name()))
                    .map(path->java.util.Base64.getUrlEncoder().withoutPadding()
                            .encodeToString(path.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                    .collect(java.util.stream.Collectors.joining("\n"));
            content.put(REMOTE_PATHS,encoded);drag.setContent(content);event.consume();
        });
        localTable.setOnDragOver(event->{
            Dragboard drag=event.getDragboard();
            if(drag.hasFiles()||drag.hasContent(REMOTE_PATHS))event.acceptTransferModes(TransferMode.COPY);
            event.consume();
        });
        remoteTable.setOnDragOver(event->{
            if(event.getDragboard().hasFiles())event.acceptTransferModes(TransferMode.COPY);
            event.consume();
        });
        localTable.setOnDragDropped(event->{
            Dragboard drag=event.getDragboard();
            Path target=localDropDirectory(event,localTable,localPath.getText());
            boolean completed=false;
            if(drag.hasContent(REMOTE_PATHS)) {
                try {
                    String encoded=(String)drag.getContent(REMOTE_PATHS);
                    List<String> paths=java.util.Arrays.stream(encoded.split("\n"))
                            .filter(value->!value.isBlank()).map(value->new String(
                                    java.util.Base64.getUrlDecoder().decode(value),java.nio.charset.StandardCharsets.UTF_8)).toList();
                    enqueueRemoteDownloads(stage,queue,manager,paths,target,refreshLocal);
                    completed=true;
                }catch(RuntimeException error){Dialogs.error(stage,"Drop failed","The remote file selection could not be read.",error);}
            } else if(drag.hasFiles()) {
                List<Path> sources=drag.getFiles().stream().map(File::toPath).toList();
                localToLocalDrop(stage,status,progress,sources,target,refreshLocal);
                completed=true;
            }
            event.setDropCompleted(completed);event.consume();
        });
        remoteTable.setOnDragDropped(event->{
            Dragboard drag=event.getDragboard();boolean completed=false;
            if(drag.hasFiles()) {
                String target=remoteDropDirectory(event,remoteTable,remotePath.getText());
                enqueueLocalUploads(stage,queue,manager,drag.getFiles().stream().map(File::toPath).toList(),target.toString(),refreshRemote);
                completed=true;
            }
            event.setDropCompleted(completed);event.consume();
        });
    }

    private static Path localDropDirectory(DragEvent event,TableView<Entry> table,String current) {
        Entry item=entryAt(event,table);
        Path base=Path.of(current);
        return item!=null&&item.directory()?base.resolve(item.name()):base;
    }

    private static String remoteDropDirectory(DragEvent event,TableView<Entry> table,String current) {
        Entry item=entryAt(event,table);
        return item!=null&&item.directory()?joinRemote(current,item.name()):current;
    }

    private static Entry entryAt(DragEvent event,TableView<Entry> table) {
        Node node=event.getPickResult().getIntersectedNode();
        while(node!=null&&!(node instanceof TableRow<?>))node=node.getParent();
        return node instanceof TableRow<?> row&&row.getItem() instanceof Entry item?item:null;
    }

    private static void enqueueLocalUploads(Stage stage,TransferQueue queue,SessionManager manager,
                                            List<Path> sources,String remoteDirectory,Runnable refreshRemote) {
        if(sources.isEmpty())return;
        String details=sources.stream().map(path->path+"  →  "+joinRemote(remoteDirectory,path.getFileName().toString()))
                .collect(java.util.stream.Collectors.joining("\n"));
        if(!Dialogs.confirm(stage,"Upload dropped item(s)?",
                "Queue these uploads? Matching remote files will be replaced; dropped folders are copied recursively.\n"+details))return;
        for(Path source:sources) {
            String remote=joinRemote(remoteDirectory,source.getFileName().toString());
            queue.enqueue("Upload "+source.getFileName(),context->{
                try(SftpClient sftp=manager.openSftpChannel()) {
                    context.onCancel(()->{try{sftp.close();}catch(IOException ignored){}});
                    uploadTree(sftp,source,remote,context::isCancelled,context::progress,false);
                    Platform.runLater(refreshRemote);
                }
            });
        }
    }

    private static void enqueueRemoteDownloads(Stage stage,TransferQueue queue,SessionManager manager,
                                               List<String> remotePaths,Path localDirectory,Runnable refreshLocal) {
        if(remotePaths.isEmpty())return;
        String details=remotePaths.stream().map(path->path+"  →  "+localDirectory.resolve(remoteName(path)))
                .collect(java.util.stream.Collectors.joining("\n"));
        if(!Dialogs.confirm(stage,"Download dropped item(s)?",
                "Queue these downloads? Existing local files will be replaced.\n"+details))return;
        for(String remote:remotePaths) {
            Path local=localDirectory.resolve(remoteName(remote));
            queue.enqueue("Download "+remoteName(remote),context->{
                try(SftpClient sftp=manager.openSftpChannel()) {
                    context.onCancel(()->{try{sftp.close();}catch(IOException ignored){}});
                    downloadTree(sftp,remote,local,context::isCancelled,context::progress,false);
                    Platform.runLater(refreshLocal);
                }
            });
        }
    }

    private static String remoteName(String remote) {
        int slash=remote.lastIndexOf('/');
        return slash<0?remote:remote.substring(slash+1);
    }

    private static void localToLocalDrop(Stage stage,Label status,ProgressIndicator progress,List<Path> sources,
                                         Path targetDirectory,Runnable refreshLocal) {
        String details=sources.stream().map(path->path+"  →  "+targetDirectory.resolve(path.getFileName()))
                .collect(java.util.stream.Collectors.joining("\n"));
        if(!Dialogs.confirm(stage,"Copy dropped item(s)?","Copy into this local folder? Existing items will be replaced:\n"+details))return;
        async(stage,status,progress,()->{
            for(Path source:sources) {
                Path target=targetDirectory.resolve(source.getFileName());
                if(source.toAbsolutePath().normalize().equals(target.toAbsolutePath().normalize()))continue;
                if(target.toAbsolutePath().normalize().startsWith(source.toAbsolutePath().normalize())
                        &&Files.isDirectory(source,LinkOption.NOFOLLOW_LINKS))
                    throw new IOException("A folder cannot be copied into itself.");
                copyLocalTree(source,target);
            }
            refreshLocal.run();
        });
    }

    private static void copyLocalTree(Path source,Path target)throws IOException {
        if(Files.isSymbolicLink(source)) {
            Files.copy(source,target,StandardCopyOption.REPLACE_EXISTING,LinkOption.NOFOLLOW_LINKS);return;
        }
        if(Files.isDirectory(source,LinkOption.NOFOLLOW_LINKS)) {
            if(Files.exists(target)&&!Files.isDirectory(target,LinkOption.NOFOLLOW_LINKS))Files.delete(target);
            Files.createDirectories(target);
            try(var files=Files.list(source)){for(Path child:files.toList())copyLocalTree(child,target.resolve(child.getFileName()));}
            return;
        }
        Files.copy(source,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.COPY_ATTRIBUTES);
    }

    private static void editRemoteFile(Stage stage,Label status,TextField remoteDirectory,TableView<Entry> remoteTable,
                                       SessionManager manager,Profile profile,AppSettings settings,String forcedEditor) {
        if(remoteTable.getSelectionModel().getSelectedItems().size()!=1)return;
        Entry entry=remoteTable.getSelectionModel().getSelectedItem();
        if(entry==null||entry.directory()||entry.symlink())return;
        String remote=joinRemote(remoteDirectory.getText(),entry.name());
        if(!manager.isConnected()){Dialogs.warn(stage,"Connection lost","Reconnect before editing a remote file.");return;}
        Path tempRoot=settings.tempDir==null||settings.tempDir.isBlank()
                ?AppPaths.defaultPaths().tempDir():Path.of(settings.tempDir);
        String profileId=profile.id==null?"profile":profile.id.replaceAll("[^a-zA-Z0-9._-]","_");
        String name=entry.name().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_");
        Path local=tempRoot.resolve(profileId).resolve(System.currentTimeMillis()+"-"+name);
        Thread.ofVirtual().name("open-remote-edit").start(()->{
            RemoteEditSession edit=null;
            try {
                edit=RemoteEditSession.download(manager,remote,local,new RemoteEditSession.Listener() {
                    @Override public boolean confirmUpload(String path,Path file,boolean remoteChanged) {
                        String message=remoteChanged
                                ?"The remote file changed since it was downloaded. Uploading will overwrite the newer remote version.\n\nRemote: "+path+"\nLocal: "+file
                                :"The local file was saved. Upload these changes to the remote file?\n\nRemote: "+path+"\nLocal: "+file;
                        return confirmOnFx(stage,remoteChanged?"Remote file changed — confirm overwrite":"Upload saved edit",message);
                    }
                    @Override public void uploadCompleted(String path) {
                        Platform.runLater(()->status.setText("Saved and uploaded: "+path));
                    }
                    @Override public void failed(String path,Exception error) {
                        Platform.runLater(()->Dialogs.error(stage,"Could not sync edited file",
                                "Wayfar could not upload the saved local changes to "+path+". Your local copy is retained at "+local,error));
                    }
                });
                launchEditor(forcedEditor,settings.editorCommand,profile.sftp.editorCommand,local);
                Platform.runLater(()->status.setText("Editing remote file: "+remote));
            } catch(Exception error) {
                if(edit!=null)edit.close();
                Platform.runLater(()->Dialogs.error(stage,"Could not open remote file",
                        "The file could not be downloaded or opened in the configured editor. The remote file was not changed.",error));
            }
        });
    }

    private static boolean confirmOnFx(Stage owner,String title,String message) {
        CompletableFuture<Boolean> result=new CompletableFuture<>();
        try {
            Platform.runLater(()->{
                try { result.complete(Dialogs.confirm(owner,title,message)); }
                catch(RuntimeException error){result.complete(false);}
            });
        } catch(IllegalStateException platformClosed) { return false; }
        try{return result.get();}
        catch(InterruptedException interrupted){Thread.currentThread().interrupt();return false;}
        catch(java.util.concurrent.ExecutionException error){return false;}
    }

    private static void launchEditor(String forcedCommand,String globalCommand,String profileCommand,Path file)throws Exception {
        String command=forcedCommand;
        if(command==null&&java.awt.Desktop.isDesktopSupported()) {
            try {
                java.awt.Desktop.getDesktop().open(file.toFile());
                return;
            } catch(IOException|UnsupportedOperationException noAssociation) {
                // Fall back to a user-configured editor command below.
            }
        }
        if(command==null||command.isBlank())
            command=profileCommand==null||profileCommand.isBlank()?globalCommand:profileCommand;
        if(command==null||command.isBlank())
            throw new IOException("No system-associated application or configured editor is available.");
        List<String> args=splitCommand(command);
        boolean inserted=false;
        for(int i=0;i<args.size();i++) {
            String arg=args.get(i);
            if(arg.contains("{file}")||arg.contains("%file%")) {
                args.set(i,arg.replace("{file}",file.toString()).replace("%file%",file.toString()));
                inserted=true;
            }
        }
        if(!inserted)args.add(file.toString());
        new ProcessBuilder(args).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    }

    private static List<String> splitCommand(String command) {
        java.util.regex.Matcher matcher=java.util.regex.Pattern
                .compile("\"((?:\\\\.|[^\"])*)\"|'((?:\\\\.|[^'])*)'|(\\S+)").matcher(command);
        List<String> args=new java.util.ArrayList<>();
        while(matcher.find()) {
            String token=matcher.group(1)!=null?matcher.group(1):matcher.group(2)!=null?matcher.group(2):matcher.group(3);
            args.add(token.replace("\\\"","\"").replace("\\'","'"));
        }
        if(args.isEmpty())throw new IllegalArgumentException("Editor command is empty.");
        return args;
    }

    private static TableView<Entry> table() {
        TableView<Entry> table=new TableView<>();
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        TableColumn<Entry,Entry> name=new TableColumn<>("Name");
        name.setCellValueFactory(v->new javafx.beans.property.ReadOnlyObjectWrapper<>(v.getValue()));
        name.setCellFactory(column->new TableCell<>() {
            @Override protected void updateItem(Entry item,boolean empty) {
                super.updateItem(item,empty);
                if(empty||item==null){setGraphic(null);setText(null);return;}
                var glyph=Icons.icon(FileTypeIcons.forName(item.name(),item.directory(),item.symlink()),17,
                        FileTypeIcons.colorForName(item.name(),item.directory(),item.symlink()));
                StackPane badge=new StackPane(glyph);
                badge.getStyleClass().add("file-entry-icon-badge");
                Label label=new Label(item.name());
                HBox row=new HBox(9,badge,label);row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);setGraphic(row);setText(null);
            }
        });
        name.setPrefWidth(260);
        TableColumn<Entry,String> kind=new TableColumn<>("Type"); kind.setCellValueFactory(v->new javafx.beans.property.SimpleStringProperty(v.getValue().directory()?"Folder":v.getValue().symlink()?"Link":"File")); kind.setPrefWidth(90);
        TableColumn<Entry,String> size=new TableColumn<>("Size");
        size.setCellValueFactory(v->new javafx.beans.property.SimpleStringProperty(
                v.getValue().directory()?"—":humanSize(v.getValue().size())));
        size.setPrefWidth(95);
        TableColumn<Entry,String> modified=new TableColumn<>("Last modified");
        modified.setCellValueFactory(v->new javafx.beans.property.SimpleStringProperty(
                v.getValue().modified()==null?"—":FILE_TIME.format(v.getValue().modified())));
        modified.setPrefWidth(150);
        table.getColumns().setAll(name,kind,size,modified); table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN); return table;
    }

    private static String humanSize(long size) {
        if(size<0)return "—";
        if(size<1024)return size+" B";
        if(size<1024L*1024)return String.format(java.util.Locale.ROOT,"%.1f KB",size/1024.0);
        if(size<1024L*1024*1024)return String.format(java.util.Locale.ROOT,"%.1f MB",size/(1024.0*1024));
        if(size<1024L*1024*1024*1024)return String.format(java.util.Locale.ROOT,"%.1f GB",size/(1024.0*1024*1024));
        return String.format(java.util.Locale.ROOT,"%.1f TB",size/(1024.0*1024*1024*1024));
    }

    private static void transfer(Stage stage,Label status,ProgressIndicator progress,TransferQueue queue,
                                 TextField lp,TextField rp,TableView<Entry> lt,TableView<Entry> rt,
                                 SessionManager manager,boolean upload,boolean resume,Runnable refresh) {
        List<Entry> selected=List.copyOf((upload?lt:rt).getSelectionModel().getSelectedItems());
        if(selected.isEmpty())return;
        String paths=selected.stream().map(item->upload?joinRemote(rp.getText(),item.name()):
                Path.of(lp.getText()).resolve(item.name()).toString()).collect(java.util.stream.Collectors.joining("\n"));
        String details=(upload?"Upload to ":"Download to ")+paths+
                (resume?"\nContinue each partial file from its current byte offset?":
                        "\nExisting destination files will be replaced.");
        if(!Dialogs.confirm(stage,resume?"Resume transfer?":"Transfer selected item(s)?",details))return;
        for(Entry item:selected) {
            Path local=Path.of(lp.getText()).resolve(item.name()).toAbsolutePath().normalize();
            String remote=joinRemote(rp.getText(),item.name());
            String label=(resume?"Resume ":"")+(upload?"Upload ":"Download ")+item.name();
            queue.enqueue(label, context -> {
                try (SftpClient sftp=manager.openSftpChannel()) {
                    context.onCancel(()->{try{sftp.close();}catch(IOException ignored){}});
                    if(upload) uploadTree(sftp,local,remote,context::isCancelled,context::progress,resume);
                    else downloadTree(sftp,remote,local,context::isCancelled,context::progress,resume);
                    Platform.runLater(refresh);
                }
            });
        }
    }

    private static void deleteRemoteTree(SftpClient sftp,String path)throws IOException {
        SftpClient.Attributes attrs=sftp.lstat(path);
        if(attrs.isDirectory()) {
            for(SftpClient.DirEntry item:sftp.readDir(path)) {
                String name=item.getFilename();
                if(!name.equals(".")&&!name.equals(".."))deleteRemoteTree(sftp,joinRemote(path,name));
            }
            sftp.rmdir(path);
        } else sftp.remove(path);
    }

    private static void deleteLocalTree(Path path)throws IOException {
        if(!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS)){Files.delete(path);return;}
        Files.walkFileTree(path,new SimpleFileVisitor<>(){
            @Override public FileVisitResult visitFile(Path file,java.nio.file.attribute.BasicFileAttributes attrs)throws IOException {
                Files.delete(file);return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path dir,IOException error)throws IOException {
                if(error!=null)throw error;Files.delete(dir);return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void uploadTree(SftpClient sftp,Path local,String remote,BooleanSupplier cancelled,
                                   DoubleConsumer progress,boolean resume) throws Exception {
        if(cancelled.getAsBoolean())throw new java.util.concurrent.CancellationException();
        if(Files.isSymbolicLink(local))throw new IOException("Symbolic-link upload is not supported: "+local);
        if(Files.isDirectory(local,LinkOption.NOFOLLOW_LINKS)) {
            try{sftp.mkdir(remote);}catch(IOException exists){if(!remoteExists(sftp,remote))throw exists;}
            try(var children=Files.list(local)) {
                for(Path child:children.toList()) uploadTree(sftp,child,joinRemote(remote,child.getFileName().toString()),cancelled,progress,resume);
            }
            return;
        }
        long size=Files.size(local);
        if(resume) resumeUploadFile(sftp,local,remote,size,cancelled,progress);
        else try(InputStream in=Files.newInputStream(local);OutputStream out=sftp.write(remote)) {
            copyCancellable(in,out,size,cancelled,progress);
        }
        if(sftp.stat(remote).getSize()!=size) throw new IOException("Upload size verification failed for "+remote);
    }

    private static void downloadTree(SftpClient sftp,String remote,Path local,BooleanSupplier cancelled,
                                     DoubleConsumer progress,boolean resume) throws Exception {
        if(cancelled.getAsBoolean())throw new java.util.concurrent.CancellationException();
        SftpClient.Attributes attr=sftp.lstat(remote);
        if(attr.isSymbolicLink())throw new IOException("Downloading symbolic links is not supported: "+remote);
        if(attr.isDirectory()) {
            Files.createDirectories(local);
            for(SftpClient.DirEntry entry:sftp.readDir(remote)) {
                String name=entry.getFilename();
                if(name.equals(".")||name.equals(".."))continue;
                downloadTree(sftp,joinRemote(remote,name),local.resolve(name),cancelled,progress,resume);
            }
            return;
        }
        long expected=attr.getSize();
        Files.createDirectories(local.getParent());
        if(resume) resumeDownloadFile(sftp,remote,local,expected,cancelled,progress);
        else try(InputStream in=sftp.read(remote);OutputStream out=Files.newOutputStream(local)) {
            copyCancellable(in,out,expected,cancelled,progress);
        }
        if(Files.size(local)!=expected) throw new IOException("Download size verification failed for "+remote);
    }

    private static void resumeUploadFile(SftpClient sftp,Path local,String remote,long total,
                                         BooleanSupplier cancelled,DoubleConsumer progress)throws IOException {
        long offset=remoteExists(sftp,remote)?sftp.stat(remote).getSize():0;
        if(offset>total)throw new IOException("Remote partial file is larger than the local source: "+remote);
        try(InputStream in=Files.newInputStream(local);SftpClient.CloseableHandle handle=
                sftp.open(remote,SftpClient.OpenMode.Write,SftpClient.OpenMode.Create)) {
            in.skipNBytes(offset);byte[] buffer=new byte[64*1024];long position=offset;int n;
            while((n=in.read(buffer))>=0){if(cancelled.getAsBoolean())throw new java.util.concurrent.CancellationException();sftp.write(handle,position,buffer,0,n);position+=n;progress.accept(total==0?1d:(double)position/total);}
        }
    }

    private static void resumeDownloadFile(SftpClient sftp,String remote,Path local,long total,
                                           BooleanSupplier cancelled,DoubleConsumer progress)throws IOException {
        long offset=Files.exists(local)?Files.size(local):0;
        if(offset>total)throw new IOException("Local partial file is larger than the remote source: "+local);
        Files.createDirectories(local.getParent());
        try(SftpClient.CloseableHandle handle=sftp.open(remote,SftpClient.OpenMode.Read);
            OutputStream out=Files.newOutputStream(local,StandardOpenOption.CREATE,StandardOpenOption.APPEND)) {
            byte[] buffer=new byte[64*1024];long position=offset;int n;
            while((n=sftp.read(handle,position,buffer,0,buffer.length))>0){if(cancelled.getAsBoolean())throw new java.util.concurrent.CancellationException();out.write(buffer,0,n);position+=n;progress.accept(total==0?1d:(double)position/total);}
        }
    }

    private static void copyCancellable(InputStream in,OutputStream out,long expected,BooleanSupplier cancelled,
                                        DoubleConsumer progress)throws IOException {
        byte[] buffer=new byte[64*1024]; long copied=0; int read;
        while((read=in.read(buffer))>=0) {
            if(cancelled.getAsBoolean())throw new java.util.concurrent.CancellationException("Transfer cancelled");
            out.write(buffer,0,read); copied+=read;
            progress.accept(expected<=0?-1d:Math.min(1d,(double)copied/expected));
        }
        out.flush();
    }

    private static boolean remoteExists(SftpClient sftp,String path) {
        try{sftp.lstat(path);return true;}catch(IOException missing){return false;}
    }
    private static void async(Stage stage,Label status,ProgressIndicator progress,IoTask task) {
        Platform.runLater(()->{status.setText("Working…");progress.setVisible(true);progress.setManaged(true);});
        Thread.ofVirtual().start(()->{try{task.run();Platform.runLater(()->status.setText("Ready"));}catch(Exception ex){Platform.runLater(()->Dialogs.error(stage,"File operation failed","The requested operation could not be completed. Check permissions, paths, and connection status.",ex));}finally{Platform.runLater(()->{progress.setVisible(false);progress.setManaged(false);});}});
    }
    private static String normalizeRemote(String p){if(p==null||p.isBlank())return ".";return p.replace('\\','/');}
    private static String joinRemote(String p,String name){return (normalizeRemote(p).equals("/")?"/":normalizeRemote(p).replaceAll("/+$","")+"/")+name;}
    private static String parentRemote(String p){String v=normalizeRemote(p);if(v.equals("/")||v.equals("."))return "/";int i=v.lastIndexOf('/');return i<=0?"/":v.substring(0,i);}
    private record Entry(String name,boolean directory,boolean symlink,long size,Instant modified){}
    @FunctionalInterface private interface IoTask{void run()throws Exception;}

    private static String queueLabel(TransferQueue.Job job) {
        return switch (job.state()) {
            case QUEUED -> "• " + job.label();
            case RUNNING -> "▶ " + job.label();
            case COMPLETED -> "✓ " + job.label();
            case FAILED -> "✗ " + job.label();
            case CANCELLED -> "— " + job.label();
        };
    }

    /** Queue callbacks arrive on a worker thread; never touch UI state off the FX thread. */
    private static void onFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        try {
            Platform.runLater(action);
        } catch (IllegalStateException toolkitStopped) {
            // The window and the JavaFX toolkit are already going away.
        }
    }
}
