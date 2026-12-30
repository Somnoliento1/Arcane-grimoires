package com.arcanegrimoires.magic;

import com.arcanegrimoires.coliseum.ColossusPartEntity;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.WellCue;
import com.arcanegrimoires.net.WellCue.Kind;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Singularidad Personal: a zone of heavy gravity that goes with the caster. A hostile projectile drops where it comes in, and
 * whoever walks into it is hurt and slowed down by its own weight.
 */
public final class GravityWell {
    /** Ticks until the zone opens, as in the Blender file, and for how long it stays open. */
    public static final int OPEN = 16, DURATION = 360;
    /** Ticks that it takes to spread and to close again. */
    public static final int SPREAD = 6, CLOSE = 9;
    public static final double RADIUS = 6;
    /** The same with the gravity of Puño Soberano. Whoever is there when it opens falls to its knees. */
    public static final double HEAVY = 9.5;
    /** Ticks between one blow of the weight and the next. */
    public static final int BEAT = 20;
    private static final float DAMAGE = 2;
    /** Height of the middle of the zone, and how far below the caster's feet it still reaches someone. */
    private static final double CENTER = 1, DEPTH = 2.5;
    /** Blocks per tick at which everything drops. */
    private static final double FALL = 2.2;
    /** How far from the caster a projectile has to land, and one that bursts when it does. */
    private static final double CLEAR = 1.4, BURST = 4.6;
    /** How far loose things are drawn from. */
    private static final double PULL = 15;
    private static final Map<ServerPlayer, GravityWell> ACTIVE = new IdentityHashMap<>();
    /** Projectiles on their way down, and whose zone it was. */
    private static final Map<Projectile, GravityWell> FALLING = new WeakHashMap<>();

    private final Cast cast;
    private final long start;
    private final double radius;

    private GravityWell(Cast cast) {
        this.cast = cast;
        radius = Imbue.spend(cast, cast.player.position(), HEAVY) ? HEAVY : RADIUS;
        start = cast.level.getGameTime();
    }

    public static void start(Cast cast) {
        stop(cast.player);
        var well = new GravityWell(cast);
        ACTIVE.put(cast.player, well);
        well.send(Kind.STATE, Vec3.ZERO, Vec3.ZERO);
        cast.schedule(OPEN + DURATION, well::tick, well::finish, false);
    }

    public static void stop(ServerPlayer player) {
        var well = ACTIVE.get(player);
        if (well != null) { well.finish(); }
    }

    /** What someone who starts seeing this player now has missed, or null. */
    public static WellCue snapshot(ServerPlayer player) {
        var well = ACTIVE.get(player);
        return well == null || player.level() != well.cast.level ? null : well.cue(Kind.STATE, Vec3.ZERO, Vec3.ZERO);
    }

    /** How far the zone reaches, the same for the server and for everyone who sees it. */
    public static double reach(double age, double radius) {
        double t = Mth.clamp((age - OPEN) / SPREAD, 0, 1);
        return radius * (1 - (1 - t) * (1 - t));
    }

    /** @return from 0 to 1, the part of the way in which it comes into the zone, or infinity if it never does */
    public static double entry(Vec3 from, Vec3 to, Vec3 center, double reach) {
        Vec3 offset = from.subtract(center), way = to.subtract(from);
        double outside = offset.lengthSqr() - reach * reach;
        if (outside <= 0) { return 0; }
        double a = way.lengthSqr(), b = offset.dot(way), root = b * b - a * outside;
        if (a < 1E-10 || b >= 0 || root < 0) { return Double.POSITIVE_INFINITY; }
        double t = (-b - Math.sqrt(root)) / a;
        return t <= 1 ? t : Double.POSITIVE_INFINITY;
    }

    // --- What comes in ---

    /** Right before a projectile moves. */
    public static void pull(Projectile projectile) {
        if (ACTIVE.isEmpty() && FALLING.isEmpty() || !(projectile.level() instanceof ServerLevel level) || projectile.isRemoved()) { return; }
        var from = projectile.position();
        var well = FALLING.get(projectile);
        if (well != null) {
            // Some of them steer. Once it has hit something it does not move, and then it is free.
            if (projectile.tickCount > 1 && projectile.yo - projectile.getY() < .05) { FALLING.remove(projectile); }
            else { projectile.setDeltaMovement(well.drop(projectile, from)); }
            return;
        }
        // What is stuck in the ground or in a wall does not come in.
        var way = projectile.getDeltaMovement();
        if (projectile.noPhysics || way.lengthSqr() < .01 || projectile.tickCount > 1 && from.distanceToSqr(projectile.xo, projectile.yo, projectile.zo) < 1E-4) { return; }
        for (var each : ACTIVE.values()) {
            double t = each.cast.level != level || !each.cast.hostileProjectile(projectile) ? Double.POSITIVE_INFINITY : entry(from, from.add(way), each.center(), each.reach());
            if (t > 1) { continue; }
            var at = from.add(way.scale(t));
            projectile.setPos(at);
            FALLING.put(projectile, each);
            var down = each.drop(projectile, at);
            projectile.setDeltaMovement(down);
            projectile.setXRot(-90);
            projectile.xRotO = -90;
            projectile.hurtMarked = projectile.hasImpulse = true;
            each.brought(at, down);
            return;
        }
    }

    /** Whether a projectile that is being brought down passes by this one. It never lands on whoever brought it down. */
    public static boolean spares(Projectile projectile, Entity target) {
        var well = FALLING.get(projectile);
        return well != null && (target == well.cast.player || target instanceof LivingEntity living && well.cast.allied(living));
    }

    /** A spell that flies without being an entity. @return where the zone of an enemy ends it, or null */
    static Vec3 catches(Cast shot, Vec3 from, Vec3 to) {
        for (var well : ACTIVE.values()) {
            if (well.cast.level != shot.level || well.cast.player == shot.caster || !well.cast.enemy(shot.caster) || well.cast.allied(shot.caster)) { continue; }
            double t = entry(from, to, well.center(), well.reach());
            if (t > 1) { continue; }
            var at = from.lerp(to, t);
            well.brought(at, new Vec3(0, -FALL, 0));
            return at;
        }
        return null;
    }

    /** Straight down, or a bit away from the caster if it would land too close. */
    private Vec3 drop(Projectile projectile, Vec3 at) {
        boolean bursts = projectile instanceof AbstractHurtingProjectile || projectile instanceof ThrownPotion || projectile instanceof FireworkRocketEntity;
        var out = at.subtract(cast.player.position()).multiply(1, 0, 1);
        double apart = out.length(), missing = (bursts ? BURST : CLEAR) - apart;
        if (missing <= 0) { return new Vec3(0, -FALL, 0); }
        var way = apart < .01 ? cast.player.getLookAngle().multiply(1, 0, 1).normalize() : out.scale(1 / apart);
        double left = Math.max(1, (at.y - cast.player.getY()) / FALL);
        return way.scale(Math.min(missing / left, 3)).add(0, -FALL, 0);
    }

    private void brought(Vec3 at, Vec3 way) {
        cast.sound(SoundEvents.MACE_SMASH_AIR, at, .8F, .7F);
        send(Kind.CATCH, at, way);
    }

    private boolean tick(int age) {
        var player = cast.player;
        if (ACTIVE.get(player) != this || player.isSpectator()) { return false; }
        if (age == 3) { cast.sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, player.position(), .5F, .5F); }
        if (age == OPEN) {
            cast.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, player.position(), 1, .6F);
            cast.sound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), player.position(), .7F, .55F);
        }
        if (age < OPEN) { return true; }
        if (age == OPEN && radius > RADIUS) {
            for (var enemy : cast.level.getEntitiesOfClass(LivingEntity.class, new AABB(center(), center()).inflate(radius), this::threat)) {
                if (enemy.getBoundingBox().distanceToSqr(center()) <= radius * radius) { Weight.crush(cast, enemy); }
            }
        }
        double reach = reach(age, radius);
        var center = center();
        for (var enemy : Weight.once(cast.level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(reach), this::threat))) {
            var box = enemy.getBoundingBox();
            if (box.distanceToSqr(center) > reach * reach || box.maxY < player.getY() - DEPTH) { continue; }
            if (age % 5 == 0) { Weight.load(enemy, player); }
            boolean flies = enemy instanceof FlyingMob || enemy.isNoGravity();
            if ((flies || !enemy.onGround()) && !enemy.isPassenger() && !enemy.noPhysics && !enemy.isInWater()) { cast.move(enemy, sink(enemy, flies)); }
            if ((age - OPEN) % BEAT == BEAT / 2) { cast.piercingDamage(enemy, DAMAGE, Plunge.source(cast)); }
        }
        for (var loose : cast.level.getEntities(player, new AABB(center, center).inflate(PULL), entity -> entity instanceof ItemEntity || entity instanceof ExperienceOrb)) {
            var way = center.subtract(loose.position());
            if (way.lengthSqr() < PULL * PULL) { cast.move(loose, way.normalize().scale(Math.min(.75, .07 + way.length() * .12))); }
        }
        return true;
    }

    /** Neither jumping over the zone nor flying helps. */
    private Vec3 sink(LivingEntity enemy, boolean flies) {
        var way = enemy.getDeltaMovement();
        // Whoever flies pushes itself up again on every tick.
        double down = Math.max(flies ? Math.min(way.y, 0) - .35 : Math.min(way.y, .1) - .12, flies ? -.8 : -1.2);
        if (enemy instanceof Vex) {
            // It goes through blocks, so the ground would not stop it.
            var box = enemy.getBoundingBox();
            down = !cast.level.noCollision(enemy, box) ? .2 : cast.level.noCollision(enemy, box.expandTowards(0, down, 0)) ? down : 0;
        }
        return new Vec3(way.x * .8, down, way.z * .8);
    }

    /** Animals, villagers and whoever minds its own business can walk through it. */
    private boolean threat(LivingEntity entity) {
        if (!cast.enemy(entity) || cast.allied(entity)) { return false; }
        if (entity instanceof ServerPlayer other) { return !other.isCreative(); }
        if (entity instanceof Mob mob && mob.getTarget() == cast.player) { return true; }
        return entity instanceof ColossusPartEntity || entity instanceof Enemy && !(entity instanceof NeutralMob neutral && !neutral.isAngry());
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        send(Kind.END, Vec3.ZERO, Vec3.ZERO);
        if (age() >= OPEN) { cast.sound(SoundEvents.BEACON_DEACTIVATE, cast.player.position(), .7F, .6F); }
    }

    private Vec3 center() { return cast.player.position().add(0, CENTER, 0); }
    private double reach() { return reach(age(), radius); }
    private int age() { return (int) (cast.level.getGameTime() - start); }
    private WellCue cue(Kind kind, Vec3 point, Vec3 way) { return new WellCue(kind, cast.player.getId(), cast.visualSequence, age(), (float) radius, point, way); }
    private void send(Kind kind, Vec3 point, Vec3 way) { ArcaneVisuals.well(cast, cue(kind, point, way)); }
}
