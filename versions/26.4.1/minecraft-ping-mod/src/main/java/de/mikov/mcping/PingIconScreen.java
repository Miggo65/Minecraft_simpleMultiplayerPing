package de.mikov.mcping;

import de.mikov.mcping.ui.FlatButtonWidget;
import de.mikov.mcping.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class PingIconScreen extends BaseGlassScreen {
    private final PingConfig config;
    private PingIcon selectedIcon;

    public PingIconScreen(Screen parent, PingConfig config) {
        super(Component.literal("Ping Icon Selection"), parent);
        this.config = config;
        this.selectedIcon = config.pingIcon();
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int top = this.height / 2 - 52;

        // Icon grid: 3 icons per row, 2 rows
        int cellSize = 52;
        int gap = 4;
        int cols = 3;
        int gridW = cols * cellSize + (cols - 1) * gap;
        int gridStartX = cx - gridW / 2;

        PingIcon[] standardIcons = {PingIcon.STANDARD, PingIcon.CIRCLE, PingIcon.DIAMOND,
                                     PingIcon.STAR, PingIcon.ARROW};

        for (int i = 0; i < standardIcons.length; i++) {
            int col = i % cols;
            int row = i / cols;
            int sx = gridStartX + col * (cellSize + gap);
            int sy = top + row * (cellSize + gap);
            PingIcon icon = standardIcons[i];
            this.addRenderableWidget(new IconCell(sx, sy, cellSize, icon, () -> selectIcon(icon)));
        }

        // "Coming Soon" placeholder in place of Custom
        int comingSoonCol = standardIcons.length % cols;
        int comingSoonRow = standardIcons.length / cols;
        int csx = gridStartX + comingSoonCol * (cellSize + gap);
        int csy = top + comingSoonRow * (cellSize + gap);
        this.addRenderableWidget(new ComingSoonCell(csx, csy, cellSize));

        // Back button
        int btnY = top + 2 * (cellSize + gap) + 6;
        this.addRenderableWidget(new FlatButtonWidget(cx - 100, btnY, 200, 20,
                Component.literal("Back"), this::onClose));
    }

    private void selectIcon(PingIcon icon) {
        selectedIcon = icon;
        config.setPingIcon(icon);
        config.save();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        super.extractRenderState(context);
        int cx = this.width / 2;
        int top = this.height / 2 - 52;

        context.centeredText(this.font, this.title, cx, top - 14, Theme.TEXT);
    }

    /** Grid cell that shows an icon preview and its name. */
    private class IconCell extends AbstractWidget {
        private final PingIcon icon;
        private final Runnable action;

        IconCell(int x, int y, int size, PingIcon icon, Runnable action) {
            super(x, y, size, size, Component.literal(icon.displayName()));
            this.icon = icon;
            this.action = action;
        }

        @Override
        public void onClick(MouseButtonEvent click, boolean doubleClick) {
            this.playDownSound(Minecraft.getInstance().getSoundManager());
            this.action.run();
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor context) {
            int mouseX = context.mouseX();
            int mouseY = context.mouseY();
            float delta = context.partialTicks();
            int x1 = getX(), y1 = getY();
            int x2 = x1 + getWidth(), y2 = y1 + getHeight();
            int cx = x1 + getWidth() / 2;
            int cy = y1 + getWidth() / 2 - 4;

            boolean selected = (selectedIcon == icon);
            boolean hovered = isHovered();

            // Background
            int bg = selected ? Theme.BG_HOVERED : (hovered ? 0xA0000000 : Theme.BG_DEFAULT);
            context.fill(x1, y1, x2, y2, bg);

            // Border
            if (selected) {
                Theme.drawBorder(context, x1, y1, x2, y2, Theme.ACCENT);
            } else if (hovered) {
                Theme.drawBorder(context, x1, y1, x2, y2, Theme.BORDER);
            }

            // Draw icon preview (mini version)
            drawIconPreview(context, cx, cy, icon);

            // Icon name below preview
            String name = icon.displayName();
            context.centeredText(
                    Minecraft.getInstance().font,
                    name, cx, y2 - 10, selected ? Theme.TEXT : Theme.TEXT_DIM);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput builder) {}
    }

    /** Non-clickable "Coming Soon" placeholder cell. */
    private static class ComingSoonCell extends AbstractWidget {
        ComingSoonCell(int x, int y, int size) {
            super(x, y, size, size, Component.literal("Coming Soon"));
        }

        @Override
        public void onClick(MouseButtonEvent click, boolean doubleClick) {
            // Not clickable
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor context) {
            int mouseX = context.mouseX();
            int mouseY = context.mouseY();
            float delta = context.partialTicks();
            int x1 = getX(), y1 = getY();
            int x2 = x1 + getWidth(), y2 = y1 + getHeight();
            int cx = x1 + getWidth() / 2;

            context.fill(x1, y1, x2, y2, Theme.BG_DEFAULT);

            // "..." dots in center
            int dotY = y1 + getHeight() / 2 - 5;
            context.fill(cx - 5, dotY, cx - 3, dotY + 2, Theme.TEXT_DIM);
            context.fill(cx - 1, dotY, cx + 1, dotY + 2, Theme.TEXT_DIM);
            context.fill(cx + 3, dotY, cx + 5, dotY + 2, Theme.TEXT_DIM);

            context.centeredText(
                    Minecraft.getInstance().font,
                    "Soon\u2122", cx, y2 - 10, Theme.TEXT_DIM);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput builder) {}
    }

    /** Draw a small preview of the icon in the UI using GuiGraphicsExtractor fill calls. */
    private void drawIconPreview(GuiGraphicsExtractor ctx, int cx, int cy, PingIcon icon) {
        int color = 0xFF000000 | config.normalColorRgb;
        int bright = brighten(config.normalColorRgb) | 0xFF000000;
        int dim = darken(config.normalColorRgb) | 0xFF000000;

        switch (icon) {
            case STANDARD -> drawStandardPreview(ctx, cx, cy, color, bright, dim);
            case CIRCLE -> drawCirclePreview(ctx, cx, cy, color, bright, dim);
            case DIAMOND -> drawDiamondPreview(ctx, cx, cy, color, bright, dim);
            case STAR -> drawStarPreview(ctx, cx, cy, color, bright, dim);
            case ARROW -> drawArrowPreview(ctx, cx, cy, color, bright, dim);
            case CUSTOM -> drawCustomPreview(ctx, cx, cy);
        }
    }

    private void drawStandardPreview(GuiGraphicsExtractor ctx, int cx, int cy, int color, int bright, int dim) {
        // Pixel-art ring (matches the standard billboard)
        ctx.fill(cx - 1, cy - 3, cx + 2, cy - 2, bright);
        ctx.fill(cx - 1, cy + 3, cx + 2, cy + 4, bright);
        ctx.fill(cx - 3, cy - 1, cx - 2, cy + 2, bright);
        ctx.fill(cx + 3, cy - 1, cx + 4, cy + 2, bright);
        ctx.fill(cx - 2, cy - 2, cx - 1, cy - 1, bright);
        ctx.fill(cx + 2, cy - 2, cx + 3, cy - 1, bright);
        ctx.fill(cx - 2, cy + 2, cx - 1, cy + 3, bright);
        ctx.fill(cx + 2, cy + 2, cx + 3, cy + 3, bright);
        ctx.fill(cx - 1, cy - 2, cx + 2, cy + 3, color);
        ctx.fill(cx - 2, cy - 1, cx + 3, cy + 2, color);
        ctx.fill(cx - 1, cy - 1, cx + 2, cy + 2, dim);
        ctx.fill(cx, cy, cx + 1, cy + 1, 0xFF000000);
    }

    private void drawCirclePreview(GuiGraphicsExtractor ctx, int cx, int cy, int color, int bright, int dim) {
        // Glowing orb: dark outline, bright center, dim ring between
        int outline = darken(darken(config.normalColorRgb)) | 0xFF000000;
        // Dark outline ring
        ctx.fill(cx - 1, cy - 3, cx + 2, cy - 2, outline);
        ctx.fill(cx - 2, cy - 2, cx + 3, cy - 1, outline);
        ctx.fill(cx - 3, cy - 1, cx + 4, cy + 2, outline);
        ctx.fill(cx - 2, cy + 2, cx + 3, cy + 3, outline);
        ctx.fill(cx - 1, cy + 3, cx + 2, cy + 4, outline);
        // Dim ring
        ctx.fill(cx - 1, cy - 2, cx + 2, cy - 1, dim);
        ctx.fill(cx - 2, cy - 1, cx + 3, cy + 2, dim);
        ctx.fill(cx - 1, cy + 2, cx + 2, cy + 3, dim);
        // Bright center glow
        ctx.fill(cx - 1, cy - 1, cx + 2, cy + 2, color);
        ctx.fill(cx, cy, cx + 1, cy + 1, bright);
    }

    private void drawDiamondPreview(GuiGraphicsExtractor ctx, int cx, int cy, int color, int bright, int dim) {
        // Diamond with 5-layer gradient: bright edge ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â ÃƒÂ¢Ã¢â€šÂ¬Ã¢â€žÂ¢ main ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â ÃƒÂ¢Ã¢â€šÂ¬Ã¢â€žÂ¢ mid ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â ÃƒÂ¢Ã¢â€šÂ¬Ã¢â€žÂ¢ dim ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â ÃƒÂ¢Ã¢â€šÂ¬Ã¢â€žÂ¢ black center
        int mid = blendColors(color, dim);
        // Outer bright
        int[] d7 = {1, 3, 5, 7, 5, 3, 1};
        for (int i = 0; i < d7.length; i++) {
            int w = d7[i];
            ctx.fill(cx - w / 2, cy - 3 + i, cx - w / 2 + w, cy - 2 + i, bright);
        }
        // Main color
        int[] d5 = {1, 3, 5, 3, 1};
        for (int i = 0; i < d5.length; i++) {
            int w = d5[i];
            ctx.fill(cx - w / 2, cy - 2 + i, cx - w / 2 + w, cy - 1 + i, color);
        }
        // Mid tone
        int[] d3 = {1, 3, 1};
        for (int i = 0; i < d3.length; i++) {
            int w = d3[i];
            ctx.fill(cx - w / 2, cy - 1 + i, cx - w / 2 + w, cy + i, mid);
        }
        // Dim center
        ctx.fill(cx, cy, cx + 1, cy + 1, dim);
    }

    private void drawStarPreview(GuiGraphicsExtractor ctx, int cx, int cy, int color, int bright, int dim) {
        // Star: background diamond with dark corners, narrow cross arms, layered inner diamond
        int corner = darken(darken(config.normalColorRgb)) | 0xFF000000;
        // Background diamond (bright outline)
        int[] d7 = {1, 3, 5, 7, 5, 3, 1};
        for (int i = 0; i < d7.length; i++) {
            int w = d7[i];
            ctx.fill(cx - w / 2, cy - 3 + i, cx - w / 2 + w, cy - 2 + i, bright);
        }
        // Corner fill (dark, visible between arms)
        int[] d5 = {1, 3, 5, 3, 1};
        for (int i = 0; i < d5.length; i++) {
            int w = d5[i];
            ctx.fill(cx - w / 2, cy - 2 + i, cx - w / 2 + w, cy - 1 + i, corner);
        }
        // Cross arms (narrow, 1px, bright outline + color fill)
        ctx.fill(cx, cy - 4, cx + 1, cy + 5, bright);   // vertical
        ctx.fill(cx - 4, cy, cx + 5, cy + 1, bright);   // horizontal
        // Inner diamond (bright ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â ÃƒÂ¢Ã¢â€šÂ¬Ã¢â€žÂ¢ color ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â ÃƒÂ¢Ã¢â€šÂ¬Ã¢â€žÂ¢ dim ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â ÃƒÂ¢Ã¢â€šÂ¬Ã¢â€žÂ¢ black)
        int[] d3 = {1, 3, 1};
        for (int i = 0; i < d3.length; i++) {
            int w = d3[i];
            ctx.fill(cx - w / 2, cy - 1 + i, cx - w / 2 + w, cy + i, bright);
        }
        ctx.fill(cx, cy, cx + 1, cy + 1, dim);
    }

    private void drawArrowPreview(GuiGraphicsExtractor ctx, int cx, int cy, int color, int bright, int dim) {
        // Arrow: 4 color tones ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â dark outline, dim body, main inner, bright accent
        int dark = darken(darken(config.normalColorRgb)) | 0xFF000000;
        // Dark outline ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â shaft
        ctx.fill(cx - 2, cy - 4, cx + 3, cy + 1, dark);
        // Dark outline ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â head
        ctx.fill(cx - 4, cy - 1, cx + 5, cy + 1, dark);
        ctx.fill(cx - 3, cy + 1, cx + 4, cy + 2, dark);
        ctx.fill(cx - 2, cy + 2, cx + 3, cy + 3, dark);
        ctx.fill(cx - 1, cy + 3, cx + 2, cy + 4, dark);
        ctx.fill(cx, cy + 4, cx + 1, cy + 5, dark);
        // Dim body ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â shaft
        ctx.fill(cx - 1, cy - 3, cx + 2, cy + 1, dim);
        // Dim body ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â head
        ctx.fill(cx - 3, cy, cx + 4, cy + 1, dim);
        ctx.fill(cx - 2, cy + 1, cx + 3, cy + 2, dim);
        ctx.fill(cx - 1, cy + 2, cx + 2, cy + 3, dim);
        ctx.fill(cx, cy + 3, cx + 1, cy + 4, dim);
        // Main color ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â shaft
        ctx.fill(cx, cy - 2, cx + 1, cy + 1, color);
        // Main color ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â head
        ctx.fill(cx - 2, cy, cx + 3, cy + 1, color);
        ctx.fill(cx - 1, cy + 1, cx + 2, cy + 2, color);
        // Bright accent ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â shaft stripe
        ctx.fill(cx, cy - 1, cx + 1, cy, bright);
    }

    private void drawCustomPreview(GuiGraphicsExtractor ctx, int cx, int cy) {
        // File icon / placeholder
        int x1 = cx - 4, y1 = cy - 4;
        int x2 = cx + 5, y2 = cy + 5;
        ctx.fill(x1, y1, x2, y2, Theme.BG_DARKER);
        Theme.drawBorder(ctx, x1, y1, x2, y2, Theme.TEXT_DIM);
        // "+" symbol
        ctx.fill(cx - 2, cy, cx + 3, cy + 1, Theme.TEXT_DIM);
        ctx.fill(cx, cy - 2, cx + 1, cy + 3, Theme.TEXT_DIM);
    }

    private static int brighten(int rgb) {
        int r = Math.min(255, (int)(((rgb >> 16) & 0xFF) * 1.3));
        int g = Math.min(255, (int)(((rgb >>  8) & 0xFF) * 1.3));
        int b = Math.min(255, (int)((rgb & 0xFF) * 1.3));
        return (r << 16) | (g << 8) | b;
    }

    private static int darken(int rgb) {
        int r = (int)(((rgb >> 16) & 0xFF) * 0.6);
        int g = (int)(((rgb >>  8) & 0xFF) * 0.6);
        int b = (int)((rgb & 0xFF) * 0.6);
        return (r << 16) | (g << 8) | b;
    }

    private static int blendColors(int a, int b) {
        int r = (((a >> 16) & 0xFF) + ((b >> 16) & 0xFF)) / 2;
        int g = (((a >> 8) & 0xFF) + ((b >> 8) & 0xFF)) / 2;
        int bl = ((a & 0xFF) + (b & 0xFF)) / 2;
        return (a & 0xFF000000) | (r << 16) | (g << 8) | bl;
    }
}
