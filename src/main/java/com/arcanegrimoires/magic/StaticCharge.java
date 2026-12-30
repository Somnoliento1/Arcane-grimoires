package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.CrimsonCue;
import com.arcanegrimoires.net.CrimsonCue.Kind;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * La Carga: every electric hit of Relámpago Carmesí leaves one on the enemy, up to three.
 * Sobrecarga Neural, Juicio Celestial and Tormenta Apocalíptica spend them.
 */
public final class StaticCharge {
    public static final int MAX = 3, LIFE = 240;

    private static final class Charge {
        final int entity;
        int count;
        long until;

        Charge(int entity) { this.entity = entity; }
    }

    private static final Map<ServerLevel, Map<UUID, Charge>> LEVELS = new IdentityHashMap<>();

    private StaticCharge() {}

    public static int next(int count, int added) { return Math.clamp(count + added, 0, MAX); }

    public static int of(LivingEntity target) {
        var charges = target.level() instanceof ServerLevel level ? LEVELS.get(level) : null;
        var charge = charges == null ? null : charges.get(ElementalCombos.body(target).getUUID());
        return charge == null || charge.until <= target.level().getGameTime() ? 0 : charge.count;
    }

    public static boolean full(LivingEntity target) { return of(target) >= MAX; }

    static void add(Cast c, LivingEntity target) {
        if (!c.enemy(target)) { return; }
        LivingEntity body = ElementalCombos.body(target);
        int count = next(of(target), 1);
        var charge = LEVELS.computeIfAbsent(c.level, ignored -> new HashMap<>())
                .computeIfAbsent(body.getUUID(), ignored -> new Charge(body.getId()));
        charge.count = count;
        charge.until = c.level.getGameTime() + LIFE;
        CrimsonCue.send(c, Kind.CHARGE, target.getBoundingBox().getCenter(), Vec3.ZERO, body.getId(), count, LIFE);
    }

    /** Takes every charge off the enemy and says how many there were. */
    static int spend(Cast c, LivingEntity target) {
        int count = of(target);
        if (count > 0) {
            LivingEntity body = ElementalCombos.body(target);
            LEVELS.get(c.level).remove(body.getUUID());
            CrimsonCue.send(c, Kind.CHARGE, target.getBoundingBox().getCenter(), Vec3.ZERO, body.getId(), 0, 0);
        }
        return count;
    }

    /** What somebody who starts seeing this entity has to be told, or null. */
    public static CrimsonCue snapshot(Entity entity) {
        if (!(entity instanceof LivingEntity target)) { return null; }
        int count = of(target);
        if (count == 0) { return null; }
        var charge = LEVELS.get((ServerLevel) target.level()).get(ElementalCombos.body(target).getUUID());
        return new CrimsonCue(Kind.CHARGE, -1, 0, target.getBoundingBox().getCenter(), Vec3.ZERO, charge.entity, count,
                (int) (charge.until - target.level().getGameTime()));
    }

    static void tick(ServerLevel level) {
        var charges = LEVELS.get(level);
        if (charges != null && level.getGameTime() % 20 == 0) {
            charges.values().removeIf(charge -> charge.until <= level.getGameTime());
            if (charges.isEmpty()) { LEVELS.remove(level); }
        }
    }

    /** Whoever dies or changes sides leaves without its charges. */
    static void clear(Entity entity) {
        if (!(entity.level() instanceof ServerLevel level)) { return; }
        var charges = LEVELS.get(level);
        var charge = charges == null ? null : charges.remove(entity.getUUID());
        if (charge != null) {
            ArcaneVisuals.crimson(level, entity.position(), new CrimsonCue(Kind.CHARGE, -1, 0, entity.getBoundingBox().getCenter(),
                    Vec3.ZERO, charge.entity, 0, 0));
        }
    }

    static void stop(MinecraftServer server) { LEVELS.keySet().removeIf(level -> level.getServer() == server); }
}
