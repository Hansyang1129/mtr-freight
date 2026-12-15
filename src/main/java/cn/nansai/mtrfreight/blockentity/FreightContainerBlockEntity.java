package cn.nansai.mtrfreight.blockentity;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.freight.ContainerRecord;
import cn.nansai.mtrfreight.freight.FreightState;
import cn.nansai.mtrfreight.menu.FreightContainerMenu;
import cn.nansai.mtrfreight.mtr.MtrDataAccess;
import cn.nansai.mtrfreight.registry.ModBlockEntities;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class FreightContainerBlockEntity extends BlockEntity implements ExtendedScreenHandlerFactory {
    private long stationId;
    private String stationName = "";

    public FreightContainerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FREIGHT_CONTAINER, pos, state);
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
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        final FreightState state = FreightState.get(serverLevel);
        final ContainerRecord record = state.ensureContainer(serverLevel, worldPosition);
        if (stationId == 0) {
            final MtrDataAccess.StationInfo info = MtrDataAccess.resolveStation(serverLevel, worldPosition);
            if (info != null) {
                stationId = info.id();
                stationName = info.name();
            }
        }
        if (record.stationId == 0 && stationId != 0) {
            record.stationId = stationId;
            state.setDirty();
            cn.nansai.mtrfreight.freight.FreightPlanner.invalidate();
        } else if (record.stationId != 0 && stationId == 0) {
            stationId = record.stationId;
            final MtrDataAccess.StationInfo info = MtrDataAccess.getStation(serverLevel, stationId);
            if (info != null) {
                stationName = info.name();
            }
        }
    }

    public ContainerRecord getRecord() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        final ContainerRecord record = FreightState.get(serverLevel).ensureContainer(serverLevel, worldPosition);
        if (record.stationId == 0 && stationId != 0) {
            record.stationId = stationId;
        }
        return record;
    }

    public int getPendingCount() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return 0;
        }
        return FreightState.get(serverLevel).bufferCount(MtrDataAccess.dimensionString(serverLevel), getStationId());
    }

    @Override
    public Component getDisplayName() {
        final Component base = ComponentCompat.translatable("block.mtr-freight.freight_container");
        final String name = getStationName();
        return name.isEmpty() ? base : base.copy().append(" · ").append(name);
    }

    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
        return new FreightContainerMenu(syncId, inventory, this);
    }

    @Override
    public void writeScreenOpeningData(ServerPlayer player, FriendlyByteBuf buf) {
        refreshStation();
        buf.writeBlockPos(worldPosition);
        buf.writeLong(stationId);
        buf.writeUtf(stationName);
        buf.writeVarInt(getPendingCount());
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level instanceof ServerLevel serverLevel) {
            FreightState.get(serverLevel).setDirty();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putLong("stationId", stationId);
        tag.putString("stationName", stationName);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        stationId = tag.getLong("stationId");
        stationName = tag.getString("stationName");
    }
}
