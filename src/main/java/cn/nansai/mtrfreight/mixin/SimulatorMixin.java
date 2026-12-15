package cn.nansai.mtrfreight.mixin;

import cn.nansai.mtrfreight.FreightConfig;
import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.event.SimulatorContext;
import cn.nansai.mtrfreight.event.VehicleRegistry;
import org.mtr.core.data.Siding;
import org.mtr.core.data.Vehicle;
import org.mtr.core.simulation.Simulator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Simulator.class, remap = false)
public abstract class SimulatorMixin {
    @Unique
    private long mtrfreight$lastSnapshot;

    @Inject(method = "tick()V", at = @At("HEAD"), remap = false)
    private void mtrfreight$beforeTick(CallbackInfo ci) {
        SimulatorContext.setDimension(((Simulator) (Object) this).dimension);
    }

    @Inject(method = "tick()V", at = @At("RETURN"), remap = false)
    private void mtrfreight$afterTick(CallbackInfo ci) {
        final long now = System.currentTimeMillis();
        if (now - mtrfreight$lastSnapshot < 1000L) {
            SimulatorContext.clear();
            return;
        }
        mtrfreight$lastSnapshot = now;
        final Simulator simulator = (Simulator) (Object) this;
        int vehicleCount = 0;
        int onRouteCount = 0;
        try {
            for (Siding siding : simulator.sidings) {
                for (Vehicle vehicle : ((SidingAccessor) (Object) siding).mtrfreight$getVehicles()) {
                    vehicleCount++;
                    if (vehicle.getIsOnRoute()) {
                        onRouteCount++;
                    }
                    VehicleRegistry.seen(vehicle.getId(), simulator.dimension, vehicle.getIsOnRoute(),
                            vehicle.vehicleExtraData.getThisRouteId(), now);
                }
            }
            VehicleRegistry.markSnapshot(now);
            if (FreightConfig.get().debug) {
                MtrFreight.LOGGER.info("MTRF snapshot dim={} vehicles={} onRoute={}",
                        simulator.dimension, vehicleCount, onRouteCount);
            }
        } finally {
            SimulatorContext.clear();
        }
    }
}
