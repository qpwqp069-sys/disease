package com.diseasemod.client.mixin;

import com.diseasemod.client.AmnesiaTracker;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MapRenderer.class)
public class MapRendererMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void diseases$hideMapMarkersOnAmnesia(
            MapId mapId, MapItemSavedData data, MapRenderState renderState, CallbackInfo ci) {
        if (AmnesiaTracker.isActive() && renderState.decorations != null) {
            renderState.decorations.clear();
        }
    }
}
