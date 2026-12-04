package africa.jopen.wayfar.session;

import africa.jopen.wayfar.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/** App-local known-hosts store with SHA-256 fingerprints. */
public final class KnownHostsStore {
    public static final int FORMAT_VERSION = 1;

    public static final class File {
        public int version = FORMAT_VERSION;
        public List<KnownHostRecord> hosts = new ArrayList<>();
    }

    public enum Status {
        MATCH, NEW, MISMATCH
    }

    public record Check(Status status, KnownHostRecord stored) {
    }

    private final Path file;
    private final List<KnownHostRecord> hosts = new CopyOnWriteArrayList<>();

    public KnownHostsStore() {
        this(africa.jopen.wayfar.AppPaths.defaultPaths().knownHostsFile());
    }

    public KnownHostsStore(Path file) {
        this.file = file;
        File loaded = Json.read(file, File.class, null);
        if (loaded != null && loaded.hosts != null) {
            hosts.addAll(loaded.hosts);
        }
    }

    public Path file() {
        return file;
    }

    public List<KnownHostRecord> all() {
        return List.copyOf(hosts);
    }

    public Check check(String host, int port, PublicKey key) {
        String keyType = key.getAlgorithm();
        String encoded = Base64.getEncoder().encodeToString(key.getEncoded());
        Optional<KnownHostRecord> existing = hosts.stream()
                .filter(h -> sameHost(h.host, host) && h.port == port)
                .findFirst();
        if (existing.isEmpty()) {
            return new Check(Status.NEW, null);
        }
        KnownHostRecord record = existing.get();
        boolean same = record.keyType.equalsIgnoreCase(keyType) && record.keyBase64.equals(encoded);
        return new Check(same ? Status.MATCH : Status.MISMATCH, record);
    }

    public synchronized void remember(String host, int port, PublicKey key, String fingerprint) {
        String keyType = key.getAlgorithm();
        String encoded = Base64.getEncoder().encodeToString(key.getEncoded());
        hosts.removeIf(h -> sameHost(h.host, host) && h.port == port);
        KnownHostRecord record = new KnownHostRecord();
        record.host = host;
        record.port = port;
        record.keyType = keyType;
        record.keyBase64 = encoded;
        record.fingerprint = fingerprint;
        hosts.add(record);
        save();
    }

    public synchronized void remove(KnownHostRecord record) {
        hosts.remove(record);
        save();
    }

    public synchronized void clear() {
        hosts.clear();
        save();
    }

    /**
     * Import simple (non-hashed) entries from an OpenSSH known_hosts file.
     * Hashed entries are skipped because resolving them needs the host hash at connect time.
     */
    public synchronized int importOpenSsh(Path knownHosts) throws IOException {
        if (!Files.exists(knownHosts)) {
            return 0;
        }
        int imported = 0;
        for (String line : Files.readAllLines(knownHosts)) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("|")) {
                continue;
            }
            String[] parts = line.split("\\s+");
            if (parts.length < 3) {
                continue;
            }
            String[] hostPatterns = parts[0].split(",");
            String keyType = parts[1];
            String keyData = parts[2];
            for (String pattern : hostPatterns) {
                if (pattern.isBlank() || pattern.startsWith("!") || pattern.contains("*")) {
                    continue;
                }
                String host = pattern;
                int port = 22;
                if (pattern.startsWith("[") && pattern.contains("]:")) {
                    int end = pattern.indexOf("]:");
                    host = pattern.substring(1, end);
                    try {
                        port = Integer.parseInt(pattern.substring(end + 2));
                    } catch (NumberFormatException ignored) {
                        port = 22;
                    }
                }
                KnownHostRecord record = new KnownHostRecord();
                record.host = host;
                record.port = port;
                record.keyType = keyType;
                record.keyBase64 = keyData;
                record.fingerprint = "imported";
                String recordHost = host;
                int recordPort = port;
                hosts.removeIf(h -> sameHost(h.host, recordHost) && h.port == recordPort);
                hosts.add(record);
                imported++;
            }
        }
        save();
        return imported;
    }

    private void save() {
        try {
            File f = new File();
            f.hosts = new ArrayList<>(hosts);
            Json.write(file, f);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save known hosts: " + e.getMessage(), e);
        }
    }

    private static boolean sameHost(String a, String b) {
        return a != null && b != null && a.trim().toLowerCase(Locale.ROOT)
                .equals(b.trim().toLowerCase(Locale.ROOT));
    }
}
