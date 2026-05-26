package de.mikov.mcping;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class PingConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("mcping-client.json");
    private static final String DEFAULT_RELAY_URL = "ws://132.145.243.149:8787";
    private static final String LEGACY_DEFAULT_RELAY_URL = "ws://158.180.50.88:8787";
    private static final int DEFAULT_PING_LIFETIME_SECONDS = 10;
    private static final int DEFAULT_PING_COLOR_RGB = 0xE66D00;
    private static final int DEFAULT_NORMAL_COLOR_RGB = 0xE66D00;
    private static final int DEFAULT_WARNING_COLOR_RGB = 0xFFD400;
    private static final int DEFAULT_GO_COLOR_RGB = 0x5BC236;
    private static final float DEFAULT_PING_SCALE = 1.0f;
    private static final boolean DEFAULT_PLAYER_COLORS_ENABLED = true;
    private static final boolean DEFAULT_SHOW_SENDER_NAME = true;
    private static final String DEFAULT_CUSTOM_SENDER_NAME = "";
    private static final float DEFAULT_PING_SOUND_VOLUME = 0.0f;
    private static final double DEFAULT_MAX_VISIBLE_PING_DISTANCE_BLOCKS = -1.0;
    private static final String DEFAULT_SELECTED_ICON = "standard";
    private static final String DEFAULT_CUSTOM_ICON_PATH = "";

    public String relayUrl = DEFAULT_RELAY_URL;
    public int pingLifetimeSeconds = DEFAULT_PING_LIFETIME_SECONDS;
    public int pingColorRgb = DEFAULT_PING_COLOR_RGB;
    public int normalColorRgb = DEFAULT_NORMAL_COLOR_RGB;
    public int warningColorRgb = DEFAULT_WARNING_COLOR_RGB;
    public int goColorRgb = DEFAULT_GO_COLOR_RGB;
    public float pingScale = DEFAULT_PING_SCALE;
    public boolean playerColorsEnabled = DEFAULT_PLAYER_COLORS_ENABLED;
    public boolean showSenderName = DEFAULT_SHOW_SENDER_NAME;
    public String customSenderName = DEFAULT_CUSTOM_SENDER_NAME;
    public float pingSoundVolume = DEFAULT_PING_SOUND_VOLUME;
    /** <= 0 means infinite distance. */
    public double maxVisiblePingDistanceBlocks = DEFAULT_MAX_VISIBLE_PING_DISTANCE_BLOCKS;
    public Map<String, Integer> playerColors = new LinkedHashMap<>();
    /** 0 = all pings use player color, 1 = only normal uses player color, warn/go use type color */
    public int playerColorMode = 0;
    public String selectedIcon = DEFAULT_SELECTED_ICON;
    public String customIconPath = DEFAULT_CUSTOM_ICON_PATH;

    public void resetToDefaults() {
        this.relayUrl = DEFAULT_RELAY_URL;
        this.pingLifetimeSeconds = DEFAULT_PING_LIFETIME_SECONDS;
        this.pingColorRgb = DEFAULT_PING_COLOR_RGB;
        this.normalColorRgb = DEFAULT_NORMAL_COLOR_RGB;
        this.warningColorRgb = DEFAULT_WARNING_COLOR_RGB;
        this.goColorRgb = DEFAULT_GO_COLOR_RGB;
        this.pingScale = DEFAULT_PING_SCALE;
        this.playerColorsEnabled = DEFAULT_PLAYER_COLORS_ENABLED;
        this.showSenderName = DEFAULT_SHOW_SENDER_NAME;
        this.customSenderName = DEFAULT_CUSTOM_SENDER_NAME;
        this.pingSoundVolume = DEFAULT_PING_SOUND_VOLUME;
        this.maxVisiblePingDistanceBlocks = DEFAULT_MAX_VISIBLE_PING_DISTANCE_BLOCKS;
        this.playerColors = new LinkedHashMap<>();
        this.playerColorMode = 0;
        this.selectedIcon = DEFAULT_SELECTED_ICON;
        this.customIconPath = DEFAULT_CUSTOM_ICON_PATH;
    }

    public static PingConfig load() {
        try {
            if (!Files.exists(CONFIG_PATH)) {
                PingConfig config = new PingConfig();
                config.save();
                return config;
            }

            String json = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
            PingConfig config = GSON.fromJson(json, PingConfig.class);
            if (config == null || config.relayUrl == null || config.relayUrl.isBlank()) {
                config = new PingConfig();
                config.save();
                return config;
            }

            String normalizedRelayUrl = normalizeRelayUrl(config.relayUrl);
            boolean relayMigrated = false;
            if (normalizeRelayUrl(LEGACY_DEFAULT_RELAY_URL).equals(normalizedRelayUrl)) {
                normalizedRelayUrl = DEFAULT_RELAY_URL;
                relayMigrated = true;
            }
            config.relayUrl = normalizedRelayUrl;
            config.pingLifetimeSeconds = clampLifetimeSeconds(config.pingLifetimeSeconds);
            config.pingColorRgb = normalizeRgb(config.pingColorRgb);
            config.normalColorRgb = normalizeRgb(config.normalColorRgb);
            config.warningColorRgb = normalizeRgb(config.warningColorRgb);
            config.goColorRgb = normalizeRgb(config.goColorRgb);
            if (config.pingScale <= 0.0f) {
                config.pingScale = DEFAULT_PING_SCALE;
            }
            config.pingScale = clampPingScale(config.pingScale);
            if (config.customSenderName == null) {
                config.customSenderName = DEFAULT_CUSTOM_SENDER_NAME;
            }
            config.pingSoundVolume = clampSoundVolume(config.pingSoundVolume);
            config.maxVisiblePingDistanceBlocks = clampVisiblePingDistance(config.maxVisiblePingDistanceBlocks);
            if (config.playerColors == null) {
                config.playerColors = new LinkedHashMap<>();
            }
            if (config.playerColorMode < 0 || config.playerColorMode > 1) {
                config.playerColorMode = 0;
            }
            if (config.selectedIcon == null || config.selectedIcon.isBlank()) {
                config.selectedIcon = DEFAULT_SELECTED_ICON;
            }
            if (config.customIconPath == null) {
                config.customIconPath = DEFAULT_CUSTOM_ICON_PATH;
            }
            if (relayMigrated) {
                config.save();
            }
            return config;
        } catch (IOException ex) {
            PingConfig config = new PingConfig();
            config.save();
            return config;
        }
    }

    public void save() {
        try {
            pingLifetimeSeconds = clampLifetimeSeconds(pingLifetimeSeconds);
            pingColorRgb = normalizeRgb(pingColorRgb);
            normalColorRgb = normalizeRgb(normalColorRgb);
            warningColorRgb = normalizeRgb(warningColorRgb);
            goColorRgb = normalizeRgb(goColorRgb);
            pingScale = clampPingScale(pingScale);
            pingSoundVolume = clampSoundVolume(pingSoundVolume);
            maxVisiblePingDistanceBlocks = clampVisiblePingDistance(maxVisiblePingDistanceBlocks);
            relayUrl = normalizeRelayUrl(relayUrl);
            if (playerColors == null) playerColors = new LinkedHashMap<>();
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public long pingLifetimeMs() {
        return (long) clampLifetimeSeconds(pingLifetimeSeconds) * 1_000L;
    }

    public int pingColorArgb() {
        return 0xFF000000 | normalizeRgb(pingColorRgb);
    }

    public int colorForType(PingType type) {
        return switch (type) {
            case WARNING -> 0xFF000000 | normalizeRgb(warningColorRgb);
            case GO -> 0xFF000000 | normalizeRgb(goColorRgb);
            default -> 0xFF000000 | normalizeRgb(normalColorRgb);
        };
    }

    public void setAllPingColors(int rgb) {
        int c = normalizeRgb(rgb);
        this.normalColorRgb = c;
        this.warningColorRgb = c;
        this.goColorRgb = c;
        this.pingColorRgb = c;
    }

    public Integer getPlayerColor(String playerName) {
        if (playerColors == null || playerName == null) return null;
        return playerColors.get(playerName.trim().toLowerCase(java.util.Locale.ROOT));
    }

    public void setPlayerColor(String playerName, int rgb) {
        if (playerColors == null) playerColors = new LinkedHashMap<>();
        playerColors.put(playerName.trim().toLowerCase(java.util.Locale.ROOT), normalizeRgb(rgb));
    }

    public void removePlayerColor(String playerName) {
        if (playerColors == null) return;
        playerColors.remove(playerName.trim().toLowerCase(java.util.Locale.ROOT));
    }

    public float pingScale() {
        return clampPingScale(pingScale);
    }

    public PingIcon pingIcon() {
        return PingIcon.fromWire(selectedIcon);
    }

    public double visiblePingDistanceLimit() {
        return clampVisiblePingDistance(maxVisiblePingDistanceBlocks);
    }

    public boolean isVisiblePingDistanceInfinite() {
        return visiblePingDistanceLimit() <= 0.0;
    }

    public void setPingIcon(PingIcon icon) {
        this.selectedIcon = icon.wireValue();
    }

    public static int clampLifetimeSeconds(int seconds) {
        return Math.max(5, Math.min(300, seconds));
    }

    public static int normalizeRgb(int rgb) {
        return rgb & 0x00FFFFFF;
    }

    public static String defaultRelayUrl() {
        return DEFAULT_RELAY_URL;
    }

    public static int defaultPingLifetimeSeconds() {
        return DEFAULT_PING_LIFETIME_SECONDS;
    }

    public static int defaultPingColorRgb() {
        return DEFAULT_PING_COLOR_RGB;
    }

    public static float defaultPingScale() {
        return DEFAULT_PING_SCALE;
    }

    public static boolean defaultPlayerColorsEnabled() {
        return DEFAULT_PLAYER_COLORS_ENABLED;
    }

    public static boolean defaultShowSenderName() {
        return DEFAULT_SHOW_SENDER_NAME;
    }

    public static float clampPingScale(float scale) {
        return Math.max(0.5f, Math.min(5.0f, scale));
    }

    public static float clampSoundVolume(float volume) {
        return Math.max(0.0f, Math.min(2.0f, volume));
    }

    public static double clampVisiblePingDistance(double distance) {
        if (!Double.isFinite(distance) || distance <= 0.0) {
            return -1.0;
        }
        return Math.max(50.0, Math.min(5000.0, distance));
    }

    public static float defaultPingSoundVolume() {
        return DEFAULT_PING_SOUND_VOLUME;
    }

    public static float parsePingScaleOrDefault(String value, float fallback) {
        if (value == null) {
            return fallback;
        }
        String normalized = value.trim().replace(',', '.');
        if (normalized.isEmpty()) {
            return fallback;
        }
        try {
            return clampPingScale(Float.parseFloat(normalized));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public static int parseRgbOrDefault(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        String normalized = value.trim();
        if (normalized.startsWith("#")) {
            normalized = normalized.substring(1);
        }
        if (!normalized.matches("[0-9a-fA-F]{6}")) {
            return fallback;
        }
        try {
            return normalizeRgb(Integer.parseInt(normalized, 16));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public static String normalizeRelayUrl(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT_RELAY_URL;
        }

        String normalized = value.trim();
        if (!normalized.contains("://")) {
            normalized = "ws://" + normalized;
        }

        if (normalized.startsWith("http://")) {
            normalized = "ws://" + normalized.substring("http://".length());
        } else if (normalized.startsWith("https://")) {
            normalized = "wss://" + normalized.substring("https://".length());
        }

        if (normalized.startsWith("ws://") || normalized.startsWith("wss://")) {
            return normalized;
        }

        return DEFAULT_RELAY_URL;
    }
}
