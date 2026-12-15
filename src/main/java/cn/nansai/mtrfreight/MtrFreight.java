package cn.nansai.mtrfreight;

import cn.nansai.mtrfreight.command.MtrFreightCommands;
import cn.nansai.mtrfreight.event.StopEvent;
import cn.nansai.mtrfreight.event.VehicleRegistry;
import cn.nansai.mtrfreight.event.VehicleStopQueue;
import cn.nansai.mtrfreight.freight.FreightPlanner;
import cn.nansai.mtrfreight.freight.FreightState;
import cn.nansai.mtrfreight.network.FreightNetwork;
import cn.nansai.mtrfreight.registry.ModBlockEntities;
import cn.nansai.mtrfreight.registry.ModBlocks;
import cn.nansai.mtrfreight.registry.ModCreativeTabs;
import cn.nansai.mtrfreight.registry.ModItems;
import cn.nansai.mtrfreight.registry.ModMenus;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MtrFreight implements ModInitializer {
    public static final String MOD_ID = "mtr-freight";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        FreightConfig.load();
        ModItems.register();
        ModBlocks.register();
        ModBlockEntities.register();
        ModMenus.register();
        ModCreativeTabs.register();
        FreightNetwork.registerServer();
        MtrFreightCommands.register();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            VehicleStopQueue.clear();
            VehicleRegistry.clear();
            FreightState.get(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            VehicleStopQueue.clear();
            VehicleRegistry.clear();
            FreightPlanner.invalidate();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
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
        });
        LOGGER.info("MTR Freight initialized");
    }
}
