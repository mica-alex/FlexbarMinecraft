package com.micatechnologies.flexbarminecraft.common;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A minimal RFC 6455 WebSocket server built only on JDK classes.
 *
 * <p>It exists so that no WebSocket library has to be shaded into five different Minecraft
 * toolchains. It supports exactly what the Flexbar link needs: text frames (including fragmented
 * ones), ping/pong and the close handshake. Binary frames are refused with close code 1003.
 *
 * <p>Threads: one accept thread, plus a reader and a writer thread per connection, all daemons so
 * they never keep the game alive. {@link Connection#send(String)} only enqueues, so it never
 * blocks the caller (the game's client thread); a peer that stops reading is dropped once its
 * queue fills.
 *
 * <p>Security: it binds the loopback address only, and refuses any handshake that carries an
 * {@code Origin} header not on the allow list. Browsers always send {@code Origin}; the Node
 * {@code ws} client the Flexbar plugin uses sends none. Without that check any web page open in a
 * browser could connect to {@code ws://127.0.0.1:port} and run chat commands as the player.
 */
public final class WebSocketServer {

    /** Receives connection events. Called on the connection's reader thread. */
    public interface Listener {
        void onOpen(Connection connection);

        void onText(Connection connection, String text);

        void onClose(Connection connection, int code, String reason);
    }

    private static final String GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final Charset ASCII = Charset.forName("US-ASCII");
    private static final int MAX_HEADER_BYTES = 8192;
    /** Largest message accepted from a client. Actions are tiny. */
    private static final int MAX_MESSAGE_BYTES = 64 * 1024;
    private static final int SEND_QUEUE = 64;
    private static final int HANDSHAKE_TIMEOUT_MS = 5000;

    private static final int OP_CONT = 0x0;
    private static final int OP_TEXT = 0x1;
    private static final int OP_BINARY = 0x2;
    private static final int OP_CLOSE = 0x8;
    private static final int OP_PING = 0x9;
    private static final int OP_PONG = 0xA;

    private final String bindHost;
    private final int port;
    private final int maxConnections;
    private final Set<String> allowedOrigins;
    private final Listener listener;
    private final LinkLogger log;
    private final List<Connection> connections = new CopyOnWriteArrayList<Connection>();
    private final AtomicInteger connectionIds = new AtomicInteger();
    private volatile ServerSocket serverSocket;
    private volatile boolean running;

    /**
     * @param bindHost       address to bind; the link always passes 127.0.0.1
     * @param allowedOrigins Origin header values to accept (lower case); a handshake with no Origin
     *                       header is always accepted
     */
    public WebSocketServer(String bindHost, int port, int maxConnections, Set<String> allowedOrigins,
                           Listener listener, LinkLogger log) {
        this.bindHost = bindHost;
        this.port = port;
        this.maxConnections = maxConnections;
        this.allowedOrigins = allowedOrigins;
        this.listener = listener;
        this.log = log;
    }

    /**
     * Binds and starts accepting. Returns false, after logging why, if the port cannot be bound; it
     * never throws, because a busy port (a second game client, say) must not crash the game.
     */
    public synchronized boolean start() {
        if (running) {
            return true;
        }
        try {
            ServerSocket ss = new ServerSocket();
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress(InetAddress.getByName(bindHost), port), 8);
            serverSocket = ss;
        } catch (IOException e) {
            log.warn("Flexbar link could not listen on " + bindHost + ":" + port + " (" + e.getMessage()
                + "); the Flexbar will not connect to this game. Is another client using that port?", null);
            return false;
        }
        running = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                acceptLoop();
            }
        }, "Flexbar-WS-Accept");
        t.setDaemon(true);
        t.start();
        log.info("Flexbar link listening on ws://" + bindHost + ":" + getPort());
        return true;
    }

    /** The bound port (useful when started on port 0), or the configured one before binding. */
    public int getPort() {
        ServerSocket ss = serverSocket;
        return ss != null ? ss.getLocalPort() : port;
    }

    public boolean isRunning() {
        return running;
    }

    public synchronized void stop() {
        running = false;
        ServerSocket ss = serverSocket;
        serverSocket = null;
        if (ss != null) {
            try {
                ss.close();
            } catch (IOException ignored) {
                // Closing anyway.
            }
        }
        for (Connection c : connections) {
            c.close(1001, "Game closing");
        }
    }

    public List<Connection> getConnections() {
        return new ArrayList<Connection>(connections);
    }

    /** Queues a text message to every open connection. Never blocks. */
    public void broadcast(String text) {
        for (Connection c : connections) {
            c.send(text);
        }
    }

    private void acceptLoop() {
        while (running) {
            Socket socket;
            try {
                ServerSocket ss = serverSocket;
                if (ss == null) {
                    break;
                }
                socket = ss.accept();
            } catch (IOException e) {
                if (running) {
                    log.warn("Flexbar link accept failed: " + e.getMessage(), null);
                    try {
                        Thread.sleep(250);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                continue;
            }
            if (!socket.getInetAddress().isLoopbackAddress()) {
                closeQuietly(socket);
                continue;
            }
            final Connection c = new Connection(socket, connectionIds.incrementAndGet());
            Thread reader = new Thread(new Runnable() {
                @Override
                public void run() {
                    c.readLoop();
                }
            }, "Flexbar-WS-Read-" + c.id);
            reader.setDaemon(true);
            reader.start();
        }
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
            // Nothing to do.
        }
    }

    static String acceptKey(String key) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            byte[] digest = sha1.digest((key + GUID).getBytes(ASCII));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 unavailable", e);
        }
    }

    /** One client connection. */
    public final class Connection {
        private final Socket socket;
        private final int id;
        private final BlockingQueue<byte[]> outbox = new ArrayBlockingQueue<byte[]>(SEND_QUEUE);
        private final AtomicBoolean closed = new AtomicBoolean();
        private volatile boolean open;
        private volatile Object attachment;

        Connection(Socket socket, int id) {
            this.socket = socket;
            this.id = id;
        }

        public int getId() {
            return id;
        }

        public Object getAttachment() {
            return attachment;
        }

        public void setAttachment(Object attachment) {
            this.attachment = attachment;
        }

        public boolean isOpen() {
            return open && !closed.get();
        }

        /** Queues a text frame. Never blocks; a peer whose queue is full is disconnected. */
        public void send(String text) {
            enqueue(frame(OP_TEXT, text.getBytes(UTF8)));
        }

        /** Starts the close handshake and drops the connection shortly after. */
        public void close(int code, String reason) {
            if (!open) {
                shutdown();
                return;
            }
            byte[] r = reason == null ? new byte[0] : reason.getBytes(UTF8);
            byte[] payload = new byte[2 + Math.min(r.length, 123)];
            payload[0] = (byte) (code >> 8);
            payload[1] = (byte) code;
            System.arraycopy(r, 0, payload, 2, payload.length - 2);
            enqueue(frame(OP_CLOSE, payload));
            enqueue(new byte[0]); // sentinel: writer closes the socket after the close frame
        }

        private void enqueue(byte[] data) {
            if (closed.get()) {
                return;
            }
            if (!outbox.offer(data)) {
                log.warn("Flexbar client " + id + " is not reading; disconnecting it", null);
                shutdown();
            }
        }

        void readLoop() {
            String closeReason = "";
            int closeCode = 1006;
            try {
                socket.setTcpNoDelay(true);
                socket.setSoTimeout(HANDSHAKE_TIMEOUT_MS);
                InputStream in = socket.getInputStream();
                OutputStream out = socket.getOutputStream();
                if (!handshake(in, out)) {
                    return;
                }
                socket.setSoTimeout(0);
                connections.add(this);
                open = true;
                startWriter(out);
                listener.onOpen(this);

                ByteArrayOutputStream message = null;
                while (!closed.get()) {
                    int b0 = in.read();
                    if (b0 < 0) {
                        break;
                    }
                    int b1 = readByte(in);
                    boolean fin = (b0 & 0x80) != 0;
                    int opcode = b0 & 0x0F;
                    boolean masked = (b1 & 0x80) != 0;
                    long len = b1 & 0x7F;
                    if (len == 126) {
                        len = (readByte(in) << 8) | readByte(in);
                    } else if (len == 127) {
                        len = 0;
                        for (int i = 0; i < 8; i++) {
                            len = (len << 8) | readByte(in);
                        }
                    }
                    if ((b0 & 0x70) != 0 || !masked) {
                        closeCode = 1002;
                        close(1002, "Protocol error");
                        break;
                    }
                    if (len > MAX_MESSAGE_BYTES) {
                        closeCode = 1009;
                        close(1009, "Message too big");
                        break;
                    }
                    byte[] mask = new byte[4];
                    readFully(in, mask);
                    byte[] payload = new byte[(int) len];
                    readFully(in, payload);
                    for (int i = 0; i < payload.length; i++) {
                        payload[i] ^= mask[i & 3];
                    }
                    if (opcode >= 0x8) {
                        if (!fin || payload.length > 125) {
                            closeCode = 1002;
                            close(1002, "Bad control frame");
                            break;
                        }
                        if (opcode == OP_PING) {
                            enqueue(frame(OP_PONG, payload));
                        } else if (opcode == OP_CLOSE) {
                            closeCode = payload.length >= 2 ? ((payload[0] & 0xFF) << 8) | (payload[1] & 0xFF) : 1005;
                            closeReason = payload.length > 2 ? new String(payload, 2, payload.length - 2, UTF8) : "";
                            close(closeCode == 1005 ? 1000 : closeCode, "");
                            break;
                        }
                        // OP_PONG: nothing to do.
                        continue;
                    }
                    if (opcode == OP_BINARY) {
                        closeCode = 1003;
                        close(1003, "Text only");
                        break;
                    }
                    if (opcode == OP_TEXT) {
                        if (message != null) {
                            closeCode = 1002;
                            close(1002, "Expected continuation");
                            break;
                        }
                        message = new ByteArrayOutputStream();
                    } else if (opcode != OP_CONT || message == null) {
                        closeCode = 1002;
                        close(1002, "Unexpected frame");
                        break;
                    }
                    if (message.size() + payload.length > MAX_MESSAGE_BYTES) {
                        closeCode = 1009;
                        close(1009, "Message too big");
                        break;
                    }
                    message.write(payload, 0, payload.length);
                    if (fin) {
                        String text = new String(message.toByteArray(), UTF8);
                        message = null;
                        try {
                            listener.onText(this, text);
                        } catch (RuntimeException e) {
                            log.warn("Flexbar link failed to handle a message", e);
                        }
                    }
                }
            } catch (EOFException | SocketException e) {
                // Peer went away.
            } catch (IOException e) {
                if (!closed.get()) {
                    log.warn("Flexbar client " + id + " read failed: " + e.getMessage(), null);
                }
            } finally {
                boolean wasOpen = open;
                connections.remove(this);
                // Let the writer flush a queued close frame before the socket goes.
                if (!closed.get()) {
                    try {
                        Thread.sleep(50);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }
                shutdown();
                if (wasOpen) {
                    try {
                        listener.onClose(this, closeCode, closeReason);
                    } catch (RuntimeException e) {
                        log.warn("Flexbar link close handler failed", e);
                    }
                }
            }
        }

        private void shutdown() {
            if (closed.compareAndSet(false, true)) {
                open = false;
                outbox.clear();
                outbox.offer(new byte[0]);
                closeQuietly(socket);
                connections.remove(this);
            }
        }

        private void startWriter(final OutputStream out) {
            Thread w = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        while (true) {
                            byte[] data = outbox.poll(30, TimeUnit.SECONDS);
                            if (closed.get() && (data == null || data.length == 0)) {
                                break;
                            }
                            if (data == null) {
                                // Idle: ping so a dead peer is noticed.
                                data = frame(OP_PING, new byte[0]);
                            }
                            if (data.length == 0) {
                                break;
                            }
                            out.write(data);
                            out.flush();
                        }
                    } catch (IOException e) {
                        // Socket closed underneath us.
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        shutdown();
                    }
                }
            }, "Flexbar-WS-Write-" + id);
            w.setDaemon(true);
            w.start();
        }

        private boolean handshake(InputStream in, OutputStream out) throws IOException {
            String request = readHeaders(in);
            if (request == null) {
                return false;
            }
            String[] lines = request.split("\r\n");
            String requestLine = lines[0];
            String key = null;
            String version = null;
            String upgrade = null;
            String origin = null;
            for (int i = 1; i < lines.length; i++) {
                int colon = lines[i].indexOf(':');
                if (colon <= 0) {
                    continue;
                }
                String name = lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT);
                String value = lines[i].substring(colon + 1).trim();
                if (name.equals("sec-websocket-key")) {
                    key = value;
                } else if (name.equals("sec-websocket-version")) {
                    version = value;
                } else if (name.equals("upgrade")) {
                    upgrade = value;
                } else if (name.equals("origin")) {
                    origin = value;
                }
            }
            if (!requestLine.startsWith("GET ") || key == null || upgrade == null
                || !upgrade.equalsIgnoreCase("websocket")) {
                reject(out, "400 Bad Request", "Expected a WebSocket upgrade");
                return false;
            }
            if (!"13".equals(version)) {
                writeAscii(out, "HTTP/1.1 426 Upgrade Required\r\nSec-WebSocket-Version: 13\r\n"
                    + "Content-Length: 0\r\nConnection: close\r\n\r\n");
                closeQuietly(socket);
                return false;
            }
            if (origin != null && !allowedOrigins.contains(origin.toLowerCase(Locale.ROOT))) {
                log.warn("Flexbar link refused a connection from origin " + origin
                    + " (browser pages may not connect; see allowedOrigins in the config)", null);
                reject(out, "403 Forbidden", "Origin not allowed");
                return false;
            }
            if (connections.size() >= maxConnections) {
                reject(out, "503 Service Unavailable", "Too many connections");
                return false;
            }
            writeAscii(out, "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                + "Sec-WebSocket-Accept: " + acceptKey(key) + "\r\n\r\n");
            out.flush();
            return true;
        }

        private void reject(OutputStream out, String status, String body) throws IOException {
            byte[] b = body.getBytes(UTF8);
            writeAscii(out, "HTTP/1.1 " + status + "\r\nContent-Type: text/plain\r\nContent-Length: " + b.length
                + "\r\nConnection: close\r\n\r\n");
            out.write(b);
            out.flush();
            closeQuietly(socket);
        }
    }

    private static void writeAscii(OutputStream out, String s) throws IOException {
        out.write(s.getBytes(ASCII));
    }

    /** Reads up to the blank line ending the HTTP headers, or null if it is too long or cut short. */
    private static String readHeaders(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int state = 0;
        while (buf.size() < MAX_HEADER_BYTES) {
            int b = in.read();
            if (b < 0) {
                return null;
            }
            buf.write(b);
            if ((state == 0 || state == 2) && b == '\r') {
                state++;
            } else if ((state == 1 || state == 3) && b == '\n') {
                state++;
                if (state == 4) {
                    return new String(buf.toByteArray(), ASCII);
                }
            } else {
                state = b == '\r' ? 1 : 0;
            }
        }
        return null;
    }

    private static int readByte(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) {
            throw new EOFException();
        }
        return b;
    }

    private static void readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n < 0) {
                throw new EOFException();
            }
            off += n;
        }
    }

    /** Builds an unmasked server-to-client frame. */
    static byte[] frame(int opcode, byte[] payload) {
        int len = payload.length;
        int headerLen = len < 126 ? 2 : (len <= 0xFFFF ? 4 : 10);
        byte[] f = new byte[headerLen + len];
        f[0] = (byte) (0x80 | opcode);
        if (len < 126) {
            f[1] = (byte) len;
        } else if (len <= 0xFFFF) {
            f[1] = 126;
            f[2] = (byte) (len >> 8);
            f[3] = (byte) len;
        } else {
            f[1] = 127;
            long l = len;
            for (int i = 0; i < 8; i++) {
                f[9 - i] = (byte) (l >> (8 * i));
            }
        }
        System.arraycopy(payload, 0, f, headerLen, len);
        return f;
    }
}
