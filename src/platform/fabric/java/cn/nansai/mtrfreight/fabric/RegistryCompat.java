package cn.nansai.mtrfreight.fabric;

import net.minecraft.core.Registry;
//#if MC_VERSION >= 11903
import net.minecraft.core.registries.BuiltInRegistries;
//#endif
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Fabric registry-name compatibility (Registry.X on <1.19.3, BuiltInRegistries.X after). */
public final class RegistryCompat {
    private RegistryCompat() {
    }

    public static void registerBlock(ResourceLocation id, Block block) {
//#if MC_VERSION >= 11903
        Registry.register(BuiltInRegistries.BLOCK, id, block);
//#else
        Registry.register(Registry.BLOCK, id, block);
//#endif
    }

    public static void registerItem(ResourceLocation id, Item item) {
//#if MC_VERSION >= 11903
        Registry.register(BuiltInRegistries.ITEM, id, item);
//#else
        Registry.register(Registry.ITEM, id, item);
//#endif
    }

    public static void registerBlockEntity(ResourceLocation id, BlockEntityType<?> type) {
//#if MC_VERSION >= 11903
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id, type);
//#else
        Registry.register(Registry.BLOCK_ENTITY_TYPE, id, type);
//#endif
    }

    public static void registerMenu(ResourceLocation id, MenuType<?> type) {
//#if MC_VERSION >= 11903
        Registry.register(BuiltInRegistries.MENU, id, type);
//#else
        Registry.register(Registry.MENU, id, type);
//#endif
    }

//#if MC_VERSION >= 12000
    public static void registerCreativeTab(ResourceLocation id, net.minecraft.world.item.CreativeModeTab tab) {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id, tab);
    }
//#endif
}
