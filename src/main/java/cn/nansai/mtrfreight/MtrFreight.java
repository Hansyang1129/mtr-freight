package cn.nansai.mtrfreight;

import cn.nansai.mtrfreight.event.StopEvent;
import cn.nansai.mtrfreight.event.VehicleRegistry;
import cn.nansai.mtrfreight.event.VehicleStopQueue;
import cn.nansai.mtrfreight.freight.FreightPlanner;
import cn.nansai.mtrfreight.freight.FreightState;
import cn.nansai.mtrfreight.network.FreightNetwork;
import cn.nansai.mtrfreight.platform.Platform;
import cn.nansai.mtrfreight.registry.ModBlockEntities;
import cn.nansai.mtrfreight.registry.ModBlocks;
import cn.nansai.mtrfreight.registry.ModCreativeTabs;
import cn.nansai.mtrfreight.registry.ModItems;
import cn.nansai.mtrfreight.registry.ModMenus;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MtrFreight {
    public static final String MOD_ID = "mtr-freight";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static boolean initialized;

    private MtrFreight() {
    }

    /** Called by the loader entrypoint after the appropriate platform event bus is available. */
    public static void initCommon() {
        if (initialized) {
            return;
        }
        initialized = true;
        Platform.init();
        FreightConfig.load();
        ModBlocks.register();
        ModItems.register();
        ModBlockEntities.register();
        ModMenus.register();
        ModCreativeTabs.register();
        FreightNetwork.registerServer();
        Platform.registerCommandHandler();
        Platform.registerCommonEvents();
        LOGGER.info("MTR Freight initialized");
    }

    public static void onServerStarted(MinecraftServer server) {
        VehicleStopQueue.clear();
        VehicleRegistry.clear();
        FreightState.get(server);
    }

    public static void onServerStopping(MinecraftServer server) {
        VehicleStopQueue.clear();
        VehicleRegistry.clear();
        FreightPlanner.invalidate();
    }

    public static void onServerTick(MinecraftServer server) {
        final FreightState state = FreightState.get(server);
        final int ticks = server.getTickCount();
        if (ticks == 1) {
            final int stations = cn.nansai.mtrfreight.mtr.MtrDataAccess.getStations(server.overworld()).size();
            LOGGER.info("MTR Freight bridge active: {} overworld station(s)", stations);
        }
        for (StopEvent event : VehicleStopQueue.drain(128)) {
            state.handleStop(event);
        }
        if (ticks % 20 == 0) {
            state.tickBuffers();
        }
        if (ticks % 600 == 0) {
            state.validateContainers();
            state.checkOrphanVehicles();
        }
    }
}
