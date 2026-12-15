package cn.nansai.mtrfreight.inventory;

import cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity;
import cn.nansai.mtrfreight.freight.PackageNbt;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Menu-only view over the packing table. The block entity is not a Container. */
public final class PackingTableInventory implements Container {
    private final PackingTableBlockEntity blockEntity;
    private final SimpleContainer clientDelegate;
    private final boolean clientSide;
    private final BlockPos pos;

    public PackingTableInventory(PackingTableBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
        this.clientDelegate = null;
        this.clientSide = false;
        this.pos = blockEntity.getBlockPos();
    }

    public PackingTableInventory(Level level, BlockPos pos) {
        this.blockEntity = null;
        this.clientDelegate = new SimpleContainer(PackingTableBlockEntity.SLOT_COUNT);
        this.clientSide = true;
        this.pos = pos;
    }

    @Override
    public int getContainerSize() {
        return PackingTableBlockEntity.SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        if (clientSide) {
            return clientDelegate.isEmpty();
        }
        return blockEntity.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return clientSide ? clientDelegate.getItem(slot) : blockEntity.getStack(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return clientSide ? clientDelegate.removeItem(slot, amount) : blockEntity.removeStack(slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return clientSide ? clientDelegate.removeItemNoUpdate(slot) : blockEntity.removeStackNoUpdate(slot, 1);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (clientSide) {
            clientDelegate.setItem(slot, stack);
        } else {
            blockEntity.setStack(slot, stack);
        }
    }

    @Override
    public void setChanged() {
        if (!clientSide) {
            blockEntity.setChanged();
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void clearContent() {
        if (clientSide) {
            clientDelegate.clearContent();
        } else {
            for (int i = 0; i < getContainerSize(); i++) {
                blockEntity.clearSlot(i);
            }
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot < PackingTableBlockEntity.INPUT_SLOTS) {
            return !PackageNbt.isPackage(stack);
        }
        return PackageNbt.isFull(stack);
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }
}
