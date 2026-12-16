package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.blockentity.FreightContainerBlockEntity;
import cn.nansai.mtrfreight.blockentity.PackageBlockEntity;
import cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity;
import cn.nansai.mtrfreight.platform.Platform;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    public static final RegistryEntry<BlockEntityType<FreightContainerBlockEntity>> FREIGHT_CONTAINER =
            new RegistryEntry<>(id("freight_container"), () -> BlockEntityCompat.create(
                    FreightContainerBlockEntity::new, ModBlocks.FREIGHT_CONTAINER.get()));
    public static final RegistryEntry<BlockEntityType<PackingTableBlockEntity>> PACKING_TABLE =
            new RegistryEntry<>(id("packing_table"), () -> BlockEntityCompat.create(
                    PackingTableBlockEntity::new, ModBlocks.PACKING_TABLE.get()));
    public static final RegistryEntry<BlockEntityType<PackageBlockEntity>> PACKAGE_BLOCK =
            new RegistryEntry<>(id("package_block"), () -> BlockEntityCompat.create(
                    PackageBlockEntity::new, ModBlocks.PACKAGE_BLOCK.get()));

    private ModBlockEntities() {
    }

    public static void register() {
        Platform.registerBlockEntity(FREIGHT_CONTAINER.id(), FREIGHT_CONTAINER);
        Platform.registerBlockEntity(PACKING_TABLE.id(), PACKING_TABLE);
        Platform.registerBlockEntity(PACKAGE_BLOCK.id(), PACKAGE_BLOCK);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MtrFreight.MOD_ID, path);
    }
}
