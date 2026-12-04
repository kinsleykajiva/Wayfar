package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.paths.PathMemory;
import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.session.SessionManager;
import africa.jopen.wayfar.sftp.Permissions;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.Node;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import org.apache.sshd.sftp.client.SftpClient;

import java.io.InputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.*;
import java.util.Comparator;
import java.util.List;
import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Practical dual-pane local/remote SFTP browser. Operations run on virtual threads. */
public final class SftpWindow {
    private SftpWindow() {}

    public static void open(Stage owner, SessionManager manager, Profile profile) {
        Stage stage = new Stage();
        stage.initOwner(owner);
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
        TransferQueue transferQueue = new TransferQueue(status, transferProgress);
        ListView<String> queueView = new ListView<>(transferQueue.labels);
        queueView.setPrefHeight(85);
        Button cancelTransfer = new Button("Cancel transfer");
        cancelTransfer.setOnAction(e -> transferQueue.cancelCurrent());
        ProgressIndicator progress = new ProgressIndicator();
        progress.setMaxSize(18, 18); progress.setVisible(false); progress.setManaged(false);
        Runnable refreshLocal = () -> async(stage, status, progress, () -> {
            Path path = Path.of(localPath.getText()).toAbsolutePath().normalize();
            List<Entry> entries;
            try (var files = Files.list(path)) {
                entries = files.filter(p -> hidden.isSelected() || !p.getFileName().toString().startsWith("."))
                        .map(p -> new Entry(p.getFileName().toString(), Files.isDirectory(p), Files.isSymbolicLink(p)))
                        .sorted(Comparator.comparing(Entry::directory).reversed().thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER)).toList();
            }
            synchronized (memory) { memory.record(path.toString(), false); memoryStore.save(profile.id, memory); }
            Platform.runLater(() -> { localPath.setText(path.toString()); localTable.getItems().setAll(entries);
                if(!localHistory.getItems().contains(path.toString()))localHistory.getItems().add(0,path.toString()); });
        });
        Runnable refreshRemote = () -> async(stage, status, progress, () -> {
            String path = normalizeRemote(remotePath.getText());
            try (SftpClient sftp = manager.openSftpChannel()) {
                List<Entry> entries = new java.util.ArrayList<>();
                for (SftpClient.DirEntry item : sftp.readDir(path)) {
                    String name = item.getFilename();
                    if (name.equals(".") || name.equals("..") || (!hidden.isSelected() && name.startsWith("."))) continue;
                    var attr = item.getAttributes();
                    entries.add(new Entry(name, attr.isDirectory(), attr.isSymbolicLink()));
                }
                entries.sort(Comparator.comparing(Entry::directory).reversed().thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
                synchronized (memory) { memory.record(path, true); memoryStore.save(profile.id, memory); }
                Platform.runLater(() -> { remotePath.setText(path); remoteTable.getItems().setAll(entries);
                    if(!remoteHistory.getItems().contains(path))remoteHistory.getItems().add(0,path); });
            }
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
                    async(stage,status,progress,()->{try(SftpClient s=manager.openSftpChannel()){s.mkdir(joinRemote(remotePath.getText(),name));}refreshRemote.run();}));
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
            if(!Dialogs.confirmDanger(stage,"Delete remote item(s)?","Delete these paths? This cannot be undone:\n"+paths,"Delete"))return;
            async(stage,status,progress,()->{try(SftpClient s=manager.openSftpChannel()){for(Entry item:selected)deleteRemoteTree(s,joinRemote(remotePath.getText(),item.name()));}refreshRemote.run();});
        });
        Button permissions = new Button("Permissions…");
        permissions.setOnAction(e -> changePermissions(stage,status,progress,remotePath,remoteTable,manager));
        MenuItem localOpen = new MenuItem("Open folder");
        localOpen.setOnAction(e -> {
            Entry item=localTable.getSelectionModel().getSelectedItem();
            if(item!=null&&item.directory()){localPath.setText(Path.of(localPath.getText()).resolve(item.name()).toString());refreshLocal.run();}
        });
        MenuItem localCreate = new MenuItem("New folder…");
        localCreate.setOnAction(e -> Dialogs.text(stage,"Create local folder","Folder name:","").ifPresent(name ->
                async(stage,status,progress,()->{Files.createDirectory(Path.of(localPath.getText()).resolve(name));refreshLocal.run();})));
        MenuItem localCopyPath = new MenuItem("Copy path");
        localCopyPath.setOnAction(e -> {
            Entry item=localTable.getSelectionModel().getSelectedItem();
            String path=item==null?localPath.getText():Path.of(localPath.getText()).resolve(item.name()).toString();
            ClipboardContent content=new ClipboardContent();content.putString(path);Clipboard.getSystemClipboard().setContent(content);
        });
        ContextMenu localMenu=new ContextMenu(localOpen,new SeparatorMenuItem(),localCreate,
                new MenuItem("Upload…"),localCopyPath,new SeparatorMenuItem(),new MenuItem("Refresh"));
        localMenu.getItems().get(3).setOnAction(e->upload.fire());
        localMenu.getItems().get(5).setOnAction(e->lrefresh.fire());
        MenuItem remoteCopyPath=new MenuItem("Copy remote path");
        remoteCopyPath.setOnAction(e->{Entry item=remoteTable.getSelectionModel().getSelectedItem();String p=item==null?remotePath.getText():joinRemote(remotePath.getText(),item.name());ClipboardContent content=new ClipboardContent();content.putString(p);Clipboard.getSystemClipboard().setContent(content);});
        MenuItem remoteRefresh=new MenuItem("Refresh");
        remoteRefresh.setOnAction(e->rrefresh.fire());
        MenuItem remoteDownload=new MenuItem("Download…");
        remoteDownload.setOnAction(e->download.fire());
        MenuItem remoteResume=new MenuItem("Resume download…");
        remoteResume.setOnAction(e->resumeDownload.fire());
        ContextMenu remoteMenu=new ContextMenu(new MenuItem("New remote folder…"),new SeparatorMenuItem(),
                remoteDownload,remoteResume,new MenuItem("Upload selected local item…"),
                new SeparatorMenuItem(),new MenuItem("Rename…"),new MenuItem("Change permissions…"),
                new MenuItem("Delete"),remoteCopyPath,new SeparatorMenuItem(),remoteRefresh);
        remoteMenu.getItems().get(0).setOnAction(e->mkdir.fire());
        remoteMenu.getItems().get(4).setOnAction(e->upload.fire());
        remoteMenu.getItems().get(6).setOnAction(e->rename.fire());
        remoteMenu.getItems().get(7).setOnAction(e->permissions.fire());
        remoteMenu.getItems().get(8).setOnAction(e->delete.fire());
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
        HBox localToolbar = new HBox(6, localUp,localBrowse,lrefresh,localPath,localHistory);
        HBox remoteToolbar = new HBox(6, remoteUp,rrefresh,remotePath,remoteHistory,hidden);
        HBox.setHgrow(localPath,Priority.ALWAYS); HBox.setHgrow(remotePath,Priority.ALWAYS);
        VBox left=new VBox(6,new Label("Local files"),localToolbar,localTable);
        VBox right=new VBox(6,new Label("Remote files"),remoteToolbar,remoteTable);
        VBox.setVgrow(localTable,Priority.ALWAYS); VBox.setVgrow(remoteTable,Priority.ALWAYS);
        SplitPane panes=new SplitPane(left,right); panes.setDividerPositions(.5);
        FlowPane actions=new FlowPane(7,5,upload,download,resumeUpload,resumeDownload,mkdir,rename,delete,
                progress,transferProgress,cancelTransfer,status); actions.setPadding(new Insets(8));
        VBox bottom = new VBox(5, actions, new Label("Transfer queue"), queueView);
        BorderPane root=new BorderPane(panes); root.setBottom(bottom); root.setPadding(new Insets(10));
        stage.setScene(new Scene(root,1100,650));
        stage.setOnCloseRequest(e -> transferQueue.cancelAll());
        localTable.setRowFactory(tv->{TableRow<Entry> row=new TableRow<>();row.setOnMouseClicked(e->{if(e.getClickCount()==2&&row.getItem()!=null&&row.getItem().directory()){localPath.setText(Path.of(localPath.getText()).resolve(row.getItem().name()).toString());refreshLocal.run();}});return row;});
        remoteTable.setRowFactory(tv->{TableRow<Entry> row=new TableRow<>();row.setOnMouseClicked(e->{if(e.getClickCount()==2&&row.getItem()!=null&&row.getItem().directory()){remotePath.setText(joinRemote(remotePath.getText(),row.getItem().name()));refreshRemote.run();}});return row;});
        hidden.selectedProperty().addListener((o,a,b)->{profile.sftp.showHiddenFiles=b;refreshLocal.run();refreshRemote.run();});
        localHistory.setOnAction(e->{if(localHistory.getValue()!=null){localPath.setText(localHistory.getValue());refreshLocal.run();}});
        remoteHistory.setOnAction(e->{if(remoteHistory.getValue()!=null){remotePath.setText(remoteHistory.getValue());refreshRemote.run();}});
        localPath.setOnAction(e->refreshLocal.run()); remotePath.setOnAction(e->refreshRemote.run());
        stage.show(); refreshLocal.run(); refreshRemote.run();
    }

    private static TableView<Entry> table() {
        TableView<Entry> table=new TableView<>();
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        TableColumn<Entry,String> name=new TableColumn<>("Name"); name.setCellValueFactory(v->new javafx.beans.property.SimpleStringProperty((v.getValue().directory()?"📁 ":"")+v.getValue().name())); name.setPrefWidth(260);
        TableColumn<Entry,String> kind=new TableColumn<>("Type"); kind.setCellValueFactory(v->new javafx.beans.property.SimpleStringProperty(v.getValue().directory()?"Folder":v.getValue().symlink()?"Link":"File")); kind.setPrefWidth(90);
        table.getColumns().setAll(name,kind); table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN); return table;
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
            queue.enqueue(label, cancel -> {
                try (SftpClient sftp=manager.openSftpChannel()) {
                    queue.setCurrentChannel(sftp);
                    if(upload) uploadTree(sftp,local,remote,cancel,queue::progress,resume);
                    else downloadTree(sftp,remote,local,cancel,queue::progress,resume);
                    Platform.runLater(refresh);
                } finally { queue.setCurrentChannel(null); }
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

    private static void uploadTree(SftpClient sftp,Path local,String remote,AtomicBoolean cancelled,
                                   Consumer<Double> progress,boolean resume) throws Exception {
        if(cancelled.get())throw new java.util.concurrent.CancellationException();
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

    private static void downloadTree(SftpClient sftp,String remote,Path local,AtomicBoolean cancelled,
                                     Consumer<Double> progress,boolean resume) throws Exception {
        if(cancelled.get())throw new java.util.concurrent.CancellationException();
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
                                         AtomicBoolean cancelled,Consumer<Double> progress)throws IOException {
        long offset=remoteExists(sftp,remote)?sftp.stat(remote).getSize():0;
        if(offset>total)throw new IOException("Remote partial file is larger than the local source: "+remote);
        try(InputStream in=Files.newInputStream(local);SftpClient.CloseableHandle handle=
                sftp.open(remote,SftpClient.OpenMode.Write,SftpClient.OpenMode.Create)) {
            in.skipNBytes(offset);byte[] buffer=new byte[64*1024];long position=offset;int n;
            while((n=in.read(buffer))>=0){if(cancelled.get())throw new java.util.concurrent.CancellationException();sftp.write(handle,position,buffer,0,n);position+=n;progress.accept(total==0?1d:(double)position/total);}
        }
    }

    private static void resumeDownloadFile(SftpClient sftp,String remote,Path local,long total,
                                           AtomicBoolean cancelled,Consumer<Double> progress)throws IOException {
        long offset=Files.exists(local)?Files.size(local):0;
        if(offset>total)throw new IOException("Local partial file is larger than the remote source: "+local);
        Files.createDirectories(local.getParent());
        try(SftpClient.CloseableHandle handle=sftp.open(remote,SftpClient.OpenMode.Read);
            OutputStream out=Files.newOutputStream(local,StandardOpenOption.CREATE,StandardOpenOption.APPEND)) {
            byte[] buffer=new byte[64*1024];long position=offset;int n;
            while((n=sftp.read(handle,position,buffer,0,buffer.length))>0){if(cancelled.get())throw new java.util.concurrent.CancellationException();out.write(buffer,0,n);position+=n;progress.accept(total==0?1d:(double)position/total);}
        }
    }

    private static void copyCancellable(InputStream in,OutputStream out,long expected,AtomicBoolean cancelled,
                                        Consumer<Double> progress)throws IOException {
        byte[] buffer=new byte[64*1024]; long copied=0; int read;
        while((read=in.read(buffer))>=0) {
            if(cancelled.get())throw new java.util.concurrent.CancellationException("Transfer cancelled");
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
    private record Entry(String name,boolean directory,boolean symlink){}
    @FunctionalInterface private interface IoTask{void run()throws Exception;}

    private static final class TransferQueue {
        private final ArrayDeque<Job> jobs=new ArrayDeque<>();
        private final javafx.collections.ObservableList<String> labels=javafx.collections.FXCollections.observableArrayList();
        private final Label status;
        private final ProgressBar progress;
        private final AtomicReference<AtomicBoolean> current=new AtomicReference<>();
        private final AtomicReference<SftpClient> currentChannel=new AtomicReference<>();
        private boolean running;
        private TransferQueue(Label status,ProgressBar progress){this.status=status;this.progress=progress;}
        synchronized void enqueue(String label,TransferTask task){
            jobs.add(new Job(label,task));labels.add(label);if(!running){running=true;Thread.ofVirtual().name("sftp-transfer-queue").start(this::run);}
            Platform.runLater(()->status.setText("Queued: "+label));
        }
        private void run(){
            while(true){
                Job job;
                synchronized(this){job=jobs.poll();if(job==null){running=false;current.set(null);Platform.runLater(()->{status.setText("Ready");progress.setVisible(false);});return;}Platform.runLater(()->labels.remove(job.label));}
                AtomicBoolean cancel=new AtomicBoolean();current.set(cancel);
                Platform.runLater(()->{status.setText(job.label);progress.setVisible(true);progress.setProgress(-1);});
                try{job.task.run(cancel);Platform.runLater(()->status.setText("Completed: "+job.label));}
                catch(java.util.concurrent.CancellationException e){Platform.runLater(()->status.setText("Cancelled: "+job.label));}
                catch(Exception e){if(cancel.get())Platform.runLater(()->status.setText("Cancelled: "+job.label));else Platform.runLater(()->Dialogs.error(null,"Transfer failed","The transfer could not be completed. Check permissions, paths, and connection status.",e));}
                finally{current.compareAndSet(cancel,null);}
            }
        }
        void cancelCurrent(){AtomicBoolean active=current.get();if(active!=null){active.set(true);SftpClient channel=currentChannel.getAndSet(null);if(channel!=null)try{channel.close();}catch(IOException ignored){}Platform.runLater(()->status.setText("Cancelling…"));}}
        synchronized void cancelAll(){jobs.clear();Platform.runLater(labels::clear);cancelCurrent();}
        void setCurrentChannel(SftpClient channel){currentChannel.set(channel);}
        void progress(double value){Platform.runLater(()->progress.setProgress(value));}
        private record Job(String label,TransferTask task){}
    }
    @FunctionalInterface private interface TransferTask{void run(AtomicBoolean cancelled)throws Exception;}
}
