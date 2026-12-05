package de.mikov.mcping;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Base screen for all mod settings screens.
 * Vanilla Screen.render() handles the darkened/blurred background automatically.
 */
public abstract class BaseGlassScreen extends Screen {
    protected final Screen parent;

    protected BaseGlassScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
