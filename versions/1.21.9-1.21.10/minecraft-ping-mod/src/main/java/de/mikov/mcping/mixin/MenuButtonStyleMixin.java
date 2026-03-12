package de.mikov.mcping.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.mikov.mcping.BaseGlassScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DrawContext.class)
public abstract class MenuButtonStyleMixin {

    @Unique
    private static final Identifier BUTTON_TEXTURE = Identifier.ofVanilla("widget/button");
    @Unique
    private static final Identifier BUTTON_DISABLED_TEXTURE = Identifier.ofVanilla("widget/button_disabled");
    @Unique
    private static final Identifier BUTTON_HIGHLIGHTED_TEXTURE = Identifier.ofVanilla("widget/button_highlighted");

    @Inject(
        method = "drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIII)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mcping$styleMenuButtons(RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, int color, CallbackInfo ci) {
        Screen currentScreen = MinecraftClient.getInstance().currentScreen;
        if (!(currentScreen instanceof BaseGlassScreen)) {
            return;
        }

        boolean isButtonTexture = sprite.getPath().equals(BUTTON_TEXTURE.getPath())
            || sprite.getPath().equals(BUTTON_DISABLED_TEXTURE.getPath())
            || sprite.getPath().equals(BUTTON_HIGHLIGHTED_TEXTURE.getPath());

        if (!isButtonTexture) {
            return;
        }

        boolean highlighted = sprite.getPath().equals(BUTTON_HIGHLIGHTED_TEXTURE.getPath());
        boolean disabled = sprite.getPath().equals(BUTTON_DISABLED_TEXTURE.getPath());

        DrawContext context = (DrawContext) (Object) this;

        int borderColor = disabled ? 0x66A6AFBF : (highlighted ? 0xCCB7D7FF : 0x99A7C6EE);
        int topColor = disabled ? 0x331A2230 : (highlighted ? 0x7A4E79B8 : 0x66415F8F);
        int bottomColor = disabled ? 0x22121822 : (highlighted ? 0xAA1F2C44 : 0x88182133);
        int highlightStripe = disabled ? 0x22FFFFFF : 0x40FFFFFF;

        context.fillGradient(x, y, x + width, y + height, topColor, bottomColor);
        context.fillGradient(x + 1, y + 1, x + width - 1, y + Math.min(y + 5, y + height - 1), highlightStripe, 0x00FFFFFF);
        context.fill(x, y, x + width, y + 1, borderColor);
        context.fill(x, y + height - 1, x + width, y + height, borderColor);
        context.fill(x, y + 1, x + 1, y + height - 1, borderColor);
        context.fill(x + width - 1, y + 1, x + width, y + height - 1, borderColor);

        ci.cancel();
    }
}
