package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;

/** Damage types of Acero Fantasmal. Both ignore the invulnerability window so every sword counts. */
final class SteelDamage {
    static final ResourceKey<DamageType> SPECTRAL_BLADE = key("spectral_blade");
    /** Contact with orbiting swords; no Danza de Espadas spends a charge on it. */
    static final ResourceKey<DamageType> ORBITING_SWORDS = key("orbiting_swords");

    private SteelDamage() {}

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ArcaneGrimoires.id(name));
    }

    static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, LivingEntity caster) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), caster, caster);
    }
}
