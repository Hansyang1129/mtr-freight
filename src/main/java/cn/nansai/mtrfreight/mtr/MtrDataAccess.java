package cn.nansai.mtrfreight.mtr;

import cn.nansai.mtrfreight.MtrFreight;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.mtr.core.data.Platform;
import org.mtr.core.data.Position;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.core.data.Station;
import org.mtr.core.simulation.Simulator;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only access to MTR's live simulation data. All methods must be called
 * from the server thread. MTRFares uses the same reflection bridge, so this is
 * known to work with MTR 4.0.x.
 */
public final class MtrDataAccess {
    private static final long GROUP_CACHE_MILLIS = 1000L;
    private static final Map<String, GroupCache> GROUP_CACHE = new HashMap<>();
    private static Field mainField;
    private static Field simulatorsField;
    private static boolean unavailable;

    private MtrDataAccess() {
    }

    public static String dimensionString(ServerLevel level) {
        return level.dimension().location().getNamespace() + "/" + level.dimension().location().getPath();
    }

    public static Simulator getSimulator(ServerLevel level) {
        if (unavailable) {
            return null;
        }
        try {
            if (mainField == null) {
                final Class<?> initClass = Class.forName("org.mtr.mod.Init");
                mainField = initClass.getDeclaredField("main");
                mainField.setAccessible(true);
            }
            final Object main = mainField.get(null);
            if (main == null) {
                return null;
            }
            if (simulatorsField == null) {
                simulatorsField = main.getClass().getDeclaredField("simulators");
                simulatorsField.setAccessible(true);
            }
            final Object simulators = simulatorsField.get(main);
            if (!(simulators instanceof Iterable<?> iterable)) {
                return null;
            }
            final String wanted = dimensionString(level);
            for (Object value : iterable) {
                if (value instanceof Simulator simulator && wanted.equals(simulator.dimension)) {
                    return simulator;
                }
            }
            return null;
        } catch (Throwable throwable) {
            unavailable = true;
            MtrFreight.LOGGER.warn("Unable to access MTR simulation data; freight planning will be unavailable", throwable);
            return null;
        }
    }

    public static StationInfo resolveStation(ServerLevel level, BlockPos pos) {
        final Simulator simulator = getSimulator(level);
        if (simulator == null) {
            return null;
        }
        final Position position = new Position(pos.getX(), pos.getY(), pos.getZ());
        Station best = null;
        double bestDistance = Double.MAX_VALUE;
        try {
            for (Station station : simulator.stations) {
                if (!station.isValid() || !station.inArea(position)) {
                    continue;
                }
                final Position center = station.getCenter();
                final double dx = center.getX() - pos.getX();
                final double dy = center.getY() - pos.getY();
                final double dz = center.getZ() - pos.getZ();
                final double distance = dx * dx + dy * dy + dz * dz;
                if (distance < bestDistance) {
                    best = station;
                    bestDistance = distance;
                }
            }
        } catch (Throwable throwable) {
            MtrFreight.LOGGER.debug("Could not resolve station at {}", pos, throwable);
            return null;
        }
        return best == null ? null : stationInfo(best);
    }

    public static StationInfo getStation(ServerLevel level, long stationId) {
        final Simulator simulator = getSimulator(level);
        if (simulator == null) {
            return null;
        }
        final Station station = simulator.stationIdMap.get(stationId);
        return station == null ? null : stationInfo(station);
    }

    public static long stationIdForPlatform(ServerLevel level, long platformId) {
        final Simulator simulator = getSimulator(level);
        if (simulator == null) {
            return 0;
        }
        final Platform platform = simulator.platformIdMap.get(platformId);
        return platform != null && platform.area != null ? platform.area.getId() : 0;
    }

    /**
     * Stations whose bounding boxes intersect are considered connected by MTR
     * itself ({@link Station#connectedStations}). A large interchange is often
     * built from several such station areas, with each line using a different
     * platform in a different area. Freight must treat the whole connected
     * group as one transfer point, exactly like MTR does for passengers.
     *
     * <p>The grouping is cached briefly because it is consulted for every
     * station stop and every pending package.</p>
     */
    public static StationGrouping stationGrouping(ServerLevel level) {
        final Simulator simulator = getSimulator(level);
        if (simulator == null) {
            return StationGrouping.EMPTY;
        }
        final String key = simulator.dimension;
        final long now = System.currentTimeMillis();
        final GroupCache cached = GROUP_CACHE.get(key);
        if (cached != null && cached.simulator == simulator && now - cached.createdAt < GROUP_CACHE_MILLIS
                && cached.stationCount == simulator.stations.size()) {
            return cached.grouping;
        }
        final StationGrouping grouping = buildStationGrouping(simulator);
        GROUP_CACHE.put(key, new GroupCache(simulator, now, simulator.stations.size(), grouping));
        return grouping;
    }

    public static long canonicalStation(ServerLevel level, long stationId) {
        return stationId == 0 ? 0 : stationGrouping(level).canonical(stationId);
    }

    public static boolean sameStation(ServerLevel level, long first, long second) {
        if (first == second) {
            return true;
        }
        return first != 0 && second != 0 && stationGrouping(level).canonical(first) == stationGrouping(level).canonical(second);
    }

    private static StationGrouping buildStationGrouping(Simulator simulator) {
        final Map<Long, Long> parent = new HashMap<>();
        for (Station station : simulator.stations) {
            if (station.isValid()) {
                parent.put(station.getId(), station.getId());
            }
        }
        for (Station station : simulator.stations) {
            if (!station.isValid()) {
                continue;
            }
            final long stationId = station.getId();
            for (Station connected : station.connectedStations) {
                if (connected == null || !connected.isValid()) {
                    continue;
                }
                final long connectedId = connected.getId();
                parent.putIfAbsent(connectedId, connectedId);
                union(parent, stationId, connectedId);
            }
        }
        final Map<Long, Long> canonical = new HashMap<>();
        final Map<Long, List<Long>> members = new HashMap<>();
        for (long stationId : parent.keySet()) {
            final long root = find(parent, stationId);
            canonical.put(stationId, root);
            members.computeIfAbsent(root, ignored -> new ArrayList<>()).add(stationId);
        }
        return new StationGrouping(canonical, members);
    }

    private static long find(Map<Long, Long> parent, long stationId) {
        long root = stationId;
        while (true) {
            final Long next = parent.get(root);
            if (next == null || next == root) {
                break;
            }
            root = next;
        }
        long current = stationId;
        while (current != root) {
            final Long next = parent.get(current);
            if (next == null) {
                break;
            }
            parent.put(current, root);
            current = next;
        }
        return root;
    }

    private static void union(Map<Long, Long> parent, long first, long second) {
        final long firstRoot = find(parent, first);
        final long secondRoot = find(parent, second);
        if (firstRoot == secondRoot) {
            return;
        }
        if (firstRoot < secondRoot) {
            parent.put(secondRoot, firstRoot);
        } else {
            parent.put(firstRoot, secondRoot);
        }
    }

    /** Immutable view of the connected-station equivalence classes. */
    public static final class StationGrouping {
        public static final StationGrouping EMPTY = new StationGrouping(Map.of(), Map.of());

        private final Map<Long, Long> canonical;
        private final Map<Long, List<Long>> members;

        private StationGrouping(Map<Long, Long> canonical, Map<Long, List<Long>> members) {
            this.canonical = canonical;
            this.members = members;
        }

        public long canonical(long stationId) {
            return stationId == 0 ? 0 : canonical.getOrDefault(stationId, stationId);
        }

        public List<Long> members(long stationId) {
            final long root = canonical(stationId);
            final List<Long> list = members.get(root);
            return list == null ? List.of(root) : list;
        }

        public boolean same(long first, long second) {
            return first == second || (first != 0 && second != 0 && canonical(first) == canonical(second));
        }
    }

    private record GroupCache(Simulator simulator, long createdAt, int stationCount, StationGrouping grouping) {
    }

    public static Route getRoute(ServerLevel level, long routeId) {
        final Simulator simulator = getSimulator(level);
        return simulator == null ? null : simulator.routeIdMap.get(routeId);
    }

    public static List<RouteInfo> getRoutes(ServerLevel level) {
        final Simulator simulator = getSimulator(level);
        final List<RouteInfo> result = new ArrayList<>();
        if (simulator == null) {
            return result;
        }
        try {
            for (Route route : simulator.routes) {
                final RouteInfo info = routeInfo(route);
                if (info != null) {
                    result.add(info);
                }
            }
        } catch (Throwable throwable) {
            MtrFreight.LOGGER.debug("Could not read MTR routes", throwable);
        }
        return result;
    }

    public static RouteInfo routeInfo(Route route) {
        if (route == null) {
            return null;
        }
        final List<RouteStop> stops = new ArrayList<>();
        final List<Integer> stopRoutePlatformIndices = new ArrayList<>();
        try {
            final List<RoutePlatformData> routePlatforms = route.getRoutePlatforms();
            for (int routePlatformIndex = 0; routePlatformIndex < routePlatforms.size(); routePlatformIndex++) {
                final RoutePlatformData routePlatform = routePlatforms.get(routePlatformIndex);
                final Platform platform = routePlatform == null ? null : routePlatform.getPlatform();
                if (platform == null || platform.area == null || !platform.area.isValid()) {
                    continue;
                }
                final Station station = platform.area;
                final Position center = station.getCenter();
                final long stationId = station.getId();
                if (!stops.isEmpty() && stops.get(stops.size() - 1).stationId() == stationId) {
                    continue;
                }
                stops.add(new RouteStop(stationId, platform.getId(), station.getName(), station.getZone1(),
                        center.getX(), center.getY(), center.getZ(), Double.NaN));
                stopRoutePlatformIndices.add(routePlatformIndex);
            }
        } catch (Throwable throwable) {
            MtrFreight.LOGGER.debug("Could not read stops for route {}", route.getId(), throwable);
            return null;
        }
        if (stops.isEmpty()) {
            return null;
        }
        try {
            final int[] indices = new int[stopRoutePlatformIndices.size()];
            for (int i = 0; i < indices.length; i++) {
                indices[i] = stopRoutePlatformIndices.get(i);
            }
            final double[] distances = RailRouteDistance.stopDistances(route, indices);
            if (distances != null && distances.length == stops.size()) {
                for (int i = 0; i < stops.size(); i++) {
                    final RouteStop stop = stops.get(i);
                    stops.set(i, new RouteStop(stop.stationId(), stop.platformId(), stop.stationName(), stop.zone(),
                            stop.x(), stop.y(), stop.z(), distances[i]));
                }
            } else {
                MtrFreight.LOGGER.debug("No generated MTR depot path for route {}; freight distance falls back to straight-line",
                        route.getId());
            }
        } catch (Throwable throwable) {
            MtrFreight.LOGGER.debug("Could not compute rail distance for route {}", route.getId(), throwable);
        }
        final String type = route.getRouteType() == null ? "NORMAL" : route.getRouteType().name();
        final boolean circular = route.getCircularState() != Route.CircularState.NONE;
        return new RouteInfo(route.getId(), route.getName(), route.getRouteNumber(), route.getHexId(), type, circular, stops);
    }

    public static List<StationInfo> getStations(ServerLevel level) {
        final Simulator simulator = getSimulator(level);
        final List<StationInfo> result = new ArrayList<>();
        if (simulator == null) {
            return result;
        }
        try {
            for (Station station : simulator.stations) {
                if (station.isValid()) {
                    result.add(stationInfo(station));
                }
            }
        } catch (Throwable throwable) {
            MtrFreight.LOGGER.debug("Could not read MTR stations", throwable);
        }
        result.sort(java.util.Comparator.comparing(StationInfo::name, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private static StationInfo stationInfo(Station station) {
        final Position center = station.getCenter();
        return new StationInfo(station.getId(), station.getName(), station.getZone1(),
                center.getX(), center.getY(), center.getZ());
    }

    public record StationInfo(long id, String name, long zone, double x, double y, double z) {
    }

    /**
     * @param routeDistanceMeters cumulative rail distance from the route's first
     *                            stop to this stop, or {@code NaN} when MTR has no
     *                            generated depot path for the route
     */
    public record RouteStop(long stationId, long platformId, String stationName, long zone, double x, double y, double z,
                            double routeDistanceMeters) {
    }

    public record RouteInfo(long routeId, String name, String number, String hexId, String routeTypeName,
                            boolean circular, List<RouteStop> stops) {
    }
}
