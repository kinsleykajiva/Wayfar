package africa.jopen.wayfar.paths;

import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.Json;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Per-profile navigation memory: last folders, recents, bookmarks and folder pairs. */
public class PathMemory {
    public String lastLocal = "";
    public String lastRemote = "";
    public List<Recent> localRecents = new ArrayList<>();
    public List<Recent> remoteRecents = new ArrayList<>();
    public List<Bookmark> bookmarks = new ArrayList<>();
    public List<FolderPair> workspaces = new ArrayList<>();

    public static class Recent {
        public String path = "";
        public int count = 0;
        public Instant lastUsed = Instant.now();

        public Recent() {
        }

        public Recent(String path) {
            this.path = path;
        }
    }

    public static class Bookmark {
        public String id = java.util.UUID.randomUUID().toString();
        public String name = "";
        public String path = "";
        public boolean remote = false;
        public Instant createdAt = Instant.now();
    }

    public static class FolderPair {
        public String id = java.util.UUID.randomUUID().toString();
        public String name = "";
        public String localPath = "";
        public String remotePath = "";
    }

    public void record(String path, boolean remote) {
        if (path == null || path.isBlank()) {
            return;
        }
        if (remote) {
            lastRemote = path;
        } else {
            lastLocal = path;
        }
        List<Recent> list = remote ? remoteRecents : localRecents;
        Recent found = list.stream().filter(r -> Objects.equals(r.path, path)).findFirst().orElse(null);
        if (found == null) {
            found = new Recent(path);
            list.add(found);
        }
        found.count++;
        found.lastUsed = Instant.now();
        list.sort(Comparator.comparing((Recent r) -> r.lastUsed).reversed());
        while (list.size() > 30) {
            list.removeLast();
        }
    }

    public List<Recent> recents(boolean remote) {
        return remote ? remoteRecents : localRecents;
    }

    public void addBookmark(String name, String path, boolean remote) {
        Bookmark b = new Bookmark();
        b.name = name == null || name.isBlank() ? path : name;
        b.path = path;
        b.remote = remote;
        bookmarks.add(b);
    }

    public void removeBookmark(Bookmark bookmark) {
        bookmarks.remove(bookmark);
    }

    public void addWorkspace(String name, String localPath, String remotePath) {
        FolderPair pair = new FolderPair();
        pair.name = name;
        pair.localPath = localPath;
        pair.remotePath = remotePath;
        workspaces.add(pair);
    }

    /** Store per profile. */
    public static final class Store {
        private final Path dir;

        public Store() {
            this(AppPaths.defaultPaths());
        }

        public Store(AppPaths paths) {
            this.dir = paths.pathMemoryDir();
        }

        public PathMemory load(String profileId) {
            Path file = dir.resolve(safe(profileId) + ".json");
            PathMemory memory = Json.read(file, PathMemory.class, null);
            if (memory == null) {
                memory = new PathMemory();
            }
            if (memory.localRecents == null) {
                memory.localRecents = new ArrayList<>();
            }
            if (memory.remoteRecents == null) {
                memory.remoteRecents = new ArrayList<>();
            }
            if (memory.bookmarks == null) {
                memory.bookmarks = new ArrayList<>();
            }
            if (memory.workspaces == null) {
                memory.workspaces = new ArrayList<>();
            }
            return memory;
        }

        public void save(String profileId, PathMemory memory) {
            try {
                Json.write(dir.resolve(safe(profileId) + ".json"), memory);
            } catch (IOException e) {
                throw new IllegalStateException("Could not save folder memory: " + e.getMessage(), e);
            }
        }

        private static String safe(String id) {
            return id == null ? "default" : id.replaceAll("[^a-zA-Z0-9._-]", "_");
        }
    }
}
