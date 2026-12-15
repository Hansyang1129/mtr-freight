package cn.nansai.mtrfreight.freight;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * The authoritative record of a package while it is inside a container, in a
 * station buffer, or on a vehicle. Packages carried by players are plain items
 * and their NBT is authoritative instead.
 */
public final class PackageOrder {
    public static final int CONTENT_SLOTS = 9;

    public UUID id = UUID.randomUUID();
    public UUID owner;
    public String ownerName = "";
    public String dimension = "";
    public long originStationId;
    public long destinationStationId;
    public long currentStationId;
    public String originName = "";
    public String destinationName = "";
    public int segmentIndex;
    public PackageState state = PackageState.PENDING;
    public List<PlanSegment> plan = new ArrayList<>();
    public List<ItemStack> contents = emptyContents();
    public int totalFareCents;
    public boolean farePaid;
    public long createdAt;
    /** Container key while stored, empty while in a station buffer. */
    public String containerKey = "";
    /** Vehicle id while in transit, 0 otherwise. */
    public long vehicleId;

    public static List<ItemStack> emptyContents() {
        final List<ItemStack> stacks = new ArrayList<>(CONTENT_SLOTS);
        for (int i = 0; i < CONTENT_SLOTS; i++) {
            stacks.add(ItemStack.EMPTY);
        }
        return stacks;
    }

    public PlanSegment currentSegment() {
        if (segmentIndex < 0 || segmentIndex >= plan.size()) {
            return null;
        }
        return plan.get(segmentIndex);
    }

    public boolean isFinalSegment() {
        return segmentIndex >= plan.size() - 1;
    }

    public boolean hasContents() {
        for (ItemStack stack : contents) {
            if (!stack.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public PackageOrder copy() {
        final PackageOrder copy = new PackageOrder();
        copy.id = id;
        copy.owner = owner;
        copy.ownerName = ownerName;
        copy.dimension = dimension;
        copy.originStationId = originStationId;
        copy.destinationStationId = destinationStationId;
        copy.currentStationId = currentStationId;
        copy.originName = originName;
        copy.destinationName = destinationName;
        copy.segmentIndex = segmentIndex;
        copy.state = state;
        copy.plan = new ArrayList<>();
        for (PlanSegment segment : plan) {
            copy.plan.add(segment.copy());
        }
        copy.contents = new ArrayList<>(CONTENT_SLOTS);
        for (ItemStack stack : contents) {
            copy.contents.add(stack.copy());
        }
        copy.totalFareCents = totalFareCents;
        copy.farePaid = farePaid;
        copy.createdAt = createdAt;
        copy.containerKey = containerKey;
        copy.vehicleId = vehicleId;
        return copy;
    }

    public void normalize() {
        if (plan == null) {
            plan = new ArrayList<>();
        }
        if (state == null) {
            state = PackageState.PENDING;
        }
        if (contents == null) {
            contents = emptyContents();
        }
        while (contents.size() < CONTENT_SLOTS) {
            contents.add(ItemStack.EMPTY);
        }
        while (contents.size() > CONTENT_SLOTS) {
            contents.remove(contents.size() - 1);
        }
        if (segmentIndex < 0) {
            segmentIndex = 0;
        }
        if (segmentIndex >= plan.size()) {
            segmentIndex = Math.max(0, plan.size() - 1);
            if (state == PackageState.PENDING) {
                state = PackageState.DELIVERED;
            }
        }
        if (containerKey == null) {
            containerKey = "";
        }
        if (dimension == null) {
            dimension = "";
        }
        if (dimension.isEmpty() && !plan.isEmpty() && plan.get(0).dimension != null) {
            dimension = plan.get(0).dimension;
        }
        if (currentStationId == 0) {
            if (state == PackageState.DELIVERED && destinationStationId != 0) {
                currentStationId = destinationStationId;
            } else if (!plan.isEmpty()) {
                final int index = Math.max(0, Math.min(segmentIndex, plan.size() - 1));
                currentStationId = plan.get(index).boardStationId;
            }
        }
    }

    public CompoundTag save() {
        final CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        if (owner != null) {
            tag.putUUID("owner", owner);
        }
        tag.putString("ownerName", ownerName);
        tag.putString("dimension", dimension);
        tag.putLong("originStationId", originStationId);
        tag.putLong("destinationStationId", destinationStationId);
        tag.putLong("currentStationId", currentStationId);
        tag.putString("originName", originName);
        tag.putString("destinationName", destinationName);
        tag.putInt("segmentIndex", segmentIndex);
        tag.putString("state", state.name());
        tag.put("plan", PlanSegment.saveList(plan));
        final ListTag contentsTag = new ListTag();
        for (ItemStack stack : contents) {
            contentsTag.add(stack.isEmpty() ? new CompoundTag() : stack.save(new CompoundTag()));
        }
        tag.put("contents", contentsTag);
        tag.putInt("totalFareCents", totalFareCents);
        tag.putBoolean("farePaid", farePaid);
        tag.putLong("createdAt", createdAt);
        tag.putString("containerKey", containerKey);
        tag.putLong("vehicleId", vehicleId);
        return tag;
    }

    public static PackageOrder load(CompoundTag tag) {
        final PackageOrder order = new PackageOrder();
        if (tag.hasUUID("id")) {
            order.id = tag.getUUID("id");
        }
        if (tag.hasUUID("owner")) {
            order.owner = tag.getUUID("owner");
        }
        order.ownerName = tag.getString("ownerName");
        order.dimension = tag.getString("dimension");
        order.originStationId = tag.getLong("originStationId");
        order.destinationStationId = tag.getLong("destinationStationId");
        order.currentStationId = tag.getLong("currentStationId");
        order.originName = tag.getString("originName");
        order.destinationName = tag.getString("destinationName");
        order.segmentIndex = tag.getInt("segmentIndex");
        order.state = PackageState.byName(tag.getString("state"));
        order.plan = PlanSegment.loadList(tag, "plan");
        final ListTag contentsTag = tag.getList("contents", 10);
        order.contents = emptyContents();
        for (int i = 0; i < Math.min(CONTENT_SLOTS, contentsTag.size()); i++) {
            final CompoundTag stackTag = contentsTag.getCompound(i);
            order.contents.set(i, stackTag.isEmpty() ? ItemStack.EMPTY : ItemStack.of(stackTag));
        }
        order.totalFareCents = tag.getInt("totalFareCents");
        order.farePaid = tag.getBoolean("farePaid");
        order.createdAt = tag.getLong("createdAt");
        order.containerKey = tag.getString("containerKey");
        order.vehicleId = tag.getLong("vehicleId");
        order.normalize();
        return order;
    }

    public List<ItemStack> immutableContents() {
        return Collections.unmodifiableList(contents);
    }
}
