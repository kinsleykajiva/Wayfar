package africa.jopen.wayfar.session;

import africa.jopen.wayfar.Fx;
import africa.jopen.wayfar.settings.AppSettings;
import africa.jopen.wayfar.profile.AuthMethod;
import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.profile.SecretService;
import africa.jopen.wayfar.profile.TerminalPrefs;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import org.apache.sshd.client.SshClient;
import org.apache.sshd.client.auth.keyboard.UserInteraction;
import org.apache.sshd.client.channel.ChannelExec;
import org.apache.sshd.client.channel.ChannelShell;
import org.apache.sshd.client.channel.ClientChannelEvent;
import org.apache.sshd.client.future.AuthFuture;
import org.apache.sshd.client.future.ConnectFuture;
import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.common.channel.PtyChannelConfiguration;
import org.apache.sshd.common.channel.PtyMode;
import org.apache.sshd.common.config.keys.FilePasswordProvider;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.kex.KexProposalOption;
import org.apache.sshd.common.keyprovider.FileKeyPairProvider;
import org.apache.sshd.core.CoreModuleProperties;
import org.apache.sshd.sftp.client.SftpClient;
import org.apache.sshd.sftp.client.SftpClientFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.PublicKey;
import java.time.Duration;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javafx.beans.property.LongProperty;
import javafx.beans.property.SimpleLongProperty;

/**
 * Owns the one SSH connection for the active profile. All windows request channels from here.
 * Every blocking operation runs on a background thread.
 */
public final class SessionManager {
    private static final Logger LOG = LoggerFactory.getLogger(SessionManager.class);

    public interface Listener {
        void stateChanged(SessionState oldState, SessionState newState);
    }

    public interface InteractivePrompt {
        /** Return the answer, or null to abort. secret=true renders a password field. */
        String prompt(String title, String message, boolean secret);
    }

    private final Profile profile;
    private final AppSettings settings;
    private final ConnectionLog log;
    private final KnownHostsStore knownHosts;
    private final SecretService secrets;
    private final HostKeyPrompter hostKeyPrompter;
    private final InteractivePrompt interactivePrompt;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    private final ObjectProperty<SessionState> state = new SimpleObjectProperty<>(SessionState.DISCONNECTED);
    private final ObjectProperty<ConnectionInfo> connectionInfo = new SimpleObjectProperty<>();
    private final LongProperty latencyMs = new SimpleLongProperty(-1);
    private final LongProperty bytesIn = new SimpleLongProperty(0);
    private final LongProperty bytesOut = new SimpleLongProperty(0);
    private final AtomicLong totalBytesIn = new AtomicLong();
    private final AtomicLong totalBytesOut = new AtomicLong();

    private final AtomicBoolean connecting = new AtomicBoolean(false);
    private final AtomicBoolean closing = new AtomicBoolean(false);
    private final AtomicInteger reconnectAttempt = new AtomicInteger();
    private volatile SshClient client;
    private volatile ClientSession session;
    private volatile SftpClient sftp;
    private volatile ProxyTunnel proxyTunnel;
    private volatile ScheduledExecutorService monitor;

    public SessionManager(Profile profile, AppSettings settings, ConnectionLog log,
                          KnownHostsStore knownHosts, SecretService secrets,
                          HostKeyPrompter hostKeyPrompter, InteractivePrompt interactivePrompt) {
        this.profile = profile;
        this.settings = settings;
        this.log = log;
        this.knownHosts = knownHosts;
        this.secrets = secrets;
        this.hostKeyPrompter = hostKeyPrompter;
        this.interactivePrompt = interactivePrompt;
    }

    public Profile profile() {
        return profile;
    }

    public ConnectionLog log() {
        return log;
    }

    public SessionState state() {
        return state.get();
    }

    public ObjectProperty<SessionState> stateProperty() {
        return state;
    }

    public ObjectProperty<ConnectionInfo> connectionInfoProperty() {
        return connectionInfo;
    }

    public ConnectionInfo connectionInfo() {
        return connectionInfo.get();
    }

    public LongProperty latencyMsProperty() {
        return latencyMs;
    }

    public LongProperty bytesInProperty() {
        return bytesIn;
    }

    public LongProperty bytesOutProperty() {
        return bytesOut;
    }

    public void recordBytesIn(long delta) {
        if (delta > 0) {
            long val = totalBytesIn.addAndGet(delta);
            Fx.run(() -> bytesIn.set(val));
        }
    }

    public void recordBytesOut(long delta) {
        if (delta > 0) {
            long val = totalBytesOut.addAndGet(delta);
            Fx.run(() -> bytesOut.set(val));
        }
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public boolean isConnected() {
        ClientSession s = session;
        return s != null && s.isOpen() && s.isAuthenticated();
    }

    public ClientSession session() {
        return session;
    }

    /** Connect in the background. The returned future completes on success or exceptionally. */
    public CompletableFuture<Void> connect() {
        closing.set(false);
        if (isConnected()) {
            return CompletableFuture.completedFuture(null);
        }
        CompletableFuture<Void> result = new CompletableFuture<>();
        Thread.ofVirtual().name("ssh-connect-" + profile.name).start(() -> {
            try {
                doConnect();
                result.complete(null);
            } catch (Exception e) {
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    private void doConnect() throws Exception {
        if (!connecting.compareAndSet(false, true)) {
            return;
        }
        if (closing.get()) {
            connecting.set(false);
            return;
        }
        setState(SessionState.CONNECTING);
        log.info("Connecting to " + profile.username + "@" + profile.displayHost() + ":" + profile.port + " ...");
        try {
            SshClient c = SshClient.setUpDefaultClient();
            WayfarServerKeyVerifier serverKeyVerifier = new WayfarServerKeyVerifier(
                    knownHosts, hostKeyPrompter, log, profile.host, profile.port);
            c.setServerKeyVerifier(serverKeyVerifier);
            if (profile.authMethod == AuthMethod.AGENT && OpenSshAgentFactory.isAvailable()) {
                c.setAgentFactory(OpenSshAgentFactory.fromEnv());
            }
            CoreModuleProperties.IO_CONNECT_TIMEOUT.set(c, Duration.ofSeconds(20));
            CoreModuleProperties.AUTH_TIMEOUT.set(c, Duration.ofSeconds(30));
            CoreModuleProperties.CHANNEL_OPEN_TIMEOUT.set(c, Duration.ofSeconds(20));
            if (profile.keepaliveSeconds > 0) {
                CoreModuleProperties.HEARTBEAT_INTERVAL.set(c, Duration.ofSeconds(profile.keepaliveSeconds));
            }
            c.start();
            this.client = c;

            String connectHost = profile.host;
            int connectPort = profile.port;
            if (profile.proxy != null && profile.proxy.type != africa.jopen.wayfar.profile.ProxyConfig.Type.NONE
                    && profile.proxy.host != null && !profile.proxy.host.isBlank()) {
                if (profile.proxy.useAuthentication && (profile.proxy.password == null || profile.proxy.password.isEmpty())
                        && secrets != null) {
                    String savedProxyPass = secrets.getSecret(secrets.proxyPasswordKey(profile));
                    if (savedProxyPass != null) {
                        profile.proxy.password = savedProxyPass;
                    }
                }
                log.info("Opening " + profile.proxy.type + " tunnel via "
                        + profile.proxy.host + ":" + profile.proxy.port);
                proxyTunnel = ProxyTunnel.start(profile.proxy, profile.host, profile.port);
                connectHost = "127.0.0.1";
                connectPort = proxyTunnel.localPort();
            }

            long startNs = System.nanoTime();
            ConnectFuture connect = c.connect(profile.username, connectHost, connectPort)
                    .verify(Duration.ofSeconds(25));
            ClientSession s = connect.getSession();
            long connectMs = Math.max(1, (System.nanoTime() - startNs) / 1_000_000L);
            Fx.run(() -> latencyMs.set(connectMs));
            this.session = s;
            log.success("Connection established with " + s.getServerVersion());
            PublicKey serverKey = serverKeyVerifier.verifiedServerKey();
            if (serverKey == null) {
                throw new IOException("The SSH server did not provide a verifiable host key");
            }
            String serverKeyAlgorithm = serverKey.getAlgorithm();
            String fingerprint = KeyUtils.getFingerPrint(serverKey);
            log.info("Host key: " + serverKeyAlgorithm + " " + fingerprint);
            String cipher = s.getNegotiatedKexParameter(KexProposalOption.C2SENC);
            String mac = s.getNegotiatedKexParameter(KexProposalOption.C2SMAC);
            String kex = s.getNegotiatedKexParameter(KexProposalOption.ALGORITHMS);
            log.info("Key exchange: " + kex + " · cipher " + cipher + " · MAC " + mac);
            setState(SessionState.AUTHENTICATING);
            authenticate(s);
            log.success("Authentication completed");
            ConnectionInfo info = new ConnectionInfo(
                    s.getServerVersion(), serverKeyAlgorithm, fingerprint, cipher, mac, kex);
            Fx.run(() -> connectionInfo.set(info));
            setState(SessionState.CONNECTED);
            reconnectAttempt.set(0);
            startMonitor();
        } catch (Exception e) {
            closeQuietly();
            setState(SessionState.ERROR);
            String message = friendly(e);
            log.error("Connection failed: " + message);
            throw e;
        } finally {
            connecting.set(false);
        }
    }

    private void authenticate(ClientSession s) throws Exception {
        if (profile.keyboardInteractiveFallback || profile.authMethod == AuthMethod.KEYBOARD_INTERACTIVE) {
            s.setUserInteraction(new UserInteraction() {
                @Override
                public String[] interactive(ClientSession session, String name, String instruction,
                                            String lang, String[] prompts, boolean[] echo) {
                    String[] answers = new String[prompts.length];
                    for (int i = 0; i < prompts.length; i++) {
                        String text = prompts[i];
                        boolean secret = !echo[i] || looksSecret(text);
                        answers[i] = ask(text, secret);
                        if (answers[i] == null) {
                            return null;
                        }
                    }
                    return answers;
                }

                @Override
                public String getUpdatedPassword(ClientSession session, String prompt, String lang) {
                    return ask(prompt, true);
                }
            });
        }

        switch (profile.authMethod) {
            case PUBLIC_KEY -> addPublicKey(s);
            case PASSWORD -> addPassword(s);
            case KEYBOARD_INTERACTIVE -> {
                // Interactive prompts are handled by UserInteraction.
            }
            case AGENT -> {
                if (OpenSshAgentFactory.isAvailable()) {
                    log.info("Using SSH agent (" + System.getenv("SSH_AUTH_SOCK") + ")");
                } else {
                    log.warn("SSH_AUTH_SOCK is not set; falling back to password prompt");
                    addPassword(s);
                }
            }
        }

        AuthFuture auth = s.auth().verify(Duration.ofSeconds(40));
        if (!s.isAuthenticated()) {
            throw new IOException("The server did not accept the credentials");
        }
    }

    private void addPassword(ClientSession s) {
        String password = profile.password;
        if (password == null || password.isEmpty()) {
            password = ask("Password for " + profile.username + "@" + profile.target(), true);
        }
        if (password == null) {
            throw new IllegalStateException("No password supplied");
        }
        profile.password = password;
        s.addPasswordIdentity(password);
    }

    private void addPublicKey(ClientSession s) throws Exception {
        String keyPath = profile.privateKeyPath;
        if (keyPath == null || keyPath.isBlank()) {
            throw new IllegalStateException("Choose a private key file first");
        }
        String passphrase = profile.keyPassphrase;
        if (passphrase == null || passphrase.isEmpty()) {
            // Ask only if needed: try without a passphrase first.
            passphrase = "";
        }
        FileKeyPairProvider provider = new FileKeyPairProvider(Path.of(keyPath));
        if (!passphrase.isEmpty()) {
            provider.setPasswordFinder(FilePasswordProvider.of(passphrase));
        }
        Iterable<KeyPair> keys;
        try {
            keys = provider.loadKeys(s);
        } catch (Exception e) {
            String typed = ask("Passphrase for " + Path.of(keyPath).getFileName(), true);
            if (typed == null) {
                throw new IllegalStateException("The private key could not be loaded", e);
            }
            profile.keyPassphrase = typed;
            FileKeyPairProvider retry = new FileKeyPairProvider(Path.of(keyPath));
            retry.setPasswordFinder(FilePasswordProvider.of(typed));
            keys = retry.loadKeys(s);
        }
        int added = 0;
        for (KeyPair kp : keys) {
            s.addPublicKeyIdentity(kp);
            added++;
        }
        if (added == 0) {
            throw new IllegalStateException("No usable key pairs found in " + keyPath);
        }
        log.info("Loaded " + added + " key pair(s) from " + keyPath);
    }

    private String ask(String message, boolean secret) {
        if (interactivePrompt == null) {
            return profile.password == null || profile.password.isEmpty() ? null : profile.password;
        }
        String answer = interactivePrompt.prompt("Authentication", message, secret);
        if (answer != null && secret) {
            profile.password = answer;
        }
        return answer;
    }

    private static boolean looksSecret(String prompt) {
        String p = prompt == null ? "" : prompt.toLowerCase();
        return p.contains("password") || p.contains("passphrase") || p.contains("verification code")
                || p.contains("token") || p.contains("otp");
    }

    private void startMonitor() {
        if (monitor != null) {
            monitor.shutdownNow();
        }
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ssh-health-" + profile.name);
            t.setDaemon(true);
            return t;
        });
        monitor = scheduler;
        scheduler.scheduleWithFixedDelay(this::healthCheck, 5, 5, TimeUnit.SECONDS);
    }

    private void healthCheck() {
        if (closing.get()) {
            return;
        }
        SessionState current = state.get();
        if (current != SessionState.CONNECTED) {
            return;
        }
        ClientSession s = session;
        SshClient c = client;
        if (s == null || !s.isOpen() || c == null || !c.isStarted()) {
            onConnectionLost();
            return;
        }
        try {
            long t0 = System.nanoTime();
            s.sendIgnoreMessage(new byte[0]);
            long ms = Math.max(1, (System.nanoTime() - t0) / 1_000_000L);
            Fx.run(() -> latencyMs.set(ms));
        } catch (IOException e) {
            onConnectionLost();
        }
    }

    private void onConnectionLost() {
        if (closing.get()) {
            return;
        }
        log.warn("Connection lost to " + profile.target());
        closeChannels();
        if (profile.autoReconnect) {
            setState(SessionState.RECONNECTING);
            scheduleReconnect();
        } else {
            setState(SessionState.OFFLINE);
        }
    }

    private void scheduleReconnect() {
        int attempt = reconnectAttempt.incrementAndGet();
        if (attempt > 6) {
            setState(SessionState.OFFLINE);
            log.error("Giving up after 6 reconnect attempts");
            return;
        }
        long baseDelay = Math.min(30, (1L << Math.min(5, attempt))) * 1000L;
        long delay = baseDelay + (long) (Math.random() * 600);
        log.info("Reconnect attempt " + attempt + " in " + (delay / 1000) + "s");
        Thread.ofVirtual().start(() -> {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (closing.get()) {
                return;
            }
            try {
                closeQuietly();
                doConnect();
                log.success("Reconnected to " + profile.target());
                notifyReconnected();
            } catch (Exception e) {
                log.error("Reconnect failed: " + friendly(e));
                scheduleReconnect();
            }
        });
    }

    private void notifyReconnected() {
        for (Listener l : listeners) {
            try {
                l.stateChanged(SessionState.RECONNECTING, SessionState.CONNECTED);
            } catch (RuntimeException e) {
                LOG.debug("Listener failed", e);
            }
        }
    }

    /** Force a reconnect now (manual Retry). */
    public CompletableFuture<Void> reconnect() {
        closing.set(false);
        reconnectAttempt.set(0);
        closeQuietly();
        setState(SessionState.RECONNECTING);
        return connect();
    }

    public SftpClient sftp() throws IOException {
        ClientSession s = session;
        if (s == null || !s.isOpen() || !s.isAuthenticated()) {
            throw new IOException("Not connected");
        }
        SftpClient current = sftp;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (sftp == null) {
                sftp = SftpClientFactory.instance().createSftpClient(s);
                log.info("SFTP channel opened (version " + sftp.getVersion() + ")");
            }
            return sftp;
        }
    }

    /** Dedicated SFTP channel for parallel background transfers (caller must close). */
    public SftpClient openSftpChannel() throws IOException {
        ClientSession s = session;
        if (s == null || !s.isOpen() || !s.isAuthenticated()) {
            throw new IOException("Not connected");
        }
        return SftpClientFactory.instance().createSftpClient(s);
    }

    public synchronized void restartSftp() throws IOException {
        closeSftp();
        sftp();
    }

    /** Tear down the SSH connection and rebuild it while keeping the manager instance alive. */
    public CompletableFuture<Void> resetSession() {
        log.warn("Resetting SSH session for " + profile.target());
        closing.set(false);
        return reconnect();
    }

    public synchronized void closeSftp() {
        if (sftp != null) {
            try {
                sftp.close();
                log.info("SFTP channel closed");
            } catch (IOException e) {
                LOG.debug("SFTP close failed", e);
            }
            sftp = null;
        }
    }

    public ChannelShell openShell(int columns, int rows, TerminalPrefs prefs) throws IOException {
        ClientSession s = session;
        if (s == null || !s.isOpen() || !s.isAuthenticated()) {
            throw new IOException("Not connected");
        }
        PtyChannelConfiguration pty = new PtyChannelConfiguration();
        pty.setPtyType("xterm-256color");
        pty.setPtyColumns(Math.max(20, columns));
        pty.setPtyLines(Math.max(5, rows));
        pty.setPtyWidth(0);
        pty.setPtyHeight(0);
        pty.setPtyModes(Map.of(PtyMode.IUTF8, 1, PtyMode.ECHO, 1, PtyMode.ICANON, 1, PtyMode.ISIG, 1));
        Map<String, Object> env = new HashMap<>();
        env.put("TERM", "xterm-256color");
        env.put("LANG", "en_US.UTF-8");
        env.put("LC_ALL", "en_US.UTF-8");
        env.put("COLORTERM", "truecolor");
        ChannelShell channel = s.createShellChannel(pty, env);
        channel.open().verify(Duration.ofSeconds(20));
        log.success("Terminal channel opened");
        return channel;
    }

    public String execute(String command, Duration timeout) throws IOException {
        ClientSession s = session;
        if (s == null || !s.isOpen()) {
            throw new IOException("Not connected");
        }
        try (ChannelExec channel = s.createExecChannel(command, StandardCharsets.UTF_8, null, null)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            channel.setOut(out);
            channel.setErr(err);
            channel.open().verify(timeout);
            channel.waitFor(EnumSet.of(ClientChannelEvent.CLOSED), timeout);
            String stdout = out.toString(StandardCharsets.UTF_8);
            String stderr = err.toString(StandardCharsets.UTF_8);
            if (!stderr.isBlank() && stdout.isBlank()) {
                return stderr;
            }
            return stdout + (stderr.isBlank() ? "" : "\n" + stderr);
        }
    }

    public void disconnect() {
        closing.set(true);
        if (monitor != null) {
            monitor.shutdownNow();
            monitor = null;
        }
        closeQuietly();
        setState(SessionState.DISCONNECTED);
        log.info("Logged out from " + profile.target());
    }

    public void shutdown() {
        disconnect();
    }

    private void closeChannels() {
        closeSftp();
        ClientSession s = session;
        if (s != null) {
            s.close(true);
        }
        session = null;
    }

    private void closeQuietly() {
        closeChannels();
        SshClient c = client;
        if (c != null) {
            try {
                c.stop();
            } catch (RuntimeException e) {
                LOG.debug("Client stop failed", e);
            }
        }
        client = null;
        if (proxyTunnel != null) {
            proxyTunnel.close();
            proxyTunnel = null;
        }
        Fx.run(() -> {
            connectionInfo.set(null);
            latencyMs.set(-1);
        });
    }

    private void setState(SessionState next) {
        SessionState previous = state.get();
        if (previous == next) {
            return;
        }
        Fx.run(() -> state.set(next));
        for (Listener l : listeners) {
            try {
                l.stateChanged(previous, next);
            } catch (RuntimeException e) {
                LOG.debug("Listener failed", e);
            }
        }
    }

    public static String friendly(Throwable error) {
        Throwable e = error;
        while (e.getCause() != null && (e.getMessage() == null || e.getMessage().isBlank())) {
            e = e.getCause();
        }
        String message = e.getMessage();
        if (message == null || message.isBlank()) {
            message = e.getClass().getSimpleName();
        }
        String lower = message.toLowerCase();
        if (lower.contains("auth fail") || lower.contains("did not accept")) {
            return "Authentication failed. Check the username, password or key.";
        }
        if (lower.contains("connection refused")) {
            return "The server refused the connection on port " + ".";
        }
        if (lower.contains("unknown host") || lower.contains("unresolved")) {
            return "The host name could not be resolved. Check the spelling and your network.";
        }
        if (lower.contains("timeout") || lower.contains("timed out")) {
            return "The connection timed out. The server may be unreachable or a firewall is blocking it.";
        }
        if (lower.contains("host key")) {
            return "The host key could not be verified. The connection was stopped for your safety.";
        }
        return message;
    }

    /** Convenience for tests and diagnostics. */
    public String base64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }
}
