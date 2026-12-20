package de.mikov.mcping;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * Holds the world projection matrix of the current frame so pings can be
 * projected onto the HUD.
 * <p>
 * Pings used to be drawn as world-space geometry during level rendering.
 * Shader packs (Iris) replace that whole phase with their own programs and
 * buffers, so custom world geometry ends up invisible, mis-coloured or
 * blurred depending on the pack. Drawing the pings in the HUD instead keeps
 * them out of the shader pipeline entirely. The matrix captured here is the
 * same one vanilla uses for the frame (including view bobbing and nausea
 * distortion), so the markers stay locked to their world position.
 */
public final class PingScreenProjection {
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static boolean capturedThisFrame;

    private PingScreenProjection() {
    }

    /** Called once per frame (before the HUD is extracted) with this frame's projection matrix. */
    public static void capture(Matrix4fc projection) {
        PROJECTION.set(projection);
        capturedThisFrame = true;
    }

    /**
     * Returns the projection captured for the current frame, or {@code null}
     * if no level was rendered since the last call (e.g. title screen).
     */
    public static Matrix4f consume() {
        if (!capturedThisFrame) return null;
        capturedThisFrame = false;
        return PROJECTION;
    }
}
