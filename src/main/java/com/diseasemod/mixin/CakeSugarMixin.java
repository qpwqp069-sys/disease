package com.diseasemod.mixin;

import com.diseasemod.DiseaseManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CakeBlock.class)
public class CakeSugarMixin {
    @Inject(method = "eat", at = @At("RETURN"))
    private static void diseases$onCakeSliceEaten(
            LevelAccessor level, BlockPos pos, BlockState state, Player player,
            CallbackInfoReturnable<InteractionResult> cir) {
        if (cir.getReturnValue().consumesAction() && player instanceof ServerPlayer sp) {
            DiseaseManager.onCakeSliceEaten(sp);
        }
    }
}
