package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.fabric.RegistryCompat;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

//#if MC_VERSION >= 12000
/** Modern registry-backed creative tab (1.20+). */
public final class ModCreativeTabs {
    public static final CreativeModeTab FREIGHT = CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
            .title(Component.translatable("itemGroup.mtr-freight"))
            .icon(() -> new ItemStack(ModBlocks.PACKING_TABLE.get()))
            .displayItems((parameters, output) -> {
                output.accept(ModBlocks.FREIGHT_CONTAINER.get());
                output.accept(ModBlocks.PACKING_TABLE.get());
                output.accept(ModItems.PACKAGE.get());
            })
            .build();

    private ModCreativeTabs() {
    }

    public static void register() {
        RegistryCompat.registerCreativeTab(new ResourceLocation(MtrFreight.MOD_ID, "freight"), FREIGHT);
    }
}
//#elseif MC_VERSION >= 11903
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;

/** 1.19.4 creative tab: FabricItemGroup.builder registers the tab when built. */
public final class ModCreativeTabs {
    public static final CreativeModeTab FREIGHT = FabricItemGroup.builder(
                    new ResourceLocation(MtrFreight.MOD_ID, "freight"))
            .title(Component.translatable("itemGroup.mtr-freight"))
            .icon(() -> new ItemStack(ModBlocks.PACKING_TABLE.get()))
            .displayItems((parameters, output) -> {
                output.accept(ModBlocks.FREIGHT_CONTAINER.get());
                output.accept(ModBlocks.PACKING_TABLE.get());
                output.accept(ModItems.PACKAGE.get());
            })
            .build();

    private ModCreativeTabs() {
    }

    public static void register() {
    }
}
//#else
import net.fabricmc.fabric.api.client.itemgroup.FabricItemGroupBuilder;

/** Legacy Fabric item group (1.18.2 / 1.19.2); FabricItemGroupBuilder registers it on build. */
public final class ModCreativeTabs {
    public static final CreativeModeTab FREIGHT = FabricItemGroupBuilder.create(
                    new ResourceLocation(MtrFreight.MOD_ID, "freight"))
            .icon(() -> new ItemStack(ModBlocks.PACKING_TABLE.get()))
            .appendItems(stacks -> {
                stacks.add(new ItemStack(ModBlocks.FREIGHT_CONTAINER.get()));
                stacks.add(new ItemStack(ModBlocks.PACKING_TABLE.get()));
                stacks.add(new ItemStack(ModItems.PACKAGE.get()));
            })
            .build();

    private ModCreativeTabs() {
    }

    public static void register() {
    }
}
//#endif
