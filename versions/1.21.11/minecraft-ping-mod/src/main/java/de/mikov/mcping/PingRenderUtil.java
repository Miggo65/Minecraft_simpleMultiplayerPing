package de.mikov.mcping;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.texture.NativeImage;

/**
 * Renders ping markers as world-space billboards (like entity name tags).
 * <p>
 * The icons are drawn directly in 3D world space using the GPU's matrix pipeline,
 * so camera transforms (FOV, bob, rotation) are handled natively with no jitter.
 */
public class PingRenderUtil {

    private static final int RGB_RED    = 0xFF3333;
    private static final int RGB_GREEN  = 0x5BC236;
    private static final int RGB_BLUE   = 0x4AA3FF;

    // Custom icon texture state
    private static int[][] customIconPixels = null;
    private static int customIconW = 0;
    private static int customIconH = 0;
    private static String loadedCustomIconPath = null;

    private static final int[] PRIMARY_PLAYER_COLORS = {
        RGB_RED, RGB_GREEN, RGB_BLUE
    };

    private static final int[] EXTRA_PLAYER_COLORS = {
        0xFFD400, 0xFF8A65, 0xBA68C8, 0xF06292,
        0x26C6DA, 0xAED581, 0xFFB74D, 0xE57373
    };

    private static final Map<String, Integer> ASSIGNED_PLAYER_COLORS = new LinkedHashMap<>();

    // ── Pixel-art bitmap font ───────────────────────────────────────────────
    // Each entry: {width, row0, row1, row2, row3, row4}.
    // Rows are bitmasks; bit (width-1-col) = pixel at column col.
    // Glyphs are 3px wide (digits/letters) or 5px wide (M, N, W, m).
    private static final int[][] GLYPH = new int[128][];
    static {
        GLYPH['0'] = new int[]{3, 7,5,5,5,7};
        GLYPH['1'] = new int[]{3, 2,6,2,2,7};
        GLYPH['2'] = new int[]{3, 7,1,7,4,7};
        GLYPH['3'] = new int[]{3, 7,1,7,1,7};
        GLYPH['4'] = new int[]{3, 5,5,7,1,1};
        GLYPH['5'] = new int[]{3, 7,4,7,1,7};
        GLYPH['6'] = new int[]{3, 7,4,7,5,7};
        GLYPH['7'] = new int[]{3, 7,1,1,1,1};
        GLYPH['8'] = new int[]{3, 7,5,7,5,7};
        GLYPH['9'] = new int[]{3, 7,5,7,1,7};
        GLYPH['A'] = new int[]{3, 2,5,7,5,5};
        GLYPH['B'] = new int[]{3, 6,5,6,5,6};
        GLYPH['C'] = new int[]{3, 7,4,4,4,7};
        GLYPH['D'] = new int[]{3, 6,5,5,5,6};
        GLYPH['E'] = new int[]{3, 7,4,7,4,7};
        GLYPH['F'] = new int[]{3, 7,4,7,4,4};
        GLYPH['G'] = new int[]{3, 7,4,5,5,7};
        GLYPH['H'] = new int[]{3, 5,5,7,5,5};
        GLYPH['I'] = new int[]{3, 7,2,2,2,7};
        GLYPH['J'] = new int[]{3, 1,1,1,5,2};
        GLYPH['K'] = new int[]{3, 5,6,4,6,5};
        GLYPH['L'] = new int[]{3, 4,4,4,4,7};
        GLYPH['M'] = new int[]{5, 17,27,21,17,17};
        GLYPH['N'] = new int[]{5, 17,25,21,19,17};
        GLYPH['O'] = new int[]{3, 7,5,5,5,7};
        GLYPH['P'] = new int[]{3, 7,5,7,4,4};
        GLYPH['Q'] = new int[]{3, 7,5,5,7,1};
        GLYPH['R'] = new int[]{3, 7,5,7,6,5};
        GLYPH['S'] = new int[]{3, 7,4,7,1,7};
        GLYPH['T'] = new int[]{3, 7,2,2,2,2};
        GLYPH['U'] = new int[]{3, 5,5,5,5,7};
        GLYPH['V'] = new int[]{3, 5,5,5,5,2};
        GLYPH['W'] = new int[]{5, 17,17,21,27,10};
        GLYPH['X'] = new int[]{3, 5,5,2,5,5};
        GLYPH['Y'] = new int[]{3, 5,5,7,2,2};
        GLYPH['Z'] = new int[]{3, 7,1,2,4,7};
        GLYPH['m'] = new int[]{5, 0,27,21,21,17};
        GLYPH['.'] = new int[]{1, 0,0,0,0,1};
        GLYPH['-'] = new int[]{3, 0,0,7,0,0};
        GLYPH['_'] = new int[]{3, 0,0,0,0,7};
        GLYPH[' '] = new int[]{2, 0,0,0,0,0};
    }

    private PingRenderUtil() {
    }

    public static void resetAssignedPlayerColors() {
        ASSIGNED_PLAYER_COLORS.clear();
    }

    // ── World-space billboard rendering ─────────────────────────────────────

    /**
     * Render all active pings as world-space billboards.
     * Called from {@code WorldRenderEvents.END}.
     *
     * <p>We build our own MatrixStack (with the view rotation) and set
     * {@code RenderSystem.getModelViewMatrix()} to identity so that vertex
     * positions baked via the MatrixStack are the only transform the shader
     * sees.  This avoids the double-transform issue that occurs when the
     * shader's ModelViewMat is non-identity during world rendering.</p>
     */
    public static void renderWorldPings(Camera camera,
                                         MinecraftClient client,
                                         List<PingRecord> pings, PingConfig config) {
        PlayerEntity player = client.player;
        if (player == null || pings.isEmpty()) return;

        long nowMs = System.currentTimeMillis();
        Vec3d cameraPos = camera.getCameraPos();
        String ownPlayerName = client.getSession() != null
                ? client.getSession().getUsername() : "";
        float pingScale = config.pingScale();
        PingIcon selectedIcon = config.pingIcon();
        double maxVisibleDistance = config.visiblePingDistanceLimit();

        // Ensure custom icon texture is loaded if needed
        if (selectedIcon == PingIcon.CUSTOM) {
            loadCustomIcon(config.customIconPath);
        }

        // Camera forward direction in world space for behind-camera culling.
        // camera.getRotation() maps camera-local → world, and camera looks
        // along -Z in its local space.
        Vector3f camForward = new Vector3f(0, 0, -1);
        camForward.rotate(camera.getRotation());

        // Build a fresh MatrixStack with the view rotation as base.
        // conjugate(camRot) = world → camera-space (view matrix).
        MatrixStack matrices = new MatrixStack();
        matrices.multiply(new Quaternionf(camera.getRotation()).conjugate());

        // Save and set GL state for ping rendering.
        boolean depthWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean depthMaskWas = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        // Disable depth test so pings render through blocks/walls.
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);

        for (PingRecord ping : pings) {
            double dx = ping.position().x - cameraPos.x;
            double dy = ping.position().y - cameraPos.y;
            double dz = ping.position().z - cameraPos.z;

            // Cull pings behind the camera (dot with forward vector)
            double dot = dx * camForward.x + dy * camForward.y + dz * camForward.z;
            if (dot <= 0) continue;

            // Distance from player for the label
            double distance = Math.sqrt(
                sq(player.getX() - ping.position().x)
              + sq(player.getY() - ping.position().y)
              + sq(player.getZ() - ping.position().z));
            if (maxVisibleDistance > 0.0 && distance > maxVisibleDistance) {
                continue;
            }

            matrices.push();

            // 1) Translate to ping world position
            matrices.translate(dx, dy, dz);

            // 2) Billboard: rotate local axes to face the camera
            matrices.multiply(camera.getRotation());

            // 3) Scale: compensate perspective so the icon stays readable.
            //    Y is negated so that +Y in local coords = down on screen,
            //    matching our pixel-coord convention.
            float distFactor = (float) Math.max(1.0, 0.6 + distance * 0.06);
            float worldScale = Math.min(0.025f * distFactor * pingScale, 0.35f * pingScale);

            // Calculate fade factor (1.0 = fully visible, 0.0 = gone)
            float fadeFactor = 1.0f;
            if (nowMs >= ping.expiresAtMs()) {
                float fadeProgress = (float)(nowMs - ping.expiresAtMs()) / PingManager.FADE_DURATION_MS;
                fadeFactor = Math.max(0.0f, 1.0f - fadeProgress);
            }
            if (fadeFactor <= 0.0f) continue;

            // Apply fade by shrinking the billboard
            worldScale *= fadeFactor;
            matrices.scale(worldScale, -worldScale, worldScale);

            Matrix4f posMatrix = matrices.peek().getPositionMatrix();
            int senderColor = resolvePingColorArgb(ping.sender(), ownPlayerName, config, ping.type());

            // Icon (all Tessellator-based, no TextRenderer)
            if (ping.type() == PingType.WARNING) {
                drawWarningBillboard(posMatrix, senderColor);
            } else if (ping.type() == PingType.GO) {
                drawGoBillboard(posMatrix, senderColor);
            } else {
                drawNormalPingIcon(posMatrix, senderColor, selectedIcon);
            }

            // Distance label (pixel-art bitmap font)
            String distText = String.format(Locale.ROOT, "%.0fm", distance);
            drawBitmapString(posMatrix, distText, 6, 0xFFFFFFFF, 0xFF3F3F3F);

            // Sender name
            if (config.showSenderName) {
                drawBitmapString(posMatrix, ping.sender().toUpperCase(Locale.ROOT),
                    14, 0xFFBFBFBF, 0xFF2F2F2F);
            }

            matrices.pop();
        }

        // Restore previous GL state.
        GL11.glDepthMask(depthMaskWas);
        if (depthWasEnabled) GL11.glEnable(GL11.GL_DEPTH_TEST); else GL11.glDisable(GL11.GL_DEPTH_TEST);
    }

    // ── Billboard icon drawing ──────────────────────────────────────────────

    private static void drawNormalBillboard(Matrix4f m, int senderColor) {
        int cY = -4;
        int r = (senderColor >> 16) & 0xFF;
        int g = (senderColor >>  8) & 0xFF;
        int b =  senderColor        & 0xFF;

        int dimColor = ((int)(r * 0.6) << 16) | ((int)(g * 0.6) << 8)
                     | (int)(b * 0.6) | 0xFF000000;
        int olR = Math.min(255, (int)(r * 1.3));
        int olG = Math.min(255, (int)(g * 1.3));
        int olB = Math.min(255, (int)(b * 1.3));
        int outline = (olR << 16) | (olG << 8) | olB | 0xFF000000;
        int sc    = senderColor | 0xFF000000;
        int black = 0xFF000000;

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS,
                                        VertexFormats.POSITION_COLOR);

        // Outer outline
        bFill(m, buf, -1, cY - 3,  2, cY - 2, outline);
        bFill(m, buf, -1, cY + 3,  2, cY + 4, outline);
        bFill(m, buf, -3, cY - 1, -2, cY + 2, outline);
        bFill(m, buf,  3, cY - 1,  4, cY + 2, outline);
        bFill(m, buf, -2, cY - 3, -1, cY - 2, outline);
        bFill(m, buf,  2, cY - 3,  3, cY - 2, outline);
        bFill(m, buf, -3, cY - 2, -2, cY - 1, outline);
        bFill(m, buf,  3, cY - 2,  4, cY - 1, outline);
        bFill(m, buf, -3, cY + 2, -2, cY + 3, outline);
        bFill(m, buf,  3, cY + 2,  4, cY + 3, outline);
        bFill(m, buf, -2, cY + 3, -1, cY + 4, outline);
        bFill(m, buf,  2, cY + 3,  3, cY + 4, outline);

        // Main ring (sender colour)
        bFill(m, buf, -1, cY - 2,  2, cY - 1, sc);
        bFill(m, buf, -1, cY + 2,  2, cY + 3, sc);
        bFill(m, buf, -2, cY - 1, -1, cY + 2, sc);
        bFill(m, buf,  2, cY - 1,  3, cY + 2, sc);
        bFill(m, buf, -2, cY - 2, -1, cY - 1, sc);
        bFill(m, buf,  2, cY - 2,  3, cY - 1, sc);
        bFill(m, buf, -2, cY + 2, -1, cY + 3, sc);
        bFill(m, buf,  2, cY + 2,  3, cY + 3, sc);

        // Inner field
        bFill(m, buf, -1, cY - 1,  2, cY + 2, dimColor);

        // Centre dot
        bFill(m, buf,  0, cY,  1, cY + 1, black);

        drawPingQuads(buf);
    }

    private static void drawWarningBillboard(Matrix4f m, int senderColor) {
        int sc    = senderColor | 0xFF000000;
        int black = 0xFF101010;

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS,
                                        VertexFormats.POSITION_COLOR);

        bFill(m, buf,  0, -9,  1, -8, sc);
        bFill(m, buf, -1, -8,  2, -7, sc);
        bFill(m, buf, -1, -7,  2, -6, sc);
        bFill(m, buf, -2, -6,  3, -5, sc);
        bFill(m, buf, -2, -5,  3, -4, sc);
        bFill(m, buf, -3, -4,  4, -3, sc);
        bFill(m, buf, -3, -3,  4, -2, sc);
        bFill(m, buf, -4, -2,  5, -1, sc);

        bFill(m, buf,  0, -7,  1, -4, black);
        bFill(m, buf,  0, -3,  1, -2, black);

        drawPingQuads(buf);
    }

    private static void drawGoBillboard(Matrix4f m, int senderColor) {
        int sc = senderColor | 0xFF000000;

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS,
                                        VertexFormats.POSITION_COLOR);

        // Mast (Gleiche Farbe wie Flagge, Mast x=0)
        bFill(m, buf, 0, -9, 1, -1, sc);

        // Flag body:
        // Mast (M) ist bei x=0
        // y=-9: MXX..XX (x=1..2, x=5..6)
        // y=-8: MXXXXXX (x=1..6)
        // y=-7: MXXXXXX (x=1..6)
        // y=-6: MXXXXXX (x=1..6)
        // y=-5: MXXXXXX (x=1..6)
        // y=-4: M..XX.. (x=3..4)
        // y=-3: M...... (Kein Flaggenstoff)
        // y=-2: M...... (Kein Flaggenstoff)
        
        bFill(m, buf, 1, -9, 3, -8, sc); // row 1, part 1
        bFill(m, buf, 5, -9, 7, -8, sc); // row 1, part 2
        
        bFill(m, buf, 1, -8, 7, -7, sc); // row 2
        bFill(m, buf, 1, -7, 7, -6, sc); // row 3
        bFill(m, buf, 1, -6, 7, -5, sc); // row 4
        bFill(m, buf, 1, -5, 7, -4, sc); // row 5
        
        bFill(m, buf, 3, -4, 5, -3, sc); // row 6

        drawPingQuads(buf);
    }

    // ── Diamond icon (smooth rotated square) ────────────────────────────────

    private static void drawDiamondBillboard(Matrix4f m, int senderColor) {
        float cx = 0.5f, cy = -3.5f;
        int sc = senderColor | 0xFF000000;

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS,
                                        VertexFormats.POSITION_COLOR);

        // Soft gradient: edge highlight → main → mid → dark center
        bDiamond(m, buf, cx, cy, 3.8f, shadeColor(senderColor, 1.12f));
        bDiamond(m, buf, cx, cy, 3.2f, sc);
        bDiamond(m, buf, cx, cy, 2.2f, shadeColor(senderColor, 0.78f));
        bDiamond(m, buf, cx, cy, 1.2f, shadeColor(senderColor, 0.50f));
        bDiamond(m, buf, cx, cy, 0.45f, 0xFF000000);

        drawPingQuads(buf);
    }

    // ── Smooth circle icon ──────────────────────────────────────────────────

    private static void drawCircleBillboard(Matrix4f m, int senderColor) {
        float cx = 0.5f, cy = -3.5f;
        float radius = 3.8f;
        float step = 0.15f;

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS,
                                        VertexFormats.POSITION_COLOR);

        // Dark outline ring
        bCircleFill(m, buf, cx, cy, radius, 0.3f, shadeColor(senderColor, 0.5f));

        // Glow: bright center (1.15x) → dim edge (0.45x), ease-in curve
        float inner = radius - 0.5f;
        float brightF = 1.15f;
        float dimF = 0.45f;
        for (float r = inner; r > 0.01f; r -= step) {
            float t = 1.0f - (r / inner); // 0=edge, 1=center
            float curved = 1.0f - (1.0f - t) * (1.0f - t);
            float factor = dimF + (brightF - dimF) * curved;
            bCircleFill(m, buf, cx, cy, r, 0.3f, shadeColor(senderColor, factor));
        }

        drawPingQuads(buf);
    }

    // ── Star icon (4-point star, smooth) ────────────────────────────────────

    private static void drawStarBillboard(Matrix4f m, int senderColor) {
        float cx = 0.5f, cy = -3.5f;
        int sc = senderColor | 0xFF000000;
        int outline = shadeColor(senderColor, 1.3f);
        int dim = shadeColor(senderColor, 0.6f);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS,
                                        VertexFormats.POSITION_COLOR);

        // Background diamond (outline stays bright, corners show fill)
        int cornerColor = shadeColor(senderColor, 0.5f);
        bDiamond(m, buf, cx, cy, 3.8f, outline);
        bDiamond(m, buf, cx, cy, 3.0f, cornerColor);

        // Cross arms — narrower so background diamond corners are visible
        float armLen = 3.8f;
        float armHW = 1.0f;
        // Vertical arm (outline)
        bFill(m, buf, cx - armHW, cy - armLen, cx + armHW, cy + armLen, outline);
        // Horizontal arm (outline)
        bFill(m, buf, cx - armLen, cy - armHW, cx + armLen, cy + armHW, outline);
        // Vertical arm (fill)
        bFill(m, buf, cx - armHW + 0.3f, cy - armLen + 0.3f, cx + armHW - 0.3f, cy + armLen - 0.3f, sc);
        // Horizontal arm (fill)
        bFill(m, buf, cx - armLen + 0.3f, cy - armHW + 0.3f, cx + armLen - 0.3f, cy + armHW - 0.3f, sc);

        // Inner diamond gradient (4-step: outline → main → dim → black)
        bDiamond(m, buf, cx, cy, 2.2f, outline);
        bDiamond(m, buf, cx, cy, 1.8f, sc);
        bDiamond(m, buf, cx, cy, 1.2f, dim);
        bDiamond(m, buf, cx, cy, 0.5f, 0xFF000000);

        drawPingQuads(buf);
    }

    // ── Arrow (down-pointing, smooth) icon ──────────────────────────────────

    private static void drawArrowBillboard(Matrix4f m, int senderColor) {
        float cx = 0.5f, cy = -3.5f;
        int bright = shadeColor(senderColor, 1.2f);
        int sc     = senderColor | 0xFF000000;
        int dim    = shadeColor(senderColor, 0.6f);
        int dark   = shadeColor(senderColor, 0.35f);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS,
                                        VertexFormats.POSITION_COLOR);

        // Arrow geometry: shaft on top, chevron head below
        float shaftTop = cy - 3.5f;
        float shaftBot = cy - 0.5f;
        float tipY     = cy + 3.5f;
        float headHW   = 3.5f;

        // === LAYER 1: Dark outline (entire arrow shape, slightly expanded) ===
        float o = 0.4f; // outline thickness
        // Shaft outline
        bFill(m, buf, cx - 1.5f - o, shaftTop - o, cx + 1.5f + o, shaftBot + o, dark);
        // Head outline — two triangles approximated by trapezoids
        // Left wing
        bQuad(m, buf,
              cx - headHW - o, shaftBot - o,       // top-left
              cx + headHW + o, shaftBot - o,        // top-right
              cx + o,          tipY + o,             // bottom-right (tip)
              cx - o,          tipY + o,             // bottom-left (tip)
              dark);

        // === LAYER 2: Dim fill (main arrow body) ===
        bFill(m, buf, cx - 1.5f, shaftTop, cx + 1.5f, shaftBot, dim);
        bQuad(m, buf,
              cx - headHW, shaftBot,
              cx + headHW, shaftBot,
              cx + 0.1f,   tipY,
              cx - 0.1f,   tipY,
              dim);

        // === LAYER 3: Main color (inner shaft + inner head) ===
        bFill(m, buf, cx - 1.0f, shaftTop + 0.4f, cx + 1.0f, shaftBot, sc);
        bQuad(m, buf,
              cx - headHW + 0.7f, shaftBot + 0.3f,
              cx + headHW - 0.7f, shaftBot + 0.3f,
              cx + 0.1f,          tipY - 0.5f,
              cx - 0.1f,          tipY - 0.5f,
              sc);

        // === LAYER 4: Bright center stripe (vertical accent) ===
        bFill(m, buf, cx - 0.35f, shaftTop + 0.8f, cx + 0.35f, shaftBot, bright);
        // Small bright diamond at center of head
        bDiamond(m, buf, cx, shaftBot + 1.2f, 0.8f, bright);

        drawPingQuads(buf);
    }

    /** Draw an arbitrary quad (4 corners, single color). */
    private static void bQuad(Matrix4f m, BufferBuilder buf,
                               float x1, float y1, float x2, float y2,
                               float x3, float y3, float x4, float y4,
                               int argb) {
        bVertexColor(buf, m, x1, y1, 0, argb);
        bVertexColor(buf, m, x4, y4, 0, argb);
        bVertexColor(buf, m, x3, y3, 0, argb);
        bVertexColor(buf, m, x2, y2, 0, argb);
    }

    // ── Custom texture icon ─────────────────────────────────────────────────

    static void loadCustomIcon(String path) {
        if (path == null || path.isBlank()) {
            clearCustomIcon();
            return;
        }
        if (path.equals(loadedCustomIconPath) && customIconPixels != null) return;

        clearCustomIcon();
        try {
            java.io.InputStream stream = java.nio.file.Files.newInputStream(java.nio.file.Path.of(path));
            NativeImage image = NativeImage.read(stream);
            stream.close();
            int w = image.getWidth();
            int h = image.getHeight();
            // Cap to 32x32 to keep performance reasonable
            int maxDim = 32;
            if (w > maxDim || h > maxDim) {
                float scale = Math.min((float) maxDim / w, (float) maxDim / h);
                w = Math.max(1, Math.round(w * scale));
                h = Math.max(1, Math.round(h * scale));
            }
            customIconPixels = new int[h][w];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int srcX = x * image.getWidth() / w;
                    int srcY = y * image.getHeight() / h;
                    int abgr = image.getColorArgb(srcX, srcY);
                    customIconPixels[y][x] = abgr;
                }
            }
            customIconW = w;
            customIconH = h;
            image.close();
            loadedCustomIconPath = path;
        } catch (Exception e) {
            customIconPixels = null;
            loadedCustomIconPath = null;
        }
    }

    private static void clearCustomIcon() {
        customIconPixels = null;
        customIconW = 0;
        customIconH = 0;
        loadedCustomIconPath = null;
    }

    static boolean hasCustomIcon() {
        return customIconPixels != null;
    }

    private static void drawCustomBillboard(Matrix4f m) {
        if (customIconPixels == null) return;
        int h = customIconH;
        int w = customIconW;
        float halfW = w / 2f;
        float halfH = h / 2f;
        float yOff = -4 - halfH;

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS,
                                        VertexFormats.POSITION_COLOR);

        for (int row = 0; row < h; row++) {
            for (int col = 0; col < w; col++) {
                int argb = customIconPixels[row][col];
                int a = (argb >>> 24) & 0xFF;
                if (a < 10) continue; // skip transparent pixels
                float px = col - halfW;
                float py = yOff + row;
                bFill(m, buf, px, py, px + 1, py + 1, argb);
            }
        }

        drawPingQuads(buf);
    }

    // ── Icon dispatch ───────────────────────────────────────────────────────

    private static void drawNormalPingIcon(Matrix4f m, int senderColor, PingIcon icon) {
        switch (icon) {
            case CIRCLE -> drawCircleBillboard(m, senderColor);
            case DIAMOND -> drawDiamondBillboard(m, senderColor);
            case STAR -> drawStarBillboard(m, senderColor);
            case ARROW -> drawArrowBillboard(m, senderColor);
            case CUSTOM -> {
                if (hasCustomIcon()) drawCustomBillboard(m);
                else drawNormalBillboard(m, senderColor);
            }
            default -> drawNormalBillboard(m, senderColor);
        }
    }

    // ── Pixel-art text rendering ────────────────────────────────────────────

    /**
     * Draw a string as pixel-art quads, horizontally centred around x=0.
     * Uses the static {@code GLYPH} table.  Lowercase a-z is mapped to
     * uppercase; unknown characters are skipped with a small gap.
     *
     * @param m       position matrix (already has billboard + scale baked in)
     * @param text    the text to render
     * @param y       Y offset in local billboard coords (positive = down)
     * @param fg      foreground ARGB colour
     * @param shadow  shadow ARGB colour (drawn at +1,+1 offset)
     */
    private static void drawBitmapString(Matrix4f m, String text, float y,
                                          int fg, int shadow) {
        if (text == null || text.isEmpty()) return;

        float totalW = bitmapStringWidth(text);
        float x = -totalW / 2f;

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS,
                                        VertexFormats.POSITION_COLOR);

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 'a' && c <= 'z') c = (char)(c - 32);
            int[] glyph = (c < 128) ? GLYPH[c] : null;
            if (glyph == null) { x += 4; continue; }
            int w = glyph[0];

            // Shadow pass (+1, +1)
            for (int row = 0; row < 5; row++) {
                int bits = glyph[1 + row];
                for (int col = 0; col < w; col++) {
                    if ((bits & (1 << (w - 1 - col))) != 0) {
                        bFill(m, buf, x + col + 1, y + row + 1,
                                      x + col + 2, y + row + 2, shadow);
                    }
                }
            }
            // Foreground pass
            for (int row = 0; row < 5; row++) {
                int bits = glyph[1 + row];
                for (int col = 0; col < w; col++) {
                    if ((bits & (1 << (w - 1 - col))) != 0) {
                        bFill(m, buf, x + col, y + row,
                                      x + col + 1, y + row + 1, fg);
                    }
                }
            }
            x += w + 1;
        }

        drawPingQuads(buf);
    }

    private static float bitmapStringWidth(String text) {
        float w = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 'a' && c <= 'z') c = (char)(c - 32);
            int[] glyph = (c < 128) ? GLYPH[c] : null;
            if (glyph == null) { w += 4; continue; }
            w += glyph[0] + 1;
        }
        return w > 0 ? w - 1 : 0;
    }

    // ── Tessellator helper ──────────────────────────────────────────────────

    private static void bVertexColor(BufferBuilder buf, Matrix4f m, float x, float y, float z, int argb) {
        Vector4f transformed = new Vector4f(x, y, z, 1.0f).mul(m);
        buf.vertex(transformed.x, transformed.y, transformed.z).color(argb);
    }
    private static void bVertexColor(BufferBuilder buf, Matrix4f m, float x, float y, float z,
                                     int r, int g, int b, int a) {
        Vector4f transformed = new Vector4f(x, y, z, 1.0f).mul(m);
        buf.vertex(transformed.x, transformed.y, transformed.z).color(r, g, b, a);
    }

    /** Add a coloured rectangle (one quad = 4 vertices) to the buffer. */
    private static void bFill(Matrix4f m, BufferBuilder buf,
                               float x1, float y1, float x2, float y2, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>  16) & 0xFF;
        int g = (argb >>   8) & 0xFF;
        int b =  argb         & 0xFF;
        bVertexColor(buf, m, x1, y1, 0, r, g, b, a);
        bVertexColor(buf, m, x1, y2, 0, r, g, b, a);
        bVertexColor(buf, m, x2, y2, 0, r, g, b, a);
        bVertexColor(buf, m, x2, y1, 0, r, g, b, a);
    }

    /**
     * Draw a diamond (rotated square) as a single quad with 4 vertices
     * at the compass points. This produces perfectly smooth edges.
     *
     * @param cx center X
     * @param cy center Y
     * @param halfSize half-diagonal length (distance from center to any tip)
     */
    private static void bDiamond(Matrix4f m, BufferBuilder buf,
                                  float cx, float cy, float halfSize, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>  16) & 0xFF;
        int g = (argb >>   8) & 0xFF;
        int b =  argb         & 0xFF;
        // Vertices at top, left, bottom, right (counter-clockwise for quads)
        bVertexColor(buf, m, cx, cy - halfSize, 0, r, g, b, a);       // top
        bVertexColor(buf, m, cx - halfSize, cy, 0, r, g, b, a);       // left
        bVertexColor(buf, m, cx, cy + halfSize, 0, r, g, b, a);       // bottom
        bVertexColor(buf, m, cx + halfSize, cy, 0, r, g, b, a);       // right
    }

    /**
     * Draw a filled circle using horizontal scanline quads.
     * With step=0.3, a radius-5 circle produces ~34 quads — smooth and fast.
     */
    private static void bCircleFill(Matrix4f m, BufferBuilder buf,
                                     float cx, float cy, float radius,
                                     float step, int argb) {
        float rSq = radius * radius;
        for (float y = -radius; y < radius; y += step) {
            float yNext = Math.min(y + step, radius);
            float halfW1 = (float) Math.sqrt(Math.max(0, rSq - y * y));
            float halfW2 = (float) Math.sqrt(Math.max(0, rSq - yNext * yNext));
            float halfW = Math.max(halfW1, halfW2);
            if (halfW < 0.01f) continue;
            bFill(m, buf, cx - halfW, cy + y, cx + halfW, cy + yNext, argb);
        }
    }

    private static void drawPingQuads(BufferBuilder buf) {
        PingRenderLayerAccess.NO_DEPTH_QUADS.draw(buf.end());
    }

    private static double sq(double v) { return v * v; }

    /** Scale RGB channels of a colour by a factor, keeping alpha at 0xFF. */
    private static int shadeColor(int rgb, float factor) {
        int r = Math.min(255, (int)(((rgb >> 16) & 0xFF) * factor));
        int g = Math.min(255, (int)(((rgb >> 8) & 0xFF) * factor));
        int b = Math.min(255, (int)((rgb & 0xFF) * factor));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Scale the alpha channel of an ARGB color by a factor (0.0 to 1.0). */
    private static int applyAlpha(int argb, float alpha) {
        int a = (argb >>> 24) & 0xFF;
        a = Math.round(a * Math.max(0f, Math.min(1f, alpha)));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    /** Fade a color by scaling its RGB channels towards zero (keeps alpha=0xFF). */
    private static int fadeColor(int argb, float fade) {
        float f = Math.max(0f, Math.min(1f, fade));
        int r = Math.round(((argb >> 16) & 0xFF) * f);
        int g = Math.round(((argb >> 8) & 0xFF) * f);
        int b = Math.round((argb & 0xFF) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ── HUD rendering (ping selection overlay only) ─────────────────────────

    public static void renderPingSelectionOverlay(DrawContext drawContext,
                                                   MinecraftClient client,
                                                   PingType selectedType) {
        int width   = drawContext.getScaledWindowWidth();
        int height  = drawContext.getScaledWindowHeight();
        int centerX = width / 2;
        int centerY = height / 2;
        TextRenderer textRenderer = client.textRenderer;

        int boxH = 14;
        int topY    = centerY - 20;
        int bottomY = centerY + 6;

        boolean warnSel = selectedType == PingType.WARNING;
        boolean goSel   = selectedType == PingType.GO;

        // Warning (top): narrow top → wider bottom (pointing toward crosshair)
        drawTrapezoidBox(drawContext, centerX, topY, boxH, 58, 70, warnSel);
        // Move (bottom): wider top → narrow bottom (pointing toward crosshair)
        drawTrapezoidBox(drawContext, centerX, bottomY, boxH, 70, 58, goSel);

        drawContext.drawCenteredTextWithShadow(textRenderer, "\u25B2 Warning",
            centerX, topY + 3,
            warnSel ? 0xFFFFFFFF : 0xFFB0B0B0);
        drawContext.drawCenteredTextWithShadow(textRenderer, "\u2691 Move",
            centerX, bottomY + 3,
            goSel ? 0xFFFFFFFF : 0xFFB0B0B0);
    }

    private static void drawTrapezoidBox(DrawContext dc, int cx, int y,
                                          int h, int wTop, int wBot, boolean selected) {
        int fill   = selected ? 0xC0000000 : 0x90000000;
        int border = 0xFF94E4D3;

        for (int row = 0; row < h; row++) {
            float t = h <= 1 ? 0f : row / (float)(h - 1);
            int w = Math.round(wTop + (wBot - wTop) * t);
            int half = w / 2;
            int left  = cx - half;
            int right = cx + half + 1;
            dc.fill(left, y + row, right, y + row + 1, fill);
        }

        if (selected) {
            // Top edge
            int halfT = Math.round(wTop / 2f);
            dc.fill(cx - halfT, y, cx + halfT + 1, y + 1, border);
            // Bottom edge
            int halfB = Math.round(wBot / 2f);
            dc.fill(cx - halfB, y + h - 1, cx + halfB + 1, y + h, border);
            // Side edges
            for (int row = 1; row < h - 1; row++) {
                float t = row / (float)(h - 1);
                int w = Math.round(wTop + (wBot - wTop) * t);
                int half = w / 2;
                int left  = cx - half;
                int right = cx + half;
                dc.fill(left, y + row, left + 1, y + row + 1, border);
                dc.fill(right, y + row, right + 1, y + row + 1, border);
            }
        }
    }

    // ── Colour resolution ───────────────────────────────────────────────────

    private static int resolvePingColorArgb(String sender, String ownPlayerName,
                                             PingConfig config, PingType pingType) {
        // Own pings use per-type colors
        if (sender == null || sender.isBlank() || sender.equalsIgnoreCase(ownPlayerName)) {
            return config.colorForType(pingType);
        }

        if (!config.playerColorsEnabled) return config.colorForType(pingType);

        // Mode 1: only normal uses player color, warn/go use type color
        if (config.playerColorMode == 1 && pingType != PingType.NORMAL) {
            return config.colorForType(pingType);
        }

        // Check persistent player color assignment from config
        Integer persistentColor = config.getPlayerColor(sender);
        if (persistentColor != null) return 0xFF000000 | (persistentColor & 0x00FFFFFF);

        // Check session-assigned colors
        String key = sender.trim().toLowerCase(Locale.ROOT);
        Integer assigned = ASSIGNED_PLAYER_COLORS.get(key);
        if (assigned != null) return 0xFF000000 | (assigned & 0x00FFFFFF);

        // Auto-assign a color that's distinct from own color and all assigned colors
        List<Integer> candidates = buildCandidateColors(config, sender);
        if (candidates.isEmpty()) return config.colorForType(pingType);

        int picked = candidates.get(
            Math.floorMod(ASSIGNED_PLAYER_COLORS.size(), candidates.size()));
        ASSIGNED_PLAYER_COLORS.put(key, picked);
        return 0xFF000000 | (picked & 0x00FFFFFF);
    }

    private static List<Integer> buildCandidateColors(PingConfig config, String excludePlayer) {
        // Collect all colors already in use (own + persistent + session-assigned)
        List<Integer> usedColors = new ArrayList<>();
        usedColors.add(config.normalColorRgb & 0x00FFFFFF);
        usedColors.add(config.warningColorRgb & 0x00FFFFFF);
        usedColors.add(config.goColorRgb & 0x00FFFFFF);
        if (config.playerColors != null) {
            String excKey = excludePlayer != null ? excludePlayer.trim().toLowerCase(Locale.ROOT) : "";
            for (Map.Entry<String, Integer> entry : config.playerColors.entrySet()) {
                if (!entry.getKey().equals(excKey)) {
                    usedColors.add(entry.getValue() & 0x00FFFFFF);
                }
            }
        }
        for (int c : ASSIGNED_PLAYER_COLORS.values()) {
            usedColors.add(c & 0x00FFFFFF);
        }

        List<Integer> list = new ArrayList<>();
        for (int c : PRIMARY_PLAYER_COLORS)
            if (!usedColors.contains(c)) list.add(c);
        for (int c : EXTRA_PLAYER_COLORS)
            if (!usedColors.contains(c) && !list.contains(c)) list.add(c);
        // Fallback: if all colors are taken, return all candidates
        if (list.isEmpty()) {
            for (int c : PRIMARY_PLAYER_COLORS) list.add(c);
            for (int c : EXTRA_PLAYER_COLORS)
                if (!list.contains(c)) list.add(c);
        }
        return list;
    }

    // ── Server / dimension helpers ──────────────────────────────────────────

    public static String currentDimensionKey(MinecraftClient client) {
        return client.world == null ? "unknown"
            : client.world.getRegistryKey().getValue().toString();
    }

    public static String currentServerId(MinecraftClient client) {
        if (client.getCurrentServerEntry() != null
                && client.getCurrentServerEntry().address != null) {
            String fromEntry = normalizeServerAddress(
                client.getCurrentServerEntry().address);
            if (!"unknown".equals(fromEntry)) return fromEntry;
        }
        try {
            if (client.getNetworkHandler() != null
                    && client.getNetworkHandler().getConnection() != null) {
                SocketAddress addr =
                    client.getNetworkHandler().getConnection().getAddress();
                if (addr instanceof InetSocketAddress inet) {
                    String host = inet.getHostString();
                    int port = inet.getPort();
                    if (host != null && !host.isBlank()) {
                        host = host.trim().toLowerCase(Locale.ROOT);
                        return (port <= 0 || port == 25565)
                            ? host : host + ":" + port;
                    }
                }
                if (addr != null) {
                    String fb = addr.toString();
                    if (fb != null && !fb.isBlank())
                        return fb.trim().toLowerCase(Locale.ROOT);
                }
            }
        } catch (Throwable ignored) {}
        return client.isInSingleplayer() ? "singleplayer" : "unknown";
    }

    private static String normalizeServerAddress(String input) {
        if (input == null) return "unknown";
        String raw = input.trim().toLowerCase(Locale.ROOT);
        if (raw.isBlank()) return "unknown";
        try {
            URI uri = URI.create("dummy://" + raw);
            String host = uri.getHost();
            int port = uri.getPort();
            if (host == null || host.isBlank()) return raw;
            return (port == -1 || port == 25565) ? host : host + ":" + port;
        } catch (IllegalArgumentException ex) {
            return raw;
        }
    }
}
