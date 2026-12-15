package cn.nansai.mtrfreight.network;

import cn.nansai.mtrfreight.FreightConfig;
import cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity;
import cn.nansai.mtrfreight.fare.FareService;
import cn.nansai.mtrfreight.fare.FreightPricing;
import cn.nansai.mtrfreight.freight.CargoEntry;
import cn.nansai.mtrfreight.freight.FreightPlanner;
import cn.nansai.mtrfreight.freight.FreightState;
import cn.nansai.mtrfreight.freight.PackageOrder;
import cn.nansai.mtrfreight.freight.PackageState;
import cn.nansai.mtrfreight.mtr.MtrDataAccess;
import cn.nansai.mtrfreight.mtr.ServerCompat;
import cn.nansai.mtrfreight.menu.PackingTableMenu;
import cn.nansai.mtrfreight.service.PackingService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.core.data.Route;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Handlers that always run on the server thread. */
public final class FreightServerActions {
    private FreightServerActions() {
    }

    public static void toggleRoute(ServerPlayer player, long routeId, boolean enabled) {
        final ServerLevel level = ServerCompat.level(player);
        final String dimension = MtrDataAccess.dimensionString(level);
        final Route route = MtrDataAccess.getRoute(level, routeId);
        if (route == null) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.route_missing");
            return;
        }
        final FreightState state = FreightState.get(level);
        final cn.nansai.mtrfreight.freight.FreightRoute freightRoute = state.setRouteFreight(dimension, routeId, enabled);
        final MtrDataAccess.RouteInfo info = MtrDataAccess.routeInfo(route);
        if (info != null) {
            freightRoute.routeName = info.name();
            freightRoute.routeNumber = info.number();
            freightRoute.routeHexId = info.hexId();
            freightRoute.routeTypeName = info.routeTypeName();
        }
        FreightPlanner.invalidate();
        broadcastRouteState(player, dimension, routeId);
    }

    public static void setRoutePricing(ServerPlayer player, long routeId, boolean customPricing) {
        final ServerLevel level = ServerCompat.level(player);
        final String dimension = MtrDataAccess.dimensionString(level);
        final Route route = MtrDataAccess.getRoute(level, routeId);
        if (route == null) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.route_missing");
            return;
        }
        final FreightState state = FreightState.get(level);
        final cn.nansai.mtrfreight.freight.FreightRoute freightRoute =
                state.setRouteCustomPricing(dimension, routeId, customPricing);
        final MtrDataAccess.RouteInfo info = MtrDataAccess.routeInfo(route);
        if (info != null) {
            freightRoute.routeName = info.name();
            freightRoute.routeNumber = info.number();
            freightRoute.routeHexId = info.hexId();
            freightRoute.routeTypeName = info.routeTypeName();
        }
        FreightPlanner.invalidate();
        broadcastRouteState(player, dimension, routeId);
    }

    private static void broadcastRouteState(ServerPlayer player, String dimension, long routeId) {
        final FreightState state = FreightState.get(ServerCompat.level(player));
        final cn.nansai.mtrfreight.freight.FreightRoute route = state.routes.get(
                cn.nansai.mtrfreight.freight.FreightRoute.key(dimension, routeId));
        if (route == null) {
            return;
        }
        for (ServerPlayer online : player.getServer().getPlayerList().getPlayers()) {
            if (MtrDataAccess.dimensionString(ServerCompat.level(online)).equals(dimension)) {
                FreightNetwork.sendRouteState(online, routeId, route.enabled, route.customPricing,
                        route.freightBaseFareCents, route.freightPerKmCents,
                        route.freightMinFareCents, route.freightMaxFareCents);
            }
        }
    }

    public static void queryRoute(ServerPlayer player, long routeId) {
        final ServerLevel level = ServerCompat.level(player);
        final FreightState state = FreightState.get(level);
        final String dimension = MtrDataAccess.dimensionString(level);
        final cn.nansai.mtrfreight.freight.FreightRoute route = state.routes.get(
                cn.nansai.mtrfreight.freight.FreightRoute.key(dimension, routeId));
        FreightNetwork.sendRouteState(player, routeId,
                route != null && route.enabled,
                route != null && route.customPricing,
                route == null ? 0 : route.freightBaseFareCents,
                route == null ? 0 : route.freightPerKmCents,
                route == null ? 0 : route.freightMinFareCents,
                route == null ? 0 : route.freightMaxFareCents);
    }

    public static void setRoutePricingValues(ServerPlayer player, long routeId,
                                             int baseFareCents, int perKmCents, int minFareCents, int maxFareCents) {
        if (baseFareCents < 0 || perKmCents < 0 || minFareCents < 0 || maxFareCents < 0
                || baseFareCents > 1_000_000 || perKmCents > 1_000_000
                || minFareCents > 1_000_000 || maxFareCents > 1_000_000) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.pricing_range");
            return;
        }
        if (maxFareCents > 0 && minFareCents > maxFareCents) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.pricing_range");
            return;
        }
        final ServerLevel level = ServerCompat.level(player);
        final String dimension = MtrDataAccess.dimensionString(level);
        final Route route = MtrDataAccess.getRoute(level, routeId);
        if (route == null) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.route_missing");
            return;
        }
        final FreightState state = FreightState.get(level);
        final cn.nansai.mtrfreight.freight.FreightRoute freightRoute = state.setRoutePricingValues(
                dimension, routeId, baseFareCents, perKmCents, minFareCents, maxFareCents);
        final MtrDataAccess.RouteInfo info = MtrDataAccess.routeInfo(route);
        if (info != null) {
            freightRoute.routeName = info.name();
            freightRoute.routeNumber = info.number();
            freightRoute.routeHexId = info.hexId();
            freightRoute.routeTypeName = info.routeTypeName();
        }
        FreightPlanner.invalidate();
        broadcastRouteState(player, dimension, routeId);
        FreightNetwork.sendResult(player, PackingService.ActionResult.ok(
                "gui.mtr-freight.pricing_saved", freightRoute.routeName));
    }

    public static void requestCargo(ServerPlayer player) {
        final ServerLevel level = ServerCompat.level(player);
        final FreightState state = FreightState.get(level);
        final List<CargoEntry> entries = new ArrayList<>();
        // Operators moderate the network and may see every package; regular
        // players only see the packages they sent themselves.
        final boolean seeAll = player.hasPermissions(2);
        for (PackageOrder order : state.packages.values()) {
            if (!seeAll && !player.getUUID().equals(order.owner)) {
                continue;
            }
            String currentStationName = "";
            if (order.state != PackageState.IN_TRANSIT && order.currentStationId != 0) {
                final MtrDataAccess.StationInfo station = MtrDataAccess.getStation(level, order.currentStationId);
                currentStationName = station == null ? Long.toString(order.currentStationId) : station.name();
            }
            final String ownerName = order.ownerName == null || order.ownerName.isEmpty()
                    ? (order.owner == null ? "" : order.owner.toString())
                    : order.ownerName;
            entries.add(new CargoEntry(
                    order.id,
                    ownerName,
                    order.originName,
                    order.destinationName,
                    order.state.name(),
                    currentStationName,
                    order.vehicleId,
                    order.segmentIndex,
                    order.plan.size(),
                    order.totalFareCents,
                    order.farePaid,
                    order.createdAt));
        }
        entries.sort(Comparator.comparingLong(CargoEntry::createdAt).reversed());
        FreightNetwork.sendCargo(player, entries);
    }

    public static void requestCatalog(ServerPlayer player, BlockPos pos) {
        final PackingTableMenu menu = packingMenu(player, pos);
        if (menu == null) {
            return;
        }
        final ServerLevel level = ServerCompat.level(player);
        final PackingTableBlockEntity table = packingTable(player, pos);
        if (table == null) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.not_in_station");
            return;
        }
        final double fareMultiplier = FreightPricing.multiplier(table);
        final FreightPlanner.Catalog catalog = FreightPlanner.buildCatalog(level, menu.getStationId(), fareMultiplier);
        FreightNetwork.sendCatalog(player, pos, catalog, FareService.balance(player), FareService.currency());
    }

    public static void requestPlans(ServerPlayer player, BlockPos pos, long destinationStationId) {
        final PackingTableMenu menu = packingMenu(player, pos);
        if (menu == null) {
            return;
        }
        final ServerLevel level = ServerCompat.level(player);
        final FreightState state = FreightState.get(level);
        final String dimension = MtrDataAccess.dimensionString(level);
        if (!state.hasContainerAt(dimension, destinationStationId)) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.no_container");
            return;
        }
        final PackingTableBlockEntity table = packingTable(player, pos);
        if (table == null) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.not_in_station");
            return;
        }
        final double fareMultiplier = FreightPricing.multiplier(table);
        final List<FreightPlanner.PlanQuote> plans = FreightPlanner.findPlans(level, menu.getStationId(), destinationStationId,
                FreightConfig.get().maxPlans, fareMultiplier);
        if (plans.isEmpty()) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.unreachable");
            return;
        }
        final MtrDataAccess.StationInfo destination = MtrDataAccess.getStation(level, destinationStationId);
        FreightNetwork.sendPlans(player, pos, destinationStationId,
                destination == null ? Long.toString(destinationStationId) : destination.name(), plans);
    }

    public static void pack(ServerPlayer player, BlockPos pos, long destinationStationId, long planId) {
        final PackingTableMenu menu = packingMenu(player, pos);
        if (menu == null) {
            return;
        }
        final net.minecraft.world.level.block.entity.BlockEntity blockEntity = ServerCompat.level(player).getBlockEntity(pos);
        if (!(blockEntity instanceof cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity table)) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.not_in_station");
            return;
        }
        FreightNetwork.sendResult(player, PackingService.pack(player, table, destinationStationId, planId));
    }

    public static void unpack(ServerPlayer player, BlockPos pos) {
        final PackingTableMenu menu = packingMenu(player, pos);
        if (menu == null) {
            return;
        }
        final net.minecraft.world.level.block.entity.BlockEntity blockEntity = ServerCompat.level(player).getBlockEntity(pos);
        if (!(blockEntity instanceof cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity table)) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.not_in_station");
            return;
        }
        FreightNetwork.sendResult(player, PackingService.unpack(player, table));
    }

    private static PackingTableBlockEntity packingTable(ServerPlayer player, BlockPos pos) {
        return ServerCompat.level(player).getBlockEntity(pos) instanceof PackingTableBlockEntity table ? table : null;
    }

    private static PackingTableMenu packingMenu(ServerPlayer player, BlockPos pos) {
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
            FreightNetwork.sendError(player, "gui.mtr-freight.error.too_far");
            return null;
        }
        if (player.containerMenu instanceof PackingTableMenu menu && menu.getPos().equals(pos)) {
            return menu;
        }
        FreightNetwork.sendError(player, "gui.mtr-freight.error.not_open");
        return null;
    }
}
