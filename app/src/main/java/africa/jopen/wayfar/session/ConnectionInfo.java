package africa.jopen.wayfar.session;

public record ConnectionInfo(
        String serverVersion,
        String hostKeyType,
        String hostKeyFingerprint,
        String cipher,
        String mac,
        String kex) {
}
