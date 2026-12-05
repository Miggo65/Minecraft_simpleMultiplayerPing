package de.mikov.mcping;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.TextureSetup;
import org.joml.Matrix3x2f;

/**
 * Submits the projected ping quads to the HUD as one GUI element
 * (vanilla GUI pipeline: position + colour, translucent, no depth).
 */
final class PingGuiQuads implements SimpleGuiElementRenderState {
    private static final Matrix3x2f IDENTITY = new Matrix3x2f();

    private final PingQuadBuffer quads;
    private final ScreenRect bounds;

    private PingGuiQuads(PingQuadBuffer quads, ScreenRect bounds) {
        this.quads = quads;
        this.bounds = bounds;
    }

    static void submit(DrawContext context, PingQuadBuffer quads) {
        if (quads.isEmpty()) return;
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        int x0 = Math.max(0, (int) Math.floor(quads.minX()));
        int y0 = Math.max(0, (int) Math.floor(quads.minY()));
        int x1 = Math.min(w, (int) Math.ceil(quads.maxX()));
        int y1 = Math.min(h, (int) Math.ceil(quads.maxY()));
        if (x1 <= x0 || y1 <= y0) return; // entirely off-screen
        context.state.addSimpleElement(new PingGuiQuads(quads, new ScreenRect(x0, y0, x1 - x0, y1 - y0)));
    }

    @Override
    public void setupVertices(VertexConsumer vertices, float depth) {
        // 1.21.6-1.21.8: the GUI renderer passes the element's layer depth.
        for (int i = 0; i < quads.vertexCount(); i++) {
            vertices.vertex(IDENTITY, quads.x(i), quads.y(i), depth).color(quads.color(i));
        }
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.empty();
    }

    @Override
    public ScreenRect scissorArea() {
        return null;
    }

    @Override
    public ScreenRect bounds() {
        return bounds;
    }
}
