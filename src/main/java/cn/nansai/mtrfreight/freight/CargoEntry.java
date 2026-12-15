package cn.nansai.mtrfreight.freight;

import java.util.UUID;

/** One row in the /mtrcargo status panel. */
public record CargoEntry(
        UUID id,
        String ownerName,
        String originName,
        String destinationName,
        String state,
        String currentStationName,
        long vehicleId,
        int segmentIndex,
        int planSize,
        int totalFareCents,
        boolean farePaid,
        long createdAt
) {
}
