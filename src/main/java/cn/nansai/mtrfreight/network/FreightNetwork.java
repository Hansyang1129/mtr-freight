package cn.nansai.mtrfreight.network;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.freight.CargoEntry;
import cn.nansai.mtrfreight.freight.FreightPlanner;
import cn.nansai.mtrfreight.freight.PlanSegment;
import cn.nansai.mtrfreight.service.PackingService;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** Common packet definitions and server-to-client senders. */
public final class FreightNetwork {
    public static final ResourceLocation CHANNEL = new ResourceLocation(MtrFreight.MOD_ID, "main");

    public static final byte C2S_TOGGLE_ROUTE = 1;
    public static final byte C2S_QUERY_ROUTE = 2;
    public static final byte C2S_REQUEST_CATALOG = 3;
    public static final byte C2S_REQUEST_PLANS = 4;
    public static final byte C2S_PACK = 5;
    public static final byte C2S_UNPACK = 6;
    public static final byte C2S_REQUEST_CARGO = 7;
    public static final byte C2S_SET_ROUTE_PRICING = 8;
    public static final byte C2S_SET_ROUTE_PRICING_VALUES = 9;

    public static final byte S2C_ROUTE_STATE = 20;
    public static final byte S2C_CATALOG = 21;
    public static final byte S2C_PLANS = 22;
    public static final byte S2C_RESULT = 23;
    public static final byte S2C_CARGO = 24;

    private FreightNetwork() {
    }

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(CHANNEL, (server, player, handler, buf, sender) -> {
            try {
                final byte type = buf.readByte();
                switch (type) {
                    case C2S_TOGGLE_ROUTE -> {
                        final long routeId = buf.readLong();
                        final boolean enabled = buf.readBoolean();
                        server.execute(() -> FreightServerActions.toggleRoute(player, routeId, enabled));
                    }
                    case C2S_QUERY_ROUTE -> {
                        final long routeId = buf.readLong();
                        server.execute(() -> FreightServerActions.queryRoute(player, routeId));
                    }
                    case C2S_REQUEST_CATALOG -> {
                        final BlockPos pos = buf.readBlockPos();
                        server.execute(() -> FreightServerActions.requestCatalog(player, pos));
                    }
                    case C2S_REQUEST_PLANS -> {
                        final BlockPos pos = buf.readBlockPos();
                        final long destination = buf.readLong();
                        server.execute(() -> FreightServerActions.requestPlans(player, pos, destination));
                    }
                    case C2S_PACK -> {
                        final BlockPos pos = buf.readBlockPos();
                        final long destination = buf.readLong();
                        final long planId = buf.readLong();
                        server.execute(() -> FreightServerActions.pack(player, pos, destination, planId));
                    }
                    case C2S_UNPACK -> {
                        final BlockPos pos = buf.readBlockPos();
                        server.execute(() -> FreightServerActions.unpack(player, pos));
                    }
                    case C2S_REQUEST_CARGO -> server.execute(() -> FreightServerActions.requestCargo(player));
                    case C2S_SET_ROUTE_PRICING -> {
                        final long routeId = buf.readLong();
                        final boolean customPricing = buf.readBoolean();
                        server.execute(() -> FreightServerActions.setRoutePricing(player, routeId, customPricing));
                    }
                    case C2S_SET_ROUTE_PRICING_VALUES -> {
                        final long routeId = buf.readLong();
                        final int base = buf.readInt();
                        final int perKm = buf.readInt();
                        final int min = buf.readInt();
                        final int max = buf.readInt();
                        server.execute(() -> FreightServerActions.setRoutePricingValues(player, routeId, base, perKm, min, max));
                    }
                    default -> {
                    }
                }
            } catch (Throwable throwable) {
                MtrFreight.LOGGER.warn("Bad freight packet from {}", player.getGameProfile().getName(), throwable);
            }
        });
    }

    public static void sendRouteState(ServerPlayer player, long routeId, boolean enabled, boolean customPricing,
                                      int baseFareCents, int perKmCents, int minFareCents, int maxFareCents) {
        final FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeByte(S2C_ROUTE_STATE);
        buf.writeLong(routeId);
        buf.writeBoolean(enabled);
        buf.writeBoolean(customPricing);
        buf.writeInt(baseFareCents);
        buf.writeInt(perKmCents);
        buf.writeInt(minFareCents);
        buf.writeInt(maxFareCents);
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    public static void sendCatalog(ServerPlayer player, BlockPos pos, FreightPlanner.Catalog catalog, int balance, String currency) {
        final FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeByte(S2C_CATALOG);
        buf.writeBlockPos(pos);
        buf.writeVarInt(catalog.revision() == 0 ? 1 : (int) catalog.revision());
        buf.writeInt(balance);
        buf.writeUtf(currency == null ? "" : currency);
        buf.writeVarInt(catalog.entries().size());
        for (FreightPlanner.CatalogEntry entry : catalog.entries()) {
            buf.writeLong(entry.stationId());
            buf.writeUtf(entry.name());
            buf.writeLong(entry.zone());
            buf.writeDouble(entry.x());
            buf.writeDouble(entry.y());
            buf.writeDouble(entry.z());
            buf.writeByte(entry.status().ordinal());
            buf.writeVarInt(entry.minFareCents());
            buf.writeVarInt(entry.transfers());
            buf.writeBoolean(entry.fareKnown());
        }
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    public static void sendPlans(ServerPlayer player, BlockPos pos, long destinationStationId, String destinationName,
                                 List<FreightPlanner.PlanQuote> plans) {
        final FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeByte(S2C_PLANS);
        buf.writeBlockPos(pos);
        buf.writeLong(destinationStationId);
        buf.writeUtf(destinationName == null ? "" : destinationName);
        buf.writeVarInt(plans.size());
        for (FreightPlanner.PlanQuote plan : plans) {
            buf.writeLong(plan.planId());
            buf.writeInt(plan.totalFareCents());
            buf.writeBoolean(plan.fareKnown());
            buf.writeDouble(plan.distanceMeters());
            buf.writeDouble(plan.durationMinutes());
            buf.writeVarInt(plan.segments().size());
            for (PlanSegment segment : plan.segments()) {
                buf.writeLong(segment.routeId);
                buf.writeLong(segment.boardStationId);
                buf.writeLong(segment.alightStationId);
                buf.writeUtf(segment.routeName);
                buf.writeUtf(segment.boardName);
                buf.writeUtf(segment.alightName);
                buf.writeUtf(segment.routeTypeName);
                buf.writeUtf(segment.routeHexId);
                buf.writeInt(segment.boardIndex);
                buf.writeInt(segment.alightIndex);
                buf.writeInt(segment.fareCents);
                buf.writeDouble(segment.distanceMeters);
                buf.writeUtf(segment.dimension);
            }
        }
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    public static void sendCargo(ServerPlayer player, List<CargoEntry> entries) {
        final FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeByte(S2C_CARGO);
        buf.writeVarInt(entries.size());
        for (CargoEntry entry : entries) {
            buf.writeUUID(entry.id());
            buf.writeUtf(entry.ownerName());
            buf.writeUtf(entry.originName());
            buf.writeUtf(entry.destinationName());
            buf.writeUtf(entry.state());
            buf.writeUtf(entry.currentStationName());
            buf.writeLong(entry.vehicleId());
            buf.writeVarInt(entry.segmentIndex());
            buf.writeVarInt(entry.planSize());
            buf.writeInt(entry.totalFareCents());
            buf.writeBoolean(entry.farePaid());
            buf.writeLong(entry.createdAt());
        }
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    public static void sendResult(ServerPlayer player, PackingService.ActionResult result) {
        final FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeByte(S2C_RESULT);
        buf.writeBoolean(result.success());
        buf.writeUtf(result.key());
        buf.writeUtf(result.arg());
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    public static void sendError(ServerPlayer player, String key) {
        sendResult(player, PackingService.ActionResult.fail(key));
    }
}
