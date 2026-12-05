package de.mikov.mcping;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.minecraft.client.gui.screens.Screen;

public class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<Screen> getModConfigScreenFactory() {
        return parent -> {
            PingClientMod mod = PingClientMod.instance();
            if (mod == null || mod.config() == null) {
                return parent;
            }
            return new MainSettingsScreen(parent, mod.config(), mod.getPartyState(), mod.getRelayClient());
        };
    }
}
