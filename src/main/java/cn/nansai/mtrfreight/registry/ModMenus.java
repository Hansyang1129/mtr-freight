package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.menu.FreightContainerMenu;
import cn.nansai.mtrfreight.menu.PackingTableMenu;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;

public final class ModMenus {
    public static final MenuType<FreightContainerMenu> FREIGHT_CONTAINER =
            new ExtendedScreenHandlerType<>(FreightContainerMenu::new);
    public static final MenuType<PackingTableMenu> PACKING_TABLE =
            new ExtendedScreenHandlerType<>(PackingTableMenu::new);

    private ModMenus() {
    }

    public static void register() {
        RegistryCompat.registerMenu(id("freight_container"), FREIGHT_CONTAINER);
        RegistryCompat.registerMenu(id("packing_table"), PACKING_TABLE);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MtrFreight.MOD_ID, path);
    }
}
