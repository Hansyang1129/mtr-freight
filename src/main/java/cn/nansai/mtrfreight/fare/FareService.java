package cn.nansai.mtrfreight.fare;

import cn.nansai.mtrfreight.mtr.MtrDataAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** MTRFares-backed fare service. MTRFares is a required dependency. */
public final class FareService {
    private static FareProvider provider;

    private FareService() {
    }

    public static FareProvider provider() {
        if (provider == null) {
            provider = new MtrFaresFareProvider();
        }
        return provider;
    }

    public static boolean available() {
        return provider().available();
    }

    public static String currency() {
        return provider().currency();
    }

    public static int balance(ServerPlayer player) {
        return provider().balance(player);
    }

    public static FareProvider.Quote quote(ServerLevel level, MtrDataAccess.RouteInfo route, int boardIndex, int alightIndex,
                                           double distanceMeters, boolean customPricing, double itemMultiplier,
                                           FreightPricing.RoutePricing pricing) {
        return provider().quoteSegment(level, route, boardIndex, alightIndex, distanceMeters, customPricing,
                itemMultiplier, pricing);
    }

    public static FareProvider.ChargeResult charge(ServerPlayer player, int totalCents, String reason, int legs, List<String> breakdown) {
        return provider().charge(player, totalCents, reason, legs, breakdown);
    }

    public static void refund(ServerPlayer player, int totalCents, String reason) {
        provider().refund(player, totalCents, reason);
    }
}
