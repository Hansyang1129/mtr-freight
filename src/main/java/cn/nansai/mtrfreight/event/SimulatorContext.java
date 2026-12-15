package cn.nansai.mtrfreight.event;

/** Carries the dimension of the simulator whose tick is currently running. */
public final class SimulatorContext {
    private static final ThreadLocal<String> DIMENSION = new ThreadLocal<>();

    private SimulatorContext() {
    }

    public static void setDimension(String dimension) {
        DIMENSION.set(dimension);
    }

    public static String getDimension() {
        return DIMENSION.get();
    }

    public static void clear() {
        DIMENSION.remove();
    }
}
