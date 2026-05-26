package de.mikov.mcping.forge189;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
public final class PingStore {
    private static final long PING_LIFETIME_MS = 8000L;
    private final List<PingRecord> pings = new ArrayList<PingRecord>();
    public void add(double x, double y, double z) {
        pings.add(new PingRecord(x, y, z, System.currentTimeMillis()));
    }
    public List<PingRecord> snapshotAndPurge() {
        long now = System.currentTimeMillis();
        Iterator<PingRecord> it = pings.iterator();
        while (it.hasNext()) {
            PingRecord record = it.next();
            if (now - record.createdAtMs > PING_LIFETIME_MS) {
                it.remove();
            }
        }
        return new ArrayList<PingRecord>(pings);
    }
}
