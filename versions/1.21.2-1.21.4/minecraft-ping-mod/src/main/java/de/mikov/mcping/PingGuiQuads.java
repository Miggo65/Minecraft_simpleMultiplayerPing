package de.mikov.mcping;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

/**
 * Submits the projected ping quads to the HUD through the vanilla GUI render
 * layer (position + colour, translucent), the same way {@code DrawContext.fill}
 * does, and flushes them right away.
 */
final class PingGuiQuads {
    private PingGuiQuads() {
    }

    static void submit(DrawContext context, PingQuadBuffer quads) {
        if (quads.isEmpty()) return;
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        if (quads.maxX() <= 0 || quads.maxY() <= 0 || quads.minX() >= w || quads.minY() >= h) {
            return; // entirely off-screen
        }

        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        context.draw(vertexConsumers -> {
            VertexConsumer vertices = vertexConsumers.getBuffer(RenderLayer.getGui());
            for (int i = 0; i < quads.vertexCount(); i++) {
                vertices.vertex(matrix, quads.x(i), quads.y(i), 0.0f).color(quads.color(i));
            }
        });
    }
}
