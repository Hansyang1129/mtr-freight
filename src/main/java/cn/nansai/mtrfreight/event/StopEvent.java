package cn.nansai.mtrfreight.event;

/** Immutable data captured on the MTR simulation thread. */
public record StopEvent(
        long vehicleId,
        String dimension,
        long routeId,
        long stationId,
        long platformId,
        int pathIndex,
        int routeStopIndex,
        long departureIndex,
        int carCount,
        boolean terminating,
        String routeName
) {
}
