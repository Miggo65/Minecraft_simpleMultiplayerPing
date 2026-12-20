package de.mikov.mcping.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * A text field that renders a flat semi-transparent background instead of the vanilla solid-black box.
 * Modeled after Sodium's search widget styling.
 */
public class FlatTextFieldWidget extends EditBox {

    private boolean centered;
    private Component placeholderText;

    public FlatTextFieldWidget(Font textRenderer, int x, int y, int width, int height, Component text) {
        super(textRenderer, x, y, width, height, text);
        this.setBordered(false);
    }

    @Override
    public void setHint(Component hint) {
        this.placeholderText = hint;
        // When centered, give vanilla an empty hint so it doesn't render its own
        // We draw the centered placeholder ourselves in extractWidgetRenderState
        if (centered) {
            super.setHint(Component.empty());
        } else {
            super.setHint(hint);
        }
    }

    /** Compatibility delegate – vanilla renamed setPlaceholder to setHint. */
    public void setPlaceholder(Component placeholder) {
        this.setHint(placeholder);
    }

    @Override
    public void setCentered(boolean centered) {
        super.setCentered(centered);
        this.centered = centered;
        // If switching to centered, suppress vanilla's placeholder
        if (centered && placeholderText != null) {
            super.setHint(Component.empty());
        }
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        if (this.isVisible()) {
            int x1 = this.getX();
            int y1 = this.getY();
            int x2 = this.getX() + this.getWidth();
            int y2 = this.getY() + this.getHeight();

            boolean hovered = mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2;
            int bg = (this.isFocused() || hovered) ? Theme.BG_HOVERED : Theme.BG_DEFAULT;
            context.fill(x1, y1, x2, y2, bg);

            if (this.isFocused() || hovered) {
                Theme.drawBorder(context, x1, y1, x2, y2, Theme.BORDER);
            }
        }
        int yOffset = (this.getHeight() - 8) / 2;
        context.pose().pushMatrix();
        context.pose().translate(0, yOffset);
        super.extractWidgetRenderState(context);
        context.pose().popMatrix();

        // Render centered placeholder manually when vanilla doesn't center it
        if (centered && placeholderText != null && this.getValue().isEmpty() && !this.isFocused()) {
            Font tr = net.minecraft.client.Minecraft.getInstance().font;
            int textY = this.getY() + (this.getHeight() - 8) / 2;
            context.centeredText(tr, placeholderText, this.getX() + this.getWidth() / 2, textY, Theme.TEXT_DIM);
        }
    }
}
