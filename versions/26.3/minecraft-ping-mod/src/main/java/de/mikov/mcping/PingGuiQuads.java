package de.mikov.mcping;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;

/**
 * Submits the projected ping quads to the HUD as one GUI element
 * (vanilla GUI pipeline: position + colour, translucent, no depth).
 * Same element type vanilla {@code fill()} uses (ColoredRectangleRenderState),
 * just with many quads instead of one.
 */
final class PingGuiQuads implements GuiElementRenderState {
    private static final Matrix3x2f IDENTITY = new Matrix3x2f();

    private final PingQuadBuffer quads;
    private final ScreenRectangle bounds;

    private PingGuiQuads(PingQuadBuffer quads, ScreenRectangle bounds) {
        this.quads = quads;
        this.bounds = bounds;
    }

    static void submit(GuiGraphicsExtractor extractor, PingQuadBuffer quads) {
        if (quads.isEmpty()) return;
        int w = extractor.guiWidth();
        int h = extractor.guiHeight();
        int x0 = Math.max(0, (int) Math.floor(quads.minX()));
        int y0 = Math.max(0, (int) Math.floor(quads.minY()));
        int x1 = Math.min(w, (int) Math.ceil(quads.maxX()));
        int y1 = Math.min(h, (int) Math.ceil(quads.maxY()));
        if (x1 <= x0 || y1 <= y0) return; // entirely off-screen
        extractor.guiRenderState.addGuiElement(
                new PingGuiQuads(quads, new ScreenRectangle(x0, y0, x1 - x0, y1 - y0)));
    }

    @Override
    public void buildVertices(VertexConsumer vertices) {
        for (int i = 0; i < quads.vertexCount(); i++) {
            vertices.addVertexWith2DPose(IDENTITY, quads.x(i), quads.y(i)).setColor(quads.color(i));
        }
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    public ScreenRectangle scissorArea() {
        return null;
    }

    @Override
    public ScreenRectangle bounds() {
        return bounds;
    }
}
