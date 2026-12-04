package africa.jopen.wayfar.session;

import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.client.keyverifier.ServerKeyVerifier;
import org.apache.sshd.common.config.keys.KeyUtils;

import java.net.SocketAddress;
import java.security.PublicKey;

/** Verifies host keys against the app store and asks the user on first use or mismatch. */
public final class WayfarServerKeyVerifier implements ServerKeyVerifier {
    private final KnownHostsStore store;
    private final HostKeyPrompter prompter;
    private final ConnectionLog log;
    private final String expectedHost;
    private final int expectedPort;
    private volatile PublicKey verifiedServerKey;
    private volatile boolean rejected;

    public WayfarServerKeyVerifier(KnownHostsStore store, HostKeyPrompter prompter, ConnectionLog log) {
        this(store, prompter, log, null, -1);
    }

    public WayfarServerKeyVerifier(KnownHostsStore store, HostKeyPrompter prompter, ConnectionLog log,
                                   String expectedHost, int expectedPort) {
        this.store = store;
        this.prompter = prompter;
        this.log = log;
        this.expectedHost = expectedHost;
        this.expectedPort = expectedPort;
    }

    /** Returns the key accepted by the verifier for this connection, if one was accepted. */
    public PublicKey verifiedServerKey() {
        return verifiedServerKey;
    }

    public boolean wasRejected() {
        return rejected;
    }

    @Override
    public boolean verifyServerKey(ClientSession session, SocketAddress remoteAddress, PublicKey key) {
        String host = (expectedHost != null && !expectedHost.isBlank()) ? expectedHost : hostOf(remoteAddress);
        int port = expectedPort > 0 ? expectedPort : portOf(remoteAddress);
        String fingerprint = KeyUtils.getFingerPrint(key);
        KnownHostsStore.Check check = store.check(host, port, key);
        if (check.status() == KnownHostsStore.Status.MATCH) {
            log.info("Host key verified for " + host + ":" + port + " (" + fingerprint + ")");
            return accept(key);
        }
        if (prompter == null) {
            rejected = true;
            log.error("Unknown host key for " + host + ":" + port + " and no prompt is available");
            return false;
        }
        boolean changed = check.status() == KnownHostsStore.Status.MISMATCH;
        HostKeyPrompter.Decision decision = prompter.decide(new HostKeyPrompter.Context(
                host, port, key.getAlgorithm(), fingerprint, check.stored(), changed));
        if (decision == HostKeyPrompter.Decision.ACCEPT_AND_SAVE) {
            store.remember(host, port, key, fingerprint);
            log.success("Host key " + (changed ? "updated" : "trusted") + " for " + host + ":" + port);
            return accept(key);
        }
        if (decision == HostKeyPrompter.Decision.ACCEPT_ONCE) {
            log.warn("Host key accepted once for " + host + ":" + port + " (not saved)");
            return accept(key);
        }
        rejected = true;
        log.error("Host key rejected for " + host + ":" + port);
        return false;
    }

    private boolean accept(PublicKey key) {
        verifiedServerKey = key;
        return true;
    }

    private static String hostOf(SocketAddress address) {
        if (address instanceof java.net.InetSocketAddress inet) {
            return inet.getHostString();
        }
        return String.valueOf(address);
    }

    private static int portOf(SocketAddress address) {
        if (address instanceof java.net.InetSocketAddress inet) {
            return inet.getPort();
        }
        return 22;
    }
}
