package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.block.FreightContainerBlock;
import cn.nansai.mtrfreight.block.PackageBlock;
import cn.nansai.mtrfreight.block.PackingTableBlock;
import cn.nansai.mtrfreight.platform.Platform;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class ModBlocks {
    public static final RegistryEntry<Block> FREIGHT_CONTAINER = new RegistryEntry<>(id("freight_container"),
            () -> new FreightContainerBlock(BlockCompat.properties()
                    .strength(2.0F, 6.0F).requiresCorrectToolForDrops()));
    public static final RegistryEntry<Block> PACKING_TABLE = new RegistryEntry<>(id("packing_table"),
            () -> new PackingTableBlock(BlockCompat.properties()
                    .strength(2.0F, 6.0F).requiresCorrectToolForDrops()));
    /** Placed package. Its item is ModItems.PACKAGE (a BlockItem), not a generated BlockItem. */
    public static final RegistryEntry<Block> PACKAGE_BLOCK = new RegistryEntry<>(id("package_block"),
            () -> new PackageBlock(BlockCompat.properties().strength(0.5F)));

    private ModBlocks() {
    }

    public static void register() {
        registerWithItem(FREIGHT_CONTAINER);
        registerWithItem(PACKING_TABLE);
        Platform.registerBlock(PACKAGE_BLOCK.id(), PACKAGE_BLOCK);
    }

    private static void registerWithItem(RegistryEntry<Block> block) {
        Platform.registerBlock(block.id(), block);
        Platform.registerItem(block.id(), () -> new BlockItem(block.get(), new Item.Properties()));
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MtrFreight.MOD_ID, path);
    }
}
