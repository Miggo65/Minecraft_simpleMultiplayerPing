package de.mikov.mcping;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

/**
 * Collects ping quads in view space, projects every vertex with the frame's
 * projection matrix and stores the result in GUI (scaled screen) coordinates.
 * Quads keep their emit order, so the painter's-algorithm layering of the
 * icons stays the same as in the old world-space renderer.
 */
public final class PingQuadBuffer {
    /** Vertices closer than this (clip w) are treated as behind the camera. */
    private static final float MIN_CLIP_W = 0.05f;

    private final Matrix4fc projection;
    private final float guiWidth;
    private final float guiHeight;

    private float[] xs = new float[1024];
    private float[] ys = new float[1024];
    private int[] colors = new int[1024];
    private int vertexCount;

    private final float[] qx = new float[4];
    private final float[] qy = new float[4];
    private final int[] qc = new int[4];
    private int pending;
    private boolean pendingClipped;

    private final Vector4f tmp = new Vector4f();

    private float minX = Float.POSITIVE_INFINITY;
    private float minY = Float.POSITIVE_INFINITY;
    private float maxX = Float.NEGATIVE_INFINITY;
    private float maxY = Float.NEGATIVE_INFINITY;

    public PingQuadBuffer(Matrix4fc projection, float guiWidth, float guiHeight) {
        this.projection = projection;
        this.guiWidth = guiWidth;
        this.guiHeight = guiHeight;
    }

    /** Add one vertex given in local billboard coords; every 4 vertices form a quad. */
    public void vertex(Matrix4f m, float x, float y, float z, int argb) {
        tmp.set(x, y, z, 1.0f).mul(m).mul(projection);
        if (tmp.w < MIN_CLIP_W) {
            pendingClipped = true;
        } else {
            qx[pending] = (tmp.x / tmp.w * 0.5f + 0.5f) * guiWidth;
            qy[pending] = (0.5f - tmp.y / tmp.w * 0.5f) * guiHeight;
        }
        qc[pending] = argb;
        pending++;
        if (pending == 4) {
            if (!pendingClipped) addQuad();
            pending = 0;
            pendingClipped = false;
        }
    }

    private void addQuad() {
        // Shoelace sum in y-down screen space; vanilla GUI quads are negative.
        float area = 0;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            area += qx[i] * qy[j] - qx[j] * qy[i];
        }
        ensureCapacity(vertexCount + 4);
        for (int k = 0; k < 4; k++) {
            int i = area <= 0 ? k : 3 - k;
            xs[vertexCount] = qx[i];
            ys[vertexCount] = qy[i];
            colors[vertexCount] = qc[i];
            vertexCount++;
            minX = Math.min(minX, qx[i]);
            minY = Math.min(minY, qy[i]);
            maxX = Math.max(maxX, qx[i]);
            maxY = Math.max(maxY, qy[i]);
        }
    }

    private void ensureCapacity(int needed) {
        if (needed <= xs.length) return;
        int size = Math.max(needed, xs.length * 2);
        xs = java.util.Arrays.copyOf(xs, size);
        ys = java.util.Arrays.copyOf(ys, size);
        colors = java.util.Arrays.copyOf(colors, size);
    }

    public boolean isEmpty() {
        return vertexCount == 0;
    }

    public int vertexCount() {
        return vertexCount;
    }

    public float x(int i) {
        return xs[i];
    }

    public float y(int i) {
        return ys[i];
    }

    public int color(int i) {
        return colors[i];
    }

    public float minX() {
        return minX;
    }

    public float minY() {
        return minY;
    }

    public float maxX() {
        return maxX;
    }

    public float maxY() {
        return maxY;
    }
}
