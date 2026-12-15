package cn.nansai.mtrfreight.freight;

import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;

/** One ride on one MTR route, from a boarding station to an alighting station. */
public final class PlanSegment {
    public String dimension = "";
    public long routeId;
    public long boardStationId;
    public long alightStationId;
    public int boardIndex;
    public int alightIndex;
    public String routeName = "";
    public String boardName = "";
    public String alightName = "";
    public String routeTypeName = "NORMAL";
    public String routeHexId = "";
    public int fareCents;
    public double distanceMeters;

    public PlanSegment copy() {
        final PlanSegment copy = new PlanSegment();
        copy.dimension = dimension;
        copy.routeId = routeId;
        copy.boardStationId = boardStationId;
        copy.alightStationId = alightStationId;
        copy.boardIndex = boardIndex;
        copy.alightIndex = alightIndex;
        copy.routeName = routeName;
        copy.boardName = boardName;
        copy.alightName = alightName;
        copy.routeTypeName = routeTypeName;
        copy.routeHexId = routeHexId;
        copy.fareCents = fareCents;
        copy.distanceMeters = distanceMeters;
        return copy;
    }

    public CompoundTag save() {
        final CompoundTag tag = new CompoundTag();
        tag.putString("dimension", dimension);
        tag.putLong("routeId", routeId);
        tag.putLong("boardStationId", boardStationId);
        tag.putLong("alightStationId", alightStationId);
        tag.putInt("boardIndex", boardIndex);
        tag.putInt("alightIndex", alightIndex);
        tag.putString("routeName", routeName);
        tag.putString("boardName", boardName);
        tag.putString("alightName", alightName);
        tag.putString("routeTypeName", routeTypeName);
        tag.putString("routeHexId", routeHexId);
        tag.putInt("fareCents", fareCents);
        tag.putDouble("distanceMeters", distanceMeters);
        return tag;
    }

    public static PlanSegment load(CompoundTag tag) {
        final PlanSegment segment = new PlanSegment();
        segment.dimension = tag.getString("dimension");
        segment.routeId = tag.getLong("routeId");
        segment.boardStationId = tag.getLong("boardStationId");
        segment.alightStationId = tag.getLong("alightStationId");
        segment.boardIndex = tag.getInt("boardIndex");
        segment.alightIndex = tag.getInt("alightIndex");
        segment.routeName = tag.getString("routeName");
        segment.boardName = tag.getString("boardName");
        segment.alightName = tag.getString("alightName");
        segment.routeTypeName = tag.getString("routeTypeName");
        segment.routeHexId = tag.getString("routeHexId");
        segment.fareCents = tag.getInt("fareCents");
        segment.distanceMeters = tag.getDouble("distanceMeters");
        return segment;
    }

    public static List<PlanSegment> loadList(CompoundTag parent, String key) {
        final List<PlanSegment> result = new ArrayList<>();
        final net.minecraft.nbt.ListTag list = parent.getList(key, 10);
        for (int i = 0; i < list.size(); i++) {
            result.add(load(list.getCompound(i)));
        }
        return result;
    }

    public static net.minecraft.nbt.ListTag saveList(List<PlanSegment> segments) {
        final net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (PlanSegment segment : segments) {
            list.add(segment.save());
        }
        return list;
    }
}
