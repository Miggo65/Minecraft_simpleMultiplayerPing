package de.mikov.mcping;

import de.mikov.mcping.ui.FlatButtonWidget;
import de.mikov.mcping.ui.FlatTextFieldWidget;
import de.mikov.mcping.ui.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class MainSettingsScreen extends BaseGlassScreen {
    private final PingConfig config;
    private final PartyState partyState;
    private final RelayClient relayClient;

    private FlatTextFieldWidget codeField;

    public MainSettingsScreen(Screen parent, PingConfig config, PartyState partyState, RelayClient relayClient) {
        super(Text.literal("Simple Multiplayer Ping"), parent);
        this.config = config;
        this.partyState = partyState;
        this.relayClient = relayClient;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int top = this.height / 2 - 90;

        codeField = new FlatTextFieldWidget(this.textRenderer, cx - 100, top + 8, 200, 20, Text.literal("Party Code"));
        codeField.setCentered(true);
        codeField.setMaxLength(32);
        codeField.setText(partyState.partyCode().isBlank() ? "1" : partyState.partyCode());
        codeField.setPlaceholder(Text.literal("Party Code..."));
        codeField.setChangedListener(this::onPartyCodeChanged);
        this.addDrawableChild(codeField);

        this.addDrawableChild(new FlatButtonWidget(cx - 100, top + 38, 200, 20, Text.literal("General Settings"),
                () -> client.setScreen(new GeneralSettingsScreen(this, config))));

        this.addDrawableChild(new FlatButtonWidget(cx - 100, top + 64, 200, 20, Text.literal("Ping Icon Selection"),
                () -> client.setScreen(new PingIconScreen(this, config))));

        this.addDrawableChild(new FlatButtonWidget(cx - 100, top + 90, 200, 20, Text.literal("Color Customization"),
                () -> client.setScreen(new ColorCustomizationScreen(this, config, relayClient))));

        this.addDrawableChild(new FlatButtonWidget(cx - 100, top + 120, 200, 20, Text.literal("Reset Settings to Default"),
                () -> { config.resetToDefaults(); config.save(); client.setScreen(new MainSettingsScreen(parent, config, partyState, relayClient)); }));

        this.addDrawableChild(new FlatButtonWidget(cx - 100, top + 156, 200, 20, Text.literal("Close"), this::close));
    }

    private void onPartyCodeChanged(String newCode) {
        String trimmed = newCode.trim().toUpperCase();
        if (!trimmed.isBlank() && !trimmed.equals(partyState.partyCode())) {
            String serverId = PingRenderUtil.currentServerId(client);
            partyState.joinParty(trimmed, serverId);
            if (relayClient != null) {
                relayClient.sendJoin(trimmed, serverId);
            }
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int cx = this.width / 2;
        int top = this.height / 2 - 90;

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, top - 14, Theme.TEXT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Party Code"), cx, top - 2, Theme.TEXT_DIM);
    }
}
