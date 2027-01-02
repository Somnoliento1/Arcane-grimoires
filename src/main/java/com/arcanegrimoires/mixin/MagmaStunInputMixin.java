package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.client.vfx.ChronostasisClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
abstract class MagmaStunInputMixin extends Input {
    @Inject(method = "tick", at = @At("RETURN"))
    private void arcane$stopMovementWhileStunned(boolean slowing, float factor, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if(com.arcanegrimoires.client.MalakorRenderer.inIntro()){
            forwardImpulse=leftImpulse=0;
            up=down=left=right=jumping=shiftKeyDown=false;
            player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            return;
        }
        if (com.arcanegrimoires.client.vfx.ScribeClashView.held(player)) {
            forwardImpulse = leftImpulse = 0;
            up = down = left = right = jumping = shiftKeyDown = false;
            player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            return;
        }
        if (com.arcanegrimoires.client.vfx.ChannelHud.dodging()) {
            forwardImpulse *= .1f;
            leftImpulse *= .1f;
            jumping = false;
            var velocity = player.getDeltaMovement();
            player.setDeltaMovement(velocity.multiply(.25, .35, .25));
        }
        if (com.arcanegrimoires.coliseum.GladiatorNetEntity.holds(player) || ArcaneScene.magmaStunned(player) || ArcaneScene.stasisSuspended(player)
                || ArcaneScene.bubbleSuspended(player) || com.arcanegrimoires.client.vfx.StranglingRootsView.held(player) || com.arcanegrimoires.client.vfx.WeightPose.crushed(player) || ArcaneScene.supernovaCharging(player) || ChronostasisClient.frozen(player) || ChronostasisClient.cinematicActive() || ArcaneScene.delugeInvocation()
                || ArcaneScene.spellInvocation() || com.arcanegrimoires.client.vfx.ImbueView.locked(player) || com.arcanegrimoires.client.vfx.CollapseView.locked(player) || com.arcanegrimoires.client.ColossusCinematic.active() || com.arcanegrimoires.client.SaberCinematic.active()) {
            forwardImpulse = 0;
            leftImpulse = 0;
            up = down = left = right = jumping = false;
        }
    }
}
