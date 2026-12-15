package cn.nansai.mtrfreight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Server side configuration. The client never reads this file; the values that
 * affect a screen (container size) are sent in the screen opening payload.
 */
public final class FreightConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile FreightConfig instance = new FreightConfig();

    /** Number of packages a single vehicle car can carry. */
    public int packagesPerCar = 9;
    /** Number of package slots in a freight container. */
    public int containerSlots = 27;
    /** Maximum number of rides (route segments) in a plan; 0 means unlimited. */
    public int maxSegments = 0;
    /** Maximum number of plans shown in the GUI. */
    public int maxPlans = 3;
    /** Search budget. */
    public int maxSearchNodes = 20000;
    public int searchTimeMs = 100;
    public boolean debug = false;

    // Custom freight pricing, used by routes whose "independent pricing" flag is set.
    /** Base fare per package, in cents. */
    public int freightBaseFareCents = 200;
    /** Distance fare per kilometer, in cents. */
    public int freightPerKmCents = 60;
    /** Minimum custom fare per package, in cents. */
    public int freightMinFareCents = 200;
    /** Maximum custom fare per package, in cents; 0 means unlimited. */
    public int freightMaxFareCents = 1500;
    /** How billable units are counted: ITEM (one per item) or STACK (one per occupied input slot). */
    public String freightMultiplierMode = "ITEM";
    /** Fare percentage per billable unit; 100 means 1x per unit. */
    public int freightMultiplierPercent = 100;

    public static FreightConfig get() {
        return instance;
    }

    public static void load() {
        final Path path = FabricLoader.getInstance().getConfigDir().resolve("mtr-freight.json");
        FreightConfig config = new FreightConfig();
        if (Files.isRegularFile(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                final FreightConfig read = GSON.fromJson(reader, FreightConfig.class);
                if (read != null) {
                    config = read;
                }
            } catch (Exception e) {
                MtrFreight.LOGGER.warn("Could not read {}, using defaults", path, e);
            }
        }
        config.fixup();
        instance = config;
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(config, writer);
            }
        } catch (IOException e) {
            MtrFreight.LOGGER.warn("Could not write {}", path, e);
        }
    }

    private void fixup() {
        packagesPerCar = clamp(packagesPerCar, 1, 27);
        // The first version uses a fixed 27-slot container GUI.
        containerSlots = 27;
        maxSegments = clamp(maxSegments, 0, 512);
        maxPlans = clamp(maxPlans, 1, 3);
        maxSearchNodes = clamp(maxSearchNodes, 100, 200000);
        searchTimeMs = clamp(searchTimeMs, 5, 2000);
        freightBaseFareCents = clamp(freightBaseFareCents, 0, 10_000_000);
        freightPerKmCents = clamp(freightPerKmCents, 0, 10_000_000);
        freightMinFareCents = clamp(freightMinFareCents, 0, 10_000_000);
        freightMaxFareCents = clamp(freightMaxFareCents, 0, 10_000_000);
        if (freightMaxFareCents > 0 && freightMaxFareCents < freightMinFareCents) {
            freightMaxFareCents = freightMinFareCents;
        }
        if (!"STACK".equalsIgnoreCase(freightMultiplierMode)) {
            freightMultiplierMode = "ITEM";
        }
        freightMultiplierPercent = clamp(freightMultiplierPercent, 0, 10_000);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
