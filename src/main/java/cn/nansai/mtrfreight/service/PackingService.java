package cn.nansai.mtrfreight.service;

import cn.nansai.mtrfreight.blockentity.PackingTableBlockEntity;
import cn.nansai.mtrfreight.fare.FareProvider;
import cn.nansai.mtrfreight.fare.FareService;
import cn.nansai.mtrfreight.freight.FreightPlanner;
import cn.nansai.mtrfreight.freight.FreightState;
import cn.nansai.mtrfreight.freight.PackageNbt;
import cn.nansai.mtrfreight.freight.PackageOrder;
import cn.nansai.mtrfreight.freight.PlanSegment;
import cn.nansai.mtrfreight.mtr.MtrDataAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Server-thread packing and unpacking operations. */
public final class PackingService {
    private PackingService() {
    }

    public static ActionResult pack(ServerPlayer player, PackingTableBlockEntity table, long destinationStationId, long planId) {
        if (!(table.getLevel() instanceof ServerLevel level)) {
            return ActionResult.fail("gui.mtr-freight.error.not_in_station");
        }
        final long originStationId = table.getStationId();
        if (originStationId == 0) {
            return ActionResult.fail("gui.mtr-freight.error.not_in_station");
        }
        if (!table.getOutput().isEmpty()) {
            return ActionResult.fail("gui.mtr-freight.error.output_occupied");
        }
        boolean hasInput = false;
        for (int i = 0; i < PackingTableBlockEntity.INPUT_SLOTS; i++) {
            final ItemStack stack = table.getStack(i);
            if (PackageNbt.isPackage(stack)) {
                return ActionResult.fail("gui.mtr-freight.error.package_in_input");
            }
            if (!stack.isEmpty()) {
                hasInput = true;
            }
        }
        if (!hasInput) {
            return ActionResult.fail("gui.mtr-freight.error.empty_input");
        }

        final FreightPlanner.PlanQuote quote = FreightPlanner.getCachedPlan(planId);
        final double fareMultiplier = cn.nansai.mtrfreight.fare.FreightPricing.multiplier(table);
        if (quote == null || quote.revision() != FreightPlanner.revision()
                || quote.originStationId() != originStationId
                || quote.destinationStationId() != destinationStationId
                || quote.segments().isEmpty()
                || Math.abs(quote.fareMultiplier() - fareMultiplier) > 0.0001D) {
            return ActionResult.fail("gui.mtr-freight.error.plan_expired");
        }
        final String dimension = MtrDataAccess.dimensionString(level);
        final FreightState state = FreightState.get(level);
        if (!state.hasContainerAt(dimension, originStationId)) {
            return ActionResult.fail("gui.mtr-freight.error.origin_no_container");
        }
        if (!state.hasContainerAt(dimension, destinationStationId)) {
            return ActionResult.fail("gui.mtr-freight.error.no_container");
        }
        for (PlanSegment segment : quote.segments()) {
            if (!dimension.equals(segment.dimension) || !state.isRouteFreight(dimension, segment.routeId)) {
                return ActionResult.fail("gui.mtr-freight.error.plan_expired");
            }
        }

        final MtrDataAccess.StationInfo origin = MtrDataAccess.getStation(level, originStationId);
        final MtrDataAccess.StationInfo destination = MtrDataAccess.getStation(level, destinationStationId);
        final String originName = origin == null ? Long.toString(originStationId) : origin.name();
        final String destinationName = destination == null ? Long.toString(destinationStationId) : destination.name();
        final List<String> breakdown = new ArrayList<>();
        for (PlanSegment segment : quote.segments()) {
            breakdown.add(segment.routeName + ": " + segment.boardName + " -> " + segment.alightName);
        }
        final FareProvider.ChargeResult charge = FareService.charge(player, quote.totalFareCents(),
                "Freight " + originName + " -> " + destinationName, quote.segments().size(), breakdown);
        if (!charge.success()) {
            return ActionResult.fail(charge.error());
        }

        try {
            final PackageOrder order = new PackageOrder();
            order.owner = player.getUUID();
            order.ownerName = player.getGameProfile().getName();
            order.dimension = dimension;
            order.originStationId = originStationId;
            order.destinationStationId = destinationStationId;
            order.currentStationId = originStationId;
            order.originName = originName;
            order.destinationName = destinationName;
            order.segmentIndex = 0;
            order.state = cn.nansai.mtrfreight.freight.PackageState.PENDING;
            order.plan = new ArrayList<>();
            for (PlanSegment segment : quote.segments()) {
                order.plan.add(segment.copy());
            }
            order.contents = new ArrayList<>(PackageOrder.CONTENT_SLOTS);
            for (int i = 0; i < PackageOrder.CONTENT_SLOTS; i++) {
                order.contents.add(table.getStack(i).copy());
            }
            order.totalFareCents = quote.totalFareCents();
            order.farePaid = charge.charged();
            order.createdAt = System.currentTimeMillis();
            table.setOutput(PackageNbt.createFullStack(order));
            table.clearInputs();
            return ActionResult.ok("gui.mtr-freight.packed", destinationName);
        } catch (Throwable throwable) {
            FareService.refund(player, quote.totalFareCents(), "Freight packing failed");
            return ActionResult.fail("gui.mtr-freight.error.pack_failed");
        }
    }

    public static ActionResult unpack(ServerPlayer player, PackingTableBlockEntity table) {
        if (!(table.getLevel() instanceof ServerLevel level)) {
            return ActionResult.fail("gui.mtr-freight.error.not_in_station");
        }
        final ItemStack unpackStack = table.getUnpack();
        final PackageOrder itemOrder = PackageNbt.readFull(unpackStack);
        if (itemOrder == null) {
            return ActionResult.fail("gui.mtr-freight.error.no_package");
        }
        final FreightState state = FreightState.get(level);
        final PackageOrder stateOrder = state.packages.get(itemOrder.id);
        if (stateOrder != null && stateOrder.state == cn.nansai.mtrfreight.freight.PackageState.IN_TRANSIT) {
            return ActionResult.fail("gui.mtr-freight.error.package_in_transit");
        }
        final List<ItemStack> contents = stateOrder != null ? stateOrder.contents : itemOrder.contents;
        if (contents.isEmpty()) {
            return ActionResult.fail("gui.mtr-freight.error.no_package");
        }
        if (!canFit(contents, table, player.getInventory())) {
            return ActionResult.fail("gui.mtr-freight.error.no_space");
        }
        for (ItemStack stack : contents) {
            ItemStack remaining = stack.copy();
            if (!PackageNbt.isPackage(remaining)) {
                remaining = insertIntoTable(table, remaining);
            }
            if (!remaining.isEmpty()) {
                insertIntoInventory(player.getInventory(), remaining);
            }
        }        table.setUnpack(ItemStack.EMPTY);
        if (stateOrder != null) {
            state.removePackageEverywhere(itemOrder.id);
        }
        return ActionResult.ok("gui.mtr-freight.unpacked", itemOrder.destinationName);
    }

    private static boolean canFit(List<ItemStack> contents, PackingTableBlockEntity table, Inventory inventory) {
        final List<ItemStack> tableSim = new ArrayList<>();
        for (int i = 0; i < PackingTableBlockEntity.INPUT_SLOTS; i++) {
            tableSim.add(table.getStack(i).copy());
        }
        final List<ItemStack> inventorySim = new ArrayList<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            inventorySim.add(inventory.getItem(i).copy());
        }
        for (ItemStack stack : contents) {
            ItemStack remaining = stack.copy();
            if (!PackageNbt.isPackage(remaining)) {
                remaining = insertSim(tableSim, remaining);
            }
            remaining = insertSim(inventorySim, remaining);
            if (!remaining.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static ItemStack insertSim(List<ItemStack> slots, ItemStack stack) {
        for (int i = 0; i < slots.size() && !stack.isEmpty(); i++) {
            final ItemStack existing = slots.get(i);
            if (!existing.isEmpty() && ItemStack.isSameItemSameTags(existing, stack)) {
                final int space = Math.min(existing.getMaxStackSize(), stack.getMaxStackSize()) - existing.getCount();
                if (space > 0) {
                    final int moved = Math.min(space, stack.getCount());
                    existing.grow(moved);
                    stack.shrink(moved);
                }
            }
        }
        for (int i = 0; i < slots.size() && !stack.isEmpty(); i++) {
            if (slots.get(i).isEmpty()) {
                final int moved = Math.min(stack.getMaxStackSize(), stack.getCount());
                final ItemStack copy = stack.copy();
                copy.setCount(moved);
                slots.set(i, copy);
                stack.shrink(moved);
            }
        }
        return stack;
    }

    private static ItemStack insertIntoTable(PackingTableBlockEntity table, ItemStack stack) {
        for (int i = 0; i < PackingTableBlockEntity.INPUT_SLOTS && !stack.isEmpty(); i++) {
            final ItemStack existing = table.getStack(i);
            if (!existing.isEmpty() && ItemStack.isSameItemSameTags(existing, stack)) {
                final int space = Math.min(existing.getMaxStackSize(), stack.getMaxStackSize()) - existing.getCount();
                if (space > 0) {
                    final int moved = Math.min(space, stack.getCount());
                    final ItemStack copy = existing.copy();
                    copy.grow(moved);
                    table.setStack(i, copy);
                    stack.shrink(moved);
                }
            }
        }
        for (int i = 0; i < PackingTableBlockEntity.INPUT_SLOTS && !stack.isEmpty(); i++) {
            if (table.getStack(i).isEmpty()) {
                final int moved = Math.min(stack.getMaxStackSize(), stack.getCount());
                final ItemStack copy = stack.copy();
                copy.setCount(moved);
                table.setStack(i, copy);
                stack.shrink(moved);
            }
        }
        return stack;
    }

    private static void insertIntoInventory(Inventory inventory, ItemStack stack) {
        for (int i = 0; i < inventory.getContainerSize() && !stack.isEmpty(); i++) {
            final ItemStack existing = inventory.getItem(i);
            if (!existing.isEmpty() && ItemStack.isSameItemSameTags(existing, stack)) {
                final int space = Math.min(existing.getMaxStackSize(), stack.getMaxStackSize()) - existing.getCount();
                if (space > 0) {
                    final int moved = Math.min(space, stack.getCount());
                    existing.grow(moved);
                    stack.shrink(moved);
                }
            }
        }
        for (int i = 0; i < inventory.getContainerSize() && !stack.isEmpty(); i++) {
            if (inventory.getItem(i).isEmpty()) {
                final int moved = Math.min(stack.getMaxStackSize(), stack.getCount());
                final ItemStack copy = stack.copy();
                copy.setCount(moved);
                inventory.setItem(i, copy);
                stack.shrink(moved);
            }
        }
        if (!stack.isEmpty()) {
            inventory.add(stack);
        }
    }

    public record ActionResult(boolean success, String key, String arg) {
        public static ActionResult ok(String key, String arg) {
            return new ActionResult(true, key, arg);
        }

        public static ActionResult fail(String key) {
            return new ActionResult(false, key, "");
        }
    }
}
