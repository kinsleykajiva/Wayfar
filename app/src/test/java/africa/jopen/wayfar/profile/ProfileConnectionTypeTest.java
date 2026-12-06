package africa.jopen.wayfar.profile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProfileConnectionTypeTest {
    @TempDir
    Path temp;

    @Test
    void oldProfilesDefaultToSsh() throws Exception {
        Path file = temp.resolve("profiles.json");
        Files.writeString(file, """
                {"version":1,"profiles":[{"id":"legacy","name":"Old profile","host":"example.com","port":22,"username":"alice"}]}
                """);

        Profile profile = new ProfileStore(file).first();

        assertEquals(ConnectionType.SSH, profile.connectionType);
    }

    @Test
    void ftpTypeSurvivesProfileCopyAndPersistence() {
        Path file = temp.resolve("profiles.json");
        ProfileStore store = new ProfileStore(file);
        Profile ftp = Profile.createDefault("FTP server");
        ftp.connectionType = ConnectionType.FTP;
        ftp.port = ConnectionType.FTP.defaultPort();
        store.save(ftp);

        Profile copied = ftp.copy();
        assertEquals(ConnectionType.FTP, copied.connectionType);

        Profile loaded = new ProfileStore(file).findById(ftp.id).orElseThrow();
        assertEquals(ConnectionType.FTP, loaded.connectionType);
        assertEquals(21, loaded.port);
    }
}
