package africa.jopen.wayfar.session;

import org.apache.sshd.agent.SshAgent;
import org.apache.sshd.agent.SshAgentConstants;
import org.apache.sshd.agent.SshAgentFactory;
import org.apache.sshd.agent.SshAgentKeyConstraint;
import org.apache.sshd.agent.SshAgentServer;
import org.apache.sshd.common.FactoryManager;
import org.apache.sshd.common.channel.ChannelFactory;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.session.ConnectionService;
import org.apache.sshd.common.session.Session;
import org.apache.sshd.common.session.SessionContext;
import org.apache.sshd.common.util.buffer.Buffer;
import org.apache.sshd.common.util.buffer.ByteArrayBuffer;

import java.io.EOFException;
import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Lightweight OpenSSH agent client using JDK UnixDomainSocketAddress (no native APR needed).
 */
public final class OpenSshAgentFactory implements SshAgentFactory {
    private final String socketPath;

    public OpenSshAgentFactory(String socketPath) {
        this.socketPath = socketPath;
    }

    public static boolean isAvailable() {
        String sock = System.getenv(SshAgent.SSH_AUTHSOCKET_ENV_NAME);
        return sock != null && !sock.isBlank();
    }

    public static OpenSshAgentFactory fromEnv() {
        return new OpenSshAgentFactory(System.getenv(SshAgent.SSH_AUTHSOCKET_ENV_NAME));
    }

    @Override
    public List<ChannelFactory> getChannelForwardingFactories(FactoryManager manager) {
        return List.of();
    }

    @Override
    public SshAgent createClient(Session session, FactoryManager manager) throws IOException {
        if (socketPath == null || socketPath.isBlank()) {
            throw new IOException("SSH_AUTH_SOCK is not set");
        }
        return new UnixSocketAgent(socketPath);
    }

    @Override
    public SshAgentServer createServer(ConnectionService service) throws IOException {
        return null;
    }

    private static final class UnixSocketAgent implements SshAgent {
        private final String path;
        private volatile boolean open = true;

        UnixSocketAgent(String path) {
            this.path = path;
        }

        @Override
        public Iterable<? extends Map.Entry<PublicKey, String>> getIdentities() throws IOException {
            ByteArrayBuffer req = new ByteArrayBuffer(5);
            req.putByte(SshAgentConstants.SSH2_AGENTC_REQUEST_IDENTITIES);
            Buffer resp = roundTrip(req);
            byte type = resp.getByte();
            if (type != SshAgentConstants.SSH2_AGENT_IDENTITIES_ANSWER) {
                throw new IOException("Unexpected SSH agent reply type: " + type);
            }
            int count = resp.getInt();
            List<Map.Entry<PublicKey, String>> list = new ArrayList<>(Math.max(0, count));
            for (int i = 0; i < count; i++) {
                byte[] blob = resp.getBytes();
                String comment = resp.getString();
                try {
                    PublicKey key = new ByteArrayBuffer(blob).getRawPublicKey();
                    list.add(new AbstractMap.SimpleImmutableEntry<>(key, comment));
                } catch (Exception ignored) {
                    // Skip unsupported key types rather than failing all identities.
                }
            }
            return list;
        }

        @Override
        public Map.Entry<String, byte[]> sign(SessionContext session, PublicKey key, String algo, byte[] data)
                throws IOException {
            ByteArrayBuffer keyBuf = new ByteArrayBuffer();
            keyBuf.putRawPublicKey(key);
            byte[] keyBlob = keyBuf.getCompactData();

            ByteArrayBuffer req = new ByteArrayBuffer(keyBlob.length + data.length + 32);
            req.putByte(SshAgentConstants.SSH2_AGENTC_SIGN_REQUEST);
            req.putBytes(keyBlob);
            req.putBytes(data);
            int flags = 0;
            if (algo != null) {
                if (algo.contains("rsa-sha2-512")) {
                    flags = 4;
                } else if (algo.contains("rsa-sha2-256")) {
                    flags = 2;
                }
            }
            req.putInt(flags);

            Buffer resp = roundTrip(req);
            byte type = resp.getByte();
            if (type != SshAgentConstants.SSH2_AGENT_SIGN_RESPONSE) {
                throw new IOException("SSH agent declined to sign with key " + KeyUtils.getFingerPrint(key));
            }
            byte[] sigBlob = resp.getBytes();
            ByteArrayBuffer sigBuf = new ByteArrayBuffer(sigBlob);
            String sigAlgo = sigBuf.getString();
            byte[] sigBytes = sigBuf.getBytes();
            return new AbstractMap.SimpleImmutableEntry<>(sigAlgo, sigBytes);
        }

        @Override
        public void addIdentity(KeyPair keyPair, String comment, SshAgentKeyConstraint... constraints)
                throws IOException {
            throw new UnsupportedOperationException("Adding identities to external SSH agent is not supported");
        }

        @Override
        public void removeIdentity(PublicKey key) throws IOException {
            throw new UnsupportedOperationException("Removing identities from external SSH agent is not supported");
        }

        @Override
        public void removeAllIdentities() throws IOException {
            throw new UnsupportedOperationException("Removing identities from external SSH agent is not supported");
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public void close() {
            open = false;
        }

        private Buffer roundTrip(ByteArrayBuffer payload) throws IOException {
            byte[] body = payload.getCompactData();
            ByteBuffer packet = ByteBuffer.allocate(4 + body.length);
            packet.putInt(body.length);
            packet.put(body);
            packet.flip();

            try (SocketChannel ch = SocketChannel.open(UnixDomainSocketAddress.of(path))) {
                while (packet.hasRemaining()) {
                    ch.write(packet);
                }
                ByteBuffer lenBuf = ByteBuffer.allocate(4);
                readFully(ch, lenBuf);
                lenBuf.flip();
                int respLen = lenBuf.getInt();
                if (respLen <= 0 || respLen > 1024 * 1024) {
                    throw new IOException("Invalid SSH agent response length: " + respLen);
                }
                ByteBuffer respBuf = ByteBuffer.allocate(respLen);
                readFully(ch, respBuf);
                return new ByteArrayBuffer(respBuf.array());
            }
        }

        private static void readFully(SocketChannel ch, ByteBuffer buf) throws IOException {
            while (buf.hasRemaining()) {
                int r = ch.read(buf);
                if (r < 0) {
                    throw new EOFException("SSH agent closed the socket");
                }
            }
        }
    }

    @Override
    public String toString() {
        return "OpenSshAgentFactory[" + Objects.toString(socketPath, "") + "]";
    }
}
