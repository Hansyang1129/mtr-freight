package cn.nansai.mtrfreight.platform;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Loader-neutral menu screen constructor. */
@FunctionalInterface
public interface ScreenFactory<T extends AbstractContainerMenu> {
    Screen create(T menu, Inventory inventory, Component title);
}
