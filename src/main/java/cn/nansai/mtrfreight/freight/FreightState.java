package cn.nansai.mtrfreight.freight;

import cn.nansai.mtrfreight.FreightConfig;
import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.event.StopEvent;
import cn.nansai.mtrfreight.event.VehicleRegistry;
import cn.nansai.mtrfreight.mtr.MtrDataAccess;
import cn.nansai.mtrfreight.registry.ModBlocks;
import cn.nansai.mtrfreight.blockentity.FreightContainerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
//#if MC_VERSION >= 12004
import net.minecraft.util.datafix.DataFixTypes;
//#endif

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Authoritative freight inventory and journey state. Everything in this class
 * is touched on the server thread only.
 */
public final class FreightState extends SavedData {
    private static final String DATA_NAME = "mtr_freight";
    private static final int DATA_VERSION = 1;

    public final Map<UUID, PackageOrder> packages = new HashMap<>();
    public final Map<String, FreightRoute> routes = new HashMap<>();
    public final Map<String, ContainerRecord> containers = new HashMap<>();
    /** Station key -> package ids that are not inside a container. */
    public final Map<String, List<UUID>> buffers = new HashMap<>();

    private final transient Map<String, Set<UUID>> stationIndex = new HashMap<>();
    private final transient Map<Long, Set<UUID>> vehicleIndex = new HashMap<>();
    private final transient Map<Long, Integer> vehicleMissing = new HashMap<>();
    /** Handled stops for the current departure of each vehicle. */
    private final transient Map<Long, HandledDeparture> handledStops = new HashMap<>();
    private transient MinecraftServer server;
    private transient boolean started;

    public static FreightState get(MinecraftServer server) {
//#if MC_VERSION >= 12004
        final FreightState state = server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(FreightState::new, FreightState::load,
                        DataFixTypes.SAVED_DATA_MAP_DATA), DATA_NAME);
//#else
        final FreightState state = server.overworld().getDataStorage()
                .computeIfAbsent(FreightState::load, FreightState::new, DATA_NAME);
//#endif
        state.server = server;
        if (!state.started) {
            state.started = true;
            state.onServerStarted();
        }
        return state;
    }

    public static FreightState get(ServerLevel level) {
        return get(level.getServer());
    }

    public static FreightState load(CompoundTag tag) {
        final FreightState state = new FreightState();
        final ListTag routeList = tag.getList("routes", 10);
        for (int i = 0; i < routeList.size(); i++) {
            final FreightRoute route = FreightRoute.load(routeList.getCompound(i));
            state.routes.put(route.key(), route);
        }
        final ListTag packageList = tag.getList("packages", 10);
        for (int i = 0; i < packageList.size(); i++) {
            final PackageOrder order = PackageOrder.load(packageList.getCompound(i));
            state.packages.put(order.id, order);
        }
        final ListTag containerList = tag.getList("containers", 10);
        for (int i = 0; i < containerList.size(); i++) {
            final ContainerRecord record = ContainerRecord.load(containerList.getCompound(i));
            state.containers.put(record.key(), record);
        }
        final ListTag bufferList = tag.getList("buffers", 10);
        for (int i = 0; i < bufferList.size(); i++) {
            final CompoundTag bufferTag = bufferList.getCompound(i);
            final String dimension = bufferTag.getString("dimension");
            final long stationId = bufferTag.getLong("stationId");
            final ListTag ids = bufferTag.getList("ids", 10);
            final List<UUID> list = new ArrayList<>();
            for (int j = 0; j < ids.size(); j++) {
                final CompoundTag idTag = ids.getCompound(j);
                if (idTag.hasUUID("id")) {
                    list.add(idTag.getUUID("id"));
                }
            }
            if (!list.isEmpty()) {
                state.buffers.put(stationKey(dimension, stationId), list);
            }
        }
        state.normalize();
        state.rebuildTransientIndexes();
        return state;
    }

    private void normalize() {
        for (PackageOrder order : packages.values()) {
            order.normalize();
        }
        final int size = FreightConfig.get().containerSlots;
        for (ContainerRecord record : containers.values()) {
            record.ensureSize(size);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("version", DATA_VERSION);
        final ListTag routeList = new ListTag();
        for (FreightRoute route : routes.values()) {
            routeList.add(route.save());
        }
        tag.put("routes", routeList);

        final ListTag packageList = new ListTag();
        for (PackageOrder order : packages.values()) {
            order.normalize();
            packageList.add(order.save());
        }
        tag.put("packages", packageList);

        final ListTag containerList = new ListTag();
        for (ContainerRecord record : containers.values()) {
            containerList.add(record.save());
        }
        tag.put("containers", containerList);

        final ListTag bufferList = new ListTag();
        for (Map.Entry<String, List<UUID>> entry : buffers.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }
            final int split = entry.getKey().lastIndexOf('/');
            if (split < 0) {
                continue;
            }
            final CompoundTag bufferTag = new CompoundTag();
            bufferTag.putString("dimension", entry.getKey().substring(0, split));
            bufferTag.putLong("stationId", parseLong(entry.getKey().substring(split + 1)));
            final ListTag ids = new ListTag();
            for (UUID id : entry.getValue()) {
                final CompoundTag idTag = new CompoundTag();
                idTag.putUUID("id", id);
                ids.add(idTag);
            }
            bufferTag.put("ids", ids);
            bufferList.add(bufferTag);
        }
        tag.put("buffers", bufferList);
        return tag;
    }

    private void onServerStarted() {
        recoverInTransitOnStartup();
        rebuildTransientIndexes();
        validateContainers();
        tryFillAllBuffers(1000);
        setDirty();
    }

    private void recoverInTransitOnStartup() {
        int recovered = 0;
        for (PackageOrder order : packages.values()) {
            if (order.state != PackageState.IN_TRANSIT) {
                continue;
            }
            final long station = order.plan.isEmpty() ? order.originStationId : order.plan.get(0).boardStationId;
            if (order.dimension.isEmpty() && !order.plan.isEmpty()) {
                order.dimension = order.plan.get(0).dimension;
            }
            order.state = PackageState.PENDING;
            order.segmentIndex = 0;
            order.currentStationId = station;
            order.vehicleId = 0;
            order.containerKey = "";
            recovered++;
        }
        if (recovered > 0) {
            MtrFreight.LOGGER.info("Recovered {} in-transit freight packages to their origin stations", recovered);
        }
    }

    /** Rebuilds the transient indexes and validates container slots. */
    public void rebuildTransientIndexes() {
        stationIndex.clear();
        vehicleIndex.clear();
        final Set<UUID> foundInContainers = new HashSet<>();

        for (PackageOrder order : packages.values()) {
            order.normalize();
            if (order.state == PackageState.IN_TRANSIT) {
                vehicleIndex.computeIfAbsent(order.vehicleId, ignored -> new HashSet<>()).add(order.id);
            }
        }

        for (ContainerRecord record : containers.values()) {
            record.ensureSize(FreightConfig.get().containerSlots);
            for (int slot = 0; slot < record.slots.length; slot++) {
                final UUID id = record.slots[slot];
                if (id == null) {
                    continue;
                }
                final PackageOrder order = packages.get(id);
                if (order == null || order.state == PackageState.IN_TRANSIT) {
                    record.slots[slot] = null;
                    continue;
                }
                if (record.stationId != 0) {
                    order.currentStationId = record.stationId;
                }
                if (order.dimension.isEmpty()) {
                    order.dimension = record.dimension;
                }
                order.containerKey = record.key();
                order.state = stateForStation(order);
                order.vehicleId = 0;
                foundInContainers.add(id);
                stationIndex.computeIfAbsent(stationKey(record.dimension, record.stationId), ignored -> new HashSet<>()).add(id);
            }
        }

        buffers.clear();
        for (PackageOrder order : packages.values()) {
            if (order.state == PackageState.IN_TRANSIT) {
                continue;
            }
            if (!foundInContainers.contains(order.id)) {
                order.containerKey = "";
                addToBufferInternal(order.dimension, order.currentStationId, order.id);
            }
        }
    }

    private void addToBufferInternal(String dimension, long stationId, UUID id) {
        if (dimension == null) {
            dimension = "";
        }
        final String key = stationKey(dimension, stationId);
        final List<UUID> list = buffers.computeIfAbsent(key, ignored -> new ArrayList<>());
        if (!list.contains(id)) {
            list.add(id);
        }
        stationIndex.computeIfAbsent(key, ignored -> new HashSet<>()).add(id);
        final PackageOrder order = packages.get(id);
        if (order != null) {
            order.containerKey = "";
            order.currentStationId = stationId;
            order.vehicleId = 0;
            order.state = stateForStation(order);
        }
    }

    private void removeFromBuffer(String dimension, long stationId, UUID id) {
        final String key = stationKey(dimension, stationId);
        final List<UUID> list = buffers.get(key);
        if (list != null) {
            list.remove(id);
            if (list.isEmpty()) {
                buffers.remove(key);
            }
        }
    }

    private void removeFromStationIndex(String dimension, long stationId, UUID id) {
        final String key = stationKey(dimension, stationId);
        final Set<UUID> set = stationIndex.get(key);
        if (set != null) {
            set.remove(id);
            if (set.isEmpty()) {
                stationIndex.remove(key);
            }
        }
    }

    private PackageState stateForStation(PackageOrder order) {
        if (order.plan.isEmpty()) {
            return PackageState.PENDING;
        }
        if (order.segmentIndex >= order.plan.size() - 1) {
            // MTR's station data is not available yet during the initial SavedData
            // load, so connected groups cannot be resolved then. Do not downgrade a
            // package that already reached the destination group (possibly at a
            // different platform) just because the raw station ids differ.
            if (order.state == PackageState.DELIVERED
                    || sameStationGroup(order.dimension, order.currentStationId, order.destinationStationId)) {
                return PackageState.DELIVERED;
            }
        }
        return PackageState.PENDING;
    }

    /**
     * Connected station areas are one interchange for passengers, so freight
     * treats them as one station too. A container or buffer on any platform of
     * the group can serve a train stopping at any other platform of the group.
     */
    private boolean sameStationGroup(String dimension, long first, long second) {
        if (first == second) {
            return true;
        }
        if (first == 0 || second == 0) {
            return false;
        }
        final ServerLevel level = getLevel(dimension);
        return level != null && MtrDataAccess.sameStation(level, first, second);
    }

    public boolean isRouteFreight(String dimension, long routeId) {
        final FreightRoute route = routes.get(FreightRoute.key(dimension, routeId));
        return route != null && route.enabled;
    }

    public boolean isRouteCustomPricing(String dimension, long routeId) {
        final FreightRoute route = routes.get(FreightRoute.key(dimension, routeId));
        return route != null && route.customPricing;
    }

    public FreightRoute setRouteCustomPricing(String dimension, long routeId, boolean customPricing) {
        final FreightRoute route = routes.computeIfAbsent(FreightRoute.key(dimension, routeId),
                ignored -> new FreightRoute(dimension, routeId));
        route.customPricing = customPricing;
        setDirty();
        return route;
    }

    public FreightRoute setRouteFreight(String dimension, long routeId, boolean enabled) {
        final FreightRoute route = routes.computeIfAbsent(FreightRoute.key(dimension, routeId),
                ignored -> new FreightRoute(dimension, routeId));
        route.enabled = enabled;
        setDirty();
        return route;
    }

    public FreightRoute route(String dimension, long routeId) {
        return routes.get(FreightRoute.key(dimension, routeId));
    }

    public FreightRoute setRoutePricingValues(String dimension, long routeId,
                                              int baseFareCents, int perKmCents, int minFareCents, int maxFareCents) {
        final FreightRoute route = routes.computeIfAbsent(FreightRoute.key(dimension, routeId),
                ignored -> new FreightRoute(dimension, routeId));
        route.freightBaseFareCents = baseFareCents;
        route.freightPerKmCents = perKmCents;
        route.freightMinFareCents = minFareCents;
        route.freightMaxFareCents = maxFareCents;
        setDirty();
        return route;
    }

    public boolean hasContainerAt(String dimension, long stationId) {
        if (stationId == 0) {
            return false;
        }
        for (ContainerRecord record : containers.values()) {
            if (record.stationId != 0 && record.dimension.equals(dimension)
                    && sameStationGroup(dimension, record.stationId, stationId)) {
                return true;
            }
        }
        return false;
    }

    /** Container stations collapsed to their connected-station group ids. */
    public Set<Long> containerStationGroups(ServerLevel level, String dimension) {
        final MtrDataAccess.StationGrouping grouping = MtrDataAccess.stationGrouping(level);
        final Set<Long> result = new HashSet<>();
        for (ContainerRecord record : containers.values()) {
            if (record.dimension.equals(dimension) && record.stationId != 0) {
                result.add(grouping.canonical(record.stationId));
            }
        }
        return result;
    }

    public ContainerRecord ensureContainer(ServerLevel level, BlockPos pos) {
        final String dimension = MtrDataAccess.dimensionString(level);
        final String key = ContainerRecord.key(dimension, pos);
        ContainerRecord record = containers.get(key);
        if (record == null) {
            final MtrDataAccess.StationInfo station = MtrDataAccess.resolveStation(level, pos);
            record = new ContainerRecord(dimension, pos, station == null ? 0 : station.id(),
                    FreightConfig.get().containerSlots);
            containers.put(key, record);
            setDirty();
            FreightPlanner.invalidate();
        } else {
            record.ensureSize(FreightConfig.get().containerSlots);
            if (record.stationId == 0) {
                final MtrDataAccess.StationInfo station = MtrDataAccess.resolveStation(level, pos);
                if (station != null) {
                    record.stationId = station.id();
                    setDirty();
                    FreightPlanner.invalidate();
                }
            }
        }
        return record;
    }

    public void removeContainer(ServerLevel level, BlockPos pos) {
        final String dimension = MtrDataAccess.dimensionString(level);
        final ContainerRecord record = containers.remove(ContainerRecord.key(dimension, pos));
        if (record == null) {
            return;
        }
        FreightPlanner.invalidate();
        for (int slot = 0; slot < record.slots.length; slot++) {
            final UUID id = record.slots[slot];
            record.slots[slot] = null;
            if (id == null) {
                continue;
            }
            final PackageOrder order = packages.get(id);
            if (order == null) {
                continue;
            }
            order.containerKey = "";
            if (record.stationId != 0) {
                addToBufferInternal(record.dimension, record.stationId, id);
            } else {
                dropPackage(level, record.pos(), order);
                packages.remove(id);
                removeFromIndexes(id);
            }
        }
        setDirty();
    }

    public void clearContainer(ContainerRecord record) {
        for (int slot = 0; slot < record.slots.length; slot++) {
            final UUID id = record.slots[slot];
            record.slots[slot] = null;
            if (id == null) {
                continue;
            }
            final PackageOrder order = packages.get(id);
            if (order != null) {
                order.containerKey = "";
                addToBufferInternal(record.dimension, record.stationId, id);
            }
        }
        setDirty();
    }

    public boolean canInsert(PackageOrder order, ContainerRecord record, int slot) {
        return canInsert(order, record, slot, false);
    }

    /**
     * @param replacing true when the slot's current package has already been handed
     *                  to the player (menu swap) and may be replaced by this package.
     */
    public boolean canInsert(PackageOrder order, ContainerRecord record, int slot, boolean replacing) {
        if (order == null || record == null || slot < 0 || slot >= record.slots.length) {
            return false;
        }
        if (record.stationId == 0) {
            return false;
        }
        final UUID existing = record.slots[slot];
        if (!replacing && existing != null) {
            return false;
        }
        if (existing != null && existing.equals(order.id)) {
            return true;
        }
        if (packages.containsKey(order.id) || order.plan.isEmpty() || !order.hasContents()) {
            return false;
        }
        if (order.state == PackageState.IN_TRANSIT
                || !sameStationGroup(record.dimension, order.currentStationId, record.stationId)) {
            return false;
        }
        return order.dimension.isEmpty() || order.dimension.equals(record.dimension);
    }

    public void importPackage(PackageOrder order, ContainerRecord record, int slot) {
        order.normalize();
        final UUID previous = record.slots[slot];
        if (previous != null && !previous.equals(order.id)) {
            // Defensive: a replacing caller normally removes the old package first,
            // but never leave an orphaned record in the package map.
            packages.remove(previous);
            removeFromIndexes(previous);
        }
        order.dimension = record.dimension;
        order.containerKey = record.key();
        order.currentStationId = record.stationId;
        order.vehicleId = 0;
        order.state = stateForStation(order);
        packages.put(order.id, order);
        record.slots[slot] = order.id;
        stationIndex.computeIfAbsent(stationKey(record.dimension, record.stationId), ignored -> new HashSet<>()).add(order.id);
        removeFromBuffer(record.dimension, record.stationId, order.id);
        setDirty();
    }

    public PackageOrder takePackage(ContainerRecord record, int slot) {
        if (record == null || slot < 0 || slot >= record.slots.length) {
            return null;
        }
        final UUID id = record.slots[slot];
        if (id == null) {
            return null;
        }
        record.slots[slot] = null;
        final PackageOrder order = packages.remove(id);
        if (order != null) {
            // The item form is authoritative now; the container key is stale.
            order.containerKey = "";
        }
        removeFromIndexes(id);
        setDirty();
        return order;
    }

    /** Removes a package from every state index and container slot. Used by unpacking. */
    public PackageOrder removePackageEverywhere(UUID id) {
        final PackageOrder order = packages.remove(id);
        if (order == null) {
            return null;
        }
        for (ContainerRecord record : containers.values()) {
            final int slot = record.slotOf(id);
            if (slot >= 0) {
                record.slots[slot] = null;
                markContainerChanged(record);
            }
        }
        removeFromIndexes(id);
        setDirty();
        return order;
    }

    public void dropPackage(ServerLevel level, BlockPos pos, PackageOrder order) {
        if (level == null || order == null) {
            return;
        }
        final ItemStack stack = PackageNbt.createFullStack(order);
        Block.popResource(level, pos, stack);
    }

    public void handleStop(StopEvent event) {
        final ServerLevel level = getLevel(event.dimension());
        if (level == null) {
            return;
        }
        final MtrDataAccess.StationGrouping grouping = MtrDataAccess.stationGrouping(level);
        if (FreightConfig.get().debug) {
            MtrFreight.LOGGER.info(
                    "MTRF handleStop: vehicle={} route={} station={} platform={} path={} stop={} departure={} terminating={} cars={} terminal={}",
                    event.vehicleId(), event.routeId(), event.stationId(), event.platformId(),
                    event.pathIndex(), event.routeStopIndex(), event.departureIndex(),
                    event.terminating(), event.carCount(), event.pathIndex() < 0);
        }
        final boolean terminal = event.pathIndex() < 0;
        long stationId = event.stationId();
        if (terminal) {
            final MtrDataAccess.RouteInfo info = MtrDataAccess.routeInfo(MtrDataAccess.getRoute(level, event.routeId()));
            if (info == null || info.stops().isEmpty()) {
                return;
            }
            stationId = info.stops().get(info.stops().size() - 1).stationId();
        } else if (stationId == 0) {
            stationId = MtrDataAccess.stationIdForPlatform(level, event.platformId());
        }
        if (stationId == 0) {
            return;
        }
        final long vehicleId = event.vehicleId();
        // Server-side dedupe uses the resolved station and the departure index.
        // Terminal and platform events for one stop share the departure index and
        // are merged; a real second visit on a later departure is not.
        final HandledDeparture handled = handledStops.compute(vehicleId, (id, current) ->
                current == null || current.departureIndex != event.departureIndex()
                        ? new HandledDeparture(event.departureIndex())
                        : current);
        if (terminal) {
            // A terminal event reuses the last platform's stop index. Deduplicate
            // it separately, otherwise it is swallowed by the platform event that
            // precedes it and packages that should be recovered at the terminus
            // stay on the train into the depot.
            if (handled.terminalHandled) {
                return;
            }
            handled.terminalHandled = true;
        } else if (!handled.keys.add(new HandledKey(stationId, event.routeStopIndex()))) {
            return;
        }
        if (handledStops.size() > 1024) {
            handledStops.clear();
        }

        final List<UUID> onboard = new ArrayList<>(vehicleIndex.getOrDefault(vehicleId, Collections.emptySet()));
        for (UUID id : onboard) {
            final PackageOrder order = packages.get(id);
            if (order == null || order.state != PackageState.IN_TRANSIT || order.vehicleId != vehicleId) {
                removeVehicleIndex(vehicleId, id);
                continue;
            }
            final PlanSegment segment = order.currentSegment();
            if (segment == null) {
                recoverToOrigin(level, order);
                continue;
            }
            if (segment.routeId != event.routeId()) {
                if (FreightConfig.get().debug) {
                    MtrFreight.LOGGER.info("MTRF recover package {}: route mismatch {} != {}",
                            order.id, segment.routeId, event.routeId());
                }
                recoverToBoard(level, order, segment);
                continue;
            }
            if (grouping.same(segment.alightStationId, stationId)) {
                if (order.isFinalSegment()) {
                    order.segmentIndex = order.plan.size() - 1;
                    order.state = PackageState.DELIVERED;
                } else {
                    order.segmentIndex++;
                    order.state = PackageState.PENDING;
                }
                if (FreightConfig.get().debug) {
                    MtrFreight.LOGGER.info("MTRF unload package {} at station {} (segment {}/{})",
                            order.id, stationId, order.segmentIndex + 1, order.plan.size());
                }
                unloadToStation(level, order, stationId);
            } else if (event.terminating()) {
                if (FreightConfig.get().debug) {
                    MtrFreight.LOGGER.info("MTRF recover package {}: train terminated at station {} (alight {})",
                            order.id, stationId, segment.alightStationId);
                }
                recoverToBoard(level, order, segment);
            }
        }

        if (event.terminating()) {
            final List<UUID> remaining = new ArrayList<>(vehicleIndex.getOrDefault(vehicleId, Collections.emptySet()));
            for (UUID id : remaining) {
                final PackageOrder order = packages.get(id);
                if (order == null) {
                    removeVehicleIndex(vehicleId, id);
                    continue;
                }
                final PlanSegment segment = order.currentSegment();
                if (segment != null) {
                    recoverToBoard(level, order, segment);
                } else {
                    recoverToOrigin(level, order);
                }
            }
        }

        if (!event.terminating() && isRouteFreight(event.dimension(), event.routeId())) {
            final int capacity = Math.max(1, event.carCount()) * FreightConfig.get().packagesPerCar;
            int space = capacity - vehicleIndex.getOrDefault(vehicleId, Collections.emptySet()).size();
            final Set<UUID> atStation = new LinkedHashSet<>();
            for (long member : grouping.members(stationId)) {
                final Set<UUID> ids = stationIndex.get(stationKey(event.dimension(), member));
                if (ids != null) {
                    atStation.addAll(ids);
                }
            }
            if (FreightConfig.get().debug) {
                MtrFreight.LOGGER.info("MTRF load scan: station={} group={} route={} space={} atStation={}",
                        stationId, grouping.canonical(stationId), event.routeId(), space, atStation.size());
            }
            if (space > 0) {
                for (UUID id : atStation) {
                    if (space <= 0) {
                        break;
                    }
                    final PackageOrder order = packages.get(id);
                    if (order == null || order.state != PackageState.PENDING
                            || !grouping.same(order.currentStationId, stationId)) {
                        continue;
                    }
                    final PlanSegment segment = order.currentSegment();
                    if (segment == null || segment.routeId != event.routeId()
                            || !grouping.same(segment.boardStationId, stationId)
                            || !matchesPlannedBoardPlatform(level, segment, event.platformId())) {
                        if (FreightConfig.get().debug) {
                            MtrFreight.LOGGER.info(
                                    "MTRF skip package {}: state={} currentStation={} segmentRoute={} board={} boardIndex={} stop={} platform={}",
                                    id, order.state, order.currentStationId,
                                    segment == null ? -1 : segment.routeId,
                                    segment == null ? -1 : segment.boardStationId,
                                    segment == null ? -1 : segment.boardIndex,
                                    event.routeStopIndex(), event.platformId());
                        }
                        continue;
                    }
                    if (FreightConfig.get().debug) {
                        MtrFreight.LOGGER.info("MTRF load package {} onto vehicle {} at station {} (group {})",
                                order.id, vehicleId, stationId, grouping.canonical(stationId));
                    }
                    putOnVehicle(order, vehicleId);
                    space--;
                }
            }
        }
        setDirty();
    }

    /**
     * A route can visit the same station (or connected station group) more than
     * once, for example a non-circular 2 -> 4 -> 2 route. Every visit uses its own
     * platform, so matching only the station would let a package board the final
     * visit heading into the depot instead of the planned departure. Compare the
     * stopped platform with the platform at the planned board index.
     */
    private boolean matchesPlannedBoardPlatform(ServerLevel level, PlanSegment segment, long platformId) {
        if (platformId == 0 || segment.boardIndex < 0) {
            return true;
        }
        final MtrDataAccess.RouteInfo info = MtrDataAccess.routeInfo(MtrDataAccess.getRoute(level, segment.routeId));
        if (info == null || segment.boardIndex >= info.stops().size()) {
            return true;
        }
        final MtrDataAccess.RouteStop planned = info.stops().get(segment.boardIndex);
        if (!MtrDataAccess.sameStation(level, planned.stationId(), segment.boardStationId)) {
            // The route was edited after the plan was created; do not block boarding.
            return true;
        }
        return planned.platformId() == 0 || planned.platformId() == platformId;
    }

    private void unloadToStation(ServerLevel level, PackageOrder order, long stationId) {
        removeVehicleIndex(order.vehicleId, order.id);
        order.vehicleId = 0;
        order.currentStationId = stationId;
        order.state = stateForStation(order);
        stationIndex.computeIfAbsent(stationKey(order.dimension, stationId), ignored -> new HashSet<>()).add(order.id);
        if (!tryPlaceInContainer(level, order, stationId)) {
            addToBufferInternal(order.dimension, stationId, order.id);
        }
        setDirty();
    }

    private void putOnVehicle(PackageOrder order, long vehicleId) {
        detachFromStation(order);
        order.state = PackageState.IN_TRANSIT;
        order.vehicleId = vehicleId;
        order.currentStationId = 0;
        order.containerKey = "";
        vehicleIndex.computeIfAbsent(vehicleId, ignored -> new HashSet<>()).add(order.id);
        setDirty();
    }

    private void recoverToBoard(ServerLevel level, PackageOrder order, PlanSegment segment) {
        removeVehicleIndex(order.vehicleId, order.id);
        order.vehicleId = 0;
        order.currentStationId = segment.boardStationId;
        order.state = stateForStation(order);
        stationIndex.computeIfAbsent(stationKey(order.dimension, order.currentStationId), ignored -> new HashSet<>()).add(order.id);
        if (!tryPlaceInContainer(level, order, order.currentStationId)) {
            addToBufferInternal(order.dimension, order.currentStationId, order.id);
        }
        setDirty();
    }

    private void recoverToOrigin(ServerLevel level, PackageOrder order) {
        removeVehicleIndex(order.vehicleId, order.id);
        order.vehicleId = 0;
        order.currentStationId = order.plan.isEmpty() ? order.originStationId : order.plan.get(0).boardStationId;
        order.segmentIndex = 0;
        order.state = stateForStation(order);
        stationIndex.computeIfAbsent(stationKey(order.dimension, order.currentStationId), ignored -> new HashSet<>()).add(order.id);
        if (!tryPlaceInContainer(level, order, order.currentStationId)) {
            addToBufferInternal(order.dimension, order.currentStationId, order.id);
        }
        setDirty();
    }

    private void detachFromStation(PackageOrder order) {
        if (!order.containerKey.isEmpty()) {
            final ContainerRecord record = containers.get(order.containerKey);
            if (record != null) {
                final int slot = record.slotOf(order.id);
                if (slot >= 0) {
                    record.slots[slot] = null;
                    markContainerChanged(record);
                }
                removeFromBuffer(record.dimension, record.stationId, order.id);
                removeFromStationIndex(record.dimension, record.stationId, order.id);
            }
        }
        removeFromBuffer(order.dimension, order.currentStationId, order.id);
        removeFromStationIndex(order.dimension, order.currentStationId, order.id);
        order.containerKey = "";
    }

    private boolean tryPlaceInContainer(ServerLevel level, PackageOrder order, long stationId) {
        if (level == null || stationId == 0) {
            return false;
        }
        final MtrDataAccess.StationGrouping grouping = MtrDataAccess.stationGrouping(level);
        final long stationGroup = grouping.canonical(stationId);
        for (ContainerRecord record : containers.values()) {
            if (record.stationId == 0 || !record.dimension.equals(order.dimension)
                    || grouping.canonical(record.stationId) != stationGroup) {
                continue;
            }
            final int slot = record.findEmptySlot();
            if (slot < 0) {
                continue;
            }
            final BlockPos pos = record.pos();
            if (!level.isLoaded(pos)) {
                continue;
            }
            final BlockEntity blockEntity = level.getBlockEntity(pos);
            if (!(blockEntity instanceof FreightContainerBlockEntity container)) {
                continue;
            }
            final long previousStation = order.currentStationId;
            record.slots[slot] = order.id;
            order.containerKey = record.key();
            order.currentStationId = record.stationId;
            order.vehicleId = 0;
            order.state = stateForStation(order);
            removeFromBuffer(order.dimension, stationId, order.id);
            removeFromStationIndex(order.dimension, stationId, order.id);
            if (previousStation != stationId) {
                removeFromBuffer(order.dimension, previousStation, order.id);
                removeFromStationIndex(order.dimension, previousStation, order.id);
            }
            stationIndex.computeIfAbsent(stationKey(order.dimension, record.stationId),
                    ignored -> new HashSet<>()).add(order.id);
            container.setChanged();
            setDirty();
            return true;
        }
        return false;
    }

    private void markContainerChanged(ContainerRecord record) {
        final ServerLevel level = getLevel(record.dimension);
        if (level != null && level.isLoaded(record.pos())) {
            final BlockEntity blockEntity = level.getBlockEntity(record.pos());
            if (blockEntity instanceof FreightContainerBlockEntity container) {
                container.setChanged();
            }
        }
        setDirty();
    }

    private void removeVehicleIndex(long vehicleId, UUID id) {
        final Set<UUID> set = vehicleIndex.get(vehicleId);
        if (set != null) {
            set.remove(id);
            if (set.isEmpty()) {
                vehicleIndex.remove(vehicleId);
                vehicleMissing.remove(vehicleId);
            }
        }
    }

    private void removeFromIndexes(UUID id) {
        for (Set<UUID> set : stationIndex.values()) {
            set.remove(id);
        }
        for (Set<UUID> set : vehicleIndex.values()) {
            set.remove(id);
        }
        for (List<UUID> list : buffers.values()) {
            list.remove(id);
        }
    }

    public void tickBuffers() {
        tryFillAllBuffers(200);
    }

    private void tryFillAllBuffers(int budget) {
        int remaining = budget;
        for (String key : new ArrayList<>(buffers.keySet())) {
            if (remaining <= 0) {
                break;
            }
            final int split = key.lastIndexOf('/');
            if (split < 0) {
                continue;
            }
            final String dimension = key.substring(0, split);
            final long stationId = parseLong(key.substring(split + 1));
            final ServerLevel level = getLevel(dimension);
            if (level == null) {
                continue;
            }
            final List<UUID> ids = new ArrayList<>(buffers.getOrDefault(key, Collections.emptyList()));
            for (UUID id : ids) {
                if (remaining-- <= 0) {
                    break;
                }
                final PackageOrder order = packages.get(id);
                if (order == null || order.state == PackageState.IN_TRANSIT) {
                    removeFromBuffer(dimension, stationId, id);
                    removeFromStationIndex(dimension, stationId, id);
                    continue;
                }
                tryPlaceInContainer(level, order, stationId);
            }
        }
    }

    public void validateContainers() {
        for (ContainerRecord record : new ArrayList<>(containers.values())) {
            final ServerLevel level = getLevel(record.dimension);
            if (level == null || !level.isLoaded(record.pos())) {
                continue;
            }
            if (!level.getBlockState(record.pos()).is(ModBlocks.FREIGHT_CONTAINER.get())) {
                removeContainer(level, record.pos());
                continue;
            }
            final BlockEntity blockEntity = level.getBlockEntity(record.pos());
            if (blockEntity instanceof FreightContainerBlockEntity container) {
                if (record.stationId == 0 || container.getStationId() == 0) {
                    container.refreshStation();
                }
                if (record.stationId == 0 && container.getStationId() != 0) {
                    record.stationId = container.getStationId();
                    setDirty();
                    FreightPlanner.invalidate();
                }
            } else {
                // The block state is still a freight container but the block entity is
                // gone (for example after a corrupted chunk save). Treat it as broken.
                removeContainer(level, record.pos());
            }
        }
    }

    private record HandledKey(long stationId, int routeStopIndex) {
    }

    private static final class HandledDeparture {
        private final long departureIndex;
        private final Set<HandledKey> keys = new HashSet<>();
        private boolean terminalHandled;

        private HandledDeparture(long departureIndex) {
            this.departureIndex = departureIndex;
        }
    }

    public void checkOrphanVehicles() {
        if (!VehicleRegistry.hasSnapshot()) {
            return;
        }
        final long now = System.currentTimeMillis();
        VehicleRegistry.prune(now);
        for (long vehicleId : new ArrayList<>(vehicleIndex.keySet())) {
            final Set<UUID> ids = vehicleIndex.get(vehicleId);
            if (ids == null || ids.isEmpty()) {
                vehicleIndex.remove(vehicleId);
                vehicleMissing.remove(vehicleId);
                continue;
            }
            final VehicleRegistry.Seen seen = VehicleRegistry.get(vehicleId);
            // A train waiting in a depot still exists: it is not on a route for a
            // while, but the same vehicle resumes service later. Only treat the
            // vehicle as lost once its snapshot is actually gone. Requiring the
            // route id only while it is on a route also avoids false positives
            // during the on-route/depot transition.
            boolean missing = seen == null || now - seen.lastSeen() > 45_000L;
            if (!missing && seen.onRoute() && seen.routeId() != 0) {
                for (UUID id : ids) {
                    final PackageOrder order = packages.get(id);
                    final PlanSegment segment = order == null ? null : order.currentSegment();
                    if (segment == null || seen.routeId() != segment.routeId
                            || !java.util.Objects.equals(seen.dimension(), order.dimension)) {
                        missing = true;
                        break;
                    }
                }
            }
            if (!missing) {
                vehicleMissing.remove(vehicleId);
                continue;
            }
            final int count = vehicleMissing.getOrDefault(vehicleId, 0) + 1;
            if (count >= 2) {
                MtrFreight.LOGGER.warn("Freight vehicle {} disappeared; returning {} packages to their boarding stations",
                        vehicleId, ids.size());
                recoverVehicle(vehicleId);
                vehicleMissing.remove(vehicleId);
            } else {
                vehicleMissing.put(vehicleId, count);
            }
        }
    }

    private void recoverVehicle(long vehicleId) {
        for (UUID id : new ArrayList<>(vehicleIndex.getOrDefault(vehicleId, Collections.emptySet()))) {
            final PackageOrder order = packages.get(id);
            if (order == null) {
                removeVehicleIndex(vehicleId, id);
                continue;
            }
            final PlanSegment segment = order.currentSegment();
            final ServerLevel level = getLevel(order.dimension);
            if (segment != null) {
                recoverToBoard(level, order, segment);
            } else {
                recoverToOrigin(level, order);
            }
        }
        setDirty();
    }

    public ServerLevel getLevel(String dimension) {
        if (server == null) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (MtrDataAccess.dimensionString(level).equals(dimension)) {
                return level;
            }
        }
        return null;
    }

    public Set<Long> containerStations(String dimension) {
        final Set<Long> result = new HashSet<>();
        for (ContainerRecord record : containers.values()) {
            if (record.dimension.equals(dimension) && record.stationId != 0) {
                result.add(record.stationId);
            }
        }
        return result;
    }

    public int bufferCount(String dimension, long stationId) {
        final ServerLevel level = getLevel(dimension);
        if (level == null) {
            return buffers.getOrDefault(stationKey(dimension, stationId), Collections.emptyList()).size();
        }
        int count = 0;
        for (long member : MtrDataAccess.stationGrouping(level).members(stationId)) {
            count += buffers.getOrDefault(stationKey(dimension, member), Collections.emptyList()).size();
        }
        return count;
    }

    public static String stationKey(String dimension, long stationId) {
        return dimension + "/" + stationId;
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
