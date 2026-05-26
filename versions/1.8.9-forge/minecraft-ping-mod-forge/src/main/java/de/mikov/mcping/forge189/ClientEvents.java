package de.mikov.mcping.forge189;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import java.util.List;
public final class ClientEvents {
    private static final String KEY_CATEGORY = "key.categories.mcping";
    private static final KeyBinding PING_KEY = new KeyBinding("key.mcping.ping", -100 + Mouse.BUTTON2, KEY_CATEGORY);
    private static final ResourceLocation PING_SOUND = new ResourceLocation(SimpleMultiplayerPingForge.MODID, "ping");
    private final PingStore pingStore;
    public ClientEvents(PingStore pingStore) {
        this.pingStore = pingStore;
    }
    public KeyBinding pingKey() {
        return PING_KEY;
    }
    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        handlePingInput();
    }

    @SubscribeEvent
    public void onMouseInput(InputEvent.MouseInputEvent event) {
        handlePingInput();
    }

    private void handlePingInput() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        while (PING_KEY.isPressed()) {
            MovingObjectPosition hit = mc.objectMouseOver;
            if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
                continue;
            }
            BlockPos pos = hit.getBlockPos();
            double x = pos.getX() + 0.5D;
            double y = pos.getY() + 1.01D;
            double z = pos.getZ() + 0.5D;
            pingStore.add(x, y, z);
            playPingSound(mc, x, y, z);
        }
    }
    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        double camX = mc.getRenderManager().viewerPosX;
        double camY = mc.getRenderManager().viewerPosY;
        double camZ = mc.getRenderManager().viewerPosZ;
        List<PingRecord> pings = pingStore.snapshotAndPurge();
        if (pings.isEmpty()) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.disableCull();
        GL11.glLineWidth(2.0F);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        for (PingRecord ping : pings) {
            double x = ping.x - camX;
            double y = ping.y - camY;
            double z = ping.z - camZ;
            double s = 0.4D;
            line(wr, x - s, y, z, x + s, y, z);
            line(wr, x, y, z - s, x, y, z + s);
            line(wr, x, y + s, z, x, y - s, z);
        }
        tess.draw();
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.enableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }
    private static void line(WorldRenderer wr, double x1, double y1, double z1, double x2, double y2, double z2) {
        wr.pos(x1, y1, z1).color(255, 70, 70, 220).endVertex();
        wr.pos(x2, y2, z2).color(255, 70, 70, 220).endVertex();
    }
    private static void playPingSound(Minecraft mc, double x, double y, double z) {
        double dx = mc.thePlayer.posX - x;
        double dy = mc.thePlayer.posY - y;
        double dz = mc.thePlayer.posZ - z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double maxDistance = 64.0D;
        if (distance > maxDistance) {
            return;
        }
        float attenuation = 1.0F - (float) (distance / maxDistance);
        float volume = 0.35F + (0.65F * attenuation);
        // World sound keeps positional/directional audio in Forge 1.8.9.
        mc.theWorld.playSound(x, y, z, SimpleMultiplayerPingForge.MODID + ":ping", volume, 1.0F, false);
        // A quiet UI layer softens extreme back attenuation without killing direction.
        mc.getSoundHandler().playSound(PositionedSoundRecord.create(PING_SOUND, 0.12F * volume));
    }
}
