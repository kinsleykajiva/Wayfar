package africa.jopen.wayfar.session;

import africa.jopen.wayfar.profile.Profile;
import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/** Owns a direct FTP connection for one FTP-only profile; it never creates an SSH session. */
public final class FtpSessionManager implements AutoCloseable {
    private static final int CONNECT_TIMEOUT_MILLIS = 10_000;
    private static final Duration DATA_TIMEOUT = Duration.ofSeconds(30);
    private static final int BUFFER_SIZE = 64 * 1024;

    public record Entry(String name, boolean directory, long size, Instant modified) { }

    private final Profile profile;
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private volatile FTPClient client;
    private volatile InputStream activeInput;
    private volatile OutputStream activeOutput;

    public FtpSessionManager(Profile profile) {
        this.profile = profile;
    }

    public CompletableFuture<Void> connect() {
        CompletableFuture<Void> result = new CompletableFuture<>();
        Thread.ofVirtual().name("ftp-connect-" + safeName(profile.name)).start(() -> {
            try {
                doConnect();
                result.complete(null);
            } catch (Exception error) {
                result.completeExceptionally(error);
            }
        });
        return result;
    }

    private void doConnect() throws IOException {
        FTPClient candidate = new FTPClient();
        candidate.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
        candidate.setDefaultTimeout(CONNECT_TIMEOUT_MILLIS);
        candidate.setDataTimeout(DATA_TIMEOUT);
        candidate.setBufferSize(BUFFER_SIZE);
        candidate.setAutodetectUTF8(true);
        try {
            candidate.connect(profile.host, profile.port);
            if (!FTPReply.isPositiveCompletion(candidate.getReplyCode())) {
                throw new IOException("FTP server rejected the connection: " + reply(candidate));
            }
            candidate.enterLocalPassiveMode();
            if (!candidate.login(profile.username, profile.password == null ? "" : profile.password)) {
                throw new IOException("FTP login was rejected: " + reply(candidate));
            }
            if (!candidate.setFileType(FTP.BINARY_FILE_TYPE)) {
                throw new IOException("FTP server could not switch to binary transfer mode: " + reply(candidate));
            }
            client = candidate;
        } catch (IOException | RuntimeException error) {
            disconnectQuietly(candidate);
            throw error;
        }
    }

    public boolean isConnected() {
        FTPClient current = client;
        return current != null && current.isConnected();
    }

    public String currentDirectory() throws IOException {
        FTPClient current = requireClient();
        String directory = current.printWorkingDirectory();
        if (directory == null) throw commandFailure(current, "read the current remote folder");
        return directory;
    }

    public synchronized List<Entry> list(String remoteDirectory) throws IOException {
        FTPClient current = requireClient();
        String path = remoteDirectory == null || remoteDirectory.isBlank() ? null : remoteDirectory;
        FTPFile[] files = current.listFiles(path);
        if (files == null) throw commandFailure(current, "list the remote folder");
        List<Entry> entries = new ArrayList<>();
        for (FTPFile file : files) {
            String name = file.getName();
            if (name == null || name.isBlank() || name.equals(".") || name.equals("..")) continue;
            Instant modified = file.getTimestamp() == null ? null : file.getTimestamp().toInstant();
            entries.add(new Entry(name, file.isDirectory(), file.getSize(), modified));
        }
        entries.sort(Comparator.comparing(Entry::directory).reversed().thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    public synchronized boolean exists(String remotePath) throws IOException {
        FTPClient current = requireClient();
        String original = current.printWorkingDirectory();
        if (current.changeWorkingDirectory(remotePath)) {
            current.changeWorkingDirectory(original);
            return true;
        }
        String normalized = remotePath == null ? "" : remotePath;
        int slash = normalized.lastIndexOf('/');
        String parent = slash <= 0 ? "/" : normalized.substring(0, slash);
        String name = slash < 0 ? normalized : normalized.substring(slash + 1);
        FTPFile[] matches = current.listFiles(parent);
        if (matches == null) throw commandFailure(current, "check the remote destination");
        for (FTPFile match : matches) if (name.equals(match.getName())) return true;
        return false;
    }

    public synchronized void makeDirectory(String remotePath) throws IOException {
        FTPClient current = requireClient();
        if (!current.makeDirectory(remotePath)) throw commandFailure(current, "create the remote folder");
    }

    public synchronized void rename(String source, String destination) throws IOException {
        FTPClient current = requireClient();
        if (!current.rename(source, destination)) throw commandFailure(current, "rename the remote item");
    }

    public synchronized void delete(String remotePath) throws IOException {
        FTPClient current = requireClient();
        String originalDirectory = current.printWorkingDirectory();
        if (current.changeWorkingDirectory(remotePath)) {
            FTPFile[] children = current.listFiles();
            if (children != null) {
                for (FTPFile child : children) {
                    String name = child.getName();
                    if (name == null || name.equals(".") || name.equals("..")) continue;
                    delete(join(remotePath, name));
                }
            }
            current.changeWorkingDirectory(originalDirectory);
            if (!current.removeDirectory(remotePath)) throw commandFailure(current, "delete the remote folder");
        } else if (!current.deleteFile(remotePath)) {
            throw commandFailure(current, "delete the remote file");
        }
    }

    public synchronized void upload(Path local, String remotePath) throws IOException {
        cancelled.set(false);
        uploadInternal(local, remotePath);
    }

    private void uploadInternal(Path local, String remotePath) throws IOException {
        ensureNotCancelled();
        if (Files.isDirectory(local)) {
            FTPClient current = requireClient();
            if (!current.makeDirectory(remotePath) && !current.changeWorkingDirectory(remotePath)) {
                throw commandFailure(current, "create the remote folder");
            }
            try (var children = Files.list(local)) {
                for (Path child : children.toList()) uploadInternal(child, join(remotePath, child.getFileName().toString()));
            }
            return;
        }
        uploadFile(local, remotePath);
    }

    private void uploadFile(Path local, String remotePath) throws IOException {
        FTPClient current = requireClient();
        try (InputStream input = Files.newInputStream(local)) {
            OutputStream output = current.storeFileStream(remotePath);
            if (output == null) throw commandFailure(current, "start the upload");
            activeOutput = output;
            copy(input, output);
            output.close();
            activeOutput = null;
            if (!current.completePendingCommand()) throw commandFailure(current, "finish the upload");
        } finally {
            activeOutput = null;
        }
        ensureNotCancelled();
        long localSize = Files.size(local);
        FTPFile[] result = current.listFiles(remotePath);
        if (result != null && result.length == 1 && result[0].getSize() >= 0 && result[0].getSize() != localSize) {
            throw new IOException("Upload size verification failed for " + local.getFileName());
        }
    }

    public synchronized void download(String remotePath, Path local) throws IOException {
        cancelled.set(false);
        downloadInternal(remotePath, local);
    }

    private void downloadInternal(String remotePath, Path local) throws IOException {
        ensureNotCancelled();
        FTPClient current = requireClient();
        FTPFile[] entries = current.listFiles(remotePath);
        if (entries == null || entries.length == 0) throw commandFailure(current, "inspect the remote item");
        FTPFile remote = entries[0];
        if (remote.isDirectory()) {
            Files.createDirectories(local);
            FTPFile[] children = current.listFiles(remotePath);
            if (children == null) throw commandFailure(current, "list the remote folder");
            for (FTPFile child : children) {
                String name = child.getName();
                if (name == null || name.equals(".") || name.equals("..")) continue;
                downloadInternal(join(remotePath, name), local.resolve(name));
            }
            return;
        }
        downloadFile(remotePath, local, remote.getSize());
    }

    private void downloadFile(String remotePath, Path local, long expectedSize) throws IOException {
        FTPClient current = requireClient();
        Path destination = local.toAbsolutePath().normalize();
        Files.createDirectories(destination.getParent());
        Path temporary = Files.createTempFile(destination.getParent(), ".wayfar-ftp-", ".part");
        try {
            try (OutputStream output = Files.newOutputStream(temporary)) {
                InputStream input = current.retrieveFileStream(remotePath);
                if (input == null) throw commandFailure(current, "start the download");
                activeInput = input;
                copy(input, output);
                input.close();
                activeInput = null;
                if (!current.completePendingCommand()) throw commandFailure(current, "finish the download");
            } finally {
                activeInput = null;
            }
            ensureNotCancelled();
            long actualSize = Files.size(temporary);
            if (expectedSize >= 0 && actualSize != expectedSize) {
                throw new IOException("Download size verification failed for " + destination.getFileName());
            }
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public void cancelTransfer() {
        cancelled.set(true);
        closeQuietly(activeInput);
        closeQuietly(activeOutput);
    }

    private void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        try {
            int count;
            while ((count = input.read(buffer)) >= 0) {
                ensureNotCancelled();
                output.write(buffer, 0, count);
            }
        } catch (IOException error) {
            if (cancelled.get()) throw new CancellationException("FTP transfer cancelled");
            throw error;
        }
    }

    private void ensureNotCancelled() {
        if (cancelled.get()) throw new CancellationException("FTP transfer cancelled");
    }

    private FTPClient requireClient() throws IOException {
        FTPClient current = client;
        if (current == null || !current.isConnected()) throw new IOException("The FTP connection is closed. Connect again and retry.");
        return current;
    }

    private static IOException commandFailure(FTPClient current, String action) {
        return new IOException("Could not " + action + ": " + reply(current));
    }

    private static String reply(FTPClient current) {
        String text = current.getReplyString();
        return text == null || text.isBlank() ? "server did not provide details" : text.strip();
    }

    private static String join(String directory, String child) {
        String base = directory == null || directory.isBlank() ? "/" : directory;
        return base.endsWith("/") ? base + child : base + "/" + child;
    }

    private static String safeName(String name) {
        return name == null ? "profile" : name.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    private static void closeQuietly(AutoCloseable stream) {
        if (stream != null) try { stream.close(); } catch (Exception ignored) { }
    }

    private static void disconnectQuietly(FTPClient client) {
        if (client == null || !client.isConnected()) return;
        try { client.logout(); } catch (IOException ignored) { }
        try { client.disconnect(); } catch (IOException ignored) { }
    }

    @Override
    public void close() {
        cancelTransfer();
        FTPClient closing = client;
        client = null;
        Thread.ofVirtual().name("ftp-disconnect-" + safeName(profile.name)).start(() -> disconnectQuietly(closing));
    }
}
