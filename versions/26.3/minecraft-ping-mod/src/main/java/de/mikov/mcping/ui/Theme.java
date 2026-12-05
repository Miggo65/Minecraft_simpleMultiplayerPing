package de.mikov.mcping.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Color constants for the mod settings UI.
 * Inspired by Sodium's flat design: semi-transparent backgrounds over the blurred game world.
 * All colors in ARGB format.
 */
public final class Theme {
    private Theme() {}

    // Accent (teal)
    public static final int ACCENT = 0xFF94E4D3;
    public static final int ACCENT_LIGHT = 0xFFCCFDEE;
    public static final int ACCENT_DARK = 0xFF7A9E9E;

    // Component
    public static final int TEXT = 0xFFFFFFFF;
    public static final int TEXT_DIM = 0xFFB0B0B0;
    public static final int TEXT_DISABLED = 0xFFAAAAAA;

    // Backgrounds (semi-transparent black)
    public static final int BG_DEFAULT = 0x90000000;
    public static final int BG_HOVERED = 0xE0000000;
    public static final int BG_LIGHT = 0x40000000;
    public static final int BG_DARKER = 0xB0000000;

    // Borders
    public static final int BORDER = 0x8000FFEE;

    // Slider
    public static final int SLIDER_KNOB = 0xDD94E4D3;
    public static final int SLIDER_FILL = 0x4094E4D3;

    /** Draws a 1px border inside the given rectangle. */
    public static void drawBorder(GuiGraphicsExtractor ctx, int x1, int y1, int x2, int y2, int color) {
        ctx.fill(x1, y1, x2, y1 + 1, color);
        ctx.fill(x1, y2 - 1, x2, y2, color);
        ctx.fill(x1, y1 + 1, x1 + 1, y2 - 1, color);
        ctx.fill(x2 - 1, y1 + 1, x2, y2 - 1, color);
    }
}
