package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.DomainParty;
import com.arcanegrimoires.magic.MalakorDomain;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;

@Mixin(ServerPlayer.class)
abstract class DomainPartyMixin {
    @Inject(method="canHarmPlayer",at=@At("HEAD"),cancellable=true)
    private void arcane$party(Player other,CallbackInfoReturnable<Boolean> ci) {
        if (DomainParty.teammates((ServerPlayer)(Object)this,other)) ci.setReturnValue(false);
    }
}

@Mixin(Entity.class)
abstract class DomainAllianceMixin {
    @Inject(method="isAlliedTo(Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true)
    private void arcane$party(Entity other,CallbackInfoReturnable<Boolean> ci) {
        if (DomainParty.teammates((Entity)(Object)this,other)) ci.setReturnValue(true);
    }
}

@Mixin(LivingEntity.class)
abstract class DomainEffectsMixin {
    @Inject(method="addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true)
    private void arcane$debuff(MobEffectInstance effect,Entity source,CallbackInfoReturnable<Boolean> ci) {
        if (effect.getEffect().value().getCategory()==MobEffectCategory.HARMFUL &&
                DomainParty.friendly((LivingEntity)(Object)this,source)) ci.setReturnValue(false);
    }

    @Inject(method="forceAddEffect",at=@At("HEAD"),cancellable=true)
    private void arcane$force(MobEffectInstance effect,Entity source,CallbackInfo ci) {
        if (effect.getEffect().value().getCategory()==MobEffectCategory.HARMFUL &&
                DomainParty.friendly((LivingEntity)(Object)this,source)) ci.cancel();
    }
}

@Mixin(Explosion.class)
abstract class DomainBlastMixin {
    @ModifyExpressionValue(method="explode",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> arcane$blast(List<Entity> targets) {
        var source=((Explosion)(Object)this).getIndirectSourceEntity();
        if (source==null || !MalakorDomain.inVoid(source.level())) return targets;
        var filtered=new java.util.ArrayList<>(targets);
        filtered.removeIf(target->DomainParty.friendly(target,source));
        return filtered;
    }
}
