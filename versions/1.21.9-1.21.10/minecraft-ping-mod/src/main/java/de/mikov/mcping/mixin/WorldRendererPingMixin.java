package de.mikov.mcping.mixin;

import de.mikov.mcping.PingScreenProjection;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures the frame's world projection matrix so the HUD can project ping
 * markers onto the screen. Nothing is drawn here: rendering custom geometry
 * during level rendering is what broke with shader packs.
 * <p>
 * {@code projectionMatrix} is the matrix GameRenderer builds from the FOV,
 * hurt tilt, view bobbing and nausea distortion; {@code positionMatrix} is
 * only the camera rotation, which PingRenderUtil applies itself.
 */
@Mixin(WorldRenderer.class)
public class WorldRendererPingMixin {

    @Inject(method = "render", at = @At("HEAD"))
    private void mcping$captureProjection(
            net.minecraft.client.util.ObjectAllocator objectAllocator,
            net.minecraft.client.render.RenderTickCounter renderTickCounter,
            boolean renderBlockOutline,
            Camera camera,
            org.joml.Matrix4f positionMatrix,
            org.joml.Matrix4f projectionMatrix,
            org.joml.Matrix4f matrix4f3,
            com.mojang.blaze3d.buffers.GpuBufferSlice gpuBufferSlice,
            org.joml.Vector4f vector4f,
            boolean bl,
            CallbackInfo ci
    ) {
        PingScreenProjection.capture(projectionMatrix);
    }
}
