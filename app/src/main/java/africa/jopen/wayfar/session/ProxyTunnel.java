package africa.jopen.wayfar.session;

import africa.jopen.wayfar.profile.ProxyConfig;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Local loopback tunnel that performs an HTTP CONNECT or SOCKS5 handshake synchronously
 * before handing the TCP stream to MINA SSHD.
 */
public final class ProxyTunnel implements Closeable {
    private final ServerSocket listener;
    private volatile boolean closed;

    private ProxyTunnel(ServerSocket listener) {
        this.listener = listener;
    }

    public int localPort() {
        return listener.getLocalPort();
    }

    public static ProxyTunnel start(ProxyConfig proxy, String targetHost, int targetPort) throws IOException {
        ServerSocket server = new ServerSocket(0, 4, InetAddress.getLoopbackAddress());
        ProxyTunnel tunnel = new ProxyTunnel(server);
        Thread.ofVirtual().name("proxy-tunnel-" + server.getLocalPort()).start(() -> {
            while (!tunnel.closed) {
                try {
                    Socket local = server.accept();
                    Thread.ofVirtual().name("proxy-pipe").start(() -> handle(local, proxy, targetHost, targetPort));
                } catch (IOException e) {
                    if (!tunnel.closed) {
                        break;
                    }
                }
            }
        });
        return tunnel;
    }

    private static void handle(Socket local, ProxyConfig proxy, String targetHost, int targetPort) {
        try (local; Socket remote = new Socket()) {
            remote.connect(new InetSocketAddress(proxy.host.trim(), proxy.port), 15_000);
            remote.setSoTimeout(20_000);
            if (proxy.type == ProxyConfig.Type.HTTP) {
                httpConnect(remote, proxy, targetHost, targetPort);
            } else if (proxy.type == ProxyConfig.Type.SOCKS5) {
                socks5Connect(remote, proxy, targetHost, targetPort);
            }
            remote.setSoTimeout(0);
            Thread t1 = Thread.ofVirtual().start(() -> pipe(local, remote));
            pipe(remote, local);
            t1.join(1000);
        } catch (Exception ignored) {
        }
    }

    private static void httpConnect(Socket remote, ProxyConfig proxy, String targetHost, int targetPort)
            throws IOException {
        String authority = targetHost.contains(":") && !targetHost.startsWith("[")
                ? "[" + targetHost + "]:" + targetPort
                : targetHost + ":" + targetPort;
        StringBuilder req = new StringBuilder();
        req.append("CONNECT ").append(authority).append(" HTTP/1.1\r\n");
        req.append("Host: ").append(authority).append("\r\n");
        if (proxy.useAuthentication && proxy.username != null && !proxy.username.isBlank()) {
            String creds = proxy.username + ":" + (proxy.password == null ? "" : proxy.password);
            String token = Base64.getEncoder().encodeToString(creds.getBytes(StandardCharsets.UTF_8));
            req.append("Proxy-Authorization: Basic ").append(token).append("\r\n");
        }
        req.append("\r\n");
        OutputStream out = remote.getOutputStream();
        out.write(req.toString().getBytes(StandardCharsets.US_ASCII));
        out.flush();

        BufferedInputStream in = new BufferedInputStream(remote.getInputStream());
        String statusLine = readLine(in);
        if (statusLine == null || !statusLine.contains(" 200")) {
            throw new IOException("HTTP proxy rejected CONNECT: " + statusLine);
        }
        String line;
        while ((line = readLine(in)) != null && !line.isEmpty()) {
            // Drain proxy response headers.
        }
    }

    private static void socks5Connect(Socket remote, ProxyConfig proxy, String targetHost, int targetPort)
            throws IOException {
        OutputStream out = remote.getOutputStream();
        InputStream in = remote.getInputStream();
        boolean auth = proxy.useAuthentication && proxy.username != null && !proxy.username.isBlank();
        if (auth) {
            out.write(new byte[]{0x05, 0x02, 0x00, 0x02});
        } else {
            out.write(new byte[]{0x05, 0x01, 0x00});
        }
        out.flush();

        int ver = in.read();
        int method = in.read();
        if (ver != 0x05 || method == 0xFF) {
            throw new IOException("SOCKS5 proxy rejected authentication methods");
        }
        if (method == 0x02) {
            byte[] u = (proxy.username == null ? "" : proxy.username).getBytes(StandardCharsets.UTF_8);
            byte[] p = (proxy.password == null ? "" : proxy.password).getBytes(StandardCharsets.UTF_8);
            byte[] packet = new byte[3 + u.length + p.length];
            packet[0] = 0x01;
            packet[1] = (byte) u.length;
            System.arraycopy(u, 0, packet, 2, u.length);
            packet[2 + u.length] = (byte) p.length;
            System.arraycopy(p, 0, packet, 3 + u.length, p.length);
            out.write(packet);
            out.flush();
            int authVer = in.read();
            int authStatus = in.read();
            if (authVer != 0x01 || authStatus != 0x00) {
                throw new IOException("SOCKS5 proxy authentication failed");
            }
        }

        byte[] hostBytes = targetHost.getBytes(StandardCharsets.UTF_8);
        if (hostBytes.length > 255) {
            throw new IOException("Target hostname too long for SOCKS5");
        }
        byte[] req = new byte[7 + hostBytes.length];
        req[0] = 0x05;
        req[1] = 0x01; // CONNECT
        req[2] = 0x00;
        req[3] = 0x03; // DOMAINNAME
        req[4] = (byte) hostBytes.length;
        System.arraycopy(hostBytes, 0, req, 5, hostBytes.length);
        req[5 + hostBytes.length] = (byte) ((targetPort >> 8) & 0xFF);
        req[6 + hostBytes.length] = (byte) (targetPort & 0xFF);
        out.write(req);
        out.flush();

        int rVer = in.read();
        int rep = in.read();
        in.read(); // RSV
        int atyp = in.read();
        if (rVer != 0x05 || rep != 0x00) {
            throw new IOException("SOCKS5 proxy failed to connect (code " + rep + ")");
        }
        int addrLen = switch (atyp) {
            case 0x01 -> 4;
            case 0x04 -> 16;
            case 0x03 -> in.read();
            default -> throw new IOException("Unsupported SOCKS5 address type: " + atyp);
        };
        for (int i = 0; i < addrLen + 2; i++) {
            if (in.read() < 0) {
                throw new EOFException("Truncated SOCKS5 reply");
            }
        }
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int prev = -1;
        int cur;
        while ((cur = in.read()) != -1) {
            if (cur == '\n') {
                if (prev == '\r' && !sb.isEmpty()) {
                    sb.setLength(sb.length() - 1);
                }
                return sb.toString();
            }
            sb.append((char) cur);
            prev = cur;
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    private static void pipe(Socket from, Socket to) {
        try {
            byte[] buf = new byte[16_384];
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
                out.flush();
            }
        } catch (IOException ignored) {
        } finally {
            try {
                to.shutdownOutput();
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    public void close() {
        closed = true;
        try {
            listener.close();
        } catch (IOException ignored) {
        }
    }
}
