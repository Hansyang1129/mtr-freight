package cn.nansai.mtrfreight.mtr;

import org.mtr.core.data.Depot;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;

import java.util.ArrayList;
import java.util.List;

/**
 * Computes route-stop distances from MTR's generated depot path.
 *
 * <p>MTR builds {@code Depot.path} as one continuous path through every route
 * platform assigned to the depot, in the same order as {@code platformsInRoute}.
 * Each platform after the first is the last segment of one pathfinding leg and
 * carries that platform's id and stop index; the first platform is the first
 * segment of the path (untagged) ending where its stop is positioned. Summing
 * the actual rail lengths of those segments gives the true rail distance along
 * the route rather than the straight-line distance between station centers.</p>
 */
final class RailRouteDistance {
    private RailRouteDistance() {
    }

    /**
     * @param route                    target route
     * @param stopRoutePlatformIndices index in {@code route.getRoutePlatforms()}
     *                                 corresponding to each freight stop, in order
     * @return cumulative rail distance in meters from the route's first platform
     * stop to each requested stop, or {@code null} when no depot has a valid
     * generated path covering the route
     */
    static double[] stopDistances(Route route, int[] stopRoutePlatformIndices) {
        if (route == null || stopRoutePlatformIndices == null || stopRoutePlatformIndices.length == 0) {
            return null;
        }
        for (Depot depot : route.depots) {
            final double[] distances = stopDistances(route, depot, stopRoutePlatformIndices);
            if (distances != null) {
                return distances;
            }
        }
        return null;
    }

    private static double[] stopDistances(Route route, Depot depot, int[] stopRoutePlatformIndices) {
        if (depot == null) {
            return null;
        }
        final List<PathData> path = depot.getPath();
        if (path == null || path.isEmpty()) {
            return null;
        }

        // Rebuild Depot.platformsInRoute exactly like Depot.writeRouteCache.
        final List<Long> platformIds = new ArrayList<>();
        int[] routePlatformToSequence = null;
        long previousPlatformId = 0L;
        int sequenceIndex = -1;
        for (Route depotRoute : depot.routes) {
            if (depotRoute == null) {
                continue;
            }
            final boolean target = depotRoute.getId() == route.getId();
            final List<RoutePlatformData> routePlatforms = depotRoute.getRoutePlatforms();
            final int[] mapping = target ? new int[routePlatforms.size()] : null;
            for (int i = 0; i < routePlatforms.size(); i++) {
                final RoutePlatformData routePlatform = routePlatforms.get(i);
                final Platform platform = routePlatform == null ? null : routePlatform.getPlatform();
                if (platform == null) {
                    if (mapping != null) {
                        mapping[i] = -1;
                    }
                    continue;
                }
                final long platformId = platform.getId();
                if (platformId == previousPlatformId) {
                    if (mapping != null) {
                        mapping[i] = sequenceIndex;
                    }
                    continue;
                }
                platformIds.add(platformId);
                previousPlatformId = platformId;
                sequenceIndex++;
                if (mapping != null) {
                    mapping[i] = sequenceIndex;
                }
            }
            if (target) {
                routePlatformToSequence = mapping;
            }
        }
        if (routePlatformToSequence == null) {
            return null;
        }

        final int platformCount = platformIds.size();
        if (platformCount < 2) {
            return null;
        }
        final double[] sequenceStopDistances = new double[platformCount];
        boolean seenFirstSegment = false;
        int nextStopIndex = 1;
        double cumulative = 0.0D;
        for (int i = 0; i < path.size(); i++) {
            final PathData pathData = path.get(i);
            if (pathData == null) {
                return null;
            }
            final double length = pathData.getRailLength();
            if (!Double.isFinite(length) || length < 0.0D) {
                return null;
            }
            cumulative += length;
            if (!seenFirstSegment) {
                seenFirstSegment = true;
                // The path starts with the first platform's rail; its far end is stop 0.
                sequenceStopDistances[0] = cumulative;
            }
            final long savedRailBaseId = pathData.getSavedRailBaseId();
            if (savedRailBaseId != 0L) {
                if (nextStopIndex >= platformCount || savedRailBaseId != platformIds.get(nextStopIndex)) {
                    return null;
                }
                sequenceStopDistances[nextStopIndex] = cumulative;
                nextStopIndex++;
            }
        }
        if (!seenFirstSegment || nextStopIndex != platformCount || !(cumulative > 0.0D)) {
            return null;
        }

        final double[] result = new double[stopRoutePlatformIndices.length];
        double previousDistance = -1.0D;
        for (int i = 0; i < stopRoutePlatformIndices.length; i++) {
            final int routePlatformIndex = stopRoutePlatformIndices[i];
            if (routePlatformIndex < 0 || routePlatformIndex >= routePlatformToSequence.length) {
                return null;
            }
            final int sequence = routePlatformToSequence[routePlatformIndex];
            if (sequence < 0 || sequence >= platformCount) {
                return null;
            }
            final double distance = sequenceStopDistances[sequence];
            if (!Double.isFinite(distance) || distance < 0.0D) {
                return null;
            }
            if (i > 0 && distance < previousDistance - 0.001D) {
                return null;
            }
            result[i] = distance;
            previousDistance = distance;
        }
        return result;
    }
}
