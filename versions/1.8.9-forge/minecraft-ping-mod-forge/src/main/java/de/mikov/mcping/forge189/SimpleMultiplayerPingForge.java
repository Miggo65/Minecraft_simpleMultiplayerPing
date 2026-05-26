package de.mikov.mcping.forge189;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
@Mod(modid = SimpleMultiplayerPingForge.MODID, name = SimpleMultiplayerPingForge.NAME, version = SimpleMultiplayerPingForge.VERSION, clientSideOnly = true)
public final class SimpleMultiplayerPingForge {
    public static final String MODID = "minecraft_ping_mod";
    public static final String NAME = "SimpleMultiplayerPing Forge 1.8.9";
    public static final String VERSION = "0.1.0";
    @EventHandler
    public void init(FMLInitializationEvent event) {
        PingStore pingStore = new PingStore();
        ClientEvents clientEvents = new ClientEvents(pingStore);
        ClientRegistry.registerKeyBinding(clientEvents.pingKey());
        MinecraftForge.EVENT_BUS.register(clientEvents);
    }
}
