package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ChronostasisClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
abstract class ChronostasisClientMovementMixin {
    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
    private Vec3 arcane$holdLocalPlayer(Vec3 motion) {
        return (Object) this instanceof LocalPlayer player && (ChronostasisClient.frozen(player)
                || com.arcanegrimoires.client.vfx.ArcaneScene.bubbleSuspended(player) || com.arcanegrimoires.client.vfx.ArcaneScene.delugeInvocation()) ? Vec3.ZERO : motion;
    }
}
