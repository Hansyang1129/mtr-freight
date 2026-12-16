package cn.nansai.mtrfreight.menu;

import cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity;
import cn.nansai.mtrfreight.freight.PackageNbt;
import cn.nansai.mtrfreight.inventory.PackingTableInventory;
import cn.nansai.mtrfreight.mtr.ServerCompat;
import cn.nansai.mtrfreight.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class PackingTableMenu extends AbstractContainerMenu {
    private final PackingTableInventory inventory;
    private final BlockPos pos;
    private final long stationId;
    private final String stationName;

    public PackingTableMenu(int syncId, Inventory playerInventory, PackingTableBlockEntity blockEntity) {
        super(ModMenus.PACKING_TABLE.get(), syncId);
        this.inventory = new PackingTableInventory(blockEntity);
        this.pos = blockEntity.getBlockPos();
        this.stationId = blockEntity.getStationId();
        this.stationName = blockEntity.getStationName();
        addSlots(playerInventory);
    }

    public PackingTableMenu(int syncId, Inventory playerInventory, FriendlyByteBuf buf) {
        super(ModMenus.PACKING_TABLE.get(), syncId);
        this.pos = buf.readBlockPos();
        this.stationId = buf.readLong();
        this.stationName = buf.readUtf();
        this.inventory = new PackingTableInventory(ServerCompat.playerLevel(playerInventory.player), pos);
        addSlots(playerInventory);
    }

    private void addSlots(Inventory playerInventory) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new Slot(inventory, row * 3 + col, 8 + col * 18, 17 + row * 18));
            }
        }
        addSlot(new OutputSlot(inventory, PackingTableBlockEntity.OUTPUT_SLOT, 74, 17));
        addSlot(new Slot(inventory, PackingTableBlockEntity.UNPACK_SLOT, 74, 45));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 110 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 168));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        final Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        final ItemStack stack = slot.getItem();
        final ItemStack original = stack.copy();
        final int machineSlots = PackingTableBlockEntity.SLOT_COUNT;
        if (index < machineSlots) {
            if (!moveItemStackTo(stack, machineSlots, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (PackageNbt.isPackage(stack)) {
            if (!moveItemStackTo(stack, PackingTableBlockEntity.UNPACK_SLOT, PackingTableBlockEntity.UNPACK_SLOT + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, PackingTableBlockEntity.INPUT_SLOTS, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return inventory.stillValid(player);
    }

    public BlockPos getPos() {
        return pos;
    }

    public long getStationId() {
        return stationId;
    }

    public String getStationName() {
        return stationName;
    }

    /** The output slot is written by PackingService only; players can take, not place. */
    private static final class OutputSlot extends Slot {
        private OutputSlot(net.minecraft.world.Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
