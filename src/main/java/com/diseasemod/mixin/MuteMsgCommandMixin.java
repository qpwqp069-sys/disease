package com.diseasemod.mixin;

import com.diseasemod.DiseaseManager;
import java.util.Collection;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.commands.MsgCommand;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Немота: блокирует личные сообщения (/msg, /tell, /w), минующие broadcastChatMessage. */
@Mixin(MsgCommand.class)
public class MuteMsgCommandMixin {
    @Inject(method = "sendMessage", at = @At("HEAD"), cancellable = true)
    private static void diseases$blockMutedMsg(
            CommandSourceStack source, Collection<ServerPlayer> targets, PlayerChatMessage message, CallbackInfo ci) {
        if (DiseaseManager.isMutedCommandBlocked(source)) {
            ci.cancel();
        }
    }
}
