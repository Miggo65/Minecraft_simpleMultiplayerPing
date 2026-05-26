package de.mikov.mcping;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;

/**
 * Builds a dedicated world-space quad layer that never participates in depth testing.
 */
public final class PingRenderLayerAccess {
    private PingRenderLayerAccess() {}

    private static final RenderPipeline NO_DEPTH_QUADS_PIPELINE = RenderPipeline
        .builder(RenderPipelines.POSITION_COLOR_SNIPPET)
        .withLocation("mcping/ping_no_depth_quads")
        .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
        .withCull(false)
        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
        .withDepthWrite(false)
        .build();

    public static final RenderLayer NO_DEPTH_QUADS = RenderLayer.of(
        "ping_no_depth",
        RenderSetup.builder(NO_DEPTH_QUADS_PIPELINE)
            .translucent()
            .build()
    );
}



