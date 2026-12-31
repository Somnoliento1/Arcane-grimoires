package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.BookUtility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(LivingEntity.class)
abstract class UtilityLivingMixin {
    @Unique private boolean arcane$saveWing;

    @ModifyArg(method="updateFallFlying",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"),index=0)
    private int arcane$wingWear(int amount) {
        if (BookUtility.active((LivingEntity)(Object)this,"cutting_gale")) {
            arcane$saveWing=!arcane$saveWing;
            if (arcane$saveWing) return 0;
        }
        return amount;
    }

    @ModifyReturnValue(method="getVisibilityPercent",at=@At("RETURN"))
    private double arcane$nightStealth(double visible,Entity seeker) {
        return seeker instanceof Enemy && (Object)this instanceof ServerPlayer player
                && BookUtility.active(player,"shadow_eclipse") && BookUtility.dark(player) ? visible*.5 : visible;
    }
}
