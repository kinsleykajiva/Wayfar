package africa.jopen.wayfar.profile;

public class ProxyConfig {
    public enum Type {
        NONE("None"),
        HTTP("HTTP CONNECT"),
        SOCKS5("SOCKS5");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public Type type = Type.NONE;
    public String host = "";
    public int port = 1080;
    public String username = "";
    public boolean useAuthentication = false;
    // Never serialized; kept in memory or the vault only.
    public transient String password = "";

    public ProxyConfig copy() {
        ProxyConfig p = new ProxyConfig();
        p.type = type;
        p.host = host;
        p.port = port;
        p.username = username;
        p.useAuthentication = useAuthentication;
        return p;
    }
}
