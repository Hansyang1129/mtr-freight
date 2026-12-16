package cn.nansai.mtrfreight.platform;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Client/server menu factory receiving the opening data block entity payload. */
@FunctionalInterface
public interface MenuFactory<T extends AbstractContainerMenu> {
    T create(int syncId, Inventory inventory, FriendlyByteBuf buf);
}
