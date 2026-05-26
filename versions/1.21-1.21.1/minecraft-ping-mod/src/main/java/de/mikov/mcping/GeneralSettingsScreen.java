package de.mikov.mcping;

import de.mikov.mcping.ui.FlatButtonWidget;
import de.mikov.mcping.ui.FlatTextFieldWidget;
import de.mikov.mcping.ui.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.Function;

public class GeneralSettingsScreen extends BaseGlassScreen {
    private final PingConfig config;

    private FlatSlider lifetimeSlider;
    private FlatSlider sizeSlider;
    private FlatSlider soundVolumeSlider;
    private FlatSlider pingDistanceSlider;
    private FlatTextFieldWidget relayUrlField;
    private FlatButtonWidget showSenderNameToggle;

    public GeneralSettingsScreen(Screen parent, PingConfig config) {
        super(Text.literal("General Settings"), parent);
        this.config = config;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int top = this.height / 2 - 90;

        lifetimeSlider = this.addDrawableChild(new FlatSlider(
                cx - 100, top, 200, 20, "Duration",
                PingConfig.clampLifetimeSeconds(config.pingLifetimeSeconds),
                5.0, 300.0, 1.0,
                v -> String.format(Locale.ROOT, "%ds", v.intValue()),
                v -> { config.pingLifetimeSeconds = PingConfig.clampLifetimeSeconds((int) v); config.save(); }
        ));

        sizeSlider = this.addDrawableChild(new FlatSlider(
            cx - 100, top + 22, 200, 20, "Size",
                PingConfig.clampPingScale(config.pingScale),
                0.5, 5.0, 0.05,
                v -> String.format(Locale.ROOT, "%.2fx", v),
                v -> { config.pingScale = PingConfig.clampPingScale((float) v); config.save(); }
        ));

        soundVolumeSlider = this.addDrawableChild(new FlatSlider(
            cx - 100, top + 44, 200, 20, "Ping Sound",
                PingConfig.clampSoundVolume(config.pingSoundVolume),
            0.0, 2.0, 0.01,
                v -> v <= 0.005 ? "OFF" : String.format(Locale.ROOT, "%d%%", Math.round(v * 100)),
                v -> { config.pingSoundVolume = PingConfig.clampSoundVolume((float) v); config.save(); }
        ));

        pingDistanceSlider = this.addDrawableChild(new FlatSlider(
            cx - 100, top + 66, 200, 20, "Ping Distance",
            config.isVisiblePingDistanceInfinite() ? 5050.0 : config.visiblePingDistanceLimit(),
            50.0, 5050.0, 50.0,
            v -> v >= 5001.0 ? "Infinite" : String.format(Locale.ROOT, "%.0fm", v),
            v -> {
                config.maxVisiblePingDistanceBlocks = v >= 5001.0 ? -1.0 : PingConfig.clampVisiblePingDistance(v);
                config.save();
            }
        ));

        relayUrlField = new FlatTextFieldWidget(this.textRenderer, cx - 100, top + 106, 200, 20, Text.literal("Relay URL"));
        relayUrlField.setCentered(true);
        relayUrlField.setText(config.relayUrl);
        relayUrlField.setPlaceholder(Text.literal("ws://host:port"));
        relayUrlField.setChangedListener(text -> { config.relayUrl = PingConfig.normalizeRelayUrl(text); config.save(); });
        this.addDrawableChild(relayUrlField);

        showSenderNameToggle = this.addDrawableChild(new FlatButtonWidget(
            cx - 100, top + 130, 200, 20,
                Text.literal("Show Ping Sender Name: " + (config.showSenderName ? "ON" : "OFF")),
                () -> {
                    config.showSenderName = !config.showSenderName;
                    showSenderNameToggle.setMessage(Text.literal("Show Ping Sender Name: " + (config.showSenderName ? "ON" : "OFF")));
                    config.save();
                }
        ));

        this.addDrawableChild(new FlatButtonWidget(cx - 100, top + 156, 200, 20, Text.literal("Back"), this::close));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int cx = this.width / 2;
        int top = this.height / 2 - 90;

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, top - 14, Theme.TEXT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Relay URL"), cx, top + 94, Theme.TEXT_DIM);
    }

    @Override
    public void close() {
        saveSettings();
        super.close();
    }

    private void saveSettings() {
        config.pingLifetimeSeconds = PingConfig.clampLifetimeSeconds((int) Math.round(lifetimeSlider.getRealValue()));
        config.pingScale = PingConfig.clampPingScale((float) sizeSlider.getRealValue());
        config.pingSoundVolume = PingConfig.clampSoundVolume((float) soundVolumeSlider.getRealValue());
        double pingDistance = pingDistanceSlider.getRealValue();
        config.maxVisiblePingDistanceBlocks = pingDistance >= 5001.0
            ? -1.0
            : PingConfig.clampVisiblePingDistance(pingDistance);
        config.relayUrl = PingConfig.normalizeRelayUrl(relayUrlField.getText());
        config.save();
    }

    /**
     * Flat-styled slider: semi-transparent track, teal fill + knob, centered text.
     */
    private static class FlatSlider extends SliderWidget {
        private final String label;
        private final double min, max, step;
        private final Function<Double, String> valueFormatter;
        private final DoubleConsumer onValueChanged;

        FlatSlider(int x, int y, int w, int h, String label, double initial,
                   double min, double max, double step,
                   Function<Double, String> valueFormatter, DoubleConsumer onValueChanged) {
            super(x, y, w, h, Text.empty(), normalize(initial, min, max));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.valueFormatter = valueFormatter;
            this.onValueChanged = onValueChanged;
            this.value = normalize(snap(getRealValue()), min, max);
            updateMessage();
        }

        double getRealValue() {
            return min + (max - min) * this.value;
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.literal(label + ": " + valueFormatter.apply(snap(getRealValue()))));
        }

        @Override
        protected void applyValue() {
            double snapped = snap(getRealValue());
            this.value = normalize(snapped, min, max);
            onValueChanged.accept(snapped);
            updateMessage();
        }

        @Override
        public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            int x1 = getX(), y1 = getY();
            int x2 = x1 + getWidth(), y2 = y1 + getHeight();

            // Track background
            context.fill(x1, y1, x2, y2, isHovered() ? Theme.BG_HOVERED : Theme.BG_DEFAULT);

            // Filled portion
            int fillW = (int) (this.value * getWidth());
            context.fill(x1, y1, x1 + fillW, y2, Theme.SLIDER_FILL);

            // Knob
            int knobX = x1 + (int) (this.value * (getWidth() - 6));
            context.fill(knobX, y1, knobX + 6, y2, Theme.SLIDER_KNOB);

            // Focus/hover border
            if (isFocused() || isHovered()) {
                Theme.drawBorder(context, x1, y1, x2, y2, Theme.BORDER);
            }

            // Centered label text
            context.drawCenteredTextWithShadow(
                    MinecraftClient.getInstance().textRenderer,
                    getMessage(),
                    x1 + getWidth() / 2,
                    y1 + (getHeight() - 8) / 2,
                    Theme.TEXT);
        }

        private double snap(double v) {
            return min + Math.round((v - min) / step) * step;
        }

        private static double normalize(double v, double min, double max) {
            return max <= min ? 0.0 : Math.max(0.0, Math.min(1.0, (v - min) / (max - min)));
        }
    }
}
