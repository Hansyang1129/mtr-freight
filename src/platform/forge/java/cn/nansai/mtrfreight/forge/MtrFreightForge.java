package cn.nansai.mtrfreight.forge;

import cn.nansai.mtrfreight.MtrFreight;
import net.minecraftforge.fml.common.Mod;

@Mod(MtrFreightForge.MOD_ID)
public final class MtrFreightForge {
    /** Forge mod ids do not allow '-'; registry namespaces still use MtrFreight.MOD_ID. */
    public static final String MOD_ID = "mtrfreight";

    public MtrFreightForge() {
        MtrFreight.initCommon();
    }
}
