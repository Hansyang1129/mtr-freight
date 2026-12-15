package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.blockentity.FreightContainerBlockEntity;
import cn.nansai.mtrfreight.blockentity.PackageBlockEntity;
import cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    public static final BlockEntityType<FreightContainerBlockEntity> FREIGHT_CONTAINER =
            BlockEntityCompat.create(FreightContainerBlockEntity::new, ModBlocks.FREIGHT_CONTAINER);
    public static final BlockEntityType<PackingTableBlockEntity> PACKING_TABLE =
            BlockEntityCompat.create(PackingTableBlockEntity::new, ModBlocks.PACKING_TABLE);
    public static final BlockEntityType<PackageBlockEntity> PACKAGE_BLOCK =
            BlockEntityCompat.create(PackageBlockEntity::new, ModBlocks.PACKAGE_BLOCK);

    private ModBlockEntities() {
    }

    public static void register() {
        RegistryCompat.registerBlockEntity(id("freight_container"), FREIGHT_CONTAINER);
        RegistryCompat.registerBlockEntity(id("packing_table"), PACKING_TABLE);
        RegistryCompat.registerBlockEntity(id("package_block"), PACKAGE_BLOCK);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MtrFreight.MOD_ID, path);
    }
}
