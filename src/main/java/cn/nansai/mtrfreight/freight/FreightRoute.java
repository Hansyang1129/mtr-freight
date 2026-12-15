package cn.nansai.mtrfreight.freight;

import cn.nansai.mtrfreight.FreightConfig;
import cn.nansai.mtrfreight.fare.FreightPricing;
import net.minecraft.nbt.CompoundTag;

/** The per-dimension "this route carries freight" flag and its pricing. */
public final class FreightRoute {
    public String dimension = "";
    public long routeId;
    public boolean enabled;
    /**
     * True: use mtr-freight's own freight formula (the default, required for
     * mixed passenger/freight routes). False: use the MTRFares route rule.
     */
    public boolean customPricing = true;
    public int freightBaseFareCents;
    public int freightPerKmCents;
    public int freightMinFareCents;
    public int freightMaxFareCents;
    public String routeName = "";
    public String routeNumber = "";
    public String routeHexId = "";
    public String routeTypeName = "NORMAL";

    public FreightRoute() {
    }

    public FreightRoute(String dimension, long routeId) {
        this.dimension = dimension;
        this.routeId = routeId;
        applyConfigDefaults();
    }

    /** Copies the global freight formula into this route. */
    public void applyConfigDefaults() {
        final FreightConfig config = FreightConfig.get();
        freightBaseFareCents = config.freightBaseFareCents;
        freightPerKmCents = config.freightPerKmCents;
        freightMinFareCents = config.freightMinFareCents;
        freightMaxFareCents = config.freightMaxFareCents;
    }

    public FreightPricing.RoutePricing pricing() {
        return new FreightPricing.RoutePricing(
                freightBaseFareCents, freightPerKmCents, freightMinFareCents, freightMaxFareCents);
    }

    public static String key(String dimension, long routeId) {
        return dimension + "/" + routeId;
    }

    public String key() {
        return key(dimension, routeId);
    }

    public CompoundTag save() {
        final CompoundTag tag = new CompoundTag();
        tag.putString("dimension", dimension);
        tag.putLong("routeId", routeId);
        tag.putBoolean("enabled", enabled);
        tag.putBoolean("customPricing", customPricing);
        tag.putInt("freightBaseFareCents", freightBaseFareCents);
        tag.putInt("freightPerKmCents", freightPerKmCents);
        tag.putInt("freightMinFareCents", freightMinFareCents);
        tag.putInt("freightMaxFareCents", freightMaxFareCents);
        tag.putString("routeName", routeName);
        tag.putString("routeNumber", routeNumber);
        tag.putString("routeHexId", routeHexId);
        tag.putString("routeTypeName", routeTypeName);
        return tag;
    }

    public static FreightRoute load(CompoundTag tag) {
        final FreightRoute route = new FreightRoute();
        route.dimension = tag.getString("dimension");
        route.routeId = tag.getLong("routeId");
        route.enabled = tag.getBoolean("enabled");
        route.customPricing = !tag.contains("customPricing") || tag.getBoolean("customPricing");
        final FreightConfig config = FreightConfig.get();
        route.freightBaseFareCents = tag.contains("freightBaseFareCents")
                ? tag.getInt("freightBaseFareCents") : config.freightBaseFareCents;
        route.freightPerKmCents = tag.contains("freightPerKmCents")
                ? tag.getInt("freightPerKmCents") : config.freightPerKmCents;
        route.freightMinFareCents = tag.contains("freightMinFareCents")
                ? tag.getInt("freightMinFareCents") : config.freightMinFareCents;
        route.freightMaxFareCents = tag.contains("freightMaxFareCents")
                ? tag.getInt("freightMaxFareCents") : config.freightMaxFareCents;
        route.routeName = tag.getString("routeName");
        route.routeNumber = tag.getString("routeNumber");
        route.routeHexId = tag.getString("routeHexId");
        route.routeTypeName = tag.getString("routeTypeName");
        return route;
    }
}
