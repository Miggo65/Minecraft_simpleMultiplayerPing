package de.mikov.mcping;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screen.Screen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.IdentifiedLayer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Constructor;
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

    private static final Identifier PING_SOUND_ID = Identifier.of("minecraft_ping_mod", "ping");
    private static final SoundEvent PING_SOUND_EVENT = SoundEvent.of(PING_SOUND_ID);

    private KeyBinding pingKey;
    private KeyBinding partyMenuKey;

    private PingConfig config;
    private PingManager pingManager;
    private final PartyState partyState = new PartyState();

    private RelayClient relayClient;
    private String lastKnownServerId = "";
    private String relayUrlInUse = "";

    private boolean pingKeyDown;
    private long pingKeyDownTime;
    private boolean isPingWheelOpen;
    private PingType selectedPingType = PingType.NORMAL;
    private Vec3d savedPingTarget = null;
    private boolean socialKeyUnbound = false;

    @Override
    public void onInitializeClient() {
        INSTANCE = this;
        MinecraftClient client = MinecraftClient.getInstance();
        config = PingConfig.load();
        pingManager = new PingManager(config);
        relayUrlInUse = PingConfig.normalizeRelayUrl(config.relayUrl);
        relayClient = new RelayClient(client, pingManager, partyState, relayUrlInUse);
        LOGGER.info("Minecraft Ping Mod initialized. relayUrl={} selectionDelayMs={}", relayUrlInUse, SELECTION_DELAY_MS);

        pingKey = KeyBindingHelper.registerKeyBinding(createKeyBinding(
            "key.mcping.ping",
            InputUtil.Type.MOUSE,
            GLFW.GLFW_MOUSE_BUTTON_MIDDLE
        ));

        partyMenuKey = KeyBindingHelper.registerKeyBinding(createKeyBinding(
            "key.mcping.party",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_P
        ));

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);

        // Xaero's WorldMap: middle click on the map pings that spot.
        ScreenEvents.AFTER_INIT.register((mc, screen, scaledWidth, scaledHeight) -> {
            if (!XaeroCompatBridge.isWorldMapScreen(screen)) return;
            ScreenMouseEvents.allowMouseClick(screen).register((s, mouseX, mouseY, button) -> {
                if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
                    pingAtWorldMapCursor(mc, s);
                }
                return true;
            });
        });

        // Only capture the frame's world projection here (basic projection *
        // hurt tilt * view bobbing * nausea, as passed to WorldRenderer.render).
        // Drawing during level rendering broke with shader packs, so the ping
        // markers are projected on the CPU and drawn on the HUD instead.
        WorldRenderEvents.START.register(context -> PingScreenProjection.capture(context.projectionMatrix()));

        // Ping markers are the first HUD layer, below all vanilla HUD elements.
        HudLayerRegistrationCallback.EVENT.register(layeredDrawer -> layeredDrawer.attachLayerBefore(
            IdentifiedLayer.MISC_OVERLAYS,
            Identifier.of("minecraft_ping_mod", "ping_markers"),
            (drawContext, tickCounter) -> {
                if (config == null) return;
                PingRenderUtil.renderWorldPings(
                    drawContext,
                    client.gameRenderer.getCamera(),
                    client,
                    pingManager.activePings(System.currentTimeMillis(), partyState.serverId(), PingRenderUtil.currentDimensionKey(client)),
                    config
                );
            }
        ));

        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            if (isPingWheelOpen) {
                PingRenderUtil.renderPingSelectionOverlay(drawContext, client, selectedPingType);
            }
        });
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

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return false;
        }

        long handle = client.getWindow().getHandle();
        InputUtil.Key bound = resolveBoundKey(pingKey);
        if (bound == null) {
            return false;
        }

        if (bound.getCategory() == InputUtil.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(handle, bound.getCode()) == GLFW.GLFW_PRESS;
        }

        return GLFW.glfwGetKey(handle, bound.getCode()) == GLFW.GLFW_PRESS;
    }

    private void onClientTick(MinecraftClient client) {
        if (!socialKeyUnbound && client.options != null) {
            client.options.socialInteractionsKey.setBoundKey(InputUtil.UNKNOWN_KEY);
            KeyBinding.updateKeysByCode();
            socialKeyUnbound = true;
        }
        ensureRelayClientMatchesConfig(client);
        applyDefaultPartyForCurrentServer();
        relayClient.tick();

        while (partyMenuKey.wasPressed()) {
            LOGGER.info("Opening main settings menu");
            client.setScreen(new MainSettingsScreen(null, config, partyState, relayClient));
        }

        boolean pressed = isKeyPhysicallyPressed(pingKey);
        long now = System.currentTimeMillis();

        // Xaero's WorldMap open: no wheel/ping key handling here, middle clicks
        // on the map are handled by pingAtWorldMapCursor (screen mouse event).
        if (client.currentScreen != null && XaeroCompatBridge.isWorldMapScreen(client.currentScreen)) {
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

    private void openPingWheel(MinecraftClient client) {
        if (client.player == null) {
            return;
        }
        setPingWheelOpen(client, true);
        selectedPingType = PingType.NORMAL;
        LOGGER.info("Ping wheel opened");
    }

    private void updatePingSelection(MinecraftClient client) {
        if (client.player == null) {
            selectedPingType = PingType.NORMAL;
            return;
        }

        double windowScaleY = (double) client.getWindow().getScaledHeight() / Math.max(1, client.getWindow().getHeight());
        double mouseY = client.mouse.getY() * windowScaleY;
        double centerY = client.getWindow().getScaledHeight() / 2.0;
        double deltaY = mouseY - centerY;

        if (deltaY <= -PING_SELECTION_THRESHOLD_PIXELS) {
            selectedPingType = PingType.WARNING;
        } else if (deltaY >= PING_SELECTION_THRESHOLD_PIXELS) {
            selectedPingType = PingType.GO;
        } else {
            selectedPingType = PingType.NORMAL;
        }
    }

    private void setPingWheelOpen(MinecraftClient client, boolean open) {
        isPingWheelOpen = open;
        if (open) {
            client.mouse.unlockCursor();
            return;
        }

        if (client.currentScreen == null) {
            client.mouse.lockCursor();
        }
    }

    private void trySendPingAtCrosshair(MinecraftClient client, PingType pingType) {
        if (client.player == null || client.world == null) {
            LOGGER.warn("Ping aborted: player={} world={}", client.player, client.world);
            return;
        }

        if (!partyState.inParty()) {
            client.player.sendMessage(Text.literal("Open the party menu with P and join a party first."), true);
            LOGGER.warn("Ping aborted: not in party");
            return;
        }

        Vec3d pos = savedPingTarget;
        if (pos == null) {
            pos = resolveTargetPos(client);
        }
        savedPingTarget = null;

        if (pos == null) {
            client.player.sendMessage(Text.literal("No block targeted."), true);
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
    private void pingAtWorldMapCursor(MinecraftClient client, Screen screen) {
        Vec3d worldPos = XaeroCompatBridge.getWorldMapMouseBlockPos(screen);
        if (worldPos == null) {
            return;
        }
        sendPingAtPosition(client, worldPos, PingType.NORMAL);
        // Force worldmap to refresh by re-initializing the screen next tick
        client.execute(() -> {
            if (client.currentScreen == screen) {
                screen.resize(
                    client,
                    client.getWindow().getScaledWidth(),
                    client.getWindow().getScaledHeight()
                );
            }
        });
    }

    public void sendPingAtPosition(MinecraftClient client, Vec3d pos, PingType pingType) {
        if (client.player == null || client.world == null) return;

        if (!partyState.inParty()) {
            client.player.sendMessage(Text.literal("Open the party menu with P and join a party first."), true);
            return;
        }

        String serverId = partyState.serverId();
        String dimension = PingRenderUtil.currentDimensionKey(client);
        String playerName = client.getSession().getUsername();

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

    private static Vec3d resolveTargetPos(MinecraftClient client) {
        // Primary: use Minecraft's own crosshair target (most reliable)
        try {
            HitResult crosshair = client.crosshairTarget;
            if (crosshair instanceof BlockHitResult blockHit && crosshair.getType() == HitResult.Type.BLOCK) {
                return blockHit.getPos();
            }
        } catch (Throwable ignored) {
        }

        // Fallback: manual raycast from player
        try {
            if (client.player != null) {
                HitResult target = client.player.raycast(MAX_PING_DISTANCE, 1.0F, false);
                if (target instanceof BlockHitResult blockHit && target.getType() == HitResult.Type.BLOCK) {
                    return blockHit.getPos();
                }
            }
        } catch (Throwable ignored) {
        }

        return null;
    }

    public void playPingSound(MinecraftClient client, Vec3d pingPos) {
        float baseVolume = config.pingSoundVolume;
        if (baseVolume <= 0.0f || client.player == null || client.world == null) return;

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
        // Keep directional audio, but use a loudness floor so rear sounds are less extreme.
        float softenedVolume = baseVolume * (0.35f + 0.65f * attenuation);
        if (softenedVolume <= 0.001f) return;
        client.getSoundManager().play(new PositionedSoundInstance(
            PING_SOUND_EVENT, SoundCategory.PLAYERS,
            softenedVolume, 1.0f, client.world.random,
            pingPos.x, pingPos.y, pingPos.z
        ));
    }
    private void ensureRelayClientMatchesConfig(MinecraftClient client) {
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
        MinecraftClient client = MinecraftClient.getInstance();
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

    private static KeyBinding createKeyBinding(String translationKey, InputUtil.Type inputType, int code) {
        return createKeyBindingCompat(translationKey, inputType, code);
    }

    private static KeyBinding createKeyBindingCompat(String translationKey, InputUtil.Type inputType, int code) {
        try {
            Class<?> identifierClass = Class.forName("net.minecraft.util.Identifier");
            Method identifierOf = identifierClass.getMethod("of", String.class, String.class);
            Object categoryIdentifier = identifierOf.invoke(null, "simplemultiplayerping", "general");

            Class<?> keyBindingCategoryClass = Class.forName("net.minecraft.client.option.KeyBinding$Category");
            Method categoryCreate = keyBindingCategoryClass.getMethod("create", identifierClass);
            Object category = categoryCreate.invoke(null, categoryIdentifier);

            Constructor<?> modernConstructor = KeyBinding.class.getConstructor(
                    String.class,
                    InputUtil.Type.class,
                    int.class,
                    keyBindingCategoryClass
            );
            return (KeyBinding) modernConstructor.newInstance(translationKey, inputType, code, category);
        } catch (ReflectiveOperationException ignored) {
        }

        try {
            Constructor<KeyBinding> legacyConstructor = KeyBinding.class.getConstructor(
                    String.class,
                    InputUtil.Type.class,
                    int.class,
                    String.class
            );
            return legacyConstructor.newInstance(translationKey, inputType, code, KEY_CATEGORY_TRANSLATION);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Unable to create compatible key binding", ex);
        }
    }

    private static boolean isKeyPhysicallyPressed(KeyBinding keyBinding) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return false;
        }
        long handle = client.getWindow().getHandle();
        InputUtil.Key bound = resolveBoundKey(keyBinding);
        if (bound == null) {
            return false;
        }
        if (bound.getCategory() == InputUtil.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(handle, bound.getCode()) == GLFW.GLFW_PRESS;
        }
        return GLFW.glfwGetKey(handle, bound.getCode()) == GLFW.GLFW_PRESS;
    }

    private static InputUtil.Key resolveBoundKey(KeyBinding keyBinding) {
        try {
            return KeyBindingHelper.getBoundKeyOf(keyBinding);
        } catch (Throwable ignored) {
        }

        try {
            Method getBoundKey = KeyBinding.class.getMethod("getBoundKey");
            Object key = getBoundKey.invoke(keyBinding);
            if (key instanceof InputUtil.Key inputKey) {
                return inputKey;
            }
        } catch (ReflectiveOperationException ignored) {
        }

        return null;
    }

}
