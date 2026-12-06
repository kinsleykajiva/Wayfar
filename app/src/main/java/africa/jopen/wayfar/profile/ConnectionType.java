package africa.jopen.wayfar.profile;

/** Protocol used by a saved server profile. FTP is independent from SSH/SFTP. */
public enum ConnectionType {
    SSH("SSH + SFTP", 22),
    FTP("FTP only", 21);

    private final String label;
    private final int defaultPort;

    ConnectionType(String label, int defaultPort) {
        this.label = label;
        this.defaultPort = defaultPort;
    }

    public String label() {
        return label;
    }

    public int defaultPort() {
        return defaultPort;
    }

    @Override
    public String toString() {
        return label;
    }
}
