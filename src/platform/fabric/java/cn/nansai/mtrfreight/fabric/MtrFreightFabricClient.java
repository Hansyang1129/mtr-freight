package cn.nansai.mtrfreight.fabric;

import cn.nansai.mtrfreight.MtrFreightClient;
import net.fabricmc.api.ClientModInitializer;

public final class MtrFreightFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MtrFreightClient.initClient();
    }
}
