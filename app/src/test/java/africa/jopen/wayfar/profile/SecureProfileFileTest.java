package africa.jopen.wayfar.profile;

import africa.jopen.wayfar.AppPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SecureProfileFileTest {
    @TempDir Path temp;

    @Test
    void encryptsCredentialsAndLoadsOnlyWithTheCredentialStoreKey() throws Exception {
        AppPaths paths = AppPaths.forDataDir(temp.resolve("wayfar-data"));
        SecretService secrets = new SecretService(paths, false);
        secrets.setMasterPasswordProvider(creating -> "correct horse battery staple".toCharArray());
        Profile profile = Profile.createDefault("Test profile");
        profile.host = "ssh.example";
        profile.username = "alice";

        Path file = SecureProfileFile.save(paths.profileFilesDir(), profile,
                "hidden-password", "hidden-key-passphrase", "hidden-proxy-password", secrets);
        String encoded = Files.readString(file);
        assertTrue(file.getFileName().toString().endsWith(".wayfar"));
        assertFalse(encoded.contains("hidden-password"));
        assertFalse(encoded.contains("hidden-key-passphrase"));
        assertFalse(encoded.contains("hidden-proxy-password"));

        SecretService sameInstallation = new SecretService(paths, false);
        sameInstallation.setMasterPasswordProvider(creating -> "correct horse battery staple".toCharArray());
        SecureProfileFile.Contents loaded = SecureProfileFile.load(file, sameInstallation);
        assertEquals("Test profile", loaded.profile.name);
        assertEquals("ssh.example", loaded.profile.host);
        assertEquals("hidden-password", loaded.password);
        assertEquals("hidden-key-passphrase", loaded.keyPassphrase);
        assertEquals("hidden-proxy-password", loaded.proxyPassword);

        SecretService differentInstallation = new SecretService(
                AppPaths.forDataDir(temp.resolve("other-wayfar-data")), false);
        differentInstallation.setMasterPasswordProvider(creating -> "another master password".toCharArray());
        assertThrows(Exception.class, () -> SecureProfileFile.load(file, differentInstallation));
    }
}
