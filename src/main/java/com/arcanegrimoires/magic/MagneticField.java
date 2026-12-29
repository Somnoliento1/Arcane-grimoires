package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.CrimsonCue;
import com.arcanegrimoires.net.CrimsonCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.phys.Vec3;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Campo Electromagnético: stops projectiles in mid-air, sends them back electrified and shocks whoever strikes up close. */
public final class MagneticField {
    public static final int DURATION = 220, MAX_HELD = 16, TURN_TICKS = 14;
    public static final double RADIUS = 2.6, RETURN_SPEED = 2.6, RETURN_RANGE = 48;
    public static final float SHOCK = 7, SURGE = 4;
    private static final Map<ServerPlayer, MagneticField> ACTIVE = new IdentityHashMap<>();
    /** Projectiles already returned, which still carry the current of the field that threw them. */
    private static final Map<Projectile, Cast> SURGING = new WeakHashMap<>();

    private static final class Held {
        final Vec3 heading;
        final boolean weightless;
        final long since;
        Vec3 offset;

        Held(Vec3 offset, Vec3 heading, boolean weightless, long since) {
            this.offset = offset;
            this.heading = heading;
            this.weightless = weightless;
            this.since = since;
        }
    }

    private final Cast cast;
    private final long end;
    private final Map<Projectile, Held> held = new LinkedHashMap<>();

    private MagneticField(Cast cast) {
        this.cast = cast;
        end = cast.level.getGameTime() + DURATION;
    }

    public static void start(Cast cast) {
        stop(cast.player);
        var field = new MagneticField(cast);
        ACTIVE.put(cast.player, field);
        SpellEffects.ward(cast.player, SpellEffects.Ward.STATIC_FIELD, DURATION, field::struck);
        cast.sound(SoundEvents.CONDUIT_ACTIVATE, cast.eye, .9F, 1.5F);
        cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, cast.eye, .4F, 1.7F);
        field.sync();
        cast.schedule(DURATION, age -> field.tick(age), field::finish, false);
    }

    static void stop(ServerPlayer player) {
        var field = ACTIVE.get(player);
        if (field != null) { field.finish(); }
    }

    static void snapshot(ServerPlayer player, List<CrimsonCue> cues) {
        var field = ACTIVE.get(player);
        if (field != null && player.level() == field.cast.level) { cues.add(field.cue()); }
    }

    /** Called before a projectile moves. True while a field keeps it still. */
    public static boolean hold(Projectile missile) {
        if (ACTIVE.isEmpty() || missile.isRemoved()) { return false; }
        for (var field : ACTIVE.values()) {
            if (field.cast.level != missile.level()) { continue; }
            var grip = field.held.get(missile);
            if (grip != null) { field.keep(missile, grip); return true; }
            if (field.reaches(missile)) { field.capture(missile); return true; }
        }
        return false;
    }

    /** Repeating the key returns everything the field is holding. */
    public static boolean release(ServerPlayer player) {
        var field = ACTIVE.get(player);
        if (field == null || field.held.isEmpty() || !SpellEffects.canAttack(player)) { return false; }
        field.throwBack();
        return true;
    }

    public static void afterDamage(LivingEntity target, DamageSource source, float base, float damage, boolean blocked) {
        if (blocked || SURGING.isEmpty() || !(source.getDirectEntity() instanceof Projectile missile)) { return; }
        Cast cast = SURGING.remove(missile);
        if (cast == null) { return; }
        // The hit is still being resolved: the discharge waits for it to end.
        cast.later(2, age -> {
            if (cast.enemy(target)) {
                CrimsonDamage.jolt(cast, target, SURGE);
                StaticCharge.add(cast, target);
                CrimsonCue.send(cast, Kind.ROD_HIT, target.getBoundingBox().getCenter(), target.getBoundingBox().getCenter(), target.getId(), 0, 0);
            }
            return false;
        });
    }

    private static Vec3 center(ServerPlayer player) { return player.position().add(0, player.getBbHeight() * .56, 0); }

    private boolean reaches(Projectile missile) {
        if (held.size() >= MAX_HELD || missile instanceof FishingHook || SURGING.containsKey(missile)
                || cast.player.isSpectator() || !cast.hostileProjectile(missile)) { return false; }
        // An arrow already stuck in a block does not move any more.
        if (missile.tickCount > 1 && missile.position().distanceToSqr(missile.xo, missile.yo, missile.zo) < 1.0E-6) { return false; }
        return entry(missile.position(), missile.position().add(missile.getDeltaMovement()), center(cast.player), RADIUS) != null;
    }

    /** First point of a step that lies inside the field, or null if it never gets in. */
    public static Vec3 entry(Vec3 from, Vec3 to, Vec3 center, double radius) {
        if (from.distanceToSqr(center) <= radius * radius) { return from; }
        Vec3 step = to.subtract(from), away = from.subtract(center);
        double a = step.lengthSqr(), b = away.dot(step), c = away.lengthSqr() - radius * radius;
        double root = b * b - a * c;
        if (a < 1.0E-9 || b >= 0 || root < 0) { return null; }
        double t = (-b - Math.sqrt(root)) / a;
        return t > 1 ? null : from.add(step.scale(t));
    }

    private void capture(Projectile missile) {
        Vec3 center = center(cast.player);
        Vec3 point = entry(missile.position(), missile.position().add(missile.getDeltaMovement()), center, RADIUS);
        if (missile instanceof ShulkerBullet) {
            // It steers itself, so it cannot be thrown back: it burns out against the field.
            CrimsonCue.send(cast, Kind.CATCH, point, missile.getDeltaMovement(), -1, 0, 0);
            missile.discard();
            return;
        }
        Vec3 way = missile.getDeltaMovement().normalize(), out = point.subtract(center);
        if (way.lengthSqr() < .5) { way = out.normalize().scale(-1); }
        // Whatever was fired at point blank is pushed out to where it can be seen.
        if (out.length() < RADIUS * .62) { out = (out.length() < .1 ? way.scale(-1) : out.normalize()).scale(RADIUS * .62); }
        held.put(missile, new Held(out, way, missile.isNoGravity(), cast.level.getGameTime()));
        missile.setNoGravity(true);
        keep(missile, held.get(missile));
        CrimsonCue.send(cast, Kind.CATCH, point, way, missile.getId(), 0, 0);
        cast.sound(SoundEvents.TRIDENT_HIT, point, .45F, 1.9F);
        cast.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, point, 1, .7F);
        sync();
    }

    /** It hangs around the caster and turns little by little towards where it came from. */
    private void keep(Projectile missile, Held grip) {
        double turned = Math.clamp((cast.level.getGameTime() - grip.since) / (double) TURN_TICKS, 0, 1);
        Vec3 facing = turn(grip.heading, grip.offset.normalize(), turned * turned * (3 - 2 * turned));
        Vec3 place = center(cast.player).add(grip.offset);
        missile.setPos(missile.position().distanceToSqr(place) > 36 ? place : missile.position().lerp(place, .7));
        // A crawl keeps the client from turning it to the default heading.
        missile.setDeltaMovement(facing.scale(.012));
        missile.setYRot((float) Math.toDegrees(Math.atan2(facing.x, facing.z)));
        missile.setXRot((float) Math.toDegrees(Math.atan2(facing.y, facing.horizontalDistance())));
        missile.hasImpulse = true;
    }

    public static Vec3 turn(Vec3 from, Vec3 to, double amount) {
        Vec3 side = from.cross(new Vec3(0, 1, 0));
        // Opposite headings have no middle, so it swings around by the side.
        Vec3 middle = from.dot(to) < -.95 ? side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize() : null;
        Vec3 blend = middle == null ? from.lerp(to, amount)
                : amount < .5 ? from.lerp(middle, amount * 2) : middle.lerp(to, amount * 2 - 1);
        return blend.lengthSqr() < 1.0E-6 ? to : blend.normalize();
    }

    private void throwBack() {
        var player = cast.player;
        var aim = new Cast(player, cast.book);
        Vec3 crosshair = aim.aimPoint(RETURN_RANGE);
        for (var entry : List.copyOf(held.entrySet())) {
            var missile = entry.getKey();
            held.remove(missile);
            if (missile.isRemoved()) { continue; }
            missile.setNoGravity(entry.getValue().weightless);
            Vec3 goal = crosshair;
            if (missile.getOwner() instanceof LivingEntity shooter && cast.enemy(shooter)
                    && shooter.distanceToSqr(player) < RETURN_RANGE * RETURN_RANGE && player.hasLineOfSight(shooter)) {
                goal = shooter.getBoundingBox().getCenter();
            }
            Vec3 path = goal.subtract(missile.position());
            if (missile instanceof AbstractArrow && !missile.isNoGravity()) { path = path.add(0, arch(path.length(), RETURN_SPEED), 0); }
            SpellMotion.reflect(cast, missile, path, 0);
            missile.setDeltaMovement(path.normalize().scale(RETURN_SPEED));
            SURGING.put(missile, cast);
            CrimsonCue.send(cast, Kind.RETURN, missile.position(), path.normalize(), missile.getId(), 0, 0);
        }
        cast.sound(SoundEvents.TRIDENT_THUNDER.value(), player.position(), .45F, 1.8F);
        cast.sound(SoundEvents.CROSSBOW_SHOOT, player.position(), 1, .8F);
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        sync();
    }

    /** How much higher an arrow has to aim to land on a target at this distance. */
    public static double arch(double distance, double speed) {
        double ticks = distance / speed;
        return .025 * ticks * (ticks + 1);
    }

    private boolean struck(DamageSource source, float amount) {
        if (source.getEntity() instanceof LivingEntity attacker && source.getDirectEntity() == attacker && cast.enemy(attacker)) {
            cast.later(1, age -> {
                Vec3 hand = attacker.getBoundingBox().getCenter();
                Vec3 out = hand.subtract(center(cast.player)).normalize();
                CrimsonCue.send(cast, Kind.SHOCK, center(cast.player).add(out.scale(.9)), hand, attacker.getId(), 0, 0);
                cast.magicDamage(attacker, SHOCK);
                StaticCharge.add(cast, attacker);
                MagicRuntime.pin(cast.player, attacker, 16);
                cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, hand, .5F, 1.8F);
                return false;
            });
        }
        return true;
    }

    private boolean tick(int age) {
        if (ACTIVE.get(cast.player) != this) { return false; }
        if (held.keySet().removeIf(missile -> missile.isRemoved() || missile.level() != cast.level)) { sync(); }
        if (age % 40 == 20) { cast.sound(SoundEvents.CONDUIT_AMBIENT_SHORT, cast.player.position(), .5F, 1.6F); }
        return true;
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        SpellEffects.clearWard(cast.player, SpellEffects.Ward.STATIC_FIELD);
        held.forEach((missile, grip) -> {
            if (missile.isRemoved()) { return; }
            missile.setNoGravity(grip.weightless);
            if (missile instanceof AbstractArrow) { cast.move(missile, grip.offset.normalize().scale(.08)); }
            else { missile.discard(); }
        });
        held.clear();
        CrimsonCue.aroundCaster(cast, CrimsonCue.of(cast, Kind.FIELD, cast.player.position(), Vec3.ZERO, 0, 0, 0));
    }

    private void sync() { CrimsonCue.aroundCaster(cast, cue()); }

    private CrimsonCue cue() {
        return CrimsonCue.of(cast, Kind.FIELD, cast.player.position(), Vec3.ZERO,
                (int) Math.max(1, end - cast.level.getGameTime()), held.size(), 0);
    }
}
