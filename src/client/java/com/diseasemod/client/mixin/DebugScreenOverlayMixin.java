package com.diseasemod.client.mixin;

import com.diseasemod.client.AmnesiaTracker;
import java.util.List;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(DebugScreenOverlay.class)
public class DebugScreenOverlayMixin {
    @ModifyVariable(method = "renderLines", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private List<String> diseases$maskCoordinatesOnF3(List<String> lines) {
        if (!AmnesiaTracker.isActive()) {
            return lines;
        }
        return AmnesiaTracker.filterDebugLines(lines);
    }
}
