package cn.nansai.mtrfreight.item;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.freight.PackageNbt;
import cn.nansai.mtrfreight.freight.PackageState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;

public final class PackageItem extends BlockItem {
    public PackageItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        // Legacy/blank packages are not placeable; full packages become a package block.
        if (!PackageNbt.isFull(context.getItemInHand())) {
            return InteractionResult.PASS;
        }
        return super.useOn(context);
    }

    @Override
    public Component getName(ItemStack stack) {
        final String destination = PackageNbt.getDestinationName(stack);
        if (!destination.isEmpty()) {
            return ComponentCompat.translatable("item.mtr-freight.package.named", destination);
        }
        return super.getName(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return PackageNbt.isFull(stack) && PackageNbt.isFarePaid(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        if (!PackageNbt.isPackage(stack)) {
            return;
        }
        if (PackageNbt.getId(stack) == null) {
            tooltip.add(ComponentCompat.translatable("tooltip.mtr-freight.package.empty")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        final String origin = PackageNbt.getOriginName(stack);
        final String destination = PackageNbt.getDestinationName(stack);
        if (!origin.isEmpty() || !destination.isEmpty()) {
            tooltip.add(ComponentCompat.translatable("tooltip.mtr-freight.package.route", origin, destination)
                    .withStyle(ChatFormatting.GRAY));
        }
        final int segment = PackageNbt.getSegmentIndex(stack);
        final int total = PackageNbt.getPlanSize(stack);
        if (total > 0) {
            tooltip.add(ComponentCompat.translatable("tooltip.mtr-freight.package.leg", segment + 1, total)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        final PackageState state = PackageNbt.getState(stack);
        tooltip.add(ComponentCompat.translatable("tooltip.mtr-freight.package.state." + state.name().toLowerCase())
                .withStyle(ChatFormatting.DARK_GRAY));
        final int fare = PackageNbt.getTotalFare(stack);
        if (fare > 0) {
            tooltip.add(ComponentCompat.translatable("tooltip.mtr-freight.package.fare", formatCents(fare))
                    .withStyle(ChatFormatting.GOLD));
        }
        if (!PackageNbt.isFull(stack)) {
            tooltip.add(ComponentCompat.translatable("tooltip.mtr-freight.package.display")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    public static String formatCents(int cents) {
        return String.format("%.2f", cents / 100.0D);
    }
}
