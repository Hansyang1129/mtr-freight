package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.item.PackageItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public final class ModItems {
    public static final Item PACKAGE = new PackageItem(ModBlocks.PACKAGE_BLOCK, new Item.Properties().stacksTo(1));

    private ModItems() {
    }

    public static void register() {
        RegistryCompat.registerItem(id("package"), PACKAGE);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MtrFreight.MOD_ID, path);
    }
}
