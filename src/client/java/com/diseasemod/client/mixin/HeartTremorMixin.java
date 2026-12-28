package com.diseasemod.client.mixin;

import com.diseasemod.client.DiseasesClient;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Порок сердца: лёгкое подёргивание сердечек здоровья в такт пульсу. */
@Mixin(Gui.class)
public class HeartTremorMixin {
    @ModifyVariable(method = "renderHeart", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private int diseases$jitterHeartY(int y) {
        return DiseasesClient.heartTremorY(y);
    }
}
