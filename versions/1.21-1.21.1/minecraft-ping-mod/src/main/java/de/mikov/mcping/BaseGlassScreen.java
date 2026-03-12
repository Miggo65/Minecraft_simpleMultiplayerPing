package de.mikov.mcping;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Base screen for all mod settings screens.
 * Vanilla Screen.render() handles the darkened/blurred background automatically.
 */
public abstract class BaseGlassScreen extends Screen {
    protected final Screen parent;

    protected BaseGlassScreen(Text title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }
}
