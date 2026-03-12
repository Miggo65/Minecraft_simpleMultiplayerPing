package de.mikov.mcping;

import de.mikov.mcping.ui.FlatButtonWidget;
import de.mikov.mcping.ui.FlatTextFieldWidget;
import de.mikov.mcping.ui.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

public class ColorCustomizationScreen extends BaseGlassScreen {
    private final PingConfig config;
    private final RelayClient relayClient;

    static final int[] PALETTE = {
        0xFF3333, 0xE66D00, 0xFFD400, 0xFFFF55,
        0x5BC236, 0x26C6DA, 0x4AA3FF, 0x7C4DFF,
        0xBA68C8, 0xF06292, 0xFF8A65, 0xAED581,
        0x80DEEA, 0xFFB74D, 0xFFFFFF, 0x888888
    };

    private static final String[] TARGET_LABELS = {"Normal", "Warning", "Go", "All"};
    private int targetIndex = 0;

    private FlatTextFieldWidget normalHexField;
    private FlatTextFieldWidget warningHexField;
    private FlatTextFieldWidget goHexField;
    private FlatButtonWidget targetButton;

    public ColorCustomizationScreen(Screen parent, PingConfig config, RelayClient relayClient) {
        super(Text.literal("Color Customization"), parent);
        this.config = config;
        this.relayClient = relayClient;
    }

    private void setTarget(int index) {
        targetIndex = index;
        targetButton.setMessage(Text.literal("Apply to: " + TARGET_LABELS[targetIndex]));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int top = this.height / 2 - 114;
        int previewSize = 20;
        int fieldW = 80;
        int rowH = 24;
        int clickableW = cx + 2 - (cx - 100); // width of the label+preview area

        // ── Normal Ping color row ───────────────────────────────
        int rowY = top;
        this.addDrawableChild(new InvisibleButton(cx - 100, rowY, clickableW, previewSize, () -> setTarget(0)));
        normalHexField = new FlatTextFieldWidget(this.textRenderer, cx + 2, rowY, fieldW, previewSize, Text.literal("Normal Hex"));
        normalHexField.setCentered(true);
        normalHexField.setMaxLength(7);
        normalHexField.setText(formatHex(config.normalColorRgb));
        normalHexField.setPlaceholder(Text.literal("#RRGGBB"));
        normalHexField.setChangedListener(text -> applyHex(text, ColorTarget.NORMAL));
        this.addDrawableChild(normalHexField);

        // ── Warning Ping color row ──────────────────────────────
        rowY += rowH;
        this.addDrawableChild(new InvisibleButton(cx - 100, rowY, clickableW, previewSize, () -> setTarget(1)));
        warningHexField = new FlatTextFieldWidget(this.textRenderer, cx + 2, rowY, fieldW, previewSize, Text.literal("Warning Hex"));
        warningHexField.setCentered(true);
        warningHexField.setMaxLength(7);
        warningHexField.setText(formatHex(config.warningColorRgb));
        warningHexField.setPlaceholder(Text.literal("#RRGGBB"));
        warningHexField.setChangedListener(text -> applyHex(text, ColorTarget.WARNING));
        this.addDrawableChild(warningHexField);

        // ── Go Ping color row ───────────────────────────────────
        rowY += rowH;
        this.addDrawableChild(new InvisibleButton(cx - 100, rowY, clickableW, previewSize, () -> setTarget(2)));
        goHexField = new FlatTextFieldWidget(this.textRenderer, cx + 2, rowY, fieldW, previewSize, Text.literal("Go Hex"));
        goHexField.setCentered(true);
        goHexField.setMaxLength(7);
        goHexField.setText(formatHex(config.goColorRgb));
        goHexField.setPlaceholder(Text.literal("#RRGGBB"));
        goHexField.setChangedListener(text -> applyHex(text, ColorTarget.GO));
        this.addDrawableChild(goHexField);

        // ── Target selector ─────────────────────────────────────
        rowY += rowH + 6;
        targetButton = this.addDrawableChild(new FlatButtonWidget(cx - 100, rowY, 200, 20,
                Text.literal("Apply to: " + TARGET_LABELS[targetIndex]),
                () -> setTarget((targetIndex + 1) % TARGET_LABELS.length)));

        // ── Color palette (2 rows of 8) ─────────────────────────
        rowY += 26;
        int swatchSize = 18;
        int gap = 4;
        int paletteTotalW = 8 * swatchSize + 7 * gap;
        int paletteStartX = cx - paletteTotalW / 2;

        for (int i = 0; i < PALETTE.length; i++) {
            int col = i % 8;
            int row = i / 8;
            int sx = paletteStartX + col * (swatchSize + gap);
            int sy = rowY + row * (swatchSize + gap);
            final int color = PALETTE[i];
            this.addDrawableChild(new ColorSwatch(sx, sy, swatchSize, color, () -> applyPaletteColor(color)));
        }

        // ── Player Colors button ────────────────────────────────
        rowY += 2 * (swatchSize + gap) + 6;
        this.addDrawableChild(new FlatButtonWidget(cx - 100, rowY, 200, 20, Text.literal("Player Colors..."),
                () -> client.setScreen(new PlayerColorsScreen(this, config, relayClient))));

        // ── Back button ─────────────────────────────────────────
        rowY += 26;
        this.addDrawableChild(new FlatButtonWidget(cx - 100, rowY, 200, 20, Text.literal("Back"), this::close));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int cx = this.width / 2;
        int top = this.height / 2 - 114;
        int previewSize = 20;
        int rowH = 24;

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, top - 14, Theme.TEXT);

        drawColorRow(context, cx, top, "Normal Ping", config.normalColorRgb, previewSize,
                targetIndex == 0 || targetIndex == 3);
        drawColorRow(context, cx, top + rowH, "Warning Ping", config.warningColorRgb, previewSize,
                targetIndex == 1 || targetIndex == 3);
        drawColorRow(context, cx, top + rowH * 2, "Go Ping", config.goColorRgb, previewSize,
                targetIndex == 2 || targetIndex == 3);
    }

    private void drawColorRow(DrawContext context, int cx, int rowY, String label,
                               int colorRgb, int previewSize, boolean selected) {
        int previewX = cx - 100;
        int color = 0xFF000000 | (colorRgb & 0x00FFFFFF);
        context.fill(previewX, rowY, previewX + previewSize, rowY + previewSize, color);
        int borderColor = selected ? 0xFFFFFFFF : 0xFFAAAAAA;
        Theme.drawBorder(context, previewX, rowY, previewX + previewSize, rowY + previewSize, borderColor);

        int labelX = previewX + previewSize + 4;
        int labelColor = selected ? Theme.TEXT : Theme.TEXT_DIM;
        context.drawTextWithShadow(this.textRenderer, label, labelX, rowY + (previewSize - 8) / 2, labelColor);
    }

    private void applyPaletteColor(int rgb) {
        String hex = formatHex(rgb);
        switch (targetIndex) {
            case 0 -> normalHexField.setText(hex);
            case 1 -> warningHexField.setText(hex);
            case 2 -> goHexField.setText(hex);
            case 3 -> {
                config.setAllPingColors(rgb);
                config.save();
                normalHexField.setText(hex);
                warningHexField.setText(hex);
                goHexField.setText(hex);
            }
        }
    }

    private void applyHex(String text, ColorTarget target) {
        Integer rgb = parseHex(text);
        if (rgb == null) return;
        switch (target) {
            case NORMAL -> config.normalColorRgb = PingConfig.normalizeRgb(rgb);
            case WARNING -> config.warningColorRgb = PingConfig.normalizeRgb(rgb);
            case GO -> config.goColorRgb = PingConfig.normalizeRgb(rgb);
        }
        config.save();
    }

    static String formatHex(int rgb) {
        return String.format("#%06X", rgb & 0x00FFFFFF);
    }

    static Integer parseHex(String text) {
        if (text == null) return null;
        String s = text.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() != 6) return null;
        try {
            return Integer.parseUnsignedInt(s, 16) & 0x00FFFFFF;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private enum ColorTarget { NORMAL, WARNING, GO }

    /** Invisible clickable area for selecting a color row target. */
    static class InvisibleButton extends ClickableWidget {
        private final Runnable action;

        InvisibleButton(int x, int y, int w, int h, Runnable action) {
            super(x, y, w, h, Text.empty());
            this.action = action;
        }

        @Override
        public void onClick(Click click, boolean doubleClick) {
            this.playDownSound(MinecraftClient.getInstance().getSoundManager());
            this.action.run();
        }

        @Override
        public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            // invisible — rendering is done by the screen's render() method
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }

    static class ColorSwatch extends ClickableWidget {
        private final int color;
        private final Runnable action;

        ColorSwatch(int x, int y, int size, int color, Runnable action) {
            super(x, y, size, size, Text.empty());
            this.color = color;
            this.action = action;
        }

        @Override
        public void onClick(Click click, boolean doubleClick) {
            this.playDownSound(MinecraftClient.getInstance().getSoundManager());
            this.action.run();
        }

        @Override
        public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            int x1 = getX(), y1 = getY();
            int x2 = x1 + getWidth(), y2 = y1 + getHeight();
            context.fill(x1, y1, x2, y2, 0xFF000000 | color);
            if (isHovered()) {
                Theme.drawBorder(context, x1, y1, x2, y2, 0xFFFFFFFF);
            } else {
                Theme.drawBorder(context, x1, y1, x2, y2, 0x40FFFFFF);
            }
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }
}
