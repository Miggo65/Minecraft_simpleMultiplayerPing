package de.mikov.mcping.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * A flat button that draws a semi-transparent rectangle instead of the vanilla button texture.
 * Modeled after Sodium's FlatButtonWidget.
 */
public class FlatButtonWidget extends ClickableWidget {
    private final Runnable action;

    public FlatButtonWidget(int x, int y, int width, int height, Text message, Runnable action) {
        super(x, y, width, height, message);
        this.action = action;
    }

    @Override
    public void onClick(Click click, boolean doubleClick) {
        this.playDownSound(MinecraftClient.getInstance().getSoundManager());
        this.action.run();
    }

    @Override
    public boolean keyPressed(KeyInput keyInput) {
        if (this.active && this.visible) {
            int key = keyInput.key();
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE) {
                this.playDownSound(MinecraftClient.getInstance().getSoundManager());
                this.action.run();
                return true;
            }
        }
        return false;
    }

    @Override
    public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean hovered = this.isHovered();
        boolean disabled = !this.active;

        int bg = disabled ? Theme.BG_LIGHT : (hovered ? Theme.BG_HOVERED : Theme.BG_DEFAULT);
        int textColor = disabled ? Theme.TEXT_DISABLED : Theme.TEXT;

        int x1 = this.getX(), y1 = this.getY();
        int x2 = x1 + this.getWidth(), y2 = y1 + this.getHeight();

        context.fill(x1, y1, x2, y2, bg);

        if (!disabled && (hovered || this.isFocused())) {
            Theme.drawBorder(context, x1, y1, x2, y2, Theme.BORDER);
        }

        context.drawCenteredTextWithShadow(
                MinecraftClient.getInstance().textRenderer,
                this.getMessage(),
                x1 + this.getWidth() / 2,
                y1 + (this.getHeight() - 8) / 2,
                textColor);
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        this.appendDefaultNarrations(builder);
    }
}
