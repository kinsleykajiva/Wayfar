package africa.jopen.wayfar.edit;

import africa.jopen.wayfar.session.SessionManager;
import africa.jopen.wayfar.session.SessionState;
import javafx.application.Platform;
import org.apache.sshd.sftp.client.SftpClient;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Watches a local working copy and asks before uploading each saved change to its original remote path.
 * The SFTP channel is dedicated to this edit session and never shared across concurrent operations.
 */
public final class RemoteEditSession implements AutoCloseable {
    public interface Listener {
        boolean confirmUpload(String remotePath, Path localFile, boolean remoteChanged);
        void uploadCompleted(String remotePath);
        void failed(String remotePath, Exception error);
    }

    private static final Set<RemoteEditSession> ACTIVE = ConcurrentHashMap.newKeySet();
    private final SessionManager manager;
    private final String remotePath;
    private final Path localFile;
    private final Listener listener;
    private final WatchService watcher;
    private final javafx.beans.value.ChangeListener<SessionState> stateListener;
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile long remoteSize;
    private volatile long remoteModified;
    private volatile long syncedLocalSize;
    private volatile long syncedLocalModified;

    private RemoteEditSession(SessionManager manager, String remotePath, Path localFile,
                              long remoteSize, long remoteModified, Listener listener) throws IOException {
        this.manager=manager;
        this.remotePath=remotePath;
        this.localFile=localFile;
        this.remoteSize=remoteSize;
        this.remoteModified=remoteModified;
        this.listener=listener;
        this.watcher=FileSystems.getDefault().newWatchService();
        this.stateListener=(property,oldState,newState)->{
            if(newState!=SessionState.CONNECTED)discardFor(manager);
        };
        localFile.getParent().register(watcher,StandardWatchEventKinds.ENTRY_CREATE,
                StandardWatchEventKinds.ENTRY_MODIFY,StandardWatchEventKinds.ENTRY_DELETE);
        syncedLocalSize=Files.size(localFile);
        syncedLocalModified=Files.getLastModifiedTime(localFile).toMillis();
    }

    /** Download a stable snapshot and arm save monitoring. Call from a background thread. */
    public static RemoteEditSession download(SessionManager manager,String remotePath,Path localFile,
                                             Listener listener)throws IOException {
        long size;
        long modified;
        try(SftpClient sftp=manager.openSftpChannel()) {
            SftpClient.Attributes before=sftp.stat(remotePath);
            if(!before.isRegularFile())throw new IOException("Only regular remote files can be opened for editing.");
            size=before.getSize();
            modified=millis(before.getModifyTime());
            Files.createDirectories(localFile.getParent());
            try(InputStream in=sftp.read(remotePath);OutputStream out=Files.newOutputStream(localFile,
                    StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE)) {
                in.transferTo(out);
            }
            if(Files.size(localFile)!=size)
                throw new IOException("The downloaded file size did not match the remote file.");
            try{Files.setPosixFilePermissions(localFile,java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));}
            catch(UnsupportedOperationException ignored){}
        }
        if(!manager.isConnected()) {
            Files.deleteIfExists(localFile);
            throw new IOException("The SSH connection was lost while preparing the remote edit.");
        }
        RemoteEditSession edit=new RemoteEditSession(manager,remotePath,localFile,size,modified,listener);
        ACTIVE.add(edit);
        manager.stateProperty().addListener(edit.stateListener);
        if(!manager.isConnected()) {
            discardFor(manager);
            throw new IOException("The SSH connection was lost while preparing the remote edit.");
        }
        Thread.ofVirtual().name("wayfar-edit-watch").start(edit::watch);
        return edit;
    }

    private void watch() {
        try {
            while(!closed.get()) {
                WatchKey key=watcher.take();
                boolean touched=false;
                for(WatchEvent<?> event:key.pollEvents()) {
                    if(event.kind()==StandardWatchEventKinds.OVERFLOW
                            || localFile.getFileName().equals(event.context())) touched=true;
                }
                if(!key.reset())break;
                if(!touched)continue;
                Thread.sleep(450); // Coalesce editor temp-file/atomic-save events.
                if(closed.get()||!Files.isRegularFile(localFile))continue;
                long size=Files.size(localFile);
                long modified=Files.getLastModifiedTime(localFile).toMillis();
                if(size==syncedLocalSize&&modified==syncedLocalModified)continue;
                try{synchronizeSavedFile(size,modified);}
                catch(Exception error){listener.failed(remotePath,error);}
            }
        } catch(InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch(java.nio.file.ClosedWatchServiceException ignored) {
            // Normal shutdown.
        } catch(Exception error) {
            if(!closed.get())listener.failed(remotePath,error);
        } finally {
            close();
        }
    }

    private void synchronizeSavedFile(long localSize,long localModified)throws IOException {
        if(closed.get()||!manager.isConnected())return;
        try(SftpClient sftp=manager.openSftpChannel()) {
            SftpClient.Attributes current=sftp.stat(remotePath);
            boolean changed=current.getSize()!=remoteSize||millis(current.getModifyTime())!=remoteModified;
            if(!listener.confirmUpload(remotePath,localFile,changed)) {
                syncedLocalSize=localSize;
                syncedLocalModified=localModified;
                return;
            }
            if(closed.get()||!manager.isConnected())return;
            try(InputStream in=Files.newInputStream(localFile);OutputStream out=sftp.write(remotePath)) {
                in.transferTo(out);
            }
            SftpClient.Attributes verified=sftp.stat(remotePath);
            if(verified.getSize()!=localSize)
                throw new IOException("Upload size verification failed for "+remotePath);
            remoteSize=verified.getSize();
            remoteModified=millis(verified.getModifyTime());
            syncedLocalSize=Files.size(localFile);
            syncedLocalModified=Files.getLastModifiedTime(localFile).toMillis();
            listener.uploadCompleted(remotePath);
        }
    }

    private static long millis(FileTime time) { return time==null?0:time.toMillis(); }

    @Override public void close() {
        if(closed.compareAndSet(false,true)) {
            ACTIVE.remove(this);
            try{Platform.runLater(()->manager.stateProperty().removeListener(stateListener));}
            catch(IllegalStateException ignored){}
            try{watcher.close();}catch(IOException ignored){}
        }
    }

    /** Stop watchers and discard downloaded edit copies on application shutdown. */
    public static void closeAll() {
        Thread.ofVirtual().name("discard-all-edit-caches").start(()->{
            for(RemoteEditSession edit:ACTIVE.toArray(RemoteEditSession[]::new)) {
                edit.close();
                try{Files.deleteIfExists(edit.localFile);}catch(IOException ignored){}
            }
        });
    }

    /** A dropped connection invalidates the whole editing snapshot; remove its private cache. */
    public static void discardFor(SessionManager manager) {
        Thread.ofVirtual().name("discard-remote-edit-cache").start(()->{
            for(RemoteEditSession edit:ACTIVE.toArray(RemoteEditSession[]::new)) {
                if(edit.manager!=manager)continue;
                edit.close();
                try{Files.deleteIfExists(edit.localFile);}catch(IOException ignored){}
            }
        });
    }
}
