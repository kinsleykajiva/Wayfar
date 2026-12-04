package africa.jopen.wayfar.session;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.file.NoSuchFileException;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionManagerErrorMessageTest {
    private static final String TARGET = "demo.example:2222";

    @Test
    void explainsRejectedCredentialsEvenWhenWrapped() {
        Throwable error = new CompletionException(new IOException("No more authentication methods available"));

        String message = SessionManager.friendly(error, TARGET);

        assertTrue(message.contains("rejected the login"));
        assertTrue(message.contains(TARGET));
        assertTrue(message.contains("username, password"));
    }

    @Test
    void explainsUnknownHost() {
        assertTrue(SessionManager.friendly(new UnknownHostException("demo.example"), TARGET)
                .contains("could not be resolved"));
    }

    @Test
    void explainsRefusedConnectionWithEndpoint() {
        String message = SessionManager.friendly(new ConnectException("Connection refused"), TARGET);

        assertTrue(message.contains(TARGET));
        assertTrue(message.contains("was refused"));
    }

    @Test
    void explainsNetworkRouteAndTimeoutFailures() {
        assertTrue(SessionManager.friendly(new NoRouteToHostException("No route to host"), TARGET)
                .contains("no network route"));
        assertTrue(SessionManager.friendly(new SocketTimeoutException("connect timed out"), TARGET)
                .contains("timed out"));
    }

    @Test
    void explainsHostKeyRejection() {
        assertTrue(SessionManager.friendly(new IOException("Server key did not validate"), TARGET)
                .contains("host key"));
    }

    @Test
    void explainsMissingPrivateKey() {
        Throwable error = new IOException("Private key file does not exist", new NoSuchFileException("id_ed25519"));

        assertTrue(SessionManager.friendly(error, TARGET).contains("private key file"));
    }

    @Test
    void explainsNonSshServiceAndAlgorithmMismatch() {
        assertTrue(SessionManager.friendly(new IOException("Invalid server identification string"), TARGET)
                .contains("did not respond as an SSH server"));
        assertTrue(SessionManager.friendly(new IOException("No matching key exchange method found"), TARGET)
                .contains("could not agree on secure SSH algorithms"));
        assertTrue(SessionManager.friendly(new IOException("No matching host key type found"), TARGET)
                .contains("could not agree on secure SSH algorithms"));
    }

    @Test
    void fallsBackToActionableConnectionGuidance() {
        String message = SessionManager.friendly(new IOException("Unexpected SSH packet"), TARGET);

        assertTrue(message.contains(TARGET));
        assertTrue(message.contains("Check the host, port, authentication settings"));
        assertTrue(message.contains("Unexpected SSH packet"));
    }
}
