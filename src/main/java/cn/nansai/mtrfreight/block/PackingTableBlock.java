package cn.nansai.mtrfreight.block;

import cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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

public class PackingTableBlock extends BaseEntityBlock {
    public PackingTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PackingTableBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        final BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof PackingTableBlockEntity table)) {
            return InteractionResult.PASS;
        }
        if (table.getStationId() == 0) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.mtr-freight.error.not_in_station"), true);
            return InteractionResult.CONSUME;
        }
        player.openMenu(table);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            final BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof PackingTableBlockEntity table) {
                for (int i = 0; i < PackingTableBlockEntity.SLOT_COUNT; i++) {
                    final ItemStack stack = table.getStack(i);
                    if (!stack.isEmpty()) {
                        Block.popResource(serverLevel, pos, stack.copy());
                    }
                }
                table.clearAll();
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
