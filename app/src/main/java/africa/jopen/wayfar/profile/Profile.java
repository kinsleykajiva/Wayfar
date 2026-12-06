package africa.jopen.wayfar.profile;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.Instant;
import java.util.UUID;

/** A saved connection profile. Secrets are never stored in this object on disk. */
public class Profile {
    public String id = UUID.randomUUID().toString();
    public String name = "New profile";
    public String colorTag = "#4f8cff";
    public String host = "";
    public int port = 22;
    public String username = "";
    public ConnectionType connectionType = ConnectionType.SSH;

    public AuthMethod authMethod = AuthMethod.PASSWORD;
    public String privateKeyPath = "";
    public boolean storePassword = false;
    public boolean keyboardInteractiveFallback = true;
    public String elevation = "none";

    public boolean autoOpenTerminal = true;
    public boolean autoOpenSftp = false;
    public boolean autoReconnect = true;
    public int keepaliveSeconds = 30;
    public boolean startMinimized = false;

    public TerminalPrefs terminal = new TerminalPrefs();
    public SftpPrefs sftp = new SftpPrefs();
    public ProxyConfig proxy = new ProxyConfig();

    public String notes = "";
    public Instant lastConnectedAt;
    public String group = "";
    public String tags = "";
    public boolean favorite = false;
    public String jumpHost = "";
    public boolean allowLegacyAlgorithms = false;
    public String startupCommands = "";
    public java.util.List<Snippet> snippets = new java.util.ArrayList<>();
    public java.util.List<ServerAction> serverActions = new java.util.ArrayList<>();

    public static class Snippet {
        public String name = "";
        public String command = "";
        public boolean executeImmediately = true;

        public Snippet() {
        }

        public Snippet(String name, String command, boolean executeImmediately) {
            this.name = name;
            this.command = command;
            this.executeImmediately = executeImmediately;
        }

        public Snippet copy() {
            return new Snippet(name, command, executeImmediately);
        }
    }

    public static class ServerAction {
        public String name = "";
        public String command = "";
        public boolean confirmBeforeRun = true;

        public ServerAction() {
        }

        public ServerAction(String name, String command, boolean confirmBeforeRun) {
            this.name = name;
            this.command = command;
            this.confirmBeforeRun = confirmBeforeRun;
        }

        public ServerAction copy() {
            return new ServerAction(name, command, confirmBeforeRun);
        }
    }

    /** In-memory only. Persisted separately in Keychain / the encrypted vault. */
    @JsonIgnore
    public transient String password = "";

    /** In-memory only passphrase for the private key. */
    @JsonIgnore
    public transient String keyPassphrase = "";

    public static Profile createDefault(String name) {
        Profile p = new Profile();
        p.name = name;
        return p;
    }

    public String displayHost() {
        String h = host == null ? "" : host.trim();
        if (h.contains(":") && !h.startsWith("[")) {
            return "[" + h + "]";
        }
        return h;
    }

    public String target() {
        String user = username == null || username.isBlank() ? "" : username + "@";
        return user + displayHost() + ":" + port;
    }

    public String windowTitle(String suffix) {
        return name + " - " + target() + " - " + suffix;
    }

    public Profile copy() {
        Profile p = new Profile();
        p.id = UUID.randomUUID().toString();
        p.name = name;
        p.colorTag = colorTag;
        p.host = host;
        p.port = port;
        p.username = username;
        p.connectionType = connectionType == null ? ConnectionType.SSH : connectionType;
        p.authMethod = authMethod;
        p.privateKeyPath = privateKeyPath;
        p.storePassword = false;
        p.keyboardInteractiveFallback = keyboardInteractiveFallback;
        p.elevation = elevation;
        p.autoOpenTerminal = autoOpenTerminal;
        p.autoOpenSftp = autoOpenSftp;
        p.autoReconnect = autoReconnect;
        p.keepaliveSeconds = keepaliveSeconds;
        p.startMinimized = startMinimized;
        p.terminal = terminal == null ? new TerminalPrefs() : terminal.copy();
        p.sftp = sftp == null ? new SftpPrefs() : sftp.copy();
        p.proxy = proxy == null ? new ProxyConfig() : proxy.copy();
        p.notes = notes;
        p.lastConnectedAt = null;
        p.group = group;
        p.tags = tags;
        p.favorite = favorite;
        p.jumpHost = jumpHost;
        p.allowLegacyAlgorithms = allowLegacyAlgorithms;
        p.startupCommands = startupCommands;
        if (snippets != null) {
            for (Snippet s : snippets) {
                p.snippets.add(s.copy());
            }
        }
        if (serverActions != null) {
            for (ServerAction a : serverActions) {
                p.serverActions.add(a.copy());
            }
        }
        return p;
    }

    public boolean isRunnable() {
        return host != null && !host.isBlank() && port > 0 && port <= 65535
                && username != null && !username.isBlank();
    }

    @Override
    public String toString() {
        return name;
    }
}
