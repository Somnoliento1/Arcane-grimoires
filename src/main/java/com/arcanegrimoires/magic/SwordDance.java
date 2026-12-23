package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.SteelCue;
import com.arcanegrimoires.net.SteelCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Danza de Espadas: four orbiting swords that each stop one hit and cut whoever comes too close. */
public final class SwordDance {
    public static final int CHARGES = 4, DURATION = 240, CONTACT_INTERVAL = 20;
    public static final double CONTACT_RANGE = 2.2;
    public static final float CONTACT_DAMAGE = 2;
    private static final Map<ServerPlayer, SwordDance> ACTIVE = new IdentityHashMap<>();

    private final Cast cast;
    private final long end;
    private final Map<UUID, Long> nextContact = new HashMap<>();
    private int charges = CHARGES;

    private SwordDance(Cast cast) {
        this.cast = cast;
        end = cast.level.getGameTime() + DURATION;
    }

    public static void start(Cast cast) {
        stop(cast.player);
        var dance = new SwordDance(cast);
        ACTIVE.put(cast.player, dance);
        SpellEffects.ward(cast.player, SpellEffects.Ward.SPECTRAL_SWORDS, DURATION, dance::allow);
        cast.sound(SoundEvents.TRIDENT_RETURN, cast.player.position(), .9F, 1.15F);
        dance.sync(Vec3.ZERO);
        cast.schedule(DURATION, age -> dance.tick(), dance::finish, false);
    }

    static void stop(ServerPlayer player) {
        var dance = ACTIVE.get(player);
        if (dance != null) { dance.finish(); }
    }

    static void snapshot(ServerPlayer player, List<SteelCue> cues) {
        var dance = ACTIVE.get(player);
        if (dance != null && player.level() == dance.cast.level) { cues.add(dance.cue(Vec3.ZERO)); }
    }

    private boolean allow(DamageSource source, float amount) {
        if (source.is(SteelDamage.ORBITING_SWORDS) || charges <= 0
                || source.getEntity() == null && !source.is(DamageTypeTags.IS_PROJECTILE)) { return true; }
        charges--;
        Vec3 origin = source.getSourcePosition();
        Vec3 side = origin == null ? cast.forward : origin.subtract(cast.player.position()).multiply(1, 0, 1).normalize();
        cast.sound(SoundEvents.SHIELD_BLOCK, cast.player.position(), .92F, 1.23F);
        cast.sound(SoundEvents.GLASS_BREAK, cast.player.position(), .5F, 1.5F);
        sync(side);
        if (charges == 0) { finish(); }
        return false;
    }

    private boolean tick() {
        if (ACTIVE.get(cast.player) != this) { return false; }
        long now = cast.level.getGameTime();
        var reach = cast.player.getBoundingBox().inflate(CONTACT_RANGE);
        for (var target : cast.level.getEntitiesOfClass(LivingEntity.class, reach, this::threat)) {
            if (distance(target) > CONTACT_RANGE || nextContact.getOrDefault(target.getUUID(), 0L) > now) { continue; }
            nextContact.put(target.getUUID(), now + CONTACT_INTERVAL);
            var source = SteelDamage.source(cast.level, SteelDamage.ORBITING_SWORDS, cast.player);
            if (cast.piercingDamage(target, CONTACT_DAMAGE, source)) {
                cast.fx(target.getBoundingBox().getCenter(), 8);
                cast.sound(SoundEvents.PLAYER_ATTACK_SWEEP, target.position(), .4F, 1.6F);
            }
        }
        return true;
    }

    /** Villagers, animals and pets are left alone unless they are attacking the caster. */
    private boolean threat(LivingEntity target) {
        return cast.enemy(target) && (target instanceof Enemy || target instanceof ServerPlayer
                || target instanceof Mob mob && mob.getTarget() == cast.player);
    }

    private double distance(LivingEntity target) {
        var box = target.getBoundingBox();
        Vec3 at = cast.player.position();
        return Math.hypot(Math.clamp(at.x, box.minX, box.maxX) - at.x, Math.clamp(at.z, box.minZ, box.maxZ) - at.z);
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        SpellEffects.clearWard(cast.player, SpellEffects.Ward.SPECTRAL_SWORDS);
        charges = 0;
        sync(Vec3.ZERO);
    }

    private void sync(Vec3 blocked) {
        SteelCue.sendAroundCaster(cast, cue(blocked));
    }

    private SteelCue cue(Vec3 blocked) {
        return SteelCue.of(cast, Kind.SWORDS, blocked, Vec3.ZERO, charges, (int) Math.max(0, end - cast.level.getGameTime()), 0);
    }
}
