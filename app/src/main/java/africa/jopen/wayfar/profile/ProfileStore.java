package africa.jopen.wayfar.profile;

import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.Json;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Loads and atomically saves profiles.json. */
public final class ProfileStore {
    public static final int FORMAT_VERSION = 1;

    public static final class File {
        public int version = FORMAT_VERSION;
        public List<Profile> profiles = new ArrayList<>();
    }

    private final Path file;
    private File data;

    public ProfileStore() {
        this(AppPaths.defaultPaths().profilesFile());
    }

    public ProfileStore(Path file) {
        this.file = file;
        this.data = Json.read(file, File.class, null);
        if (data == null || data.profiles == null) {
            data = new File();
        }
        if (data.profiles.isEmpty()) {
            data.profiles.add(Profile.createDefault("New profile"));
        }
        normalize();
    }

    public Path file() {
        return file;
    }

    public List<Profile> profiles() {
        return List.copyOf(data.profiles);
    }

    /** Alias for profiles() */
    public List<Profile> loadAll() {
        return profiles();
    }

    /** Save or update a single profile */
    public synchronized void save(Profile profile) {
        update(profile);
    }

    public Optional<Profile> findById(String id) {
        return data.profiles.stream().filter(p -> Objects.equals(p.id, id)).findFirst();
    }

    public Profile first() {
        return data.profiles.getFirst();
    }

    public synchronized void add(Profile profile) {
        Objects.requireNonNull(profile);
        if (profile.id == null || profile.id.isBlank()) {
            profile.id = java.util.UUID.randomUUID().toString();
        }
        profile.name = uniqueName(profile.name, null);
        data.profiles.add(profile);
        saveQuietly();
    }

    public synchronized void update(Profile profile) {
        Objects.requireNonNull(profile);
        for (int i = 0; i < data.profiles.size(); i++) {
            if (Objects.equals(data.profiles.get(i).id, profile.id)) {
                data.profiles.set(i, profile);
                saveQuietly();
                return;
            }
        }
        add(profile);
    }

    public synchronized Profile duplicate(Profile source) {
        Profile copy = source.copy();
        copy.name = uniqueName(source.name + " copy", null);
        add(copy);
        return copy;
    }

    public synchronized void delete(String id) {
        data.profiles.removeIf(p -> Objects.equals(p.id, id));
        if (data.profiles.isEmpty()) {
            data.profiles.add(Profile.createDefault("New profile"));
        }
        saveQuietly();
    }

    public synchronized void markConnected(Profile profile) {
        profile.lastConnectedAt = Instant.now();
        update(profile);
    }

    public synchronized void save() throws IOException {
        Json.write(file, data);
    }

    private void saveQuietly() {
        try {
            save();
        } catch (IOException e) {
            throw new IllegalStateException("Could not save profiles to " + file + ": " + e.getMessage(), e);
        }
    }

    private void normalize() {
        for (Profile p : data.profiles) {
            if (p.id == null || p.id.isBlank()) {
                p.id = java.util.UUID.randomUUID().toString();
            }
            if (p.name == null || p.name.isBlank()) {
                p.name = "Profile";
            }
            if (p.connectionType == null) {
                p.connectionType = ConnectionType.SSH;
            }
            if (p.port <= 0 || p.port > 65535) {
                p.port = p.connectionType.defaultPort();
            }
            if (p.terminal == null) {
                p.terminal = new TerminalPrefs();
            }
            if (p.sftp == null) {
                p.sftp = new SftpPrefs();
            }
            if (p.proxy == null) {
                p.proxy = new ProxyConfig();
            }
            if (p.authMethod == null) {
                p.authMethod = AuthMethod.PASSWORD;
            }
        }
    }

    private String uniqueName(String wanted, String ignoreId) {
        String base = wanted == null || wanted.isBlank() ? "Profile" : wanted.trim();
        String candidate = base;
        int n = 2;
        while (nameTaken(candidate, ignoreId)) {
            candidate = base + " " + n++;
        }
        return candidate;
    }

    private boolean nameTaken(String candidate, String ignoreId) {
        return data.profiles.stream().anyMatch(p -> !Objects.equals(p.id, ignoreId)
                && p.name != null && p.name.equalsIgnoreCase(candidate));
    }
}
