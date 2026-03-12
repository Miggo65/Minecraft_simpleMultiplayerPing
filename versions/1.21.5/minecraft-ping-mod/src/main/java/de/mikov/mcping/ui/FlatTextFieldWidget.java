package de.mikov.mcping.ui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/**
 * A text field that renders a flat semi-transparent background instead of the vanilla solid-black box.
 * Modeled after Sodium's search widget styling.
 */
public class FlatTextFieldWidget extends TextFieldWidget {

    private boolean centered;
    private Text placeholderText;

    public FlatTextFieldWidget(TextRenderer textRenderer, int x, int y, int width, int height, Text text) {
        super(textRenderer, x, y, width, height, text);
        this.setDrawsBackground(false);
    }

    @Override
    public void setPlaceholder(Text placeholder) {
        this.placeholderText = placeholder;
        // When centered, give vanilla an empty placeholder so it doesn't render its own
        // We draw the centered placeholder ourselves in renderWidget
        if (centered) {
            super.setPlaceholder(Text.empty());
        } else {
            super.setPlaceholder(placeholder);
        }
    }

    public void setCentered(boolean centered) {
        this.centered = centered;
        // If switching to centered, suppress vanilla's placeholder
        if (centered && placeholderText != null) {
            super.setPlaceholder(Text.empty());
        }
    }

    @Override
    public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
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
        int origY = this.getY();
        int origX = this.getX();
        this.setY(origY + yOffset);
        if (centered) {
            TextRenderer tr = net.minecraft.client.MinecraftClient.getInstance().textRenderer;
            int textWidth = tr.getWidth(this.getText());
            int xShift = Math.max(0, (this.getWidth() - textWidth) / 2);
            this.setX(origX + xShift);
        }
        super.renderWidget(context, mouseX, mouseY, delta);
        this.setY(origY);
        this.setX(origX);

        // Render centered placeholder manually when vanilla doesn't center it
        if (centered && placeholderText != null && this.getText().isEmpty() && !this.isFocused()) {
            TextRenderer tr = net.minecraft.client.MinecraftClient.getInstance().textRenderer;
            int textY = this.getY() + (this.getHeight() - 8) / 2;
            context.drawCenteredTextWithShadow(tr, placeholderText, this.getX() + this.getWidth() / 2, textY, Theme.TEXT_DIM);
        }
    }
}
