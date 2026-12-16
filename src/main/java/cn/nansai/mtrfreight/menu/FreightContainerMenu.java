package cn.nansai.mtrfreight.menu;

import cn.nansai.mtrfreight.blockentity.FreightContainerBlockEntity;
import cn.nansai.mtrfreight.FreightConfig;
import cn.nansai.mtrfreight.inventory.FreightContainerInventory;
import cn.nansai.mtrfreight.mtr.ServerCompat;
import cn.nansai.mtrfreight.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class FreightContainerMenu extends AbstractContainerMenu {
    private final FreightContainerInventory inventory;
    private final BlockPos pos;
    private final long stationId;
    private final String stationName;
    private final int pending;

    public FreightContainerMenu(int syncId, Inventory playerInventory, FreightContainerBlockEntity blockEntity) {
        super(ModMenus.FREIGHT_CONTAINER.get(), syncId);
        this.inventory = new FreightContainerInventory((ServerLevel) blockEntity.getLevel(), blockEntity);
        this.pos = blockEntity.getBlockPos();
        this.stationId = blockEntity.getStationId();
        this.stationName = blockEntity.getStationName();
        this.pending = blockEntity.getPendingCount();
        addContainerSlots();
        addPlayerSlots(playerInventory);
    }

    public FreightContainerMenu(int syncId, Inventory playerInventory, FriendlyByteBuf buf) {
        super(ModMenus.FREIGHT_CONTAINER.get(), syncId);
        this.pos = buf.readBlockPos();
        this.stationId = buf.readLong();
        this.stationName = buf.readUtf();
        this.pending = buf.readVarInt();
        final int size = FreightConfig.get().containerSlots;
        this.inventory = new FreightContainerInventory(ServerCompat.playerLevel(playerInventory.player), pos, size, stationId);
        addContainerSlots();
        addPlayerSlots(playerInventory);
    }

    private void addContainerSlots() {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, row * 9 + col, 8 + col * 18, 18 + row * 18));
            }
        }
    }

    private void addPlayerSlots(Inventory playerInventory) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 94 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 152));
        }
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < inventory.getContainerSize()) {
            if (clickType == ClickType.CLONE) {
                // The slot is backed by FreightState; a creative copy would duplicate
                // a package that the state still tracks.
                return;
            }
            if (clickType == ClickType.PICKUP) {
                final ItemStack carried = getCarried();
                if (!carried.isEmpty() && !inventory.canAccept(slotId, carried)) {
                    return;
                }
            } else if (clickType == ClickType.SWAP) {
                final Inventory playerInventory = player.getInventory();
                if (button < 0 || button >= playerInventory.getContainerSize()) {
                    return;
                }
                final ItemStack hotbar = playerInventory.getItem(button);
                if (!hotbar.isEmpty() && !inventory.canAccept(slotId, hotbar)) {
                    return;
                }
            }
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        final Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        final ItemStack stack = slot.getItem();
        final ItemStack original = stack.copy();
        final int containerSlots = inventory.getContainerSize();
        if (index < containerSlots) {
            if (!moveItemStackTo(stack, containerSlots, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, containerSlots, false)) {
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

    public int getPending() {
        return pending;
    }
}
