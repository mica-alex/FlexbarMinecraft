package com.micatechnologies.flexbarminecraft.common;

import java.io.File;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * The Flexbar link: owns the WebSocket server, turns game state into throttled snapshots and turns
 * incoming actions into calls on a {@link GameAdapter}.
 *
 * <p>Threading: socket threads only parse and queue. {@link #onClientTick()}, which each version
 * calls from its client tick event on the client thread, runs the queued actions and takes the
 * snapshots, so the adapter is never touched from another thread.
 */
public final class FlexbarLink implements WebSocketServer.Listener {

    private static final int MAX_PENDING_ACTIONS = 32;
    /** At most this many actions run per tick, so a burst cannot stall a frame. */
    private static final int ACTIONS_PER_TICK = 8;
    private static final int MAX_CHAT_LENGTH = 256;

    private final GameAdapter adapter;
    private final FlexbarConfig config;
    private final LinkLogger log;
    private final String modVersion;
    private final BlockingQueue<PendingAction> pending = new ArrayBlockingQueue<PendingAction>(MAX_PENDING_ACTIONS);
    private final int ticksPerSnapshot;
    private WebSocketServer server;

    // Client-thread state.
    private int tickCounter;
    private long seq;
    private String lastBody;
    private long lastSnapshotErrorLog;
    private volatile boolean forceSend;
    /** Last full state message sent, for get_state requests answered off-thread. */
    private volatile String lastMessage;

    public FlexbarLink(GameAdapter adapter, FlexbarConfig config, LinkLogger log, String modVersion) {
        this.adapter = adapter;
        this.config = config;
        this.log = log;
        this.modVersion = modVersion;
        this.ticksPerSnapshot = Math.max(1, 20 / Math.max(1, config.updatesPerSecond));
    }

    /**
     * Loads the config from {@code configDir} and starts the link if enabled. Returns the link, or
     * null when disabled. Never throws: a failure here must not stop the game loading.
     */
    public static FlexbarLink startFromConfig(GameAdapter adapter, File configDir, LinkLogger log, String modVersion) {
        try {
            FlexbarConfig cfg = FlexbarConfig.load(configDir, log);
            if (!cfg.enabled) {
                log.info("Flexbar link disabled in " + FlexbarConfig.FILE_NAME);
                return null;
            }
            FlexbarLink link = new FlexbarLink(adapter, cfg, log, modVersion);
            link.start();
            return link;
        } catch (RuntimeException e) {
            log.warn("Flexbar link failed to start", e);
            return null;
        }
    }

    public synchronized boolean start() {
        if (server != null && server.isRunning()) {
            return true;
        }
        server = new WebSocketServer("127.0.0.1", config.port, config.maxConnections, config.allowedOrigins, this, log);
        boolean ok = server.start();
        if (ok) {
            Thread hook = new Thread(new Runnable() {
                @Override
                public void run() {
                    stop();
                }
            }, "Flexbar-Link-Shutdown");
            try {
                Runtime.getRuntime().addShutdownHook(hook);
            } catch (IllegalStateException ignored) {
                // Already shutting down.
            }
        }
        return ok;
    }

    public synchronized void stop() {
        if (server != null) {
            server.stop();
        }
    }

    public int getPort() {
        return server != null ? server.getPort() : config.port;
    }

    // ------------------------------------------------------------------ client thread

    /** Call once per client tick, on the client thread. */
    public void onClientTick() {
        WebSocketServer s = server;
        if (s == null || !s.isRunning()) {
            return;
        }
        for (int i = 0; i < ACTIONS_PER_TICK; i++) {
            PendingAction a = pending.poll();
            if (a == null) {
                break;
            }
            // A press from a plugin that has since gone away is stale; drop it.
            if (a.connection.isOpen()) {
                runAction(a);
            }
        }
        if (s.getConnections().isEmpty()) {
            lastBody = null;
            return;
        }
        tickCounter++;
        if (!forceSend && tickCounter % ticksPerSnapshot != 0) {
            return;
        }
        boolean force = forceSend;
        forceSend = false;
        GameState state;
        try {
            state = adapter.isInWorld() ? adapter.snapshot() : new GameState();
        } catch (RuntimeException e) {
            long now = System.currentTimeMillis();
            if (now - lastSnapshotErrorLog > 60000) {
                lastSnapshotErrorLog = now;
                log.warn("Flexbar link could not read the game state", e);
            }
            return;
        }
        String body = Json.write(state);
        if (!force && body.equals(lastBody)) {
            return;
        }
        lastBody = body;
        seq++;
        // Splice the type and sequence number in front of the state's own fields.
        String message = "{\"type\":\"state\",\"seq\":" + seq + "," + body.substring(1);
        lastMessage = message;
        s.broadcast(message);
    }

    private void runAction(PendingAction a) {
        String error;
        try {
            if (!adapter.isInWorld()) {
                error = "not_in_world";
            } else {
                error = dispatch(a);
            }
        } catch (RuntimeException e) {
            log.warn("Flexbar action " + a.action + " failed", e);
            error = "internal_error: " + e.getClass().getSimpleName();
        }
        sendResult(a.connection, a.id, error);
        // Show the effect of the action at once rather than at the next scheduled snapshot.
        forceSend = true;
    }

    private String dispatch(PendingAction a) {
        Map<String, Object> m = a.message;
        if (Protocol.ACTION_CHAT.equals(a.action)) {
            return adapter.sendChat(a.text);
        }
        if (Protocol.ACTION_KEY.equals(a.action)) {
            return adapter.pressKey(a.text);
        }
        if (Protocol.ACTION_HOTBAR.equals(a.action)) {
            return adapter.selectHotbar(a.slot);
        }
        if (Protocol.ACTION_HOTBAR_SCROLL.equals(a.action)) {
            int delta = Json.getInt(m, "delta", 1);
            int next = Math.floorMod(adapter.selectedHotbarSlot() + (delta >= 0 ? 1 : -1), GameState.HOTBAR_SLOTS);
            return adapter.selectHotbar(next);
        }
        if (Protocol.ACTION_SLOT.equals(a.action)) {
            if (a.slot < GameState.HOTBAR_SLOTS) {
                return adapter.selectHotbar(a.slot);
            }
            return adapter.swapIntoHotbar(a.slot);
        }
        return "unknown_action";
    }

    // ------------------------------------------------------------------ socket threads

    @Override
    public void onOpen(WebSocketServer.Connection connection) {
        log.info("Flexbar plugin connected (client " + connection.getId() + ")");
        connection.send(Json.obj()
            .put("type", Protocol.HELLO)
            .put("protocol", Integer.valueOf(Protocol.VERSION))
            .put("mod", Protocol.MOD_ID)
            .put("modVersion", modVersion)
            .put("minecraft", adapter.minecraftVersion())
            .put("loader", adapter.loader())
            .put("allowCommands", Boolean.valueOf(config.allowCommands))
            .toString());
        forceSend = true;
    }

    @Override
    public void onClose(WebSocketServer.Connection connection, int code, String reason) {
        log.info("Flexbar plugin disconnected (client " + connection.getId() + ", code " + code + ")");
    }

    @Override
    public void onText(WebSocketServer.Connection connection, String text) {
        Map<String, Object> m;
        try {
            m = Json.parseObject(text);
        } catch (Json.ParseException e) {
            sendError(connection, "bad_json", e.getMessage());
            return;
        }
        String type = Json.getString(m, "type");
        if (Protocol.HELLO.equals(type)) {
            int theirs = Json.getInt(m, "protocol", -1);
            if (theirs != Protocol.VERSION) {
                sendError(connection, "protocol_mismatch",
                    "Mod speaks protocol " + Protocol.VERSION + ", plugin sent " + theirs);
            }
            return;
        }
        if (Protocol.GET_STATE.equals(type)) {
            forceSend = true;
            String last = lastMessage;
            if (last != null) {
                connection.send(last);
            }
            return;
        }
        if (Protocol.ACTION.equals(type)) {
            queueAction(connection, m);
            return;
        }
        sendError(connection, "unknown_type", String.valueOf(type));
    }

    private void queueAction(WebSocketServer.Connection connection, Map<String, Object> m) {
        Object rawId = m.get("id");
        String id = rawId == null ? null : (rawId instanceof Double ? Json.write(rawId) : String.valueOf(rawId));
        String action = Json.getString(m, "action");
        PendingAction a = new PendingAction(connection, id, action, m);
        String error = validate(a);
        if (error != null) {
            sendResult(connection, id, error);
            return;
        }
        if (!pending.offer(a)) {
            sendResult(connection, id, "busy");
        }
    }

    /** Checks an action's arguments off-thread, filling the parsed fields. Null when valid. */
    private String validate(PendingAction a) {
        Map<String, Object> m = a.message;
        if (a.action == null) {
            return "missing_action";
        }
        if (Protocol.ACTION_CHAT.equals(a.action)) {
            if (!config.allowCommands) {
                return "commands_disabled";
            }
            String text = Json.getString(m, "command");
            if (text == null || text.trim().isEmpty()) {
                return "missing_command";
            }
            text = text.trim();
            if (text.length() > MAX_CHAT_LENGTH || text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0) {
                return "bad_command";
            }
            a.text = text;
            return null;
        }
        if (Protocol.ACTION_KEY.equals(a.action)) {
            String key = Json.getString(m, "key");
            if (key == null || key.trim().isEmpty() || key.length() > 128) {
                return "missing_key";
            }
            a.text = key.trim();
            return null;
        }
        if (Protocol.ACTION_HOTBAR.equals(a.action)) {
            a.slot = Json.getInt(m, "slot", -1);
            return a.slot >= 0 && a.slot < GameState.HOTBAR_SLOTS ? null : "bad_slot";
        }
        if (Protocol.ACTION_SLOT.equals(a.action)) {
            a.slot = Json.getInt(m, "slot", -1);
            return a.slot >= 0 && a.slot < GameState.INVENTORY_SLOTS ? null : "bad_slot";
        }
        if (Protocol.ACTION_HOTBAR_SCROLL.equals(a.action)) {
            return null;
        }
        return "unknown_action";
    }

    private static void sendResult(WebSocketServer.Connection c, String id, String error) {
        Json.Obj o = Json.obj().put("type", Protocol.RESULT).put("id", id).put("ok", Boolean.valueOf(error == null));
        if (error != null) {
            o.put("error", error);
        }
        c.send(o.toString());
    }

    private static void sendError(WebSocketServer.Connection c, String code, String message) {
        c.send(Json.obj().put("type", Protocol.ERROR).put("error", code).put("message", message).toString());
    }

    private static final class PendingAction {
        final WebSocketServer.Connection connection;
        final String id;
        final String action;
        final Map<String, Object> message;
        String text;
        int slot = -1;

        PendingAction(WebSocketServer.Connection connection, String id, String action, Map<String, Object> message) {
            this.connection = connection;
            this.id = id;
            this.action = action;
            this.message = message;
        }
    }
}
