package com.diseasemod.client.mixin;

import com.diseasemod.client.AmnesiaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.CompassAngleState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CompassAngleState.class)
public abstract class CompassAngleStateMixin {
    @Shadow
    private float getRandomlySpinningRotation(int seed, long gameTime) {
        throw new AssertionError();
    }

    @Inject(method = "calculate", at = @At("HEAD"), cancellable = true)
    private void diseases$spinCompassOnAmnesia(
            ItemStack stack, ClientLevel level, int seed, ItemOwner owner,
            CallbackInfoReturnable<Float> cir) {
        if (AmnesiaTracker.isActive()) {
            long time = level != null ? level.getGameTime() : 0L;
            cir.setReturnValue(getRandomlySpinningRotation(seed, time));
        }
    }
}
