package de.mikov.mcping;

import de.mikov.mcping.ui.FlatButtonWidget;
import de.mikov.mcping.ui.FlatTextFieldWidget;
import de.mikov.mcping.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class MainSettingsScreen extends BaseGlassScreen {
    private final PingConfig config;
    private final PartyState partyState;
    private final RelayClient relayClient;

    private FlatTextFieldWidget codeField;

    public MainSettingsScreen(Screen parent, PingConfig config, PartyState partyState, RelayClient relayClient) {
        super(Component.literal("Simple Multiplayer Ping"), parent);
        this.config = config;
        this.partyState = partyState;
        this.relayClient = relayClient;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int top = this.height / 2 - 90;

        codeField = new FlatTextFieldWidget(this.font, cx - 100, top + 8, 200, 20, Component.literal("Party Code"));
        codeField.setCentered(true);
        codeField.setMaxLength(32);
        codeField.setValue(partyState.partyCode().isBlank() ? "1" : partyState.partyCode());
        codeField.setPlaceholder(Component.literal("Party Code..."));
        codeField.setResponder(this::onPartyCodeChanged);
        this.addRenderableWidget(codeField);

        this.addRenderableWidget(new FlatButtonWidget(cx - 100, top + 38, 200, 20, Component.literal("General Settings"),
                () -> this.minecraft.gui.setScreen(new GeneralSettingsScreen(this, config))));

        this.addRenderableWidget(new FlatButtonWidget(cx - 100, top + 64, 200, 20, Component.literal("Ping Icon Selection"),
                () -> this.minecraft.gui.setScreen(new PingIconScreen(this, config))));

        this.addRenderableWidget(new FlatButtonWidget(cx - 100, top + 90, 200, 20, Component.literal("Color Customization"),
                () -> this.minecraft.gui.setScreen(new ColorCustomizationScreen(this, config, relayClient))));

        this.addRenderableWidget(new FlatButtonWidget(cx - 100, top + 120, 200, 20, Component.literal("Reset Settings to Default"),
                () -> { config.resetToDefaults(); config.save(); this.minecraft.gui.setScreen(new MainSettingsScreen(parent, config, partyState, relayClient)); }));

        this.addRenderableWidget(new FlatButtonWidget(cx - 100, top + 156, 200, 20, Component.literal("Close"), this::onClose));
    }

    private void onPartyCodeChanged(String newCode) {
        String trimmed = newCode.trim().toUpperCase();
        if (!trimmed.isBlank() && !trimmed.equals(partyState.partyCode())) {
            String serverId = PingRenderUtil.currentServerId(Minecraft.getInstance());
            partyState.joinParty(trimmed, serverId);
            if (relayClient != null) {
                relayClient.sendJoin(trimmed, serverId);
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        super.extractRenderState(context);
        int cx = this.width / 2;
        int top = this.height / 2 - 90;

        context.centeredText(this.font, this.title, cx, top - 14, Theme.TEXT);
        context.centeredText(this.font, Component.literal("Party Code"), cx, top - 2, Theme.TEXT_DIM);
    }
}
