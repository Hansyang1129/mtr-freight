package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.menu.FreightContainerMenu;
import cn.nansai.mtrfreight.menu.PackingTableMenu;
import cn.nansai.mtrfreight.platform.Platform;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;

public final class ModMenus {
    public static final RegistryEntry<MenuType<FreightContainerMenu>> FREIGHT_CONTAINER =
            new RegistryEntry<>(id("freight_container"),
                    () -> Platform.createMenuType(FreightContainerMenu::new));
    public static final RegistryEntry<MenuType<PackingTableMenu>> PACKING_TABLE =
            new RegistryEntry<>(id("packing_table"),
                    () -> Platform.createMenuType(PackingTableMenu::new));

    private ModMenus() {
    }

    public static void register() {
        Platform.registerMenu(FREIGHT_CONTAINER.id(), FREIGHT_CONTAINER);
        Platform.registerMenu(PACKING_TABLE.id(), PACKING_TABLE);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MtrFreight.MOD_ID, path);
    }
}
