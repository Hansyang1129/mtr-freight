package cn.nansai.mtrfreight.blockentity;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.freight.PackageNbt;
import cn.nansai.mtrfreight.menu.PackingTableMenu;
import cn.nansai.mtrfreight.mtr.MtrDataAccess;
import cn.nansai.mtrfreight.registry.ModBlockEntities;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public class PackingTableBlockEntity extends BlockEntity implements ExtendedScreenHandlerFactory {
    public static final int INPUT_SLOTS = 9;
    public static final int OUTPUT_SLOT = 9;
    public static final int UNPACK_SLOT = 10;
    public static final int SLOT_COUNT = 11;

    private final ItemStack[] slots = new ItemStack[SLOT_COUNT];
    private long stationId;
    private String stationName = "";

    public PackingTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PACKING_TABLE, pos, state);
        for (int i = 0; i < slots.length; i++) {
            slots[i] = ItemStack.EMPTY;
        }
    }

    public long getStationId() {
        if (stationId == 0 && level instanceof ServerLevel) {
            refreshStation();
        }
        return stationId;
    }

    public String getStationName() {
        if (stationName.isEmpty() && level instanceof ServerLevel serverLevel && stationId != 0) {
            final MtrDataAccess.StationInfo info = MtrDataAccess.getStation(serverLevel, stationId);
            if (info != null) {
                stationName = info.name();
            }
        }
        return stationName;
    }

    public void refreshStation() {
        if (!(level instanceof ServerLevel serverLevel) || stationId != 0) {
            return;
        }
        final MtrDataAccess.StationInfo info = MtrDataAccess.resolveStation(serverLevel, worldPosition);
        if (info != null) {
            stationId = info.id();
            stationName = info.name();
            setChanged();
        }
    }

    public ItemStack getStack(int slot) {
        if (slot < 0 || slot >= slots.length) {
            return ItemStack.EMPTY;
        }
        return slots[slot];
    }

    public void setStack(int slot, ItemStack stack) {
        if (slot < 0 || slot >= slots.length) {
            return;
        }
        if (!stack.isEmpty()) {
            if (slot < INPUT_SLOTS) {
                if (PackageNbt.isPackage(stack)) {
                    return;
                }
            } else if (!PackageNbt.isFull(stack)) {
                return;
            }
        }
        slots[slot] = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        setChanged();
    }

    public ItemStack removeStack(int slot, int amount) {
        final ItemStack result = removeStackNoUpdate(slot, amount);
        if (!result.isEmpty()) {
            setChanged();
        }
        return result;
    }

    public ItemStack removeStackNoUpdate(int slot, int amount) {
        if (slot < 0 || slot >= slots.length || amount <= 0 || slots[slot].isEmpty()) {
            return ItemStack.EMPTY;
        }
        final ItemStack stack = slots[slot];
        final int taken = Math.min(amount, stack.getCount());
        final ItemStack result = stack.copy();
        result.setCount(taken);
        if (taken >= stack.getCount()) {
            slots[slot] = ItemStack.EMPTY;
        } else {
            stack.shrink(taken);
        }
        return result;
    }

    public void clearSlot(int slot) {
        if (slot >= 0 && slot < slots.length) {
            slots[slot] = ItemStack.EMPTY;
            setChanged();
        }
    }

    public void clearInputs() {
        for (int i = 0; i < INPUT_SLOTS; i++) {
            slots[i] = ItemStack.EMPTY;
        }
        setChanged();
    }

    public List<ItemStack> copyInputs() {
        final List<ItemStack> result = new ArrayList<>(INPUT_SLOTS);
        for (int i = 0; i < INPUT_SLOTS; i++) {
            result.add(slots[i].copy());
        }
        return result;
    }

    public ItemStack getOutput() {
        return slots[OUTPUT_SLOT];
    }

    public ItemStack getUnpack() {
        return slots[UNPACK_SLOT];
    }

    public void setOutput(ItemStack stack) {
        slots[OUTPUT_SLOT] = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        setChanged();
    }

    public void setUnpack(ItemStack stack) {
        slots[UNPACK_SLOT] = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        setChanged();
    }

    public boolean isEmpty() {
        for (ItemStack stack : slots) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Clears every slot without marking the block entity dirty (used when the block is removed). */
    public void clearAll() {
        for (int i = 0; i < slots.length; i++) {
            slots[i] = ItemStack.EMPTY;
        }
    }

    @Override
    public Component getDisplayName() {
        final Component base = ComponentCompat.translatable("block.mtr-freight.packing_table");
        final String name = getStationName();
        return name.isEmpty() ? base : base.copy().append(" · ").append(name);
    }

    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
        return new PackingTableMenu(syncId, inventory, this);
    }

    @Override
    public void writeScreenOpeningData(ServerPlayer player, FriendlyByteBuf buf) {
        refreshStation();
        buf.writeBlockPos(worldPosition);
        buf.writeLong(stationId);
        buf.writeUtf(stationName);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level instanceof ServerLevel serverLevel) {
            cn.nansai.mtrfreight.freight.FreightState.get(serverLevel).setDirty();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        final ListTag inputs = new ListTag();
        for (int i = 0; i < INPUT_SLOTS; i++) {
            inputs.add(slots[i].isEmpty() ? new CompoundTag() : slots[i].save(new CompoundTag()));
        }
        tag.put("inputs", inputs);
        tag.put("output", slots[OUTPUT_SLOT].isEmpty() ? new CompoundTag() : slots[OUTPUT_SLOT].save(new CompoundTag()));
        tag.put("unpack", slots[UNPACK_SLOT].isEmpty() ? new CompoundTag() : slots[UNPACK_SLOT].save(new CompoundTag()));
        tag.putLong("stationId", stationId);
        tag.putString("stationName", stationName);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        for (int i = 0; i < slots.length; i++) {
            slots[i] = ItemStack.EMPTY;
        }
        final ListTag inputs = tag.getList("inputs", 10);
        for (int i = 0; i < Math.min(INPUT_SLOTS, inputs.size()); i++) {
            final CompoundTag stackTag = inputs.getCompound(i);
            slots[i] = stackTag.isEmpty() ? ItemStack.EMPTY : ItemStack.of(stackTag);
        }
        final CompoundTag output = tag.getCompound("output");
        slots[OUTPUT_SLOT] = output.isEmpty() ? ItemStack.EMPTY : ItemStack.of(output);
        final CompoundTag unpack = tag.getCompound("unpack");
        slots[UNPACK_SLOT] = unpack.isEmpty() ? ItemStack.EMPTY : ItemStack.of(unpack);
        stationId = tag.getLong("stationId");
        stationName = tag.getString("stationName");
    }
}
