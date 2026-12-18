package de.mikov.mcping;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;

public class PingClientMod implements ClientModInitializer {
    private static PingClientMod INSTANCE;
    private static final Logger LOGGER = LoggerFactory.getLogger("mcping-client");

    private static final double MAX_PING_DISTANCE = 256.0;
    private static final double PING_SELECTION_THRESHOLD_PIXELS = 5.0;
    private static final String DEFAULT_PARTY_CODE = "1";
    private static final long SELECTION_DELAY_MS = 120;
    private static final String KEY_CATEGORY_TRANSLATION = "key.categories.simplemultiplayerping";
    private static final float PING_SOUND_MAX_DISTANCE = 256.0f;

    private static final Identifier PING_SOUND_ID = Identifier.fromNamespaceAndPath("minecraft_ping_mod", "ping");
    private static final SoundEvent PING_SOUND_EVENT = SoundEvent.createVariableRangeEvent(PING_SOUND_ID);

    private KeyMapping pingKey;
    private KeyMapping partyMenuKey;

    private PingConfig config;
    private PingManager pingManager;
    private final PartyState partyState = new PartyState();

    private RelayClient relayClient;
    private String relayUrlInUse = "";
    private String lastKnownServerId = "";

    private boolean pingKeyDown;
    private long pingKeyDownTime;
    private boolean isPingWheelOpen;
    private PingType selectedPingType = PingType.NORMAL;
    private Vec3 savedPingTarget = null;
    private boolean socialKeyUnbound = false;

    @Override
    public void onInitializeClient() {
        INSTANCE = this;
        Minecraft client = Minecraft.getInstance();
        config = PingConfig.load();
        pingManager = new PingManager(config);
        relayUrlInUse = PingConfig.normalizeRelayUrl(config.relayUrl);
        relayClient = new RelayClient(client, pingManager, partyState, relayUrlInUse);
        LOGGER.info("Minecraft Ping Mod initialized. relayUrl={} selectionDelayMs={}", relayUrlInUse, SELECTION_DELAY_MS);

        pingKey = KeyMappingHelper.registerKeyMapping(createKeyBinding(
            "key.mcping.ping",
            InputConstants.Type.MOUSE,
            GLFW.GLFW_MOUSE_BUTTON_MIDDLE
        ));

        partyMenuKey = KeyMappingHelper.registerKeyMapping(createKeyBinding(
            "key.mcping.party",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_P
        ));

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);

        // Xaero's WorldMap: middle click on the map pings that spot.
        ScreenEvents.AFTER_INIT.register((mc, screen, scaledWidth, scaledHeight) -> {
            if (!XaeroCompatBridge.isWorldMapScreen(screen)) return;
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (event.button() == InputConstants.MOUSE_BUTTON_MIDDLE) {
                    pingAtWorldMapCursor(mc, s);
                }
                return true;
            });
        });

        // Ping markers are drawn on the HUD (below all vanilla HUD elements),
        // projected with the matrix GameRendererPingMixin captures each frame.
        // Drawing them during level rendering broke with shader packs.
        HudElementRegistry.addFirst(
            Identifier.fromNamespaceAndPath("minecraft_ping_mod", "ping_markers"),
            (extractor, deltaTracker) -> {
                if (config == null) return;
                Minecraft mc = Minecraft.getInstance();
                PingRenderUtil.renderWorldPings(
                    extractor,
                    mc.gameRenderer.mainCamera(),
                    mc,
                    pingManager.activePings(
                        System.currentTimeMillis(),
                        partyState.serverId(),
                        PingRenderUtil.currentDimensionKey(mc)
                    ),
                    config
                );
            }
        );

        // HUD ping-wheel overlay via the new HudElement API.
        HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("minecraft_ping_mod", "ping_wheel"),
            (extractor, deltaTracker) -> {
                if (isPingWheelOpen) {
                    PingRenderUtil.renderPingSelectionOverlay(extractor, Minecraft.getInstance(), selectedPingType);
                }
            }
        );
    }

    public PingConfig config() {
        return config;
    }

    public PingManager getPingManager() {
        return pingManager;
    }

    public PartyState getPartyState() {
        return partyState;
    }

    public RelayClient getRelayClient() {
        return relayClient;
    }

    public static PingClientMod instance() {
        return INSTANCE;
    }
    
    public boolean isPingWheelOpen() {
        return isPingWheelOpen;
    }

    public boolean isPingKeyDown() {
        if (pingKeyDown) {
            return true;
        }
        if (pingKey == null) {
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return false;
        }

        long handle = client.getWindow().handle();
        InputConstants.Key bound = resolveBoundKey(pingKey);
        if (bound == null) {
            return false;
        }

        if (bound.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(handle, bound.getValue()) == GLFW.GLFW_PRESS;
        }

        return GLFW.glfwGetKey(handle, bound.getValue()) == GLFW.GLFW_PRESS;
    }

    private void onClientTick(Minecraft client) {
        if (!socialKeyUnbound && client.options != null) {
            client.options.keySocialInteractions.setKey(InputConstants.UNKNOWN);
            KeyMapping.resetToggleKeys();
            socialKeyUnbound = true;
        }
        ensureRelayClientMatchesConfig(client);
        applyDefaultPartyForCurrentServer();
        relayClient.tick();

        while (partyMenuKey.consumeClick()) {
            LOGGER.info("Opening main settings menu");
            client.gui.setScreen(new MainSettingsScreen(null, config, partyState, relayClient));
        }

        boolean pressed = isKeyPhysicallyPressed(pingKey);
        long now = System.currentTimeMillis();

        // Xaero's WorldMap open: no wheel/ping key handling here, middle clicks
        // on the map are handled by pingAtWorldMapCursor (screen mouse event).
        if (client.gui.screen() != null && XaeroCompatBridge.isWorldMapScreen(client.gui.screen())) {
            pingKeyDown = false;
            return;
        }

        // Key just pressed
        if (pressed && !pingKeyDown) {
            pingKeyDown = true;
            pingKeyDownTime = now;
            isPingWheelOpen = false;
            savedPingTarget = resolveTargetPos(client);
        }

        // Key held logic
        if (pressed && pingKeyDown) {
            long holdDuration = now - pingKeyDownTime;

            if (!isPingWheelOpen && holdDuration >= SELECTION_DELAY_MS) {
                openPingWheel(client);
            }

            if (isPingWheelOpen) {
                updatePingSelection(client);
            }
        }

        // Key released
        if (!pressed && pingKeyDown) {
            pingKeyDown = false;

            if (isPingWheelOpen) {
                setPingWheelOpen(client, false);
                PingType typeToSend = selectedPingType;
                selectedPingType = PingType.NORMAL;
                savedPingTarget = null; // resolve fresh target at release position
                trySendPingAtCrosshair(client, typeToSend);
            } else {
                trySendPingAtCrosshair(client, PingType.NORMAL);
            }
        }
    }

    private void openPingWheel(Minecraft client) {
        if (client.player == null) {
            return;
        }
        setPingWheelOpen(client, true);
        selectedPingType = PingType.NORMAL;
        LOGGER.info("Ping wheel opened");
    }

    private void updatePingSelection(Minecraft client) {
        if (client.player == null) {
            selectedPingType = PingType.NORMAL;
            return;
        }

        double windowScaleY = (double) client.getWindow().getGuiScaledHeight() / Math.max(1, client.getWindow().getHeight());
        double mouseY = client.mouseHandler.ypos() * windowScaleY;
        double centerY = client.getWindow().getGuiScaledHeight() / 2.0;
        double deltaY = mouseY - centerY;

        if (deltaY <= -PING_SELECTION_THRESHOLD_PIXELS) {
            selectedPingType = PingType.WARNING;
        } else if (deltaY >= PING_SELECTION_THRESHOLD_PIXELS) {
            selectedPingType = PingType.GO;
        } else {
            selectedPingType = PingType.NORMAL;
        }
    }

    private void setPingWheelOpen(Minecraft client, boolean open) {
        isPingWheelOpen = open;
        if (open) {
            client.mouseHandler.releaseMouse();
            return;
        }

        if (client.gui.screen() == null) {
            client.mouseHandler.grabMouse();
        }
    }

    private void trySendPingAtCrosshair(Minecraft client, PingType pingType) {
        if (client.player == null || client.level == null) {
            LOGGER.warn("Ping aborted: player={} world={}", client.player, client.level);
            return;
        }

        if (!partyState.inParty()) {
            client.player.sendOverlayMessage(Component.literal("Open the party menu with P and join a party first."));
            LOGGER.warn("Ping aborted: not in party");
            return;
        }

        Vec3 pos = savedPingTarget;
        if (pos == null) {
            pos = resolveTargetPos(client);
        }
        savedPingTarget = null;

        if (pos == null) {
            client.player.sendOverlayMessage(Component.literal("No block targeted."));
            LOGGER.warn("Ping aborted: no block targeted");
            return;
        }

        sendPingAtPosition(client, pos, pingType);
    }

    /**
     * Middle click on Xaero's world map pings the block under the cursor.
     * Driven by a screen mouse event: polling the button in the client tick
     * broke on 26.x (MouseHandler only tracks buttons while no screen is
     * open) and could miss short clicks between two ticks.
     */
    private void pingAtWorldMapCursor(Minecraft client, Screen screen) {
        Vec3 worldPos = XaeroCompatBridge.getWorldMapMouseBlockPos(screen);
        if (worldPos == null) {
            return;
        }
        sendPingAtPosition(client, worldPos, PingType.NORMAL);
        // Force worldmap to refresh by re-initializing the screen next tick
        client.execute(() -> {
            if (client.gui.screen() == screen) {
                screen.resize(
                    client.getWindow().getGuiScaledWidth(),
                    client.getWindow().getGuiScaledHeight()
                );
            }
        });
    }

    public void sendPingAtPosition(Minecraft client, Vec3 pos, PingType pingType) {
        if (client.player == null || client.level == null) return;

        if (!partyState.inParty()) {
            client.player.sendOverlayMessage(Component.literal("Open the party menu with P and join a party first."));
            return;
        }

        String serverId = partyState.serverId();
        String dimension = PingRenderUtil.currentDimensionKey(client);
        String playerName = client.getUser().getName();

        pingManager.addPing(playerName, pos, serverId, dimension, pingType);
        relayClient.sendPing(pos, dimension, pingType);
        playPingSound(client, pos);
        LOGGER.info("Ping created sender={} party={} serverId={} type={} pos=({}, {}, {}) dimension={}",
            playerName,
            partyState.partyCode(),
            serverId,
            pingType,
            Math.round(pos.x),
            Math.round(pos.y),
            Math.round(pos.z),
            dimension);
    }

    private static Vec3 resolveTargetPos(Minecraft client) {
        // Primary: use Minecraft's own crosshair target (most reliable)
        try {
            HitResult crosshair = client.hitResult;
            if (crosshair instanceof BlockHitResult blockHit && crosshair.getType() == HitResult.Type.BLOCK) {
                return toPingAnchor(blockHit);
            }
        } catch (Throwable ignored) {
        }

        // Fallback: manual raycast from player
        try {
            if (client.player != null) {
                HitResult target = client.player.pick(MAX_PING_DISTANCE, 1.0F, false);
                if (target instanceof BlockHitResult blockHit && target.getType() == HitResult.Type.BLOCK) {
                    return toPingAnchor(blockHit);
                }
            }
        } catch (Throwable ignored) {
        }

        return null;
    }

    private static Vec3 toPingAnchor(BlockHitResult blockHit) {
        Vec3 faceNormal = Vec3.atLowerCornerOf(blockHit.getDirection().getUnitVec3i());
        return Vec3.atCenterOf(blockHit.getBlockPos()).add(faceNormal.scale(0.501));
    }

    public void playPingSound(Minecraft client, Vec3 pingPos) {
        float baseVolume = config.pingSoundVolume;
        if (baseVolume <= 0.0f || client.player == null || client.level == null) return;

        double distance = Math.sqrt(
            (client.player.getX() - pingPos.x) * (client.player.getX() - pingPos.x)
          + (client.player.getY() - pingPos.y) * (client.player.getY() - pingPos.y)
          + (client.player.getZ() - pingPos.z) * (client.player.getZ() - pingPos.z)
        );

        double configuredPingDistance = config.visiblePingDistanceLimit();
        if (configuredPingDistance > 0.0 && distance > configuredPingDistance) {
            return;
        }

        double maxAudibleDistance = configuredPingDistance > 0.0
            ? Math.min(PING_SOUND_MAX_DISTANCE, configuredPingDistance)
            : PING_SOUND_MAX_DISTANCE;
        if (distance > maxAudibleDistance) return;

        float attenuation = 1.0f - (float) (distance / maxAudibleDistance);
        float finalVolume = baseVolume * attenuation;
        if (finalVolume <= 0.001f) return;
        // Blend mostly-directional audio with a small non-directional layer,
        // so sounds behind the player stay audible without losing direction cues.
        float directionalVolume = finalVolume * 0.82f;
        float omniVolume = finalVolume * 0.18f;
        if (directionalVolume > 0.001f) {
            client.getSoundManager().play(new SimpleSoundInstance(
                PING_SOUND_EVENT, SoundSource.PLAYERS,
                directionalVolume, 1.0f, client.level.getRandom(),
                pingPos.x, pingPos.y, pingPos.z
            ));
        }
        if (omniVolume > 0.001f) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(PING_SOUND_EVENT, 1.0f, omniVolume));
        }
    }

    private void ensureRelayClientMatchesConfig(Minecraft client) {
        String desiredRelayUrl = PingConfig.normalizeRelayUrl(config.relayUrl);
        if (desiredRelayUrl.equals(relayUrlInUse)) {
            return;
        }

        if (relayClient != null) {
            relayClient.close();
        }

        relayUrlInUse = desiredRelayUrl;
        relayClient = new RelayClient(client, pingManager, partyState, relayUrlInUse);
        LOGGER.info("Relay URL changed. Recreated relay client for {}", relayUrlInUse);
    }

    private void applyDefaultPartyForCurrentServer() {
        Minecraft client = Minecraft.getInstance();
        String serverId = PingRenderUtil.currentServerId(client);
        if ("unknown".equals(serverId)) {
            return;
        }

        if (serverId.equals(lastKnownServerId)) {
            return;
        }

        lastKnownServerId = serverId;
        partyState.joinParty(DEFAULT_PARTY_CODE, serverId);
        PingRenderUtil.resetAssignedPlayerColors();
        relayClient.sendJoin(DEFAULT_PARTY_CODE, serverId);
        LOGGER.info("Auto-joined default party={} for serverId={}", DEFAULT_PARTY_CODE, serverId);
    }

    private static final KeyMapping.Category PING_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("simplemultiplayerping", "general"));

    private static KeyMapping createKeyBinding(String translationKey, InputConstants.Type inputType, int code) {
        return new KeyMapping(translationKey, inputType, code, PING_CATEGORY);
    }

    private static boolean isKeyPhysicallyPressed(KeyMapping keyBinding) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return false;
        }
        long handle = client.getWindow().handle();
        InputConstants.Key bound = resolveBoundKey(keyBinding);
        if (bound == null) {
            return false;
        }
        if (bound.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(handle, bound.getValue()) == GLFW.GLFW_PRESS;
        }
        return GLFW.glfwGetKey(handle, bound.getValue()) == GLFW.GLFW_PRESS;
    }

    private static InputConstants.Key resolveBoundKey(KeyMapping keyBinding) {
        try {
            return KeyMappingHelper.getBoundKeyOf(keyBinding);
        } catch (Throwable ignored) {
        }

        try {
            Method getBoundKey = KeyMapping.class.getMethod("getBoundKey");
            Object key = getBoundKey.invoke(keyBinding);
            if (key instanceof InputConstants.Key inputKey) {
                return inputKey;
            }
        } catch (ReflectiveOperationException ignored) {
        }

        return null;
    }

}
