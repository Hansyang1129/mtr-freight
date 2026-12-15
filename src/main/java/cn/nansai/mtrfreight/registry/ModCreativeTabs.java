package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** A dedicated creative tab for the mod's blocks and package item. */
public final class ModCreativeTabs {
    public static final CreativeModeTab FREIGHT = CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
            .title(Component.translatable("itemGroup.mtr-freight"))
            .icon(() -> new ItemStack(ModBlocks.PACKING_TABLE))
            .displayItems((parameters, output) -> {
                output.accept(ModBlocks.FREIGHT_CONTAINER);
                output.accept(ModBlocks.PACKING_TABLE);
                output.accept(ModItems.PACKAGE);
            })
            .build();

    private ModCreativeTabs() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB,
                new ResourceLocation(MtrFreight.MOD_ID, "freight"), FREIGHT);
    }
}
