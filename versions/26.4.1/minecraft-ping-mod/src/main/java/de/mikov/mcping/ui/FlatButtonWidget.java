package de.mikov.mcping.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * A flat button that draws a semi-transparent rectangle instead of the vanilla button texture.
 * Modeled after Sodium's FlatButtonWidget.
 */
public class FlatButtonWidget extends AbstractWidget {
    private final Runnable action;

    public FlatButtonWidget(int x, int y, int width, int height, Component message, Runnable action) {
        super(x, y, width, height, message);
        this.action = action;
    }

    @Override
    public void onClick(MouseButtonEvent click, boolean doubleClick) {
        this.playDownSound(Minecraft.getInstance().getSoundManager());
        this.action.run();
    }

    @Override
    public boolean keyPressed(KeyEvent keyInput) {
        if (this.active && this.visible) {
            int key = keyInput.key();
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_SPACE) {
                this.playDownSound(Minecraft.getInstance().getSoundManager());
                this.action.run();
                return true;
            }
        }
        return false;
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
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

        context.centeredText(
                Minecraft.getInstance().font,
                this.getMessage(),
                x1 + this.getWidth() / 2,
                y1 + (this.getHeight() - 8) / 2,
                textColor);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput builder) {
        this.defaultButtonNarrationText(builder);
    }
}
