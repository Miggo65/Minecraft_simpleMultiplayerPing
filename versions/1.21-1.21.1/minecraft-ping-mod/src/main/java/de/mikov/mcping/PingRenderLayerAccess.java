package de.mikov.mcping;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

/**
 * Helper that extends RenderPhase to access its protected fields,
 * allowing creation of a custom no-depth-test RenderLayer.
 */
public class PingRenderLayerAccess extends RenderPhase {
    private PingRenderLayerAccess() { super("unused", () -> {}, () -> {}); }

    private static final ShaderProgram POS_COLOR_SHADER =
        new ShaderProgram(GameRenderer::getPositionColorProgram);

    public static final RenderLayer NO_DEPTH_QUADS = RenderLayer.of(
        "ping_no_depth",
        VertexFormats.POSITION_COLOR,
        VertexFormat.DrawMode.QUADS,
        1536,
        false,
        false,
        RenderLayer.MultiPhaseParameters.builder()
            .program(POS_COLOR_SHADER)
            .depthTest(ALWAYS_DEPTH_TEST)
            .build(false)
    );
}
