package de.mikov.mcping.forge189;
public final class PingRecord {
    public final double x;
    public final double y;
    public final double z;
    public final long createdAtMs;
    public PingRecord(double x, double y, double z, long createdAtMs) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.createdAtMs = createdAtMs;
    }
}
