package cn.nansai.mtrfreight.fare;

import cn.nansai.mtrfreight.mtr.MtrDataAccess;
import com.mtrfares.MtrFaresMod;
import com.mtrfares.config.FareConfig;
import com.mtrfares.fare.FareEngine;
import com.mtrfares.net.BillSnapshot;
import com.mtrfares.tracking.Journey;
import com.mtrfares.tracking.JourneyManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mapping.holder.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;

/** Direct MTRFares 1.2.2 adapter. */
public final class MtrFaresFareProvider implements FareProvider {
    @Override
    public boolean available() {
        return MtrFaresMod.getConfig() != null;
    }

    @Override
    public String currency() {
        final FareConfig config = MtrFaresMod.getConfig();
        return config == null || config.currency == null ? "" : config.currency;
    }

    @Override
    public int balance(ServerPlayer player) {
        try {
            return JourneyManager.getBalance(mapped(player));
        } catch (Throwable ignored) {
            return -1;
        }
    }

    @Override
    public Quote quoteSegment(ServerLevel level, MtrDataAccess.RouteInfo route, int boardIndex, int alightIndex,
                              double distanceMeters, boolean customPricing, double itemMultiplier,
                              FreightPricing.RoutePricing pricing) {
        final FareConfig config = MtrFaresMod.getConfig();
        if (config == null || route == null || boardIndex < 0 || alightIndex >= route.stops().size() || boardIndex > alightIndex) {
            return Quote.unknown();
        }
        try {
            final double multiplier = Math.max(0.0D, itemMultiplier);
            if (customPricing) {
                final FreightPricing.RoutePricing routePricing =
                        pricing == null ? FreightPricing.defaultPricing() : pricing;
                final int base = FreightPricing.customBaseCents(distanceMeters, routePricing);
                final int total = FreightPricing.applyMultiplier(base, multiplier);
                return new Quote(total, true,
                        FreightPricing.breakdown(base, total, multiplier, distanceMeters, routePricing,
                                cents -> FareEngine.format(config, cents)));
            }
            final String dimension = MtrDataAccess.dimensionString(level);
            final String routeKey = dimension + "/" + route.hexId();
            final Journey journey = new Journey(dimension, route.routeId(), route.hexId(), route.routeTypeName(), "");
            journey.distanceMeters = Math.max(0, distanceMeters);
            for (int i = boardIndex; i <= alightIndex; i++) {
                final MtrDataAccess.RouteStop stop = route.stops().get(i);
                journey.addStation(stop.stationId(), stop.stationName(), stop.zone());
            }
            final FareEngine.FareResult result = FareEngine.compute(config, config.findRuleForKey(routeKey), routeKey, route.name(), journey);
            final List<String> breakdown = new ArrayList<>();
            if (result.breakdown != null) {
                for (BillSnapshot.BreakdownLine line : result.breakdown) {
                    breakdown.add(line == null || line.toText() == null ? "" : line.toText().getString());
                }
            }
            final int total = FreightPricing.applyMultiplier(Math.max(0, result.totalCents), multiplier);
            if (multiplier != 1.0D) {
                breakdown.add(String.format("Quantity multiplier: x%.2f -> %s", multiplier, FareEngine.format(config, total)));
            }
            return new Quote(total, true, breakdown);
        } catch (Throwable throwable) {
            return Quote.unknown();
        }
    }

    @Override
    public ChargeResult charge(ServerPlayer player, int totalCents, String reason, int legs, List<String> breakdown) {
        final FareConfig config = MtrFaresMod.getConfig();
        if (config == null) {
            return ChargeResult.fail("gui.mtr-freight.error.fares_unavailable");
        }
        if (!config.chargeEnabled) {
            return ChargeResult.ok(false, balance(player));
        }
        final int balance = balance(player);
        if (!config.allowNegative && balance < totalCents) {
            return ChargeResult.fail("gui.mtr-freight.error.insufficient_balance");
        }
        final ServerPlayerEntity mapped = mapped(player);
        try {
            JourneyManager.setBalance(mapped, balance - totalCents);
            JourneyManager.recordPayment(player.getUUID(), reason, totalCents, legs, toBreakdownLines(breakdown));
            return ChargeResult.ok(true, balance - totalCents);
        } catch (Throwable throwable) {
            try {
                JourneyManager.setBalance(mapped, balance);
            } catch (Throwable ignored) {
            }
            return ChargeResult.fail("gui.mtr-freight.error.charge_failed");
        }
    }

    @Override
    public void refund(ServerPlayer player, int totalCents, String reason) {
        if (totalCents <= 0) {
            return;
        }
        try {
            final ServerPlayerEntity mapped = mapped(player);
            JourneyManager.setBalance(mapped, JourneyManager.getBalance(mapped) + totalCents);
        } catch (Throwable ignored) {
        }
    }

    private static ServerPlayerEntity mapped(ServerPlayer player) {
        return new ServerPlayerEntity(player);
    }

    private static List<BillSnapshot.BreakdownLine> toBreakdownLines(List<String> lines) {
        final List<BillSnapshot.BreakdownLine> result = new ArrayList<>();
        if (lines != null) {
            for (String line : lines) {
                result.add(BillSnapshot.BreakdownLine.literal(line == null ? "" : line));
            }
        }
        return result;
    }
}
