package cn.nansai.mtrfreight.fabric;

import cn.nansai.mtrfreight.MtrFreight;
import net.fabricmc.api.ModInitializer;

public final class MtrFreightFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        MtrFreight.initCommon();
    }
}
