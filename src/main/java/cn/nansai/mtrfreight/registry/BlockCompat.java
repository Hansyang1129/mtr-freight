package cn.nansai.mtrfreight.registry;

import net.minecraft.world.level.block.state.BlockBehaviour;
//#if MC_VERSION < 12000
import net.minecraft.world.level.material.Material;
//#endif

/** Hides the 1.20 removal of Material from BlockBehaviour.Properties.of(...). */
public final class BlockCompat {
    private BlockCompat() {
    }

    public static BlockBehaviour.Properties properties() {
//#if MC_VERSION >= 12000
        return BlockBehaviour.Properties.of();
//#else
        return BlockBehaviour.Properties.of(Material.STONE);
//#endif
    }
}
