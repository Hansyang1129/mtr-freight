package cn.nansai.mtrfreight.registry;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.platform.Platform;
import cn.nansai.mtrfreight.util.ComponentCompat;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

//#if MC_VERSION >= 12000
/** Modern registry-backed creative tab (1.20+), registered through DeferredRegister. */
public final class ModCreativeTabs {
    private ModCreativeTabs() {
    }

    public static void register() {
        Platform.registerCreativeTab(new ResourceLocation(MtrFreight.MOD_ID, "freight"), () ->
                CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                        .title(ComponentCompat.translatable("itemGroup.mtr-freight"))
                        .icon(() -> new ItemStack(ModBlocks.PACKING_TABLE.get()))
                        .displayItems((parameters, output) -> {
                            output.accept(ModBlocks.FREIGHT_CONTAINER.get());
                            output.accept(ModBlocks.PACKING_TABLE.get());
                            output.accept(ModItems.PACKAGE.get());
                        })
                        .build());
    }
}
//#elseif MC_VERSION >= 11904
import net.minecraftforge.event.CreativeModeTabEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** 1.19.4 Forge creative tab, registered through CreativeModeTabEvent.Register. */
public final class ModCreativeTabs {
    private ModCreativeTabs() {
    }

    public static void register() {
        FMLJavaModLoadingContext.get().getModEventBus().addListener((CreativeModeTabEvent.Register event) ->
                event.registerCreativeModeTab(new ResourceLocation(MtrFreight.MOD_ID, "freight"), builder -> builder
                        .title(ComponentCompat.translatable("itemGroup.mtr-freight"))
                        .icon(() -> new ItemStack(ModBlocks.PACKING_TABLE.get()))
                        .displayItems((parameters, output) -> {
                            output.accept(ModBlocks.FREIGHT_CONTAINER.get());
                            output.accept(ModBlocks.PACKING_TABLE.get());
                            output.accept(ModItems.PACKAGE.get());
                        })));
    }
}
//#else
import net.minecraft.core.NonNullList;

/** 1.18.2 / 1.19.2 Forge creative tab; the Forge-patched constructor registers it. */
public final class ModCreativeTabs {
    public static final CreativeModeTab FREIGHT = new CreativeModeTab(MtrFreight.MOD_ID + ".freight") {
        @Override
        public ItemStack makeIcon() {
            return new ItemStack(ModBlocks.PACKING_TABLE.get());
        }

        @Override
        public void fillItemList(NonNullList<ItemStack> items) {
            items.add(new ItemStack(ModBlocks.FREIGHT_CONTAINER.get()));
            items.add(new ItemStack(ModBlocks.PACKING_TABLE.get()));
            items.add(new ItemStack(ModItems.PACKAGE.get()));
        }
    };

    private ModCreativeTabs() {
    }

    public static void register() {
    }
}
//#endif
