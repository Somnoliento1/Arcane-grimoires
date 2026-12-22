package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.SpellEffects;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class ParadoxInjuryMixin {
    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;setHealth(F)V"))
    private void arcane$recordLostHealth(Player player, float health, Operation<Void> setHealth) {
        float before = player.getHealth();
        setHealth.call(player, health);
        if (player instanceof ServerPlayer serverPlayer) {
            SpellEffects.recordPlayerInjury(serverPlayer, before - player.getHealth());
        }
    }
}
