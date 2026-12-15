package cn.nansai.mtrfreight.fare;

import cn.nansai.mtrfreight.FreightConfig;
import cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity;
import com.mtrfares.config.FareConfig;
import com.mtrfares.fare.FareEngine;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Freight-specific pricing used by routes that are flagged as independently
 * priced. MTRFares remains the wallet/ledger; this class only computes the
 * freight charge.
 */
public final class FreightPricing {
    private FreightPricing() {
    }

    /** Multiplier for the current contents of a packing table. */
    public static double multiplier(PackingTableBlockEntity table) {
        int stacks = 0;
        int items = 0;
        for (int i = 0; i < PackingTableBlockEntity.INPUT_SLOTS; i++) {
            final ItemStack stack = table.getStack(i);
            if (!stack.isEmpty()) {
                stacks++;
                items += stack.getCount();
            }
        }
        return multiplier(stacks, items);
    }

    /** Multiplier for a list of package contents (9 input slots). */
    public static double multiplier(List<ItemStack> contents) {
        int stacks = 0;
        int items = 0;
        for (ItemStack stack : contents) {
            if (stack != null && !stack.isEmpty()) {
                stacks++;
                items += stack.getCount();
            }
        }
        return multiplier(stacks, items);
    }

    private static double multiplier(int stacks, int items) {
        final FreightConfig config = FreightConfig.get();
        final int units = "ITEM".equalsIgnoreCase(config.freightMultiplierMode) ? items : stacks;
        if (units <= 0) {
            return 1.0D;
        }
        return Math.max(1.0D, units * (config.freightMultiplierPercent / 100.0D));
    }

    /** Per-route price parameters. */
    public record RoutePricing(int baseFareCents, int perKmCents, int minFareCents, int maxFareCents) {
    }

    public static RoutePricing defaultPricing() {
        final FreightConfig config = FreightConfig.get();
        return new RoutePricing(config.freightBaseFareCents, config.freightPerKmCents,
                config.freightMinFareCents, config.freightMaxFareCents);
    }

    /** Base custom fare before the item multiplier. */
    public static int customBaseCents(double distanceMeters) {
        return customBaseCents(distanceMeters, defaultPricing());
    }

    public static int customBaseCents(double distanceMeters, RoutePricing pricing) {
        final RoutePricing p = pricing == null ? defaultPricing() : pricing;
        double fare = p.baseFareCents() + Math.max(0.0D, distanceMeters) / 1000.0D * p.perKmCents();
        if (p.maxFareCents() > 0) {
            fare = Math.min(fare, p.maxFareCents());
        }
        fare = Math.max(fare, p.minFareCents());
        return Math.max(0, (int) Math.round(fare));
    }

    public static int applyMultiplier(int cents, double multiplier) {
        if (cents <= 0 || multiplier <= 0.0D) {
            return Math.max(0, cents);
        }
        return Math.max(0, (int) Math.round(cents * multiplier));
    }

    public static List<String> breakdown(int baseCents, int totalCents, double multiplier, double distanceMeters,
                                         FareConfig fares, RoutePricing pricing) {
        final List<String> lines = new ArrayList<>();
        final RoutePricing p = pricing == null ? defaultPricing() : pricing;
        final double kilometers = Math.max(0.0D, distanceMeters) / 1000.0D;
        lines.add("Freight base: " + format(fares, Math.max(0, p.baseFareCents())));
        lines.add(String.format("Distance: %.2f km @ %s/km", kilometers,
                format(fares, Math.max(0, p.perKmCents()))));
        lines.add(String.format("Quantity multiplier: x%.2f -> %s", multiplier, format(fares, totalCents)));
        return lines;
    }

    private static String format(FareConfig fares, int cents) {
        return FareEngine.format(fares, Math.max(0, cents));
    }
}
