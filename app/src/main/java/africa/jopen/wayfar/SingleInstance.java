package africa.jopen.wayfar;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/** A per-user loopback rendezvous that forwards later launches to the first process. */
public final class SingleInstance implements AutoCloseable {
    private static final int PORT = 38471;
    private static final String TOKEN = "wayfar-activate-v1";
    private static final AtomicBoolean ACTIVATION_PENDING = new AtomicBoolean();
    private final ServerSocket server;
    private final Thread listener;
    private final Runnable activation;

    private SingleInstance(ServerSocket server, Runnable activation) {
        this.server = server;
        this.activation = activation;
        listener = Thread.ofVirtual().name("wayfar-instance-listener").start(() -> {
            while (!server.isClosed()) {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2000);
                    byte[] request = socket.getInputStream().readNBytes(TOKEN.length());
                    if (TOKEN.equals(new String(request, StandardCharsets.US_ASCII))) {
                        ACTIVATION_PENDING.set(true);
                        javafx.application.Platform.runLater(activation);
                    }
                } catch (IOException e) {
                    if (!server.isClosed()) Thread.yield();
                }
            }
        });
    }

    /** Returns null after asking an already-running instance to show its window. */
    public static SingleInstance acquire(Runnable activation) {
        try {
            ServerSocket socket = new ServerSocket(PORT, 8, InetAddress.getLoopbackAddress());
            socket.setReuseAddress(false);
            return new SingleInstance(socket, activation);
        } catch (IOException alreadyRunning) {
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), PORT)) {
                socket.setSoTimeout(2000);
                socket.getOutputStream().write(TOKEN.getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().flush();
            } catch (IOException unavailable) {
                // If another user/process owns the port, don't forward anything or exit the app.
                return null;
            }
            return null;
        }
    }

    public void activateIfRequested() {
        if (ACTIVATION_PENDING.getAndSet(false)) activation.run();
    }

    @Override public void close() {
        try { server.close(); } catch (IOException ignored) { }
        try { listener.join(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
