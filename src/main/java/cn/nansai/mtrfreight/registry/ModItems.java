package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.item.PackageItem;
import cn.nansai.mtrfreight.platform.Platform;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public final class ModItems {
    public static final RegistryEntry<Item> PACKAGE = new RegistryEntry<>(id("package"),
            () -> new PackageItem(ModBlocks.PACKAGE_BLOCK.get(), new Item.Properties().stacksTo(1)));

    private ModItems() {
    }

    public static void register() {
        Platform.registerItem(PACKAGE.id(), PACKAGE);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MtrFreight.MOD_ID, path);
    }
}
