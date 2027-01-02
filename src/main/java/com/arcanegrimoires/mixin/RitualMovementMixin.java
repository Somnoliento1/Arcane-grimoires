package com.arcanegrimoires.mixin;

import com.arcanegrimoires.ritual.Rituals;
import com.arcanegrimoires.magic.MagicRuntime;
import com.arcanegrimoires.magic.Supernova;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class RitualMovementMixin {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;
    @Shadow private int aboveGroundTickCount;

    @ModifyVariable(method = "handleMovePlayer", at = @At("HEAD"), argsOnly = true)
    private ServerboundMovePlayerPacket arcane$freezeDuringBinding(ServerboundMovePlayerPacket packet) {
        if(player.serverLevel().getServer().isSameThread() && com.arcanegrimoires.magic.MalakorDomain.stunned(player))
            return new ServerboundMovePlayerPacket.Rot(player.getYRot(),player.getXRot(),player.onGround());
        if (player.serverLevel().getServer().isSameThread()
                && (Rituals.locked(player) || MagicRuntime.actionsBlocked(player) && !com.arcanegrimoires.magic.Imbue.retreating(player) || com.arcanegrimoires.magic.Plunge.carries(player) || com.arcanegrimoires.magic.GravityCollapse.carries(player) || Supernova.charging(player) || com.arcanegrimoires.magic.LeviathanDeluge.cinematic(player))) {
            return new ServerboundMovePlayerPacket.Rot(packet.getYRot(player.getYRot()), packet.getXRot(player.getXRot()),
                    player.onGround());
        }
        return packet;
    }

    @Inject(method = "handleMovePlayer", at = @At("RETURN"))
    private void arcane$allowSupernovaAscent(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (player.serverLevel().getServer().isSameThread() && (Rituals.locked(player) || com.arcanegrimoires.magic.MalakorDomain.stunned(player) || com.arcanegrimoires.duel.ScribeClash.holds(player) || Supernova.charging(player) || com.arcanegrimoires.magic.GrapplingVine.heldCooldown(player)>=0 || com.arcanegrimoires.magic.SpellEffects.has(player, com.arcanegrimoires.magic.SpellEffects.Mark.ROOT_GRIP)
                || com.arcanegrimoires.magic.BubblePrison.suspended(player) || com.arcanegrimoires.magic.RaisedGround.carries(player) || com.arcanegrimoires.magic.Plunge.carries(player) || com.arcanegrimoires.magic.GravityCollapse.carries(player) || com.arcanegrimoires.magic.Imbue.striking(player) || com.arcanegrimoires.magic.GravityCollapse.casting(player) || com.arcanegrimoires.magic.LeviathanDeluge.invoking(player) || com.arcanegrimoires.magic.EdenGarden.invoking(player) || com.arcanegrimoires.magic.EdenTrunkCollision.carries(player))) {
            clientIsFloating = false;
            aboveGroundTickCount = 0;
        }
    }
}
