package cn.nansai.mtrfreight.mixin;

import cn.nansai.mtrfreight.FreightConfig;
import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.event.SimulatorContext;
import cn.nansai.mtrfreight.event.StopEvent;
import cn.nansai.mtrfreight.event.VehicleStopQueue;
import org.mtr.core.data.PathData;
import org.mtr.core.data.Vehicle;
import org.mtr.core.data.VehicleExtraData;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.Long2LongAVLTreeMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Vehicle.class, remap = false)
public abstract class VehicleMixin {
    /**
     * Set while {@link Vehicle#simulateStopped} is running. The route/station
     * fields of VehicleExtraData are refreshed later in the same simulate()
     * call (in writeVehiclePositions), so they must be read at RETURN, not at
     * the HEAD of simulateStopped. Reading them at HEAD yields the previous
     * stop's route/station for one tick.
     */
    @Unique
    private boolean mtrfreight$stoppedAtPlatform;
    @Unique
    private int mtrfreight$stoppedPathIndex;
    /**
     * Route and departure of the most recent real platform stop. MTR clears
     * {@code thisRouteId} and only writes {@code previousRouteId} one tick after
     * {@link Vehicle#simulateInDepot()} has already run, so the depot hook cannot
     * read the finished route from the vehicle itself. Remembering it here lets
     * the first depot tick emit the terminal event with the correct route.
     */
    @Unique
    private long mtrfreight$lastPlatformRouteId;
    @Unique
    private long mtrfreight$lastPlatformDepartureIndex = -1L;
    @Unique
    private boolean mtrfreight$terminalPending;
    @Unique
    private boolean mtrfreight$terminalQueued;
    @Unique
    private boolean mtrfreight$lastDepotOnRoute;

    @Inject(method = "simulateStopped", at = @At("HEAD"), remap = false)
    private void mtrfreight$onStopped(long millisElapsed, ObjectArrayList<?> vehiclePositions, int currentIndex, CallbackInfo ci) {
        final VehicleExtraData data = ((Vehicle) (Object) this).vehicleExtraData;
        if (currentIndex < 0 || currentIndex >= data.immutablePath.size()) {
            return;
        }
        // savedRailBaseId may be 0 even at a real platform stop; the platform id
        // is read from VehicleExtraData at RETURN instead.
        if (data.immutablePath.get(currentIndex).getStopIndex() < 0) {
            return;
        }
        mtrfreight$stoppedAtPlatform = true;
        mtrfreight$stoppedPathIndex = currentIndex;
    }

    @Inject(method = "simulateMoving", at = @At("HEAD"), remap = false)
    private void mtrfreight$onMoving(long millisElapsed, ObjectArrayList<?> vehiclePositions, int currentIndex, CallbackInfo ci) {
        mtrfreight$stoppedAtPlatform = false;
    }

    /**
     * MTR can enter the depot straight from the end of a route without calling
     * simulateStopped at the final platform. Emit a terminal event carrying the
     * route id; the server resolves the route's last station and unloads
     * packages whose current segment alights there (so transfers work).
     */
    @Inject(method = "simulateInDepot", at = @At("HEAD"), remap = false)
    private void mtrfreight$onDepot(CallbackInfo ci) {
        final Vehicle self = (Vehicle) (Object) this;
        final VehicleExtraData data = self.vehicleExtraData;
        final boolean onRoute = self.getIsOnRoute();
        if (FreightConfig.get().debug && onRoute != mtrfreight$lastDepotOnRoute) {
            MtrFreight.LOGGER.info("MTRF depot enter: vehicle={} onRoute={} thisRoute={} previousRoute={} stop={} dim={}",
                    self.getId(), onRoute, data.getThisRouteId(), data.getPreviousRouteId(),
                    data.getStopIndex(), SimulatorContext.getDimension());
        }
        mtrfreight$lastDepotOnRoute = onRoute;
        if (onRoute) {
            mtrfreight$terminalPending = true;
        }
        if (!mtrfreight$terminalPending || mtrfreight$terminalQueued) {
            return;
        }
        long routeId = mtrfreight$lastPlatformRouteId;
        if (routeId == 0) {
            // Fallback for a vehicle whose mixin state was lost (for example when
            // the vehicle object is recreated). previousRouteId is only available
            // one tick after the depot transition.
            routeId = data.getPreviousRouteId();
        }
        final String dimension = SimulatorContext.getDimension();
        if (routeId == 0 || dimension == null || dimension.isEmpty()) {
            if (!onRoute) {
                mtrfreight$terminalPending = false;
            }
            return;
        }
        mtrfreight$terminalQueued = true;
        mtrfreight$terminalPending = false;
        final long departureIndex = mtrfreight$lastPlatformDepartureIndex >= 0
                ? mtrfreight$lastPlatformDepartureIndex
                : self.getDepartureIndex();
        final StopEvent event = new StopEvent(
                self.getId(), dimension, routeId, 0, 0, -1, -1,
                departureIndex, data.immutableVehicleCars.size(), true, "");
        if (VehicleStopQueue.offerStop(event) && FreightConfig.get().debug) {
            MtrFreight.LOGGER.info("MTRF terminal: vehicle={} route={} departure={} cars={} dim={}",
                    self.getId(), routeId, departureIndex, data.immutableVehicleCars.size(), dimension);
        }
    }

    @Inject(method = "simulate", at = @At("RETURN"), remap = false)
    private void mtrfreight$afterSimulate(long millisElapsed, ObjectArrayList<?> vehiclePositions, Long2LongAVLTreeMap vehicleTimesAlongRoute, CallbackInfo ci) {
        if (!mtrfreight$stoppedAtPlatform) {
            return;
        }
        mtrfreight$stoppedAtPlatform = false;

        final Vehicle self = (Vehicle) (Object) this;
        final VehicleExtraData data = self.vehicleExtraData;
        if (!self.getIsOnRoute() || mtrfreight$stoppedPathIndex < 0 || mtrfreight$stoppedPathIndex >= data.immutablePath.size()) {
            return;
        }
        final long routeId = data.getThisRouteId();
        final String dimension = SimulatorContext.getDimension();
        if (routeId == 0 || dimension == null || dimension.isEmpty()) {
            return;
        }
        mtrfreight$lastPlatformRouteId = routeId;
        mtrfreight$lastPlatformDepartureIndex = self.getDepartureIndex();
        mtrfreight$terminalQueued = false;
        final PathData path = data.immutablePath.get(mtrfreight$stoppedPathIndex);
        final long platformId = data.getThisPlatformId() != 0 ? data.getThisPlatformId() : path.getSavedRailBaseId();
        final long stationId = data.getThisStationId();
        final StopEvent event = new StopEvent(
                self.getId(),
                dimension,
                routeId,
                stationId,
                platformId,
                mtrfreight$stoppedPathIndex,
                data.getStopIndex(),
                self.getDepartureIndex(),
                data.immutableVehicleCars.size(),
                data.getIsTerminating(),
                ""
        );
        if (VehicleStopQueue.offerStop(event) && FreightConfig.get().debug) {
            MtrFreight.LOGGER.info(
                    "MTRF stop: vehicle={} route={} station={} platform={} path={} stop={} departure={} terminating={} cars={} dim={}",
                    self.getId(), routeId, stationId, platformId, mtrfreight$stoppedPathIndex,
                    data.getStopIndex(), self.getDepartureIndex(), data.getIsTerminating(),
                    data.immutableVehicleCars.size(), dimension);
        }
    }
}
