package cn.nansai.mtrfreight.freight;

public enum PackageState {
    /** At a station, waiting for the next train (or for a container slot). */
    PENDING,
    /** On a vehicle, no item exists in the world. */
    IN_TRANSIT,
    /** Reached the final station; stored or waiting for a container slot. */
    DELIVERED;

    public static PackageState byName(String name) {
        try {
            return valueOf(name);
        } catch (Exception ignored) {
            return PENDING;
        }
    }
}
