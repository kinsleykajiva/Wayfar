package africa.jopen.wayfar.profile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Secret store backed by the platform credential tool:
 * macOS Keychain via {@code security}, Linux libsecret via {@code secret-tool}.
 * Windows uses the encrypted vault fallback.
 */
public final class KeychainSecretStore implements SecretStore {
    private static final String SERVICE = "Wayfar";
    private final boolean mac;
    private final boolean linux;
    private final String secretTool;

    public KeychainSecretStore() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        this.mac = os.contains("mac");
        this.linux = os.contains("linux");
        this.secretTool = findOnPath("secret-tool");
    }

    public static boolean isSupported() {
        KeychainSecretStore store = new KeychainSecretStore();
        return store.mac || (store.linux && store.secretTool != null);
    }

    @Override
    public String get(String key) throws Exception {
        if (mac) {
            Exec result = exec(List.of("security", "find-generic-password", "-s", SERVICE, "-a", key, "-w"));
            if (result.exit == 44 || result.exit == 1) {
                return null;
            }
            if (result.exit != 0) {
                throw new IOException("Keychain read failed (" + result.exit + ")");
            }
            return result.out.trim();
        }
        if (linux && secretTool != null) {
            Exec result = exec(List.of(secretTool, "lookup", "application", "wayfar", "key", key));
            if (result.exit != 0) {
                return null;
            }
            return result.out.trim();
        }
        throw new UnsupportedOperationException("No OS keychain available");
    }

    @Override
    public void put(String key, String value) throws Exception {
        if (mac) {
            Exec result = exec(List.of("security", "add-generic-password", "-U",
                    "-s", SERVICE, "-a", key, "-w", value));
            if (result.exit != 0) {
                throw new IOException("Keychain write failed (" + result.exit + ")");
            }
            return;
        }
        if (linux && secretTool != null) {
            Process p = new ProcessBuilder(secretTool, "store", "--label=Wayfar",
                    "application", "wayfar", "key", key).start();
            try (var in = p.getOutputStream()) {
                in.write(value.getBytes(StandardCharsets.UTF_8));
            }
            if (!p.waitFor(10, TimeUnit.SECONDS) || p.exitValue() != 0) {
                throw new IOException("libsecret write failed");
            }
            return;
        }
        throw new UnsupportedOperationException("No OS keychain available");
    }

    @Override
    public void remove(String key) throws Exception {
        if (mac) {
            exec(List.of("security", "delete-generic-password", "-s", SERVICE, "-a", key));
            return;
        }
        if (linux && secretTool != null) {
            exec(List.of(secretTool, "clear", "application", "wayfar", "key", key));
            return;
        }
        throw new UnsupportedOperationException("No OS keychain available");
    }

    @Override
    public String name() {
        return mac ? "macOS Keychain" : linux ? "libsecret" : "Unavailable";
    }

    private record Exec(int exit, String out) {
    }

    private static Exec exec(List<String> command) throws Exception {
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream in = p.getInputStream()) {
            in.transferTo(buffer);
        }
        if (!p.waitFor(15, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IOException("Credential tool timed out");
        }
        return new Exec(p.exitValue(), buffer.toString(StandardCharsets.UTF_8));
    }

    private static String findOnPath(String name) {
        String path = System.getenv("PATH");
        if (path == null) {
            return null;
        }
        for (String dir : path.split(java.io.File.pathSeparator)) {
            java.nio.file.Path candidate = java.nio.file.Path.of(dir, name);
            if (java.nio.file.Files.isExecutable(candidate)) {
                return candidate.toString();
            }
        }
        return null;
    }

    static List<String> macSecurityCommand(String... args) {
        List<String> cmd = new ArrayList<>();
        cmd.add("security");
        cmd.addAll(List.of(args));
        return cmd;
    }
}
