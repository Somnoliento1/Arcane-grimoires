package com.arcanegrimoires.charm;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;

/** The rings and amulets as items, and what they do in the world. */
public final class Charms {
    public static final Map<Charm, CharmItem> ITEMS = new EnumMap<>(Charm.class);

    private Charms() {}

    public static void register() {
        for (Charm charm : Charm.values()) {
            ITEMS.put(charm, Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(charm.id), new CharmItem(charm)));
        }
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> ITEMS.values().forEach(entries::accept));
    }

    public static int worn(LivingEntity wearer) { return wearer instanceof Player player ? GrimoireHolder.of(player).charms() : 0; }

    /** What the techniques of this caster are multiplied by. */
    public static float power(LivingEntity caster) { return Charm.power(worn(caster)); }

    /** Runs last, on the damage that armor, Resistance and enchantments let through. */
    public static float shield(LivingEntity target, DamageSource source, float damage) {
        if (!(target instanceof ServerPlayer player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypeTags.BYPASSES_EFFECTS)) return damage;
        var data = GrimoireHolder.of(player);
        float taken = Charm.shielded(data.charms(), damage, data.mana);
        if (taken <= 0) return damage;
        data.mana = Math.max(0, data.mana - Charm.shieldCost(taken));
        var at = player.getBoundingBox().getCenter();
        player.serverLevel().sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 6, .35, .5, .35, .03);
        player.serverLevel().playSound(null, player, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, .7F, 1.5F);
        return damage - taken;
    }

    /** The reaper's ring drinks from the fallen enemy. */
    public static void reap(ServerPlayer player, LivingEntity fallen) {
        var data = GrimoireHolder.of(player);
        if (!Charm.REAPER.in(data.charms()) || data.mana >= data.maxMana()) return;
        data.restoreMana(Charm.REAPER_MANA);
        var from = fallen.getBoundingBox().getCenter();
        player.serverLevel().sendParticles(ParticleTypes.SCULK_SOUL, from.x, from.y, from.z, 6, .25, .35, .25, .04);
        player.serverLevel().playSound(null, player, SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, .8F, 1.3F);
    }
}
