package cn.nansai.mtrfreight.block;

import cn.nansai.mtrfreight.util.ComponentCompat;

//#if MC_VERSION >= 12004
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.state.BlockBehaviour;
//#endif
import cn.nansai.mtrfreight.blockentity.PackageBlockEntity;
import cn.nansai.mtrfreight.freight.FreightState;
import cn.nansai.mtrfreight.freight.PackageNbt;
import cn.nansai.mtrfreight.freight.PackageOrder;
import cn.nansai.mtrfreight.freight.PackageState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** A placed freight package. Shift-right-click with an empty hand unpacks it. */
public class PackageBlock extends BaseEntityBlock {
//#if MC_VERSION >= 12004
    public static final MapCodec<PackageBlock> CODEC = BlockBehaviour.simpleCodec(PackageBlock::new);

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }
//#endif

    public PackageBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PackageBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.getBlockEntity(pos) instanceof PackageBlockEntity blockEntity && PackageNbt.isFull(stack)) {
            blockEntity.setPackage(stack);
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!player.isShiftKeyDown() || !player.getItemInHand(hand).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof PackageBlockEntity blockEntity)) {
            return InteractionResult.PASS;
        }
        final ItemStack packageStack = blockEntity.getPackage();
        if (packageStack.isEmpty()) {
            level.removeBlock(pos, false);
            return InteractionResult.CONSUME;
        }
        final PackageOrder order = PackageNbt.readFull(packageStack);
        if (order == null) {
            // Blank/legacy package: give the item back instead of losing it.
            blockEntity.setUnpacking(true);
            Block.popResource(level, pos, packageStack);
            level.removeBlock(pos, false);
            return InteractionResult.CONSUME;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.CONSUME;
        }
        final FreightState freightState = FreightState.get(serverLevel);
        final PackageOrder stateOrder = freightState.packages.get(order.id);
        if (stateOrder != null && stateOrder.state == PackageState.IN_TRANSIT) {
            player.displayClientMessage(ComponentCompat.translatable("gui.mtr-freight.error.package_in_transit"), true);
            return InteractionResult.CONSUME;
        }
        if (stateOrder != null) {
            // A duplicate item was placed while the authoritative copy still exists.
            freightState.removePackageEverywhere(order.id);
        }
        blockEntity.setUnpacking(true);
        for (ItemStack content : order.contents) {
            if (content.isEmpty()) {
                continue;
            }
            final ItemEntity entity = new ItemEntity(level,
                    pos.getX() + 0.5D, pos.getY() + 0.6D, pos.getZ() + 0.5D, content.copy());
            entity.setDeltaMovement(
                    (level.random.nextDouble() - 0.5D) * 0.18D,
                    0.14D + level.random.nextDouble() * 0.08D,
                    (level.random.nextDouble() - 0.5D) * 0.18D);
            entity.setDefaultPickUpDelay();
            level.addFreshEntity(entity);
        }
        player.displayClientMessage(
                ComponentCompat.translatable("gui.mtr-freight.unpacked", order.destinationName), false);
        level.removeBlock(pos, false);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel) {
            if (level.getBlockEntity(pos) instanceof PackageBlockEntity blockEntity) {
                if (!blockEntity.isUnpacking()) {
                    final ItemStack packageStack = blockEntity.getPackage();
                    if (!packageStack.isEmpty()) {
                        Block.popResource(level, pos, packageStack);
                    }
                }
                blockEntity.clearPackage();
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
