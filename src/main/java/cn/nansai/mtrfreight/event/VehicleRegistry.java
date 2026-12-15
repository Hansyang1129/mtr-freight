package cn.nansai.mtrfreight.event;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Last-seen vehicle snapshots published by the simulation thread. */
public final class VehicleRegistry {
    private static final Map<Long, Seen> SEEN = new ConcurrentHashMap<>();
    private static volatile long lastSnapshotAt;

    private VehicleRegistry() {
    }

    public static void seen(long vehicleId, String dimension, boolean onRoute, long routeId, long now) {
        SEEN.put(vehicleId, new Seen(dimension, onRoute, routeId, now));
    }

    public static Seen get(long vehicleId) {
        return SEEN.get(vehicleId);
    }

    public static long lastSnapshotAt() {
        return lastSnapshotAt;
    }

    public static void markSnapshot(long now) {
        lastSnapshotAt = now;
    }

    public static boolean hasSnapshot() {
        return lastSnapshotAt > 0;
    }

    public static void prune(long now) {
        SEEN.entrySet().removeIf(entry -> now - entry.getValue().lastSeen() > 300_000L);
    }

    public static void clear() {
        SEEN.clear();
        lastSnapshotAt = 0;
    }

    public record Seen(String dimension, boolean onRoute, long routeId, long lastSeen) {
    }
}
