package de.mikov.mcping;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

public class RelayClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("mcping-relay-client");
    private static final int MAX_INBOUND_MESSAGE_CHARS = 4096;
    private static final double MAX_ABS_COORDINATE = 30_000_000.0;
    private static final double MIN_Y = -2048.0;
    private static final double MAX_Y = 4096.0;
    private static final int MAX_PLAYER_LENGTH = 32;
    private static final int MAX_SERVER_ID_LENGTH = 96;
    private static final int MAX_DIMENSION_LENGTH = 96;

    private static final long DEFAULT_HEARTBEAT_INTERVAL_MS = 20_000L;
    private static final long DEFAULT_HEARTBEAT_TIMEOUT_MS = 60_000L;

    private static final int PING_RATE_MAX = 12;
    private static final long PING_RATE_WINDOW_MS = 1_000L;

    private final MinecraftClient client;
    private final PingManager pingManager;
    private final PartyState partyState;
    private final String relayUrl;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private WebSocket webSocket;
    private volatile boolean connecting;
    private long lastConnectAttemptMs;
    private long nextReconnectAllowedMs;
    private int reconnectAttempts;

    private volatile List<String> partyMembers = Collections.emptyList();

    private volatile long heartbeatIntervalMs = DEFAULT_HEARTBEAT_INTERVAL_MS;
    private volatile long heartbeatTimeoutMs = DEFAULT_HEARTBEAT_TIMEOUT_MS;
    private volatile long lastHeartbeatSentMs;
    private volatile long lastServerEventMs = System.currentTimeMillis();

    private final Deque<Long> recentPings = new ArrayDeque<>();

    public RelayClient(MinecraftClient client, PingManager pingManager, PartyState partyState, String relayUrl) {
        this.client = client;
        this.pingManager = pingManager;
        this.partyState = partyState;
        this.relayUrl = relayUrl;
    }

    public void tick() {
        long now = System.currentTimeMillis();

        if (!partyState.inParty()) {
            close();
            return;
        }

        if (webSocket == null && !connecting && now >= nextReconnectAllowedMs) {
            connect();
        }

        if (webSocket != null) {
            if (heartbeatIntervalMs > 0 && now - lastHeartbeatSentMs >= heartbeatIntervalMs) {
                sendHeartbeat();
            }

            if (heartbeatTimeoutMs > 0 && now - lastServerEventMs > heartbeatTimeoutMs) {
                LOGGER.warn("Heartbeat timeout ({}ms). Reconnecting...", heartbeatTimeoutMs);
                scheduleReconnect(false);
            }
        }
    }

    public void connect() {
        lastConnectAttemptMs = System.currentTimeMillis();
        connecting = true;
        LOGGER.info("Connecting to relay {}", relayUrl);

        try {
            httpClient.newWebSocketBuilder()
                    .buildAsync(URI.create(relayUrl), new Listener())
                    .whenComplete((ws, err) -> {
                        connecting = false;
                        if (err == null) {
                            webSocket = ws;
                            reconnectAttempts = 0;
                            lastServerEventMs = System.currentTimeMillis();
                            LOGGER.info("Connected to relay {}", relayUrl);
                            sendHelloOrResume();
                        } else {
                            webSocket = null;
                            LOGGER.warn("Relay connection failed: {}", err.getMessage());
                            scheduleReconnect(false);
                        }
                    });
        } catch (IllegalArgumentException | NullPointerException ex) {
            connecting = false;
            LOGGER.error("Invalid relay URL '{}', cannot connect: {}", relayUrl, ex.getMessage());
            scheduleReconnect(false);
        }
    }

    public void onPartyStateChanged() {
        partyMembers = Collections.emptyList();
        lastServerEventMs = System.currentTimeMillis();
        if (webSocket != null) {
            sendHelloOrResume();
        } else {
            scheduleReconnect(true);
        }
    }

    /**
     * Backwards-compatible entrypoint used by older UI code.
     * Relay v2 uses {@code hello/resume}; the actual party selection is stored in {@link PartyState}.
     */
    public void sendJoin(String partyCode, String serverId) {
        partyState.joinParty(partyCode, serverId);
        onPartyStateChanged();
    }

    public void sendLeave() {
        PartySnapshot party = snapshot();
        JsonObject payload = new JsonObject();
        payload.addProperty("type", "leave");
        payload.addProperty("party", party.partyCode);
        payload.addProperty("serverId", party.serverId);
        payload.addProperty("instanceId", party.instanceId);
        payload.addProperty("player", getPlayerName());
        sendJson(payload);
        partyState.setSessionId("");
        LOGGER.info("Leave sent party={} serverId={} instance={} player={}", party.partyCode, party.serverId, party.instanceId, getPlayerName());
    }

    public void sendPing(Vec3d pos, String dimension, PingType pingType) {
        if (!partyState.inParty()) {
            return;
        }

        long now = System.currentTimeMillis();
        if (!allowPing(now)) {
            LOGGER.warn("Ping rate-limit hit; dropping ping");
            return;
        }

        PartySnapshot party = snapshot();
        JsonObject payload = new JsonObject();
        payload.addProperty("type", "ping");
        payload.addProperty("party", party.partyCode);
        payload.addProperty("serverId", party.serverId);
        payload.addProperty("instanceId", party.instanceId);
        payload.addProperty("player", getPlayerName());
        payload.addProperty("x", pos.x);
        payload.addProperty("y", pos.y);
        payload.addProperty("z", pos.z);
        payload.addProperty("dimension", dimension);
        payload.addProperty("pingType", pingType.wireValue());
        sendJson(payload);
        LOGGER.info("Ping sent party={} serverId={} instance={} player={} type={} pos=({}, {}, {}) dimension={}"
                , party.partyCode
                , party.serverId
                , party.instanceId
                , getPlayerName()
                , pingType
                , Math.round(pos.x)
                , Math.round(pos.y)
                , Math.round(pos.z)
                , dimension);
    }

    public boolean isConnected() {
        return webSocket != null;
    }

    public String relayUrl() {
        return relayUrl;
    }

    public List<String> partyMembers() {
        return partyMembers;
    }

    public void close() {
        WebSocket ws = webSocket;
        webSocket = null;
        partyMembers = Collections.emptyList();
        if (ws != null) {
            try {
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "client-close");
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void sendHeartbeat() {
        lastHeartbeatSentMs = System.currentTimeMillis();
        JsonObject payload = new JsonObject();
        payload.addProperty("type", "heartbeat");
        String sid = partyState.sessionId();
        if (!sid.isBlank()) {
            payload.addProperty("sessionId", sid);
        }
        sendJson(payload);
    }

    private void sendHelloOrResume() {
        PartySnapshot party = snapshot();
        if (!party.isValid()) {
            return;
        }
        if (!party.sessionId.isBlank()) {
            sendResume(party);
        } else {
            sendHello(party);
        }
    }

    private void sendHello(PartySnapshot party) {
        JsonObject payload = new JsonObject();
        payload.addProperty("type", "hello");
        payload.addProperty("serverId", party.serverId);
        payload.addProperty("instanceId", party.instanceId);
        payload.addProperty("party", party.partyCode);
        payload.addProperty("player", getPlayerName());
        sendJson(payload);
        LOGGER.info("Hello sent party={} serverId={} instance={} player={}", party.partyCode, party.serverId, party.instanceId, getPlayerName());
    }

    private void sendResume(PartySnapshot party) {
        JsonObject payload = new JsonObject();
        payload.addProperty("type", "resume");
        payload.addProperty("serverId", party.serverId);
        payload.addProperty("instanceId", party.instanceId);
        payload.addProperty("party", party.partyCode);
        payload.addProperty("player", getPlayerName());
        payload.addProperty("sessionId", party.sessionId);
        sendJson(payload);
        LOGGER.info("Resume sent party={} serverId={} instance={} sessionId={} player={}", party.partyCode, party.serverId, party.instanceId, party.sessionId, getPlayerName());
    }

    private PartySnapshot snapshot() {
        return new PartySnapshot(partyState.partyCode(), partyState.serverId(), partyState.instanceId(), partyState.sessionId());
    }

    private void sendJson(JsonObject payload) {
        WebSocket ws = webSocket;
        if (ws == null) {
            return;
        }
        ws.sendText(payload.toString(), true);
    }

    private String getPlayerName() {
        if (client.getSession() == null) {
            return "unknown";
        }
        return client.getSession().getUsername();
    }

    private boolean allowPing(long now) {
        while (!recentPings.isEmpty() && now - recentPings.peekFirst() > PING_RATE_WINDOW_MS) {
            recentPings.removeFirst();
        }
        if (recentPings.size() >= PING_RATE_MAX) {
            return false;
        }
        recentPings.addLast(now);
        return true;
    }

    private void scheduleReconnect(boolean immediate) {
        close();

        long now = System.currentTimeMillis();
        long delayMs;
        if (immediate) {
            delayMs = 0L;
            reconnectAttempts = 0;
        } else {
            reconnectAttempts = Math.min(reconnectAttempts + 1, 7);
            delayMs = Math.min(30_000L, 1_000L * (1L << reconnectAttempts));
        }
        nextReconnectAllowedMs = now + delayMs;
    }

    private class Listener implements WebSocket.Listener {
        private final StringBuilder buffer = new StringBuilder();

        @Override
        public void onOpen(WebSocket webSocket) {
            WebSocket.Listener.super.onOpen(webSocket);
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                String message = buffer.toString();
                buffer.setLength(0);
                handleMessage(message);
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            RelayClient.this.webSocket = null;
            LOGGER.warn("Relay connection closed status={} reason={}", statusCode, reason);
            scheduleReconnect(false);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            RelayClient.this.webSocket = null;
            LOGGER.warn("Relay socket error: {}", error.getMessage());
            scheduleReconnect(false);
        }

        private void handleMessage(String message) {
            try {
                if (message == null || message.length() == 0 || message.length() > MAX_INBOUND_MESSAGE_CHARS) {
                    return;
                }

                JsonObject obj = JsonParser.parseString(message).getAsJsonObject();
                String type = readRequiredString(obj, "type", 16);
                if (type == null) {
                    return;
                }

                if ("welcome".equals(type)) {
                    handleWelcome(obj);
                    return;
                }

                if ("members".equals(type)) {
                    handleMembers(obj);
                    return;
                }

                if ("error".equals(type)) {
                    handleError(obj);
                    return;
                }

                if (!"ping".equals(type)) {
                    return;
                }

                String sender = readRequiredString(obj, "player", MAX_PLAYER_LENGTH);
                String party = readRequiredString(obj, "party", 16);
                String serverId = readRequiredString(obj, "serverId", MAX_SERVER_ID_LENGTH);
                String dimension = readRequiredString(obj, "dimension", MAX_DIMENSION_LENGTH);
                Double x = readRequiredNumber(obj, "x");
                Double y = readRequiredNumber(obj, "y");
                Double z = readRequiredNumber(obj, "z");
                if (sender == null || party == null || serverId == null || dimension == null || x == null || y == null || z == null) {
                    return;
                }

                if (!isValidIdentifier(serverId) || !isValidIdentifier(dimension) || !isValidIdentifier(party)) {
                    return;
                }
                if (!isWithinBounds(x, y, z)) {
                    return;
                }

                PingType pingType = obj.has("pingType") ? PingType.fromWire(obj.get("pingType").getAsString()) : PingType.NORMAL;

                if (!partyState.inParty()) {
                    return;
                }

                PartySnapshot snapshot = snapshot();
                if (!snapshot.serverId.equals(serverId) || !snapshot.partyCode.equalsIgnoreCase(party)) {
                    return;
                }

                lastServerEventMs = System.currentTimeMillis();

                Vec3d pingPos = new Vec3d(x, y, z);
                boolean ownPing = sender.equalsIgnoreCase(getPlayerName());
                client.execute(() -> {
                    pingManager.addPing(sender, pingPos, serverId, dimension, pingType);
                    if (!ownPing) {
                        PingClientMod mod = PingClientMod.instance();
                        if (mod != null) {
                            mod.playPingSound(client, pingPos);
                        }
                    }
                });
            } catch (RuntimeException ex) {
                LOGGER.warn("Failed to handle relay message: {}", ex.getMessage());
            }
        }

        private void handleWelcome(JsonObject obj) {
            lastServerEventMs = System.currentTimeMillis();

            String sessionId = readRequiredString(obj, "sessionId", 128);
            if (sessionId != null) {
                partyState.setSessionId(sessionId);
            }

            Long interval = readOptionalLong(obj, "heartbeatIntervalMs");
            Long timeout = readOptionalLong(obj, "heartbeatTimeoutMs");
            if (interval != null && interval > 0) {
                heartbeatIntervalMs = Math.max(2_000L, interval);
            }
            if (timeout != null && timeout > 0) {
                heartbeatTimeoutMs = Math.max(5_000L, timeout);
            }
        }

        private void handleError(JsonObject obj) {
            lastServerEventMs = System.currentTimeMillis();
            String code = readRequiredString(obj, "code", 32);
            if (code == null) {
                return;
            }
            if ("resume-not-found".equals(code)) {
                partyState.setSessionId("");
                sendHello(snapshot());
            }
        }

        private void handleMembers(JsonObject obj) {
            lastServerEventMs = System.currentTimeMillis();

            if (!obj.has("members") || !obj.get("members").isJsonArray()) {
                return;
            }

            JsonArray arr = obj.get("members").getAsJsonArray();
            ArrayList<String> members = new ArrayList<>();
            for (JsonElement el : arr) {
                if (!el.isJsonPrimitive()) {
                    continue;
                }
                JsonPrimitive prim = el.getAsJsonPrimitive();
                if (!prim.isString()) {
                    continue;
                }
                String name = prim.getAsString();
                if (name == null || name.isBlank() || name.length() > MAX_PLAYER_LENGTH) {
                    continue;
                }
                members.add(name);
            }
            partyMembers = Collections.unmodifiableList(members);
        }

        private String readRequiredString(JsonObject obj, String key, int maxLen) {
            if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
                return null;
            }
            JsonPrimitive prim = obj.get(key).getAsJsonPrimitive();
            if (!prim.isString()) {
                return null;
            }
            String s = prim.getAsString();
            if (s == null || s.isBlank() || s.length() > maxLen) {
                return null;
            }
            return s;
        }

        private Double readRequiredNumber(JsonObject obj, String key) {
            if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
                return null;
            }
            JsonPrimitive prim = obj.get(key).getAsJsonPrimitive();
            if (!prim.isNumber()) {
                return null;
            }
            try {
                return prim.getAsDouble();
            } catch (RuntimeException ex) {
                return null;
            }
        }

        private Long readOptionalLong(JsonObject obj, String key) {
            if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
                return null;
            }
            JsonPrimitive prim = obj.get(key).getAsJsonPrimitive();
            if (!prim.isNumber()) {
                return null;
            }
            try {
                return prim.getAsLong();
            } catch (RuntimeException ex) {
                return null;
            }
        }

        private boolean isWithinBounds(double x, double y, double z) {
            if (Math.abs(x) > MAX_ABS_COORDINATE || Math.abs(z) > MAX_ABS_COORDINATE) {
                return false;
            }
            return y >= MIN_Y && y <= MAX_Y;
        }

        private boolean isValidIdentifier(String s) {
            if (s == null) {
                return false;
            }
            String normalized = s.trim();
            if (normalized.isEmpty() || normalized.length() > 96) {
                return false;
            }
            for (int i = 0; i < normalized.length(); i++) {
                char c = normalized.charAt(i);
                if (Character.isLetterOrDigit(c)) {
                    continue;
                }
                if (c == '_' || c == '-' || c == '.' || c == ':' || c == '/') {
                    continue;
                }
                return false;
            }
            return true;
        }
    }

    private static final class PartySnapshot {
        final String partyCode;
        final String serverId;
        final String instanceId;
        final String sessionId;

        PartySnapshot(String partyCode, String serverId, String instanceId, String sessionId) {
            this.partyCode = partyCode == null ? "" : partyCode;
            this.serverId = serverId == null ? "" : serverId;
            this.instanceId = instanceId == null ? "" : instanceId;
            this.sessionId = sessionId == null ? "" : sessionId;
        }

        boolean isValid() {
            return !partyCode.isBlank() && !serverId.isBlank();
        }
    }
}
