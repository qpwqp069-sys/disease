package com.diseasemod.client.mixin;

import com.diseasemod.client.ArmlessTracker;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * «Без левой руки»: прячем левый рукав нагрудника прямо в момент отрисовки модели,
 * а не при добавлении в очередь рендера — иначе общая модель ArmorModelSet перебивается
 * последним игроком в кадре (deferred rendering в 1.21.11).
 */
@Mixin(ModelFeatureRenderer.class)
public class ArmorLayerMixin {
    @Unique
    private HumanoidModel<?> diseases$savedModel = null;
    @Unique
    private boolean diseases$prevLeftArmVisible = true;

    @Inject(
            method = "renderModel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void diseases$hideArmlessArmorLeftArm(
            SubmitNodeStorage.ModelSubmit<?> submit,
            RenderType renderType,
            VertexConsumer vertexConsumer,
            OutlineBufferSource outlineBufferSource,
            MultiBufferSource.BufferSource bufferSource,
            CallbackInfo ci) {
        this.diseases$savedModel = null;
        if (submit.model() instanceof HumanoidModel<?> hm
                && !(hm instanceof PlayerModel)
                && submit.state() instanceof AvatarRenderState avatar
                && hm.rightArm.visible
                && ArmlessTracker.isArmless(avatar.id)) {
            this.diseases$savedModel = hm;
            this.diseases$prevLeftArmVisible = hm.leftArm.visible;
            hm.leftArm.visible = false;
        }
    }

    @Inject(method = "renderModel", at = @At("RETURN"))
    private void diseases$restoreArmorLeftArm(
            SubmitNodeStorage.ModelSubmit<?> submit,
            RenderType renderType,
            VertexConsumer vertexConsumer,
            OutlineBufferSource outlineBufferSource,
            MultiBufferSource.BufferSource bufferSource,
            CallbackInfo ci) {
        if (this.diseases$savedModel != null) {
            this.diseases$savedModel.leftArm.visible = this.diseases$prevLeftArmVisible;
            this.diseases$savedModel = null;
        }
    }
}
