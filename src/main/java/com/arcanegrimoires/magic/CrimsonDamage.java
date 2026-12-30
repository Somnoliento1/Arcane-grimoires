package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;

/** The extra bolts of Relámpago Carmesí, which count even right after another hit. */
final class CrimsonDamage {
    static final ResourceKey<DamageType> CRIMSON_BOLT = ResourceKey.create(Registries.DAMAGE_TYPE, ArcaneGrimoires.id("crimson_bolt"));

    private CrimsonDamage() {}

    static boolean jolt(Cast cast, LivingEntity target, float amount) {
        var type = cast.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(CRIMSON_BOLT);
        if (!cast.piercingDamage(target, amount, new DamageSource(type, cast.caster, cast.caster))) { return false; }
        ElementalCombos.touch(cast, target);
        return true;
    }
}
