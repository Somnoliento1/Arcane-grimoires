package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.OrbitCue;
import com.arcanegrimoires.net.OrbitCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Órbita Defensiva: six blocks torn from the ground go around the caster. Each one can stop a hit or a projectile, and
 * repeating the key throws one at whatever is in the crosshair, so attacking leaves less to hide behind.
 */
public final class StoneOrbit {
    public static final int SLOT = 2, STONES = 6, DURATION = 240;
    /** Ticks that the stones take to be in place, as in the Blender file, and what the ring turns by then and on every tick afterwards. */
    public static final int RISE = 28;
    public static final double TURNED = Math.TAU / 3, SPIN = .13;
    public static final double RADIUS = 1.55, HEIGHT = 1.05;
    /** Ticks from the order to the throw, between one throw and the next, and until the first one can leave. */
    public static final int WINDUP = 3, INTERVAL = 10, READY = 15;
    public static final double SPEED = 1.9, RANGE = 34;
    private static final float DAMAGE = 7;
    /** How far a projectile is caught, and for how long the same hit does not cost another stone. */
    private static final double CATCH = 2.3;
    private static final int GRACE = 10;
    private static final Map<ServerPlayer, StoneOrbit> ACTIVE = new IdentityHashMap<>();

    private final Cast cast;
    private final long start;
    private final double[] places = places();
    /** With the gravity of Lanzamiento Planetario, whoever a stone hits falls to its knees. */
    private final boolean heavy;
    private int left = (1 << STONES) - 1;
    private boolean ordered;
    private long nextThrow, braced;
    private float stopped;

    private StoneOrbit(Cast cast) {
        this.cast = cast;
        start = cast.level.getGameTime();
        nextThrow = start + READY;
        heavy = Imbue.spend(cast, cast.player.position(), 3);
    }

    public static void start(Cast cast) {
        stop(cast.player);
        var orbit = new StoneOrbit(cast);
        ACTIVE.put(cast.player, orbit);
        SpellEffects.ward(cast.player, SpellEffects.Ward.PRESSURE_SHIELDS, DURATION, orbit::allow);
        cast.sound(SoundEvents.BEACON_POWER_SELECT, cast.player.position(), .7F, .55F);
        orbit.send(Kind.STATE, 0, Vec3.ZERO, Vec3.ZERO);
        ArcaneNetwork.tell(cast.player, "message.arcane_grimoires.orbit.controls");
        cast.schedule(DURATION, age -> orbit.tick(), orbit::finish, false);
    }

    public static void stop(ServerPlayer player) {
        var orbit = ACTIVE.get(player);
        if (orbit != null) { orbit.finish(); }
    }

    /** What someone who starts seeing this player now has missed, or null. */
    public static OrbitCue snapshot(ServerPlayer player) {
        var orbit = ACTIVE.get(player);
        return orbit == null || player.level() != orbit.cast.level ? null : orbit.cue(Kind.STATE, orbit.age(), Vec3.ZERO, Vec3.ZERO);
    }

    /** The key was pressed again. @return whether there is an orbit to throw from */
    public static boolean press(ServerPlayer player, AbstractGrimoire book, int slot) {
        var orbit = slot == SLOT && "sovereign_gravity".equals(book.id) ? ACTIVE.get(player) : null;
        if (orbit == null) { return false; }
        // One press too early waits for its turn.
        orbit.ordered = true;
        orbit.hurl();
        return true;
    }

    // --- Where the stones are, for the server and for everyone who sees them ---

    /** Angles in the ring, from the front towards the right hand. */
    public static double[] places() { return IntStream.range(0, STONES).mapToDouble(i -> Math.TAU * i / STONES).toArray(); }

    /** The stones that are left share out the room with as little movement as possible. */
    public static void spread(double[] places, int left) {
        var order = IntStream.range(0, STONES).filter(i -> (left >> i & 1) != 0).boxed().sorted(Comparator.comparingDouble(i -> places[i])).toList();
        if (order.isEmpty()) { return; }
        double gap = Math.TAU / order.size(), first = 0;
        for (int i = 0; i < order.size(); i++) { first += (places[order.get(i)] - i * gap) / order.size(); }
        for (int i = 0; i < order.size(); i++) { places[order.get(i)] = first + i * gap; }
    }

    /** How much the ring has turned once the stones are in place. */
    public static double turned(double age) { return TURNED + SPIN * (age - RISE); }

    /** Angle of a direction, measured as in the ring. */
    public static double angle(Vec3 way) { return Mth.atan2(way.x, -way.z); }

    private int nearest(Vec3 way) {
        double angle = angle(way) - turned(Math.max(age(), RISE * .7));
        return IntStream.range(0, STONES).filter(i -> (left >> i & 1) != 0).boxed()
                .min(Comparator.comparingDouble(i -> Math.abs(Math.IEEEremainder(places[i] - angle, Math.TAU)))).orElseThrow();
    }

    // --- What they do ---

    private boolean allow(DamageSource source, float amount) {
        if (left == 0 || source.getEntity() == null && !source.is(DamageTypeTags.IS_PROJECTILE)) { return true; }
        long now = cast.level.getGameTime();
        // Something that keeps touching the caster would only hurt twice per second, so it does not break a stone per tick either.
        if (now < braced && amount <= stopped && !source.is(DamageTypeTags.BYPASSES_COOLDOWN)) { return false; }
        braced = now + GRACE;
        stopped = amount;
        var origin = source.getSourcePosition();
        if (source.getDirectEntity() instanceof Projectile projectile) {
            origin = projectile.position().subtract(projectile.getDeltaMovement());
            catchProjectile(projectile);
        } else if (source.getDirectEntity() != null) {
            origin = source.getDirectEntity().getBoundingBox().getCenter();
        }
        guard(origin == null ? cast.player.getEyePosition().add(cast.player.getLookAngle()) : origin, 1);
        return false;
    }

    private boolean tick() {
        if (ACTIVE.get(cast.player) != this) { return false; }
        Vec3 center = chest();
        for (var projectile : cast.projectiles(center, CATCH)) {
            var moved = projectile.position().subtract(projectile.xo, projectile.yo, projectile.zo);
            var motion = projectile.tickCount < 2 ? projectile.getDeltaMovement() : moved;
            // The ones stuck in the ground or on their way somewhere else are no danger.
            if (motion.lengthSqr() < .04 || motion.dot(center.subtract(projectile.position())) <= 0) { continue; }
            var at = projectile.position();
            catchProjectile(projectile);
            guard(at, 1.25);
            if (left == 0) { return false; }
        }
        hurl();
        return left != 0;
    }

    private static void catchProjectile(Projectile projectile) {
        // A trident belongs to someone, so it drops where it was stopped.
        if (projectile instanceof ThrownTrident) { projectile.setDeltaMovement(projectile.getDeltaMovement().scale(-.06)); }
        else { projectile.discard(); }
    }

    /** The nearest stone gets in the way and breaks. */
    private void guard(Vec3 from, double reach) {
        var way = from.subtract(chest());
        if (way.lengthSqr() < 1E-4) { way = cast.player.getLookAngle(); }
        way = way.normalize();
        int stone = nearest(way);
        var at = way.scale(reach).add(0, HEIGHT, 0);
        spend(stone);
        cast.sound(SoundEvents.SHIELD_BLOCK, cast.player.position(), .8F, .62F);
        send(Kind.GUARD, stone, new Vec3(at.x, Mth.clamp(at.y, .35, 1.75), at.z), Vec3.ZERO);
        if (left == 0) { finish(); }
    }

    private void hurl() {
        long now = cast.level.getGameTime();
        if (!ordered || left == 0 || now < nextThrow || !SpellEffects.canAttack(cast.player)) { return; }
        ordered = false;
        nextThrow = now + INTERVAL;
        int stone = nearest(cast.player.getLookAngle());
        spend(stone);
        send(Kind.DRAW, stone, Vec3.ZERO, Vec3.ZERO);
        cast.later(WINDUP, age -> {
            if (age < WINDUP - 1) { return true; }
            release(stone);
            return false;
        });
        if (left == 0) { finish(); }
    }

    private void release(int stone) {
        var aim = new Cast(cast.player, cast.book);
        Vec3 from = aim.clip(aim.eye, hand(aim.eye, aim.look, aim.right)), way = aim.aimFrom(from, RANGE).normalize();
        cast.sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, from, 1, .55F);
        cast.sound(SoundEvents.WIND_CHARGE_THROW, from, .7F, .6F);
        send(Kind.THROW, stone, from, way.scale(SPEED));
        Vec3[] expected = {from};
        aim.projectile(from, way, SPEED, RANGE, .4, false, target -> {
            boolean hurt = aim.damage(target, DAMAGE);
            if (hurt && heavy) { Weight.crush(aim, target); }
            else if (hurt) { aim.push(target, way.multiply(1, 0, 1).normalize().scale(.42)); }
        }, trail -> {}, (step, start, end, impact) -> {
            if (start.distanceToSqr(expected[0]) > .01) { send(Kind.THROW, stone, start, way.scale(SPEED)); }
            expected[0] = start.add(way.scale(SPEED));
            if (impact) { send(Kind.HIT, stone, end, way); }
        });
    }

    /** Where a stone waits to be thrown. */
    public static Vec3 hand(Vec3 eye, Vec3 look, Vec3 right) { return eye.add(look.scale(1.05)).add(right.scale(.42)).add(0, -.22, 0); }

    private void spend(int stone) {
        left &= ~(1 << stone);
        spread(places, left);
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        SpellEffects.clearWard(cast.player, SpellEffects.Ward.PRESSURE_SHIELDS);
        send(Kind.END, 0, Vec3.ZERO, Vec3.ZERO);
        left = 0;
    }

    private Vec3 chest() { return cast.player.position().add(0, HEIGHT, 0); }
    private int age() { return (int) (cast.level.getGameTime() - start); }

    private OrbitCue cue(Kind kind, int value, Vec3 point, Vec3 way) {
        return new OrbitCue(kind, cast.player.getId(), cast.visualSequence, heavy ? left | OrbitCue.HEAVY : left, value, point, way);
    }

    private void send(Kind kind, int value, Vec3 point, Vec3 way) { ArcaneVisuals.orbit(cast, cue(kind, value, point, way)); }
}
