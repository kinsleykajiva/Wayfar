package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.session.SessionManager;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import org.apache.sshd.sftp.client.SftpClient;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.*;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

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
        TextField localPath = new TextField(localStart), remotePath = new TextField(remoteStart);
        TableView<Entry> localTable = table(), remoteTable = table();
        CheckBox hidden = new CheckBox("Hidden files");
        hidden.setSelected(profile.sftp.showHiddenFiles);
        Label status = new Label("Ready");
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
            Platform.runLater(() -> { localPath.setText(path.toString()); localTable.getItems().setAll(entries); });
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
                Platform.runLater(() -> { remotePath.setText(path); remoteTable.getItems().setAll(entries); });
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
        upload.setOnAction(e -> transfer(stage, status, progress, localPath, remotePath, localTable, remoteTable, manager, true, refreshRemote));
        download.setOnAction(e -> transfer(stage, status, progress, localPath, remotePath, localTable, remoteTable, manager, false, refreshLocal));
        Button mkdir = new Button("New folder"); mkdir.setOnAction(e -> {
            Dialogs.text(stage,"New remote folder","Folder name:","").ifPresent(name ->
                    async(stage,status,progress,()->{try(SftpClient s=manager.openSftpChannel()){s.mkdir(joinRemote(remotePath.getText(),name));}refreshRemote.run();}));
        });
        Button rename = new Button("Rename"); rename.setOnAction(e -> {
            Entry selected=remoteTable.getSelectionModel().getSelectedItem(); if(selected==null)return;
            Dialogs.text(stage,"Rename remote item","New name:",selected.name()).ifPresent(name ->
                    async(stage,status,progress,()->{try(SftpClient s=manager.openSftpChannel()){s.rename(joinRemote(remotePath.getText(),selected.name()),joinRemote(remotePath.getText(),name));}refreshRemote.run();}));
        });
        Button delete = new Button("Delete"); delete.setOnAction(e -> {
            Entry selected=remoteTable.getSelectionModel().getSelectedItem(); if(selected==null)return;
            String full=joinRemote(remotePath.getText(),selected.name());
            if(!Dialogs.confirmDanger(stage,"Delete remote item?","Delete "+full+"? This cannot be undone.","Delete"))return;
            async(stage,status,progress,()->{try(SftpClient s=manager.openSftpChannel()){if(selected.directory())s.rmdir(full);else s.remove(full);}refreshRemote.run();});
        });
        HBox localToolbar = new HBox(6, localUp,localBrowse,lrefresh,localPath);
        HBox remoteToolbar = new HBox(6, remoteUp,rrefresh,remotePath,hidden);
        HBox.setHgrow(localPath,Priority.ALWAYS); HBox.setHgrow(remotePath,Priority.ALWAYS);
        VBox left=new VBox(6,new Label("Local files"),localToolbar,localTable);
        VBox right=new VBox(6,new Label("Remote files"),remoteToolbar,remoteTable);
        VBox.setVgrow(localTable,Priority.ALWAYS); VBox.setVgrow(remoteTable,Priority.ALWAYS);
        SplitPane panes=new SplitPane(left,right); panes.setDividerPositions(.5);
        HBox actions=new HBox(7,upload,download,mkdir,rename,delete,progress,status); actions.setPadding(new Insets(8));
        BorderPane root=new BorderPane(panes); root.setBottom(actions); root.setPadding(new Insets(10));
        stage.setScene(new Scene(root,1100,650));
        localTable.setRowFactory(tv->{TableRow<Entry> row=new TableRow<>();row.setOnMouseClicked(e->{if(e.getClickCount()==2&&row.getItem()!=null&&row.getItem().directory()){localPath.setText(Path.of(localPath.getText()).resolve(row.getItem().name()).toString());refreshLocal.run();}});return row;});
        remoteTable.setRowFactory(tv->{TableRow<Entry> row=new TableRow<>();row.setOnMouseClicked(e->{if(e.getClickCount()==2&&row.getItem()!=null&&row.getItem().directory()){remotePath.setText(joinRemote(remotePath.getText(),row.getItem().name()));refreshRemote.run();}});return row;});
        hidden.selectedProperty().addListener((o,a,b)->{profile.sftp.showHiddenFiles=b;refreshLocal.run();refreshRemote.run();});
        localPath.setOnAction(e->refreshLocal.run()); remotePath.setOnAction(e->refreshRemote.run());
        stage.show(); refreshLocal.run(); refreshRemote.run();
    }

    private static TableView<Entry> table() {
        TableView<Entry> table=new TableView<>();
        TableColumn<Entry,String> name=new TableColumn<>("Name"); name.setCellValueFactory(v->new javafx.beans.property.SimpleStringProperty((v.getValue().directory()?"📁 ":"")+v.getValue().name())); name.setPrefWidth(260);
        TableColumn<Entry,String> kind=new TableColumn<>("Type"); kind.setCellValueFactory(v->new javafx.beans.property.SimpleStringProperty(v.getValue().directory()?"Folder":v.getValue().symlink()?"Link":"File")); kind.setPrefWidth(90);
        table.getColumns().setAll(name,kind); table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN); return table;
    }
    private static void transfer(Stage stage,Label status,ProgressIndicator progress,TextField lp,TextField rp,TableView<Entry> lt,TableView<Entry> rt,SessionManager manager,boolean upload,Runnable refresh) {
        Entry selected=(upload?lt:rt).getSelectionModel().getSelectedItem(); if(selected==null||selected.directory())return;
        Path local=Path.of(lp.getText()).resolve(selected.name()); String remote=joinRemote(rp.getText(),selected.name());
        Path target=upload?null:local;
        if(upload) {
            try(SftpClient check=manager.openSftpChannel()){ if(check.stat(remote)!=null&&!Dialogs.confirm(stage,"Overwrite remote file?","Replace "+remote+"?"))return; }
            catch(Exception ignored) {}
        } else if(Files.exists(target)&&!Dialogs.confirm(stage,"Overwrite local file?","Replace "+target+"?"))return;
        async(stage,status,progress,()->{
            if(upload){try(SftpClient s=manager.openSftpChannel();InputStream in=Files.newInputStream(local)){s.put(in, 32 * 1024, remote);}}
            else {try(SftpClient s=manager.openSftpChannel();InputStream in=s.read(remote);OutputStream out=Files.newOutputStream(target)){in.transferTo(out);}}
            refresh.run();
        });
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
}
