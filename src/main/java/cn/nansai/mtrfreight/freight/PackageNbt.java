package cn.nansai.mtrfreight.freight;

import cn.nansai.mtrfreight.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** Item NBT bridge between the package item and the authoritative package record. */
public final class PackageNbt {
    public static final String ROOT = "mtrfreight:package";
    public static final String DISPLAY = "display";

    private PackageNbt() {
    }

    public static ItemStack createFullStack(PackageOrder order) {
        final ItemStack stack = new ItemStack(ModItems.PACKAGE.get());
        final CompoundTag root = new CompoundTag();
        root.put(ROOT, order.save());
        root.putBoolean(DISPLAY, false);
        stack.setTag(root);
        return stack;
    }

    public static boolean isPackage(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.PACKAGE.get());
    }

    public static boolean isFull(ItemStack stack) {
        if (!isPackage(stack)) {
            return false;
        }
        final CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(ROOT, 10) && !tag.getBoolean(DISPLAY);
    }

    public static UUID getId(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root != null && root.hasUUID("id") ? root.getUUID("id") : null;
    }

    public static String getDestinationName(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root == null ? "" : root.getString("destinationName");
    }

    public static String getOriginName(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root == null ? "" : root.getString("originName");
    }

    public static int getSegmentIndex(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root == null ? 0 : root.getInt("segmentIndex");
    }

    public static int getPlanSize(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root == null ? 0 : root.getInt("planSize");
    }

    public static long getCurrentStationId(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root == null ? 0 : root.getLong("currentStationId");
    }

    public static long getDestinationStationId(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root == null ? 0 : root.getLong("destinationStationId");
    }

    public static PackageState getState(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root == null ? PackageState.PENDING : PackageState.byName(root.getString("state"));
    }

    public static boolean isFarePaid(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root != null && root.getBoolean("farePaid");
    }

    public static int getTotalFare(ItemStack stack) {
        final CompoundTag root = root(stack);
        return root == null ? 0 : root.getInt("totalFareCents");
    }

    /** Returns the full package order, or null for display items / malformed stacks. */
    public static PackageOrder readFull(ItemStack stack) {
        if (!isFull(stack)) {
            return null;
        }
        final CompoundTag root = root(stack);
        if (root == null) {
            return null;
        }
        final PackageOrder order = PackageOrder.load(root);
        order.normalize();
        if (order.plan.isEmpty() || !order.hasContents()) {
            return null;
        }
        return order;
    }

    private static CompoundTag root(ItemStack stack) {
        if (!isPackage(stack)) {
            return null;
        }
        final CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(ROOT, 10)) {
            return null;
        }
        return tag.getCompound(ROOT);
    }
}
