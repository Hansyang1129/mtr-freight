package cn.nansai.mtrfreight.inventory;

import cn.nansai.mtrfreight.blockentity.FreightContainerBlockEntity;
import cn.nansai.mtrfreight.freight.ContainerRecord;
import cn.nansai.mtrfreight.freight.FreightState;
import cn.nansai.mtrfreight.freight.PackageNbt;
import cn.nansai.mtrfreight.freight.PackageOrder;
import cn.nansai.mtrfreight.freight.PackageState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * A live view over FreightState. On the server this is the authoritative
 * inventory; on the client it is only a display cache fed by container sync
 * packets, so hoppers can never reach the real state.
 *
 * <p>Slots always expose the full package item (contents included). The menu
 * moves, swaps and shift-clicks stacks itself, so a compact display stack would
 * lose the package data whenever the vanilla menu logic copies a slot stack.</p>
 */
public final class FreightContainerInventory implements Container {
    private final Level level;
    private final BlockPos pos;
    private final FreightContainerBlockEntity blockEntity;
    private final SimpleContainer clientDelegate;
    private final boolean clientSide;
    private final int size;
    private final long stationId;
    private ContainerRecord record;

    public FreightContainerInventory(ServerLevel level, FreightContainerBlockEntity blockEntity) {
        this.level = level;
        this.pos = blockEntity.getBlockPos();
        this.blockEntity = blockEntity;
        this.clientDelegate = null;
        this.clientSide = false;
        this.size = cn.nansai.mtrfreight.FreightConfig.get().containerSlots;
        this.stationId = blockEntity.getStationId();
        this.record = FreightState.get(level).ensureContainer(level, pos);
        if (blockEntity.getStationId() != 0 && record.stationId == 0) {
            record.stationId = blockEntity.getStationId();
            FreightState.get(level).setDirty();
            cn.nansai.mtrfreight.freight.FreightPlanner.invalidate();
        }
    }

    public FreightContainerInventory(Level level, BlockPos pos, int size, long stationId) {
        this.level = level;
        this.pos = pos;
        this.blockEntity = null;
        this.clientDelegate = new SimpleContainer(size);
        this.clientSide = true;
        this.size = size;
        this.stationId = stationId;
    }

    private ContainerRecord record() {
        if (clientSide) {
            return null;
        }
        if (record == null && level instanceof ServerLevel serverLevel) {
            record = FreightState.get(serverLevel).ensureContainer(serverLevel, pos);
        }
        return record;
    }

    @Override
    public int getContainerSize() {
        return size;
    }

    @Override
    public boolean isEmpty() {
        if (clientSide) {
            return clientDelegate.isEmpty();
        }
        final ContainerRecord current = record();
        return current == null || current.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        if (clientSide) {
            return clientDelegate.getItem(slot);
        }
        final ContainerRecord current = record();
        if (current == null || slot < 0 || slot >= current.slots.length) {
            return ItemStack.EMPTY;
        }
        final UUID id = current.slots[slot];
        if (id == null || !(level instanceof ServerLevel serverLevel)) {
            return ItemStack.EMPTY;
        }
        final PackageOrder order = FreightState.get(serverLevel).packages.get(id);
        if (order == null || order.state == PackageState.IN_TRANSIT) {
            return ItemStack.EMPTY;
        }
        return PackageNbt.createFullStack(order);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (clientSide) {
            return clientDelegate.removeItem(slot, amount);
        }
        if (amount <= 0 || !(level instanceof ServerLevel serverLevel)) {
            return ItemStack.EMPTY;
        }
        final ContainerRecord current = record();
        if (current == null) {
            return ItemStack.EMPTY;
        }
        final PackageOrder order = FreightState.get(serverLevel).takePackage(current, slot);
        return order == null ? ItemStack.EMPTY : PackageNbt.createFullStack(order);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (clientSide) {
            return clientDelegate.removeItemNoUpdate(slot);
        }
        return removeItem(slot, 1);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (clientSide) {
            clientDelegate.setItem(slot, stack);
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        final ContainerRecord current = record();
        if (current == null) {
            return;
        }
        final FreightState state = FreightState.get(serverLevel);
        if (stack.isEmpty()) {
            // Vanilla uses set(EMPTY) after handing the slot stack to the player
            // (number-key swap, quick move). The item copy is already in the
            // player's hands, so remove the order without buffering it.
            if (current.slots[slot] != null) {
                state.takePackage(current, slot);
                if (blockEntity != null) {
                    blockEntity.setChanged();
                }
            }
            return;
        }
        final PackageOrder order = PackageNbt.readFull(stack);
        if (order == null) {
            // The menu rejects non-package insertions; never expose a state-backed
            // slot to an item that cannot be represented by FreightState.
            return;
        }
        final UUID previous = current.slots[slot];
        if (previous != null && previous.equals(order.id)) {
            return;
        }
        if (!state.canInsert(order, current, slot, true)) {
            return;
        }
        if (previous != null) {
            // The menu has already moved the previous package to the player's
            // cursor/hotbar, so drop the old state entry without buffering it.
            state.takePackage(current, slot);
        }
        state.importPackage(order, current, slot);
        if (blockEntity != null) {
            blockEntity.setChanged();
        }
    }

    @Override
    public void setChanged() {
        if (!clientSide && blockEntity != null) {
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
            return;
        }
        final ContainerRecord current = record();
        if (current != null && level instanceof ServerLevel serverLevel) {
            FreightState.get(serverLevel).clearContainer(current);
        }
    }

    /**
     * True when the stack may become the content of the slot. The current slot
     * content may be replaced; the menu has already moved the old stack to the
     * player in every swap path. Client-side this is a prediction only; the
     * server repeats the authoritative check.
     */
    public boolean canAccept(int slot, ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        if (!PackageNbt.isFull(stack)) {
            return false;
        }
        final PackageOrder order = PackageNbt.readFull(stack);
        if (order == null || order.state == PackageState.IN_TRANSIT) {
            return false;
        }
        if (clientSide) {
            final UUID existing = PackageNbt.getId(getItem(slot));
            if (existing != null && existing.equals(order.id)) {
                return true;
            }
            // The server resolves connected station areas (different platforms
            // of one interchange), so the client only does a loose check here.
            return true;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        final ContainerRecord current = record();
        return current != null && FreightState.get(serverLevel).canInsert(order, current, slot, true);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return canAccept(slot, stack);
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }
}
