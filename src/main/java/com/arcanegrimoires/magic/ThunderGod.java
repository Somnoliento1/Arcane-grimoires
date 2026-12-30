package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.CrimsonCue;
import com.arcanegrimoires.net.CrimsonCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Modo Dios del Trueno: basic attacks call a bolt down, and running leaves live current on the ground. */
public final class ThunderGod {
    public static final int DURATION = 300, BLOW_GAP = 9, TRAIL_LIFE = 50, TRAIL_INTERVAL = 14;
    public static final double TRAIL_STEP = 1.1, TRAIL_REACH = .95;
    public static final float BLOW_DAMAGE = 4, TRAIL_DAMAGE = 2;
    private static final Map<ServerPlayer, ThunderGod> ACTIVE = new IdentityHashMap<>();

    private record Track(Vec3 from, Vec3 to, long until) {}

    private final Cast cast;
    private final long end;
    private final List<Track> tracks = new ArrayList<>();
    private final Map<UUID, Long> nextBurn = new HashMap<>();
    private Vec3 step;
    private long nextBlow;

    private ThunderGod(Cast cast) {
        this.cast = cast;
        end = cast.level.getGameTime() + DURATION;
    }

    public static void start(Cast cast) {
        stop(cast.player);
        var god = new ThunderGod(cast);
        ACTIVE.put(cast.player, god);
        SpellMotion.boost(cast, "thunder_god", DURATION, 1,
                List.of(Attributes.MOVEMENT_SPEED, Attributes.ATTACK_SPEED, Attributes.JUMP_STRENGTH));
        SpellEffects.onBasicAttack(cast.player, DURATION, (target, amount) -> god.blow(target));
        CrimsonCue.aroundCaster(cast, god.cue());
        cast.sound(SoundEvents.TRIDENT_THUNDER.value(), cast.eye, .8F, 1.2F);
        cast.sound(SoundEvents.BEACON_POWER_SELECT, cast.eye, .9F, 1.5F);
        cast.schedule(DURATION, age -> god.tick(age), god::finish, false);
    }

    static void stop(ServerPlayer player) {
        var god = ACTIVE.get(player);
        if (god != null) { god.finish(); }
    }

    static void snapshot(ServerPlayer player, List<CrimsonCue> cues) {
        var god = ACTIVE.get(player);
        if (god != null && player.level() == god.cast.level) { cues.add(god.cue()); }
    }

    private void blow(LivingEntity target) {
        long now = cast.level.getGameTime();
        if (ACTIVE.get(cast.player) != this || now < nextBlow) { return; }
        nextBlow = now + BLOW_GAP;
        CrimsonCue.send(cast, Kind.BOLT, target.position(), Vec3.ZERO, 120, 1, CrimsonCue.BLOW_BOLT);
        cast.later(2, age -> {
            if (age == 0) { return true; }
            if (cast.enemy(target) && CrimsonDamage.jolt(cast, target, BLOW_DAMAGE)) { StaticCharge.add(cast, target); }
            cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, target.position(), .75F, 1.45F);
            return false;
        });
    }

    private boolean tick(int age) {
        if (ACTIVE.get(cast.player) != this) { return false; }
        long now = cast.level.getGameTime();
        tracks.removeIf(track -> track.until <= now);
        run(now);
        if (!tracks.isEmpty()) { burn(now); }
        if (age % 34 == 17) { cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, cast.player.position(), .22F, 1.9F); }
        return true;
    }

    private void run(long now) {
        Vec3 feet = cast.player.position();
        if (!cast.player.isSprinting() || cast.player.isFallFlying() || cast.player.isPassenger()) { step = null; return; }
        Vec3 floor = cast.clip(feet.add(0, .3, 0), feet.add(0, -1.6, 0));
        if (floor.y <= feet.y - 1.55) { step = null; return; }
        floor = floor.add(0, .04, 0);
        if (step == null || step.distanceToSqr(floor) > 25) { step = floor; return; }
        if (step.distanceToSqr(floor) < TRAIL_STEP * TRAIL_STEP) { return; }
        tracks.add(new Track(step, floor, now + TRAIL_LIFE));
        CrimsonCue.send(cast, Kind.TRAIL, step, floor, TRAIL_LIFE, 0, 0);
        step = floor;
    }

    private void burn(long now) {
        AABB area = new AABB(tracks.getFirst().from, tracks.getFirst().to);
        for (var track : tracks) { area = area.minmax(new AABB(track.from, track.to)); }
        for (var target : cast.level.getEntitiesOfClass(LivingEntity.class, area.inflate(TRAIL_REACH), cast::enemy)) {
            var body = ElementalCombos.body(target).getUUID();
            if (nextBurn.getOrDefault(body, 0L) > now) { continue; }
            Vec3 feet = target.position();
            double reach = TRAIL_REACH + target.getBbWidth() * .5;
            if (tracks.stream().noneMatch(track -> near(feet, track.from, track.to, reach))) { continue; }
            nextBurn.put(body, now + TRAIL_INTERVAL);
            if (CrimsonDamage.jolt(cast, target, TRAIL_DAMAGE)) {
                StaticCharge.add(cast, target);
                CrimsonCue.send(cast, Kind.ROD_HIT, feet.add(0, .05, 0), target.getBoundingBox().getCenter(), target.getId(), 0, 0);
            }
        }
    }

    /** Whether somebody stands on a stretch of the trail. Jumping over it is enough to be safe. */
    public static boolean near(Vec3 feet, Vec3 from, Vec3 to, double reach) {
        Vec3 along = to.subtract(from);
        double t = Math.clamp(feet.subtract(from).dot(along) / Math.max(1.0E-6, along.lengthSqr()), 0, 1);
        Vec3 gap = feet.subtract(from.add(along.scale(t)));
        return gap.horizontalDistanceSqr() <= reach * reach && gap.y > -1.2 && gap.y < .7;
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        CrimsonCue.aroundCaster(cast, CrimsonCue.of(cast, Kind.GOD, cast.player.position(), Vec3.ZERO, 0, 0, 0));
    }

    private CrimsonCue cue() {
        return CrimsonCue.of(cast, Kind.GOD, cast.player.position(), Vec3.ZERO, (int) Math.max(1, end - cast.level.getGameTime()), 0, 0);
    }
}
