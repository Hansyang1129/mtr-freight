package cn.nansai.mtrfreight.client;

import cn.nansai.mtrfreight.client.screen.CargoScreen;
import cn.nansai.mtrfreight.client.screen.PackingTableScreen;
import cn.nansai.mtrfreight.fare.FreightPricing;
import cn.nansai.mtrfreight.freight.CargoEntry;
import cn.nansai.mtrfreight.freight.FreightPlanner;
import cn.nansai.mtrfreight.freight.PlanSegment;
import cn.nansai.mtrfreight.network.FreightNetwork;
import cn.nansai.mtrfreight.platform.Platform;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/** Client-only packet registration and senders. */
public final class ClientFreightNetwork {
    private ClientFreightNetwork() {
    }

    public static void registerClient() {
        Platform.registerClientReceiver(FreightNetwork.CHANNEL, buf -> {
            try {
                final Minecraft client = Minecraft.getInstance();
                final byte type = buf.readByte();
                switch (type) {
                    case FreightNetwork.S2C_ROUTE_STATE -> {
                        final long routeId = buf.readLong();
                        final boolean enabled = buf.readBoolean();
                        final boolean customPricing = buf.readBoolean();
                        final FreightPricing.RoutePricing pricing = new FreightPricing.RoutePricing(
                                buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt());
                        client.execute(() -> ClientFreightState.applyRouteState(
                                routeId, enabled, customPricing, pricing));
                    }
                    case FreightNetwork.S2C_CATALOG -> {
                        final BlockPos pos = buf.readBlockPos();
                        final int revision = buf.readVarInt();
                        final int balance = buf.readInt();
                        final String currency = buf.readUtf();
                        final int count = buf.readVarInt();
                        final List<FreightPlanner.CatalogEntry> entries = new ArrayList<>(count);
                        for (int i = 0; i < count; i++) {
                            final long stationId = buf.readLong();
                            final String name = buf.readUtf();
                            final long zone = buf.readLong();
                            final double x = buf.readDouble();
                            final double y = buf.readDouble();
                            final double z = buf.readDouble();
                            final int status = buf.readByte();
                            final int fare = buf.readVarInt();
                            final int transfers = buf.readVarInt();
                            final boolean fareKnown = buf.readBoolean();
                            final FreightPlanner.CatalogStatus[] statuses = FreightPlanner.CatalogStatus.values();
                            entries.add(new FreightPlanner.CatalogEntry(stationId, name, zone, x, y, z,
                                    statuses[Math.max(0, Math.min(statuses.length - 1, status))], fare, transfers, fareKnown));
                        }
                        client.execute(() -> PackingTableScreen.handleCatalog(pos, new FreightPlanner.Catalog(revision, entries), balance, currency));
                    }
                    case FreightNetwork.S2C_PLANS -> {
                        final BlockPos pos = buf.readBlockPos();
                        final long destinationId = buf.readLong();
                        final String destinationName = buf.readUtf();
                        final int count = buf.readVarInt();
                        final List<FreightPlanner.PlanQuote> plans = new ArrayList<>(count);
                        for (int i = 0; i < count; i++) {
                            final long planId = buf.readLong();
                            final int fare = buf.readInt();
                            final boolean fareKnown = buf.readBoolean();
                            final double distance = buf.readDouble();
                            final double duration = buf.readDouble();
                            final int segmentCount = buf.readVarInt();
                            final List<PlanSegment> segments = new ArrayList<>(segmentCount);
                            for (int j = 0; j < segmentCount; j++) {
                                final PlanSegment segment = new PlanSegment();
                                segment.routeId = buf.readLong();
                                segment.boardStationId = buf.readLong();
                                segment.alightStationId = buf.readLong();
                                segment.routeName = buf.readUtf();
                                segment.boardName = buf.readUtf();
                                segment.alightName = buf.readUtf();
                                segment.routeTypeName = buf.readUtf();
                                segment.routeHexId = buf.readUtf();
                                segment.boardIndex = buf.readInt();
                                segment.alightIndex = buf.readInt();
                                segment.fareCents = buf.readInt();
                                segment.distanceMeters = buf.readDouble();
                                segment.dimension = buf.readUtf();
                                segments.add(segment);
                            }
                            plans.add(new FreightPlanner.PlanQuote(planId, 0, destinationId, segments,
                                    fare, fareKnown, distance, duration, System.currentTimeMillis(), 0, 1.0D));
                        }
                        client.execute(() -> PackingTableScreen.handlePlans(pos, destinationId, destinationName, plans));
                    }
                    case FreightNetwork.S2C_RESULT -> {
                        final boolean success = buf.readBoolean();
                        final String key = buf.readUtf();
                        final String arg = buf.readUtf();
                        client.execute(() -> PackingTableScreen.handleResult(success, key, arg));
                    }
                    case FreightNetwork.S2C_CARGO -> {
                        final int count = buf.readVarInt();
                        final List<CargoEntry> entries = new ArrayList<>(count);
                        for (int i = 0; i < count; i++) {
                            entries.add(new CargoEntry(
                                    buf.readUUID(),
                                    buf.readUtf(),
                                    buf.readUtf(),
                                    buf.readUtf(),
                                    buf.readUtf(),
                                    buf.readUtf(),
                                    buf.readLong(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readInt(),
                                    buf.readBoolean(),
                                    buf.readLong()));
                        }
                        client.execute(() -> CargoScreen.open(entries));
                    }
                    default -> {
                    }
                }
            } catch (Throwable throwable) {
                cn.nansai.mtrfreight.MtrFreight.LOGGER.warn("Bad freight S2C packet", throwable);
            }
        });
    }

    public static void toggleRoute(long routeId, boolean enabled) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(FreightNetwork.C2S_TOGGLE_ROUTE);
        buf.writeLong(routeId);
        buf.writeBoolean(enabled);
        Platform.sendToServer(FreightNetwork.CHANNEL, buf);
    }

    public static void queryRoute(long routeId) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(FreightNetwork.C2S_QUERY_ROUTE);
        buf.writeLong(routeId);
        Platform.sendToServer(FreightNetwork.CHANNEL, buf);
    }

    public static void setRoutePricing(long routeId, boolean customPricing) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(FreightNetwork.C2S_SET_ROUTE_PRICING);
        buf.writeLong(routeId);
        buf.writeBoolean(customPricing);
        Platform.sendToServer(FreightNetwork.CHANNEL, buf);
    }

    public static void setRoutePricingValues(long routeId, int baseFareCents, int perKmCents,
                                             int minFareCents, int maxFareCents) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(FreightNetwork.C2S_SET_ROUTE_PRICING_VALUES);
        buf.writeLong(routeId);
        buf.writeInt(baseFareCents);
        buf.writeInt(perKmCents);
        buf.writeInt(minFareCents);
        buf.writeInt(maxFareCents);
        Platform.sendToServer(FreightNetwork.CHANNEL, buf);
    }

    public static void requestCatalog(BlockPos pos) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(FreightNetwork.C2S_REQUEST_CATALOG);
        buf.writeBlockPos(pos);
        Platform.sendToServer(FreightNetwork.CHANNEL, buf);
    }

    public static void requestPlans(BlockPos pos, long destinationStationId) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(FreightNetwork.C2S_REQUEST_PLANS);
        buf.writeBlockPos(pos);
        buf.writeLong(destinationStationId);
        Platform.sendToServer(FreightNetwork.CHANNEL, buf);
    }

    public static void pack(BlockPos pos, long destinationStationId, long planId) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(FreightNetwork.C2S_PACK);
        buf.writeBlockPos(pos);
        buf.writeLong(destinationStationId);
        buf.writeLong(planId);
        Platform.sendToServer(FreightNetwork.CHANNEL, buf);
    }

    public static void unpack(BlockPos pos) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(FreightNetwork.C2S_UNPACK);
        buf.writeBlockPos(pos);
        Platform.sendToServer(FreightNetwork.CHANNEL, buf);
    }

    public static void requestCargo() {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(FreightNetwork.C2S_REQUEST_CARGO);
        Platform.sendToServer(FreightNetwork.CHANNEL, buf);
    }

    public static void message(String key, String arg) {
        ClientFreightState.message(key, arg);
    }

    public static Minecraft minecraft() {
        return Minecraft.getInstance();
    }
}
