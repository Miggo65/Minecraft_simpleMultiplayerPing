package de.mikov.mcping;

import net.minecraft.world.phys.Vec3;

public record PingRecord(
        String sender,
        Vec3 position,
    String serverId,
        String dimension,
    PingType type,
        long expiresAtMs
) {
    public boolean expired(long nowMs) {
        return nowMs >= expiresAtMs;
    }
}
