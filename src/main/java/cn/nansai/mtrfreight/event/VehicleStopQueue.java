package cn.nansai.mtrfreight.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The only bridge from the MTR simulation thread to the server thread. It holds
 * primitive ids only; no world, block entity, player or SavedData is touched
 * from the simulation thread.
 */
public final class VehicleStopQueue {
    /**
     * Deduplicate within one departure. MTR can call simulateStopped repeatedly
     * while a train dwells, and during simulation catch-up it can emit terminal
     * and platform events for the same stop back to back. The departure index is
     * stable for one departure and changes for the next one, so it distinguishes
     * a real second visit to a loop station from speed oscillation at one stop.
     */
    private static final ConcurrentHashMap<Long, RecentDeparture> RECENT_STOPS = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<StopEvent> QUEUE = new ConcurrentLinkedQueue<>();

    private VehicleStopQueue() {
    }

    public static boolean offerStop(StopEvent event) {
        final RecentDeparture recent = RECENT_STOPS.compute(event.vehicleId(), (id, current) ->
                current == null || current.departureIndex != event.departureIndex()
                        ? new RecentDeparture(event.departureIndex())
                        : current);
        final StopKey key = new StopKey(event.stationId(), event.platformId(), event.routeStopIndex());
        if (!recent.keys.add(key)) {
            return false;
        }
        QUEUE.offer(event);
        return true;
    }

    public static List<StopEvent> drain(int max) {
        final List<StopEvent> result = new ArrayList<>();
        for (int i = 0; i < max; i++) {
            final StopEvent event = QUEUE.poll();
            if (event == null) {
                break;
            }
            result.add(event);
        }
        return result;
    }

    public static void clear() {
        QUEUE.clear();
        RECENT_STOPS.clear();
    }

    private static final class RecentDeparture {
        private final long departureIndex;
        private final Set<StopKey> keys = ConcurrentHashMap.newKeySet();

        private RecentDeparture(long departureIndex) {
            this.departureIndex = departureIndex;
        }
    }

    private record StopKey(long stationId, long platformId, int routeStopIndex) {
    }
}
