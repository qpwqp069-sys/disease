package com.diseasemod.mixin;

import com.diseasemod.DiseaseManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Тотем бессмертия даёт 30 секунд шоковой ремиссии, если у игрока есть болезни или фобии. */
@Mixin(LivingEntity.class)
public class TotemRemissionMixin {
    @Inject(method = "checkTotemDeathProtection", at = @At("RETURN"))
    private void diseases$onTotemUsed(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && (Object) this instanceof ServerPlayer sp) {
            DiseaseManager.onTotemUsed(sp);
        }
    }
}
