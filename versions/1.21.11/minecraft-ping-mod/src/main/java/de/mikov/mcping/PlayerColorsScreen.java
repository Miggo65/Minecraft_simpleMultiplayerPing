package de.mikov.mcping;

import de.mikov.mcping.ui.FlatButtonWidget;
import de.mikov.mcping.ui.FlatTextFieldWidget;
import de.mikov.mcping.ui.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class PlayerColorsScreen extends BaseGlassScreen {
    private final PingConfig config;
    private final RelayClient relayClient;

    private static final String[] MODE_LABELS = {
        "All pings in custom color",
        "Only normal in custom color"
    };
    private static final int ROW_H = 18;
    private static final int SWATCH_SIZE = 14;
    private static final int SWATCH_GAP = 2;

    private final List<String> allNames = new ArrayList<>();
    private int selectedIndex = -1;
    private int scrollOffset = 0;
    private String partySnapshotKey = "";
    private FlatTextFieldWidget addNameField;
    private FlatTextFieldWidget hexField;
    private FlatButtonWidget modeButton;

    // Layout anchors (set in init)
    private int listTop, listBottom, listLeft, listRight;
    private int visibleRows;

    public PlayerColorsScreen(Screen parent, PingConfig config, RelayClient relayClient) {
        super(Text.literal("Player Colors"), parent);
        this.config = config;
        this.relayClient = relayClient;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;

        allNames.clear();
        selectedIndex = -1;
        scrollOffset = 0;
        partySnapshotKey = "";
        // ── Bottom-anchored layout ──────────────────────────────
        int backY = this.height / 2 + 66;
        int modeY = backY - 24;
        int paletteH = 2 * SWATCH_SIZE + SWATCH_GAP; // 30
        int paletteY = modeY - 4 - paletteH;
        int hexY = paletteY - 24;
        listBottom = hexY - 4;

        int addFieldY = this.height / 2 - 96;
        listTop = addFieldY + 22;
        listLeft = cx - 100;
        listRight = cx + 100;
        visibleRows = (listBottom - listTop) / ROW_H;

        // ── Add player name field ───────────────────────────────
        addNameField = new FlatTextFieldWidget(this.textRenderer, cx - 100, addFieldY, 160, 18, Text.literal("Name"));
        addNameField.setMaxLength(16);
        addNameField.setPlaceholder(Text.literal("Enter a Player Name..."));
        addNameField.setCentered(true);
        this.addDrawableChild(addNameField);

        this.addDrawableChild(new FlatButtonWidget(cx + 64, addFieldY, 36, 18, Text.literal("Add"), () -> {
            String name = addNameField.getText().trim();
            if (name.isEmpty()) return;
            // Avoid duplicates
            boolean found = false;
            for (int i = 0; i < allNames.size(); i++) {
                if (allNames.get(i).equalsIgnoreCase(name)) {
                    selectedIndex = i;
                    found = true;
                    break;
                }
            }
            if (!found) {
                allNames.add(name);
                selectedIndex = allNames.size() - 1;
            }
            ensureSelectedVisible();
            updateHexField();
            addNameField.setText("");
        }));

        // ── Hex input + clear ───────────────────────────────────
        hexField = new FlatTextFieldWidget(this.textRenderer, cx - 100, hexY, 160, 20, Text.literal("Hex"));
        hexField.setCentered(true);
        hexField.setMaxLength(7);
        hexField.setPlaceholder(Text.literal("Select a player..."));
        hexField.active = false;
        hexField.setChangedListener(text -> {
            if (selectedIndex < 0 || selectedIndex >= allNames.size()) return;
            String pName = allNames.get(selectedIndex);
            if (text == null || text.trim().isEmpty()) {
                config.removePlayerColor(pName);
                config.save();
                return;
            }
            Integer rgb = ColorCustomizationScreen.parseHex(text);
            if (rgb != null) {
                config.setPlayerColor(pName, rgb);
                config.save();
            }
        });
        this.addDrawableChild(hexField);

        this.addDrawableChild(new FlatButtonWidget(cx + 64, hexY, 36, 20, Text.literal("Clear"), () -> {
            if (selectedIndex >= 0 && selectedIndex < allNames.size()) {
                config.removePlayerColor(allNames.get(selectedIndex));
                config.save();
                hexField.setText("");
            }
        }));

        // ── Color palette (2 rows of 8) ─────────────────────────
        int paletteTotalW = 8 * SWATCH_SIZE + 7 * SWATCH_GAP;
        int paletteStartX = cx - paletteTotalW / 2;

        for (int i = 0; i < ColorCustomizationScreen.PALETTE.length; i++) {
            int col = i % 8;
            int row = i / 8;
            int sx = paletteStartX + col * (SWATCH_SIZE + SWATCH_GAP);
            int sy = paletteY + row * (SWATCH_SIZE + SWATCH_GAP);
            final int color = ColorCustomizationScreen.PALETTE[i];
            this.addDrawableChild(new ColorCustomizationScreen.ColorSwatch(sx, sy, SWATCH_SIZE, color, () -> {
                if (selectedIndex < 0 || selectedIndex >= allNames.size()) return;
                config.setPlayerColor(allNames.get(selectedIndex), color);
                config.save();
                hexField.setText(ColorCustomizationScreen.formatHex(color));
            }));
        }

        // ── Color mode toggle ───────────────────────────────────
        int safeModeIndex = Math.floorMod(config.playerColorMode, MODE_LABELS.length);
        config.playerColorMode = safeModeIndex;
        modeButton = this.addDrawableChild(new FlatButtonWidget(cx - 100, modeY, 200, 20,
                Text.literal(MODE_LABELS[safeModeIndex]),
                () -> {
                    config.playerColorMode = (config.playerColorMode + 1) % MODE_LABELS.length;
                    config.save();
                    modeButton.setMessage(Text.literal(MODE_LABELS[config.playerColorMode]));
                }));

        // ── Back button ─────────────────────────────────────────
        this.addDrawableChild(new FlatButtonWidget(cx - 100, backY, 200, 20, Text.literal("Back"), this::close));

        // Build list after all widgets exist (hexField is used by updateHexField).
        rebuildNameList(true);
    }

    @Override
    public void tick() {
        super.tick();
        if (refreshPartyMembersIfChanged()) {
            rebuildNameList(false);
        }
    }

    private boolean refreshPartyMembersIfChanged() {
        List<String> members = relayClient != null ? relayClient.partyMembers() : List.of();
        String snapshot = members.toString();
        if (snapshot.equals(partySnapshotKey)) {
            return false;
        }
        partySnapshotKey = snapshot;
        return true;
    }

    private void rebuildNameList(boolean resetSelection) {
        String selectedName = null;
        if (!resetSelection && selectedIndex >= 0 && selectedIndex < allNames.size()) {
            selectedName = allNames.get(selectedIndex);
        }

        String ownName = MinecraftClient.getInstance().getSession() != null
            ? MinecraftClient.getInstance().getSession().getUsername() : "";
        String ownKey = ownName.trim().toLowerCase(Locale.ROOT);

        Set<String> seen = new LinkedHashSet<>();
        List<String> rebuilt = new ArrayList<>();

        List<String> members = relayClient != null ? relayClient.partyMembers() : List.of();
        for (String member : members) {
            String normalized = member == null ? "" : member.trim().toLowerCase(Locale.ROOT);
            if (normalized.isEmpty() || normalized.equals(ownKey) || !seen.add(normalized)) {
                continue;
            }
            rebuilt.add(member.trim());
        }

        if (config.playerColors != null) {
            for (String saved : config.playerColors.keySet()) {
                if (saved == null) {
                    continue;
                }
                String normalized = saved.trim().toLowerCase(Locale.ROOT);
                if (normalized.isEmpty() || normalized.equals(ownKey) || !seen.add(normalized)) {
                    continue;
                }
                rebuilt.add(saved.trim());
            }
        }

        allNames.clear();
        allNames.addAll(rebuilt);

        if (selectedName != null) {
            selectedIndex = -1;
            for (int i = 0; i < allNames.size(); i++) {
                if (allNames.get(i).equalsIgnoreCase(selectedName)) {
                    selectedIndex = i;
                    break;
                }
            }
        } else if (resetSelection) {
            selectedIndex = -1;
        }

        int maxScroll = Math.max(0, allNames.size() - visibleRows);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));
        updateHexField();
    }

    private void ensureSelectedVisible() {
        if (selectedIndex < scrollOffset) scrollOffset = selectedIndex;
        if (selectedIndex >= scrollOffset + visibleRows) scrollOffset = selectedIndex - visibleRows + 1;
    }

    private void updateHexField() {
        if (hexField == null) {
            return;
        }

        if (selectedIndex >= 0 && selectedIndex < allNames.size()) {
            hexField.active = true;
            hexField.setEditable(true);
            Integer color = config.getPlayerColor(allNames.get(selectedIndex));
            hexField.setPlaceholder(Text.literal("#HEX Color"));
            hexField.setText(color != null ? ColorCustomizationScreen.formatHex(color) : "");
        } else {
            hexField.active = false;
            hexField.setEditable(false);
            hexField.setFocused(false);
            hexField.setPlaceholder(Text.literal("Select a player..."));
            hexField.setText("");
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean occupied) {
        double mx = click.x(), my = click.y();
        if (mx >= listLeft && mx <= listRight && my >= listTop && my < listBottom) {
            int visRow = (int) ((my - listTop) / ROW_H);
            int idx = scrollOffset + visRow;
            if (idx >= 0 && idx < allNames.size()) {
                selectedIndex = idx;
                updateHexField();
                return true;
            }
        }
        return super.mouseClicked(click, occupied);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double hAmount, double vAmount) {
        if (mouseX >= listLeft && mouseX <= listRight && mouseY >= listTop && mouseY < listBottom) {
            int maxScroll = Math.max(0, allNames.size() - visibleRows);
            scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) vAmount));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, hAmount, vAmount);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int cx = this.width / 2;
        int previewSize = 14;

        // Title
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, listTop - 22 - 14, Theme.TEXT);

        // Player list
        if (allNames.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal("Add a name or join a party."), cx, listTop + 10, Theme.TEXT_DIM);
            return;
        }

        int maxVis = Math.min(visibleRows, allNames.size() - scrollOffset);
        int hoveredIndex = -1;
        if (mouseX >= listLeft && mouseX <= listRight && mouseY >= listTop && mouseY < listBottom) {
            int visRow = (mouseY - listTop) / ROW_H;
            int candidate = scrollOffset + visRow;
            if (candidate >= 0 && candidate < allNames.size()) {
                hoveredIndex = candidate;
            }
        }

        for (int v = 0; v < maxVis; v++) {
            int idx = scrollOffset + v;
            int rowY = listTop + v * ROW_H;
            String pName = allNames.get(idx);
            boolean selected = (idx == selectedIndex);
            boolean hovered = (idx == hoveredIndex);

            if (selected) {
                context.fill(listLeft, rowY, listRight, rowY + ROW_H - 2, Theme.BG_HOVERED);
            } else if (hovered) {
                context.fill(listLeft, rowY, listRight, rowY + ROW_H - 2, Theme.BG_LIGHT);
            }

            int previewX = listLeft + 4;
            Integer playerColor = config.getPlayerColor(pName);
            int displayColor = playerColor != null ? (0xFF000000 | (playerColor & 0x00FFFFFF)) : 0xFF444444;
            context.fill(previewX, rowY + 1, previewX + previewSize, rowY + 1 + previewSize, displayColor);
                int borderColor = selected ? 0xFFFFFFFF : (hovered ? 0xFFB0B0B0 : 0xFF888888);
            Theme.drawBorder(context, previewX, rowY + 1, previewX + previewSize, rowY + 1 + previewSize, borderColor);

                int labelColor = selected ? Theme.TEXT : (hovered ? 0xFFD9D9D9 : Theme.TEXT_DIM);
            context.drawTextWithShadow(this.textRenderer, pName, previewX + previewSize + 4,
                    rowY + (ROW_H - 8) / 2, labelColor);

            if (playerColor == null) {
                context.drawTextWithShadow(this.textRenderer, "Auto", cx + 70,
                        rowY + (ROW_H - 8) / 2, 0xFF666666);
            }
        }

        // Scroll indicator
        if (allNames.size() > visibleRows) {
            int totalH = listBottom - listTop;
            int thumbH = Math.max(6, totalH * visibleRows / allNames.size());
            int maxOffset = allNames.size() - visibleRows;
            int thumbY = listTop + (totalH - thumbH) * scrollOffset / Math.max(1, maxOffset);
            context.fill(listRight - 3, listTop, listRight - 1, listBottom, 0x40FFFFFF);
            context.fill(listRight - 3, thumbY, listRight - 1, thumbY + thumbH, 0xA0FFFFFF);
        }
    }
}
