package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.block.FreightContainerBlock;
import cn.nansai.mtrfreight.block.PackageBlock;
import cn.nansai.mtrfreight.block.PackingTableBlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class ModBlocks {
    public static final Block FREIGHT_CONTAINER = new FreightContainerBlock(BlockCompat.properties()
            .strength(2.0F, 6.0F).requiresCorrectToolForDrops());
    public static final Block PACKING_TABLE = new PackingTableBlock(BlockCompat.properties()
            .strength(2.0F, 6.0F).requiresCorrectToolForDrops());
    /** Placed package. Its item is ModItems.PACKAGE (a BlockItem), not a generated BlockItem. */
    public static final Block PACKAGE_BLOCK = new PackageBlock(BlockCompat.properties()
            .strength(0.5F));

    private ModBlocks() {
    }

    public static void register() {
        registerWithItem("freight_container", FREIGHT_CONTAINER);
        registerWithItem("packing_table", PACKING_TABLE);
        RegistryCompat.registerBlock(id("package_block"), PACKAGE_BLOCK);
    }

    private static void registerWithItem(String name, Block block) {
        final ResourceLocation id = id(name);
        RegistryCompat.registerBlock(id, block);
        RegistryCompat.registerItem(id, new BlockItem(block, new Item.Properties()));
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MtrFreight.MOD_ID, path);
    }
}
