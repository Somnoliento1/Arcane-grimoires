package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;

/** Damage types of Acero Fantasmal. They all ignore the invulnerability window so every sword counts. */
final class SteelDamage {
    static final ResourceKey<DamageType> SPECTRAL_BLADE = key("spectral_blade");
    /** Contact with orbiting swords; no Danza de Espadas spends a charge on it. */
    static final ResourceKey<DamageType> ORBITING_SWORDS = key("orbiting_swords");
    /** Sweep of the twin swords: part of the victim's armor does not count. */
    static final ResourceKey<DamageType> TWIN_BLADES = key("twin_blades");

    private SteelDamage() {}

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ArcaneGrimoires.id(name));
    }

    static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, LivingEntity caster) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), caster, caster);
    }

    static float effectiveArmor(DamageSource source, float armor) { return source.is(TWIN_BLADES) ? armor * TwinBlades.ARMOR_KEPT : armor; }
}
