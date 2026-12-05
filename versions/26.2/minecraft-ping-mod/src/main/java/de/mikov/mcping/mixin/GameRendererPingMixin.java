package de.mikov.mcping.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import de.mikov.mcping.PingScreenProjection;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures the frame's world projection matrix so the HUD can project ping
 * markers onto the screen. Nothing is drawn here: rendering custom geometry
 * during level rendering is what broke with shader packs.
 * <p>
 * In 26.x the frame is split into an extract phase (camera, level and HUD
 * render state, including our HUD element) and a later render phase, where
 * {@code GameRenderer.renderLevel} builds the projection. Capturing it there
 * would only reach the HUD one frame late (visible wobble with view bobbing),
 * so the same matrix is built here, right before the HUD is extracted, from
 * the same already-extracted state: camera projection * hurt tilt * view
 * bobbing * nausea/portal distortion, mirroring {@code renderLevel} 1:1.
 */
@Mixin(GameRenderer.class)
public class GameRendererPingMixin {

    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private GameRenderState gameRenderState;
    @Shadow private float spinningEffectTime;
    @Shadow private float spinningEffectSpeed;

    @Shadow
    private void bobHurt(CameraRenderState cameraState, PoseStack poseStack) {
        throw new AssertionError();
    }

    @Shadow
    private void bobView(CameraRenderState cameraState, PoseStack poseStack) {
        throw new AssertionError();
    }

    @Inject(
            method = "extract(Lnet/minecraft/client/DeltaTracker;Z)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V")
    )
    private void mcping$captureProjection(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        // Same condition vanilla uses to extract (and later render) the level.
        if (!renderLevel || !this.minecraft.isGameLoadFinished() || this.minecraft.level == null) return;
        LocalPlayer player = this.minecraft.player;
        if (player == null) return;

        CameraRenderState cameraState = this.gameRenderState.levelRenderState.cameraRenderState;
        OptionsRenderState options = this.gameRenderState.optionsRenderState;
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);

        Matrix4f projection = new Matrix4f(cameraState.projectionMatrix);
        PoseStack bobStack = new PoseStack();
        bobHurt(cameraState, bobStack);
        if (options.bobView) {
            bobView(cameraState, bobStack);
        }
        projection.mul(bobStack.last().pose());

        float screenEffectScale = options.screenEffectScale;
        float portalIntensity = Mth.lerp(partialTick, player.oPortalEffectIntensity, player.portalEffectIntensity);
        float nauseaIntensity = player.getEffectBlendFactor(MobEffects.NAUSEA, partialTick);
        float strength = Math.max(portalIntensity, nauseaIntensity) * (screenEffectScale * screenEffectScale);
        if (strength > 0.0f) {
            float skew = 5.0f / (strength * strength + 5.0f) - strength * 0.04f;
            skew *= skew;
            Vector3f axis = new Vector3f(0.0f, Mth.SQRT_OF_TWO / 2.0f, Mth.SQRT_OF_TWO / 2.0f);
            float angle = (this.spinningEffectTime + partialTick * this.spinningEffectSpeed) * 0.017453292f;
            projection.rotate(angle, axis);
            projection.scale(1.0f / skew, 1.0f, 1.0f);
            projection.rotate(-angle, axis);
        }

        PingScreenProjection.capture(projection);
    }
}
