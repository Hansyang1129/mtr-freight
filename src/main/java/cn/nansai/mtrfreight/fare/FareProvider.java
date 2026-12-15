package cn.nansai.mtrfreight.fare;

import cn.nansai.mtrfreight.mtr.MtrDataAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Pricing and wallet adapter. The MTRFares implementation is selected by
 * {@link FareService}; the rest of the mod only depends on this interface.
 */
public interface FareProvider {
    boolean available();

    String currency();

    int balance(ServerPlayer player);

    Quote quoteSegment(ServerLevel level, MtrDataAccess.RouteInfo route, int boardIndex, int alightIndex,
                       double distanceMeters, boolean customPricing, double itemMultiplier,
                       FreightPricing.RoutePricing pricing);

    ChargeResult charge(ServerPlayer player, int totalCents, String reason, int legs, List<String> breakdown);

    void refund(ServerPlayer player, int totalCents, String reason);

    record Quote(int cents, boolean known, List<String> breakdown) {
        public static Quote unknown() {
            return new Quote(0, false, List.of());
        }
    }

    record ChargeResult(boolean success, boolean charged, String error, int balanceAfter) {
        public static ChargeResult ok(boolean charged, int balanceAfter) {
            return new ChargeResult(true, charged, "", balanceAfter);
        }

        public static ChargeResult fail(String error) {
            return new ChargeResult(false, false, error, -1);
        }
    }
}
