package com.diseasemod.mixin;

import com.diseasemod.DiseaseManager;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.commands.TeamMsgCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.PlayerTeam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Немота: блокирует сообщения команде (/teammsg, /tm), минующие broadcastChatMessage. */
@Mixin(TeamMsgCommand.class)
public class MuteTeamMsgCommandMixin {
    @Inject(method = "sendMessage", at = @At("HEAD"), cancellable = true)
    private static void diseases$blockMutedTeamMsg(
            CommandSourceStack source, Entity entity, PlayerTeam team,
            List<ServerPlayer> receivers, PlayerChatMessage message, CallbackInfo ci) {
        if (DiseaseManager.isMutedCommandBlocked(source)) {
            ci.cancel();
        }
    }
}
