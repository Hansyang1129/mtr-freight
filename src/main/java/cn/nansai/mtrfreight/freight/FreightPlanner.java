package cn.nansai.mtrfreight.freight;

import cn.nansai.mtrfreight.FreightConfig;
import cn.nansai.mtrfreight.fare.FareProvider;
import cn.nansai.mtrfreight.fare.FareService;
import cn.nansai.mtrfreight.fare.FreightPricing;
import cn.nansai.mtrfreight.mtr.MtrDataAccess;
import net.minecraft.server.level.ServerLevel;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;

/**
 * Builds the freight graph from enabled routes and container stations and runs
 * a bounded cheapest-plan search. All methods are server-thread only.
 */
public final class FreightPlanner {
    private static final long PLAN_TTL_MS = 5 * 60 * 1000L;
    private static final long CATALOG_TTL_MS = 30 * 1000L;

    private static long revision = 1;
    private static final Map<Long, PlanQuote> PLAN_CACHE = new HashMap<>();
    private static final Map<String, CatalogCache> CATALOG_CACHE = new HashMap<>();

    private FreightPlanner() {
    }

    public static long revision() {
        return revision;
    }

    public static void invalidate() {
        revision++;
        PLAN_CACHE.clear();
        CATALOG_CACHE.clear();
    }

    public static PlanQuote getCachedPlan(long planId) {
        final PlanQuote quote = PLAN_CACHE.get(planId);
        if (quote == null || quote.revision() != revision || System.currentTimeMillis() - quote.createdAt() > PLAN_TTL_MS) {
            PLAN_CACHE.remove(planId);
            return null;
        }
        return quote;
    }

    public static List<PlanQuote> findPlans(ServerLevel level, long originStationId, long destinationStationId,
                                            int limit, double fareMultiplier) {
        final FreightConfig config = FreightConfig.get();
        return search(level, originStationId, destinationStationId, limit,
                config.maxSearchNodes, config.searchTimeMs, true, fareMultiplier);
    }

    public static Catalog buildCatalog(ServerLevel level, long originStationId, double fareMultiplier) {
        final String dimension = MtrDataAccess.dimensionString(level);
        final String cacheKey = dimension + "/" + originStationId + "/" + fareMultiplier;
        final CatalogCache cached = CATALOG_CACHE.get(cacheKey);
        if (cached != null && cached.revision == revision && System.currentTimeMillis() - cached.createdAt < CATALOG_TTL_MS) {
            return cached.catalog;
        }
        final FreightState state = FreightState.get(level);
        final MtrDataAccess.StationGrouping grouping = MtrDataAccess.stationGrouping(level);
        final long originGroup = grouping.canonical(originStationId);
        final Set<Long> containerGroups = state.containerStationGroups(level, dimension);
        final Map<Long, List<Edge>> graph = buildGraph(level, dimension, containerGroups, fareMultiplier);
        final Set<Long> touched = new HashSet<>(graph.keySet());
        for (List<Edge> edges : graph.values()) {
            for (Edge edge : edges) {
                touched.add(edge.alightGroup());
            }
        }
        final List<CatalogEntry> entries = new ArrayList<>();
        for (MtrDataAccess.StationInfo station : stationList(level)) {
            final long stationGroup = grouping.canonical(station.id());
            if (stationGroup == originGroup) {
                entries.add(new CatalogEntry(station.id(), station.name(), station.zone(), station.x(), station.y(), station.z(),
                        CatalogStatus.SELF, 0, 0, false));
                continue;
            }
            if (!containerGroups.contains(stationGroup)) {
                entries.add(new CatalogEntry(station.id(), station.name(), station.zone(), station.x(), station.y(), station.z(),
                        CatalogStatus.NO_CONTAINER, 0, 0, false));
                continue;
            }
            if (!touched.contains(stationGroup)) {
                entries.add(new CatalogEntry(station.id(), station.name(), station.zone(), station.x(), station.y(), station.z(),
                        CatalogStatus.NO_FREIGHT_ROUTE, 0, 0, false));
                continue;
            }
            final List<PlanQuote> plans = search(level, originStationId, station.id(), 1, 3000, 25, false, graph, fareMultiplier);
            if (plans.isEmpty()) {
                entries.add(new CatalogEntry(station.id(), station.name(), station.zone(), station.x(), station.y(), station.z(),
                        CatalogStatus.UNREACHABLE, 0, 0, false));
            } else {
                final PlanQuote best = plans.get(0);
                entries.add(new CatalogEntry(station.id(), station.name(), station.zone(), station.x(), station.y(), station.z(),
                        best.segments().size() <= 1 ? CatalogStatus.DIRECT : CatalogStatus.TRANSFER,
                        best.totalFareCents(), Math.max(0, best.segments().size() - 1), best.fareKnown()));
            }
        }
        entries.sort(Comparator
                .comparingInt((CatalogEntry entry) -> entry.status().ordinal())
                .thenComparingInt(CatalogEntry::minFareCents)
                .thenComparing(CatalogEntry::name, String.CASE_INSENSITIVE_ORDER));
        final Catalog catalog = new Catalog(revision, entries);
        CATALOG_CACHE.put(cacheKey, new CatalogCache(revision, System.currentTimeMillis(), catalog));
        return catalog;
    }

    private static List<MtrDataAccess.StationInfo> stationList(ServerLevel level) {
        return MtrDataAccess.getStations(level);
    }

    private static Map<Long, List<Edge>> buildGraph(ServerLevel level, String dimension, Set<Long> containerGroups,
                                                    double fareMultiplier) {
        final Map<Long, List<Edge>> graph = new HashMap<>();
        final Map<String, Edge> deduplicated = new HashMap<>();
        final FreightState state = FreightState.get(level);
        final MtrDataAccess.StationGrouping grouping = MtrDataAccess.stationGrouping(level);
        for (MtrDataAccess.RouteInfo route : MtrDataAccess.getRoutes(level)) {
            final FreightRoute freightRoute = state.route(dimension, route.routeId());
            if (freightRoute == null || !freightRoute.enabled) {
                continue;
            }
            final boolean customPricing = freightRoute.customPricing;
            final FreightPricing.RoutePricing pricing = freightRoute.pricing();
            final List<MtrDataAccess.RouteStop> stops = route.stops();
            for (int i = 0; i < stops.size(); i++) {
                final MtrDataAccess.RouteStop board = stops.get(i);
                final long boardGroup = grouping.canonical(board.stationId());
                if (!containerGroups.contains(boardGroup)) {
                    continue;
                }
                for (int j = i + 1; j < stops.size(); j++) {
                    final MtrDataAccess.RouteStop alight = stops.get(j);
                    final long alightGroup = grouping.canonical(alight.stationId());
                    if (boardGroup == alightGroup || !containerGroups.contains(alightGroup)) {
                        continue;
                    }
                    final String key = route.routeId() + "|" + boardGroup + "|" + alightGroup;
                    final double distance = distanceAlong(stops, i, j);
                    final FareProvider.Quote quote = FareService.quote(level, route, i, j, distance,
                            customPricing, fareMultiplier, pricing);
                    final int fare = quote.known() ? quote.cents() : 0;
                    final Edge candidate = new Edge(route.routeId(), route.name(), route.number(), route.hexId(), route.routeTypeName(),
                            board.stationId(), alight.stationId(), boardGroup, alightGroup,
                            board.stationName(), alight.stationName(),
                            i, j, fare, quote.known(), distance, quote.breakdown());
                    final Edge existing = deduplicated.get(key);
                    if (existing == null || candidate.fareCents() < existing.fareCents()) {
                        deduplicated.put(key, candidate);
                    }
                }
            }
        }
        for (Edge edge : deduplicated.values()) {
            graph.computeIfAbsent(edge.boardGroup(), ignored -> new ArrayList<>()).add(edge);
        }
        for (List<Edge> edges : graph.values()) {
            edges.sort(Comparator.comparingInt(Edge::fareCents));
        }
        return graph;
    }

    private static double distanceAlong(List<MtrDataAccess.RouteStop> stops, int from, int to) {
        final double fromRouteDistance = stops.get(from).routeDistanceMeters();
        final double toRouteDistance = stops.get(to).routeDistanceMeters();
        if (Double.isFinite(fromRouteDistance) && Double.isFinite(toRouteDistance) && toRouteDistance >= fromRouteDistance) {
            return toRouteDistance - fromRouteDistance;
        }
        return straightLineDistanceAlong(stops, from, to);
    }

    private static double straightLineDistanceAlong(List<MtrDataAccess.RouteStop> stops, int from, int to) {
        double distance = 0;
        for (int i = from; i < to; i++) {
            final MtrDataAccess.RouteStop a = stops.get(i);
            final MtrDataAccess.RouteStop b = stops.get(i + 1);
            distance += Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
        }
        return distance;
    }

    private static List<PlanQuote> search(ServerLevel level, long origin, long destination, int limit,
                                          int maxNodes, long maxTimeMs, boolean cache, double fareMultiplier) {
        final String dimension = MtrDataAccess.dimensionString(level);
        final Set<Long> containerGroups = FreightState.get(level).containerStationGroups(level, dimension);
        final Map<Long, List<Edge>> graph = buildGraph(level, dimension, containerGroups, fareMultiplier);
        return search(level, origin, destination, limit, maxNodes, maxTimeMs, cache, graph, fareMultiplier);
    }

    private static List<PlanQuote> search(ServerLevel level, long origin, long destination, int limit,
                                          int maxNodes, long maxTimeMs, boolean cache, Map<Long, List<Edge>> graph,
                                          double fareMultiplier) {
        final String dimension = MtrDataAccess.dimensionString(level);
        final List<PlanQuote> result = new ArrayList<>();
        if (origin == 0 || destination == 0) {
            return result;
        }
        final MtrDataAccess.StationGrouping grouping = MtrDataAccess.stationGrouping(level);
        final long originGroup = grouping.canonical(origin);
        final long destinationGroup = grouping.canonical(destination);
        if (originGroup == 0 || destinationGroup == 0 || originGroup == destinationGroup) {
            return result;
        }
        final long startedAt = System.currentTimeMillis();
        final PriorityQueue<Partial> queue = new PriorityQueue<>(Comparator
                .comparingInt(Partial::weight)
                .thenComparingInt(partial -> partial.segments.size())
                .thenComparingDouble(Partial::distance));
        final Set<Long> initialStations = new HashSet<>();
        initialStations.add(originGroup);
        queue.add(new Partial(originGroup, 0, 0, new ArrayList<>(), new HashSet<>(), initialStations, 0, true));
        final Set<String> signatures = new HashSet<>();
        int expanded = 0;
        while (!queue.isEmpty()) {
            if (expanded++ >= maxNodes || System.currentTimeMillis() - startedAt > maxTimeMs) {
                break;
            }
            final Partial partial = queue.poll();
            if (partial.stationId == destinationGroup) {
                final String signature = signature(partial.segments);
                if (signatures.add(signature)) {
                    final boolean fareKnown = partial.fareKnown;
                    final List<PlanSegment> segments = new ArrayList<>(partial.segments);
                    final long planId = planId(origin, destination, segments, fareMultiplier);
                    final PlanQuote quote = new PlanQuote(planId, origin, destination, List.copyOf(segments),
                            partial.fareCents, fareKnown, partial.distance, partial.distance / 720.0,
                            System.currentTimeMillis(), revision, fareMultiplier);
                    result.add(quote);
                    if (cache) {
                        PLAN_CACHE.put(planId, quote);
                    }
                    if (result.size() >= limit) {
                        break;
                    }
                }
                continue;
            }
            if (FreightConfig.get().maxSegments > 0 && partial.segments.size() >= FreightConfig.get().maxSegments) {
                continue;
            }
            for (Edge edge : graph.getOrDefault(partial.stationId, List.of())) {
                if (partial.usedRoutes.contains(edge.routeId()) || partial.usedStations.contains(edge.alightGroup())) {
                    continue;
                }
                final int weight = edge.fareKnown() ? edge.fareCents() : (int) (edge.distanceMeters() * 10);
                if (result.size() >= limit) {
                    final PlanQuote worst = result.get(result.size() - 1);
                    if (partial.fareCents + edge.fareCents() > worst.totalFareCents()) {
                        continue;
                    }
                }
                final PlanSegment segment = new PlanSegment();
                segment.dimension = dimension;
                segment.routeId = edge.routeId();
                segment.routeName = edge.routeName();
                segment.boardStationId = edge.boardStationId();
                segment.alightStationId = edge.alightStationId();
                segment.boardIndex = edge.boardIndex();
                segment.alightIndex = edge.alightIndex();
                segment.boardName = edge.boardName();
                segment.alightName = edge.alightName();
                segment.routeTypeName = edge.routeTypeName();
                segment.routeHexId = edge.routeHexId();
                segment.fareCents = edge.fareCents();
                segment.distanceMeters = edge.distanceMeters();
                final List<PlanSegment> segments = new ArrayList<>(partial.segments);
                segments.add(segment);
                final Set<Long> usedRoutes = new HashSet<>(partial.usedRoutes);
                usedRoutes.add(edge.routeId());
                final Set<Long> usedStations = new HashSet<>(partial.usedStations);
                usedStations.add(edge.alightGroup());
                queue.add(new Partial(edge.alightGroup(), partial.fareCents + edge.fareCents(),
                        partial.weight + weight, segments, usedRoutes, usedStations,
                        partial.distance + edge.distanceMeters(), partial.fareKnown && edge.fareKnown()));
            }
        }
        result.sort(Comparator
                .comparingInt(PlanQuote::totalFareCents)
                .thenComparingDouble(PlanQuote::distanceMeters)
                .thenComparingInt(quote -> quote.segments().size()));
        if (result.size() > limit) {
            result.subList(limit, result.size()).clear();
        }
        return result;
    }

    private static String signature(List<PlanSegment> segments) {
        final StringBuilder builder = new StringBuilder();
        for (PlanSegment segment : segments) {
            builder.append(segment.routeId).append(':').append(segment.boardStationId).append(':')
                    .append(segment.alightStationId).append('|');
        }
        return builder.toString();
    }

    private static long planId(long origin, long destination, List<PlanSegment> segments, double fareMultiplier) {
        final StringBuilder builder = new StringBuilder();
        builder.append(origin).append('|').append(destination).append('|').append(revision)
                .append('|').append(fareMultiplier);
        for (PlanSegment segment : segments) {
            builder.append('|').append(segment.routeId).append(':').append(segment.boardStationId)
                    .append(':').append(segment.alightStationId);
        }
        return UUID.nameUUIDFromBytes(builder.toString().getBytes(StandardCharsets.UTF_8)).getMostSignificantBits();
    }

    public enum CatalogStatus {
        DIRECT,
        TRANSFER,
        UNREACHABLE,
        NO_CONTAINER,
        NO_FREIGHT_ROUTE,
        SELF
    }

    public record CatalogEntry(long stationId, String name, long zone, double x, double y, double z,
                               CatalogStatus status, int minFareCents, int transfers, boolean fareKnown) {
        public boolean selectable() {
            return status == CatalogStatus.DIRECT || status == CatalogStatus.TRANSFER;
        }
    }

    public record Catalog(long revision, List<CatalogEntry> entries) {
    }

    public record PlanQuote(long planId, long originStationId, long destinationStationId, List<PlanSegment> segments,
                            int totalFareCents, boolean fareKnown, double distanceMeters, double durationMinutes,
                            long createdAt, long revision, double fareMultiplier) {
    }

    private record Edge(long routeId, String routeName, String routeNumber, String routeHexId, String routeTypeName,
                        long boardStationId, long alightStationId, long boardGroup, long alightGroup,
                        String boardName, String alightName,
                        int boardIndex, int alightIndex, int fareCents, boolean fareKnown,
                        double distanceMeters, List<String> breakdown) {
    }

    private static final class Partial {
        private final long stationId;
        private final int fareCents;
        private final int weight;
        private final List<PlanSegment> segments;
        private final Set<Long> usedRoutes;
        private final Set<Long> usedStations;
        private final double distance;
        private final boolean fareKnown;

        private Partial(long stationId, int fareCents, int weight, List<PlanSegment> segments,
                        Set<Long> usedRoutes, Set<Long> usedStations, double distance, boolean fareKnown) {
            this.stationId = stationId;
            this.fareCents = fareCents;
            this.weight = weight;
            this.segments = segments;
            this.usedRoutes = usedRoutes;
            this.usedStations = usedStations;
            this.distance = distance;
            this.fareKnown = fareKnown;
        }

        private long stationId() {
            return stationId;
        }

        private int fareCents() {
            return fareCents;
        }

        private int weight() {
            return weight;
        }

        private List<PlanSegment> segments() {
            return segments;
        }

        private Set<Long> usedRoutes() {
            return usedRoutes;
        }

        private Set<Long> usedStations() {
            return usedStations;
        }

        private double distance() {
            return distance;
        }

        private boolean fareKnown() {
            return fareKnown;
        }
    }

    private record CatalogCache(long revision, long createdAt, Catalog catalog) {
    }
}
