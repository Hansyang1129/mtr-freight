package cn.nansai.mtrfreight.freight;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.UUID;

/** State-owned record for one freight container block. */
public final class ContainerRecord {
    public String dimension = "";
    public int x;
    public int y;
    public int z;
    public long stationId;
    public UUID[] slots = new UUID[0];

    public ContainerRecord() {
    }

    public ContainerRecord(String dimension, BlockPos pos, long stationId, int size) {
        this.dimension = dimension;
        this.x = pos.getX();
        this.y = pos.getY();
        this.z = pos.getZ();
        this.stationId = stationId;
        this.slots = new UUID[Math.max(1, size)];
    }

    public static String key(String dimension, BlockPos pos) {
        return dimension + "@" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    public String key() {
        return key(dimension, pos());
    }

    public BlockPos pos() {
        return new BlockPos(x, y, z);
    }

    public void ensureSize(int size) {
        final int wanted = Math.max(1, size);
        if (slots.length == wanted) {
            return;
        }
        final UUID[] next = new UUID[wanted];
        System.arraycopy(slots, 0, next, 0, Math.min(slots.length, wanted));
        slots = next;
    }

    public int findEmptySlot() {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null) {
                return i;
            }
        }
        return -1;
    }

    public int slotOf(UUID id) {
        for (int i = 0; i < slots.length; i++) {
            if (id.equals(slots[i])) {
                return i;
            }
        }
        return -1;
    }

    public boolean isEmpty() {
        for (UUID slot : slots) {
            if (slot != null) {
                return false;
            }
        }
        return true;
    }

    public int count() {
        int count = 0;
        for (UUID slot : slots) {
            if (slot != null) {
                count++;
            }
        }
        return count;
    }

    public CompoundTag save() {
        final CompoundTag tag = new CompoundTag();
        tag.putString("dimension", dimension);
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        tag.putLong("stationId", stationId);
        tag.putInt("size", slots.length);
        final ListTag list = new ListTag();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null) {
                final CompoundTag slotTag = new CompoundTag();
                slotTag.putInt("slot", i);
                slotTag.putUUID("id", slots[i]);
                list.add(slotTag);
            }
        }
        tag.put("slots", list);
        return tag;
    }

    public static ContainerRecord load(CompoundTag tag) {
        final ContainerRecord record = new ContainerRecord();
        record.dimension = tag.getString("dimension");
        record.x = tag.getInt("x");
        record.y = tag.getInt("y");
        record.z = tag.getInt("z");
        record.stationId = tag.getLong("stationId");
        final int size = Math.max(1, tag.getInt("size"));
        record.slots = new UUID[size];
        final ListTag list = tag.getList("slots", 10);
        for (int i = 0; i < list.size(); i++) {
            final CompoundTag slotTag = list.getCompound(i);
            final int slot = slotTag.getInt("slot");
            if (slot >= 0 && slot < size && slotTag.hasUUID("id")) {
                record.slots[slot] = slotTag.getUUID("id");
            }
        }
        return record;
    }
}
