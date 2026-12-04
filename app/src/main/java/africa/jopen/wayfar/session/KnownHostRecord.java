package africa.jopen.wayfar.session;

import java.time.Instant;

/** One trusted host key. */
public class KnownHostRecord {
    public String host = "";
    public int port = 22;
    public String keyType = "";
    public String keyBase64 = "";
    public String fingerprint = "";
    public Instant addedAt = Instant.now();

    /** Alias kept for display code that uses the name firstSeen. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    public Instant firstSeen() { return addedAt; }

    public String hostPort() {
        String h = host.contains(":") ? "[" + host + "]" : host;
        return h + ":" + port;
    }
}
