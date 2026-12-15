package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.blockentity.FreightContainerBlockEntity;
import cn.nansai.mtrfreight.blockentity.PackageBlockEntity;
import cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    public static final BlockEntityType<FreightContainerBlockEntity> FREIGHT_CONTAINER =
            BlockEntityType.Builder.of(FreightContainerBlockEntity::new, ModBlocks.FREIGHT_CONTAINER).build(null);
    public static final BlockEntityType<PackingTableBlockEntity> PACKING_TABLE =
            BlockEntityType.Builder.of(PackingTableBlockEntity::new, ModBlocks.PACKING_TABLE).build(null);
    public static final BlockEntityType<PackageBlockEntity> PACKAGE_BLOCK =
            BlockEntityType.Builder.of(PackageBlockEntity::new, ModBlocks.PACKAGE_BLOCK).build(null);

    private ModBlockEntities() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("freight_container"), FREIGHT_CONTAINER);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("packing_table"), PACKING_TABLE);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("package_block"), PACKAGE_BLOCK);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MtrFreight.MOD_ID, path);
    }
}
