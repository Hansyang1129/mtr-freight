package cn.nansai.mtrfreight.blockentity;

import cn.nansai.mtrfreight.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Stores the full package item while it is placed in the world. */
public class PackageBlockEntity extends BlockEntity {
    private ItemStack packageStack = ItemStack.EMPTY;
    private transient boolean unpacking;

    public PackageBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PACKAGE_BLOCK.get(), pos, state);
    }

    public ItemStack getPackage() {
        return packageStack.copy();
    }

    public void setPackage(ItemStack stack) {
        this.packageStack = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        setChanged();
    }

    public void clearPackage() {
        this.packageStack = ItemStack.EMPTY;
        setChanged();
    }

    public boolean isUnpacking() {
        return unpacking;
    }

    public void setUnpacking(boolean unpacking) {
        this.unpacking = unpacking;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!packageStack.isEmpty()) {
            tag.put("package", packageStack.save(new CompoundTag()));
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.packageStack = tag.contains("package", 10) ? ItemStack.of(tag.getCompound("package")) : ItemStack.EMPTY;
    }
}
