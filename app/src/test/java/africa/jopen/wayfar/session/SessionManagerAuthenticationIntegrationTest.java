package africa.jopen.wayfar.session;

import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.profile.AuthMethod;
import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.profile.SecretService;
import africa.jopen.wayfar.settings.AppSettings;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class SessionManagerAuthenticationIntegrationTest {
    @TempDir
    Path tempDir;

    @Test
    void rejectedPasswordIsReportedAsAuthenticationFailure() throws Exception {
        SshServer server = SshServer.setUpDefaultServer();
        server.setHost("127.0.0.1");
        server.setPort(0);
        server.setKeyPairProvider(new SimpleGeneratorHostKeyProvider(tempDir.resolve("server-key.ser")));
        server.setPasswordAuthenticator((username, password, session) -> false);
        server.start();

        SessionManager manager = null;
        try {
            Profile profile = Profile.createDefault("wrong credentials test");
            profile.host = "127.0.0.1";
            profile.port = ((InetSocketAddress) server.getBoundAddresses().iterator().next()).getPort();
            profile.username = "incorrect-user";
            profile.password = "incorrect-password";
            profile.authMethod = AuthMethod.PASSWORD;
            profile.keyboardInteractiveFallback = false;
            profile.autoReconnect = false;

            AppPaths paths = AppPaths.forDataDir(tempDir.resolve("wayfar-data"));
            ConnectionLog log = new ConnectionLog();
            manager = new SessionManager(
                    profile,
                    new AppSettings(),
                    log,
                    new KnownHostsStore(paths.knownHostsFile()),
                    new SecretService(paths, false),
                    context -> HostKeyPrompter.Decision.ACCEPT_ONCE,
                    (title, message, secret) -> null);

            try {
                manager.connect().get(20, TimeUnit.SECONDS);
                fail("The local SSH server should reject this password");
            } catch (ExecutionException expected) {
                String message = SessionManager.friendly(expected, profile.target());
                assertTrue(message.contains("rejected the login"), message + "\n" + log.asText()
                        + "\n" + expected.getCause());
                assertTrue(message.contains(profile.target()), message);
                assertTrue(log.asText().contains("SSH handshake established with SSH-2.0-APACHE-SSHD"), log.asText());
            }
        } finally {
            if (manager != null) {
                manager.disconnect();
            }
            server.stop(true);
        }
    }
}
