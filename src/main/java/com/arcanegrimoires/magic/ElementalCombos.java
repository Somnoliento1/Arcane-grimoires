package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.advancement.Advancements;
import com.arcanegrimoires.advancement.Deed;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.charm.Charm;
import com.arcanegrimoires.charm.Charms;
import com.arcanegrimoires.coliseum.ColossusPartEntity;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ComboCue;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A spell leaves its element on whoever it hits. A second spell with the matching element sets off a combo,
 * no matter which of the two came first or which player cast each one.
 */
public final class ElementalCombos {
    public enum Element {
        WATER("abyssal_tides", ParticleTypes.BUBBLE_POP), LIGHTNING("crimson_lightning", ParticleTypes.ELECTRIC_SPARK),
        ICE("eternal_winter", ParticleTypes.SNOWFLAKE), FIRE("ash_flame", ParticleTypes.SMALL_FLAME);

        final String book;
        final ParticleOptions trace;

        Element(String book, ParticleOptions trace) {
            this.book = book;
            this.trace = trace;
        }

        public Element partner() {
            return switch (this) {
                case WATER -> LIGHTNING;
                case LIGHTNING -> WATER;
                case ICE -> FIRE;
                case FIRE -> ICE;
            };
        }

        public String book() { return book; }
        public Combo combo() { return this == WATER || this == LIGHTNING ? Combo.ELECTROCUTION : Combo.STEAM; }

        public static Element of(AbstractGrimoire book) {
            for (Element element : values()) { if (element.book.equals(book.id)) { return element; } }
            return null;
        }
    }

    public enum Combo {
        ELECTROCUTION("electrocution"), STEAM("steam_burst");

        private final String id;
        final ResourceKey<DamageType> damage;

        Combo(String id) {
            this.id = id;
            this.damage = ResourceKey.create(Registries.DAMAGE_TYPE, ArcaneGrimoires.id(id));
        }

        public Component title() { return Component.translatable("combo.arcane_grimoires." + id); }
    }

    /** How long an element stays on a target, and how long a target is safe from more combos. */
    public static final int MARK_TICKS = 120, REST_TICKS = 60;
    public static final int MAX_LINKS = 5, STUN_TICKS = 20, BLIND_TICKS = 40;
    public static final double WET_REACH = 8, DRY_REACH = 6, STEAM_RADIUS = 4;
    public static final float WET_DAMAGE = 10, DRY_DAMAGE = 6, STEAM_DAMAGE = 10;

    private static final class Aura {
        final long[] until = new long[Element.values().length];
        final UUID[] owner = new UUID[Element.values().length];
        long rest;

        boolean has(Element element, long now) { return until[element.ordinal()] > now; }

        boolean finished(long now) {
            for (long end : until) { if (end > now) { return false; } }
            return rest <= now;
        }
    }

    private static final Map<ServerLevel, Map<UUID, Aura>> LEVELS = new IdentityHashMap<>();

    private ElementalCombos() {}

    /** Every part of the colossus is the same enemy. */
    static LivingEntity body(LivingEntity target) {
        return target instanceof ColossusPartEntity part && part.owner() != null ? part.owner() : target;
    }

    private static Aura aura(ServerLevel level, LivingEntity target) {
        return LEVELS.computeIfAbsent(level, ignored -> new HashMap<>()).computeIfAbsent(body(target).getUUID(), ignored -> new Aura());
    }

    /** Called for every hit or control that a spell lands. */
    static void touch(Cast cast, LivingEntity target) {
        Element element = Element.of(cast.book);
        if (element == null || cast.player == null) { return; }
        long now = cast.level.getGameTime();
        Aura aura = aura(cast.level, target);
        Element partner = element.partner();
        if (aura.has(partner, now) && aura.rest <= now) {
            UUID other = aura.owner[partner.ordinal()];
            if (element.combo() == Combo.ELECTROCUTION) { electrocute(cast, target); }
            else { steam(cast, target); }
            announce(cast, element.combo(), other);
        } else {
            aura.until[element.ordinal()] = now + MARK_TICKS + (resonant(cast) ? Charm.RESONANCE_TICKS : 0);
            aura.owner[element.ordinal()] = cast.player.getUUID();
        }
    }

    private static void announce(Cast cast, Combo combo, UUID other) {
        ServerPlayer friend = cast.player.getUUID().equals(other) ? null : cast.level.getServer().getPlayerList().getPlayer(other);
        com.arcanegrimoires.data.GrimoireHolder.of(cast.player).bond(cast.book.id).combo();
        Advancements.done(cast.player, Deed.COMBO);
        if (friend == null) {
            ArcaneNetwork.tell(cast.player, "message.arcane_grimoires.combo", combo.title());
            return;
        }
        ArcaneNetwork.tell(cast.player, "message.arcane_grimoires.combo.shared", combo.title(), friend.getScoreboardName());
        Advancements.done(friend, Deed.COMBO);
        ArcaneNetwork.tell(friend, "message.arcane_grimoires.combo.shared", combo.title(), cast.player.getScoreboardName());
    }

    private static void electrocute(Cast cast, LivingEntity first) {
        long now = cast.level.getGameTime();
        var links = new ArrayList<LivingEntity>();
        var bodies = new ArrayList<LivingEntity>();
        var wet = new ArrayList<Boolean>();
        for (LivingEntity next = first; next != null; ) {
            links.add(next);
            bodies.add(body(next));
            wet.add(next == first || aura(cast.level, next).has(Element.WATER, now));
            if (links.size() == MAX_LINKS) { break; }
            Vec3 from = next.position();
            next = cast.enemies(from, WET_REACH).stream()
                    .filter(enemy -> !bodies.contains(body(enemy)) && aura(cast.level, enemy).rest <= now
                            && (aura(cast.level, enemy).has(Element.WATER, now) || enemy.position().distanceTo(from) <= DRY_REACH))
                    .min(Comparator.comparing((LivingEntity enemy) -> !aura(cast.level, enemy).has(Element.WATER, now))
                            .thenComparingDouble(enemy -> enemy.position().distanceToSqr(from))).orElse(null);
        }
        var points = links.stream().map(link -> link.getBoundingBox().getCenter()).toList();
        for (int i = 0; i < links.size(); i++) {
            LivingEntity link = links.get(i);
            spend(cast.level, link, Combo.ELECTROCUTION, now);
            strike(cast, link, wet.get(i) ? WET_DAMAGE : DRY_DAMAGE, Combo.ELECTROCUTION);
            if (link.isAlive()) { MagicRuntime.pin(cast.player, link, STUN_TICKS); }
        }
        Vec3 heart = points.getFirst();
        ArcaneVisuals.combo(cast, new ComboCue(Combo.ELECTROCUTION, points));
        cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, heart, .95F, 1.6F);
        cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, heart, .6F, 1.5F);
    }

    private static void steam(Cast cast, LivingEntity first) {
        long now = cast.level.getGameTime();
        Vec3 heart = first.getBoundingBox().getCenter(), feet = first.position();
        var bodies = new ArrayList<LivingEntity>();
        var caught = new ArrayList<LivingEntity>();
        caught.add(first);
        caught.addAll(cast.enemies(feet, STEAM_RADIUS));
        for (LivingEntity enemy : caught) {
            if (bodies.contains(body(enemy)) || enemy != first && aura(cast.level, enemy).rest > now) { continue; }
            bodies.add(body(enemy));
            spend(cast.level, enemy, Combo.STEAM, now);
            strike(cast, enemy, STEAM_DAMAGE, Combo.STEAM);
            if (!enemy.isAlive()) { continue; }
            cast.effect(enemy, MobEffects.BLINDNESS, BLIND_TICKS, 0);
            Vec3 away = enemy.position().subtract(feet).multiply(1, 0, 1);
            if (away.lengthSqr() > .01) { cast.push(enemy, away.normalize().scale(.45).add(0, .2, 0)); }
        }
        ArcaneVisuals.combo(cast, new ComboCue(Combo.STEAM, List.of(heart)));
        cast.sound(SoundEvents.LAVA_EXTINGUISH, heart, 1.1F, .8F);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), heart, .7F, 1.55F);
    }

    /** The ring counts for whoever leaves the element, and for whoever sets off the combo. */
    private static boolean resonant(Cast cast) { return Charm.RESONANCE.in(Charms.worn(cast.player)); }

    /** The combo uses up both elements. */
    private static void spend(ServerLevel level, LivingEntity target, Combo combo, long now) {
        Aura aura = aura(level, target);
        for (Element element : Element.values()) { if (element.combo() == combo) { aura.until[element.ordinal()] = 0; } }
        aura.rest = now + REST_TICKS;
    }

    private static void strike(Cast cast, LivingEntity target, float amount, Combo combo) {
        var type = cast.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(combo.damage);
        if (resonant(cast)) { amount *= 1 + Charm.RESONANCE_POWER; }
        cast.piercingDamage(target, amount, new DamageSource(type, cast.caster, cast.caster));
    }

    static void tick(ServerLevel level) {
        var auras = LEVELS.get(level);
        if (auras == null || level.getGameTime() % 10 != 0) { return; }
        long now = level.getGameTime();
        auras.values().removeIf(aura -> aura.finished(now));
        auras.forEach((id, aura) -> {
            if (!(level.getEntity(id) instanceof LivingEntity target) || !target.isAlive()) { return; }
            Vec3 heart = target.getBoundingBox().getCenter();
            double wide = target.getBbWidth() * .4, high = target.getBbHeight() * .3;
            for (Element element : Element.values()) {
                if (aura.has(element, now)) { level.sendParticles(element.trace, heart.x, heart.y, heart.z, 3, wide, high, wide, .01); }
            }
        });
    }

    static void clear(ServerPlayer player) { LEVELS.values().forEach(auras -> auras.remove(player.getUUID())); }
    static void stop(MinecraftServer server) { LEVELS.keySet().removeIf(level -> level.getServer() == server); }
}
