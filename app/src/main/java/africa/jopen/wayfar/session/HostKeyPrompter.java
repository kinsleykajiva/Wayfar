package africa.jopen.wayfar.session;

/** Asked when a host key is new or changed. Must return quickly and never on the FX thread. */
public interface HostKeyPrompter {
    Decision decide(Context context);

    enum Decision {
        ABORT, ACCEPT_ONCE, ACCEPT_AND_SAVE
    }

    record Context(String host, int port, String keyType, String fingerprint,
                   KnownHostRecord stored, boolean changed) {
    }
}
