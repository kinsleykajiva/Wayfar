package africa.jopen.wayfar.profile;

import africa.jopen.wayfar.Json;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Export and import profiles JSON, stripping secrets unless explicitly opted in. */
public final class ProfileTransfer {
    public static final class Bundle {
        public int version = 1;
        public boolean includesSecrets = false;
        public List<Entry> entries = new ArrayList<>();
    }

    public static final class Entry {
        public Profile profile;
        public String password;
        public String keyPassphrase;
    }

    private ProfileTransfer() {
    }

    public static void exportProfiles(Path target, List<Profile> profiles, SecretService secrets, boolean includeSecrets)
            throws IOException {
        Bundle bundle = new Bundle();
        bundle.includesSecrets = includeSecrets;
        for (Profile p : profiles) {
            Entry e = new Entry();
            e.profile = p.copy();
            e.profile.id = p.id;
            e.profile.storePassword = includeSecrets && p.storePassword;
            if (includeSecrets && secrets != null && p.storePassword) {
                e.password = secrets.getSecret(secrets.passwordKey(p));
                e.keyPassphrase = secrets.getSecret(secrets.keyPassphraseKey(p));
            }
            bundle.entries.add(e);
        }
        Json.write(target, bundle);
    }

    public static int importProfiles(Path source, ProfileStore store, SecretService secrets) throws IOException {
        Bundle bundle = Json.read(source, Bundle.class, null);
        if (bundle == null || bundle.entries == null) {
            throw new IOException("Invalid or unreadable profile bundle");
        }
        int imported = 0;
        for (Entry e : bundle.entries) {
            if (e.profile == null) {
                continue;
            }
            Profile copy = e.profile.copy();
            store.add(copy);
            if (bundle.includesSecrets && secrets != null) {
                if (e.password != null && !e.password.isEmpty()) {
                    copy.storePassword = true;
                    copy.password = e.password;
                    secrets.putSecret(secrets.passwordKey(copy), e.password);
                    store.update(copy);
                }
                if (e.keyPassphrase != null && !e.keyPassphrase.isEmpty()) {
                    copy.keyPassphrase = e.keyPassphrase;
                    secrets.putSecret(secrets.keyPassphraseKey(copy), e.keyPassphrase);
                }
            }
            imported++;
        }
        return imported;
    }
}
