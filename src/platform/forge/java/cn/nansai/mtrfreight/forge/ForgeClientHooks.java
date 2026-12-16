package cn.nansai.mtrfreight.forge;

import cn.nansai.mtrfreight.MtrFreightClient;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client-only Forge hooks, loaded through DistExecutor only on the physical client. */
public final class ForgeClientHooks {
    private ForgeClientHooks() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(ForgeClientHooks::onClientSetup);
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) {
                MtrFreightClient.onClientTick(Minecraft.getInstance());
            }
        });
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(MtrFreightClient::initClient);
    }
}
