package com.diseasemod.client.mixin;

import com.diseasemod.client.AmnesiaTracker;
import java.util.function.Consumer;
import net.minecraft.client.waypoints.ClientWaypointManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.waypoints.TrackedWaypoint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientWaypointManager.class)
public class ClientWaypointManagerMixin {
    @Inject(method = "hasWaypoints", at = @At("HEAD"), cancellable = true)
    private void diseases$hideLocatorBarHasWaypoints(CallbackInfoReturnable<Boolean> cir) {
        if (AmnesiaTracker.isActive()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "forEachWaypoint", at = @At("HEAD"), cancellable = true)
    private void diseases$hideLocatorBarWaypoints(
            Entity entity, Consumer<TrackedWaypoint> consumer, CallbackInfo ci) {
        if (AmnesiaTracker.isActive()) {
            ci.cancel();
        }
    }
}
