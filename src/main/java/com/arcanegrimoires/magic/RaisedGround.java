package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.RiseCue;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Inversión de Gravedad: the ground under the enemies breaks loose and carries them up. Nobody can walk off, jump or fall while
 * the ground shoots splinters at them from below, and three seconds later it is thrown back down with them on top.
 * The blocks of the world are never touched: every client draws the pieces, see RiseView.
 */
public final class RaisedGround {
    private static final double RANGE = 24, RADIUS = 8.4, DEPTH = 8;
    private static final int MOST = 24;
    /** How far up it goes when nothing is in the way, in blocks. */
    public static final double LIFT = 5;
    /** The same with the gravity of Puño Soberano, which also drives them into the ground when they land. */
    private static final double HEAVY_LIFT = 10;
    /** Ticks in which it breaks loose, is all the way up, and starts to be held there and to shoot, as in the Blender file. */
    public static final int LOOSE = 6, UP = 18, RAISED = 20;
    public static final int HELD = 60, FALL = RAISED + HELD;
    /** Ticks from the order to fall until it starts to do so, until it hits, until the enemies can move again, and until all is still. */
    public static final int WINDUP = 3, IMPACT = 8, FREE = IMPACT + 14, STILL = 24;
    /** Ticks between two volleys that hit, and what a splinter takes to go from the ground into the enemy. */
    public static final int SHOT = 10, FLIGHT = 2;
    private static final double SWAY = .016, HEAVE = .05;
    private static final float SPLINTER = 2, SLAM = 8, SHOCK = 4;
    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, ArcaneGrimoires.id("raised_ground"));

    /** @param spot ground under the enemy @param above how far over it the enemy was */
    public record Rider(int entity, Vec3 spot, float above, float width) {
        /** How far the piece of ground that it stands on reaches, from its middle. */
        public double reach() { return Math.min(width, 7) / 2 + 1.3; }
    }

    private static final Map<Entity, RaisedGround> CARRIED = new IdentityHashMap<>();
    /** The same for the client that shares this process, or is on its own. */
    private static final Set<Entity> CARRIED_HERE = Collections.newSetFromMap(new WeakHashMap<>());
    private static long nextId;

    private final long id = ++nextId;
    private final Cast cast;
    private final long start;
    private final List<LivingEntity> enemies;
    private final List<Rider> riders;
    private final List<Weight.CrackedGround> cracks = new ArrayList<>();
    private final double lift;
    private final boolean heavy;
    private int fall = FALL;

    private RaisedGround(Cast cast, List<LivingEntity> enemies, List<Rider> riders, boolean heavy) {
        this.cast = cast;
        this.enemies = enemies;
        this.riders = riders;
        start = cast.level.getGameTime();
        this.heavy = heavy;
        double room = heavy ? HEAVY_LIFT : LIFT;
        for (int i = 0; i < riders.size(); i++) { room = Math.min(room, headroom(enemies.get(i), riders.get(i), room)); }
        lift = room;
    }

    public static void cast(Cast c) {
        Vec3 center = c.aimGround(RANGE);
        var enemies = new ArrayList<LivingEntity>();
        var riders = new ArrayList<Rider>();
        var near = c.enemies(center, RADIUS).stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(center))).toList();
        var rooted = Weight.once(near.stream().filter(Weight::rooted).toList());
        near.stream().filter(RaisedGround::liftable).limit(MOST).forEach(enemy -> {
            var floor = c.floorBelow(enemy, DEPTH);
            if (floor.getType() == HitResult.Type.MISS) { return; }
            double y = floor.getLocation().y;
            enemies.add(enemy);
            riders.add(new Rider(enemy.getId(), new Vec3(enemy.getX(), y, enemy.getZ()), (float) Math.max(0, enemy.getY() - y), enemy.getBbWidth()));
        });
        if (riders.isEmpty() && rooted.isEmpty()) { c.fail("message.arcane_grimoires.inversion.target"); return; }

        boolean heavy = Imbue.spend(c, center, RADIUS);
        // The ground cannot lift these, but the splinters reach them the same.
        Weight.endure(c, rooted, source(c), RAISED + FLIGHT, SHOT, SPLINTER, SPLINTER, SPLINTER, SPLINTER, SPLINTER, SPLINTER, heavy ? SLAM * 2 : SLAM);
        // The ones that are close together go up on the same piece.
        var waiting = new ArrayList<>(riders);
        while (!waiting.isEmpty()) {
            var together = new ArrayList<Rider>();
            var next = new ArrayDeque<>(List.of(waiting.removeFirst()));
            while (!next.isEmpty()) {
                var one = next.remove();
                together.add(one);
                waiting.removeIf(other -> adjoins(one, other) && next.add(other));
            }
            new RaisedGround(c, together.stream().map(rider -> enemies.get(riders.indexOf(rider))).toList(), together, heavy).begin();
        }
        c.focusVisual(center);
    }

    private static boolean liftable(LivingEntity enemy) {
        return !(enemy instanceof ArmorStand) && !Weight.rooted(enemy) && !Weight.carried(enemy) && !BubblePrison.active(enemy);
    }

    private static boolean adjoins(Rider a, Rider b) {
        return Math.abs(a.spot.y - b.spot.y) < 2.1 && a.spot.subtract(b.spot).horizontalDistance() < a.reach() + b.reach() + .6;
    }

    private double headroom(LivingEntity enemy, Rider rider, double most) {
        var box = enemy.getBoundingBox().move(0, rider.spot.y - enemy.getY() + .01, 0);
        double room = 0;
        while (room < most && cast.level.noBlockCollision(enemy, box.move(0, room + .25, 0))) { room += .25; }
        return Math.max(0, room - (room < most ? .1 : 0));
    }

    /** Whether the ground is holding this entity in place. Players are moved by their own client, so the server lets them. */
    public static boolean holds(Entity entity) {
        return entity.level().isClientSide ? CARRIED_HERE.contains(entity) : !(entity instanceof ServerPlayer) && CARRIED.containsKey(entity);
    }

    /** Whether the ground has this entity on top, which it also has when it lets their own client move them. */
    public static boolean carries(Entity entity) { return CARRIED.containsKey(entity); }

    public static void carryHere(Entity entity, boolean carried) {
        if (carried) { CARRIED_HERE.add(entity); }
        else { CARRIED_HERE.remove(entity); }
    }

    public static void dropHere() { CARRIED_HERE.clear(); }

    /** What someone who starts seeing this entity now has missed, or null. */
    public static RiseCue snapshot(Entity entity) {
        var ground = CARRIED.get(entity);
        return ground == null ? null : ground.cue(ground.age());
    }

    // --- Where the ground is, for the server and for everyone who sees it ---

    /** Part of the way up. @param fall tick in which it is told to come down */
    public static double height(double age, double fall) {
        if (age >= fall) {
            double since = age - fall, from = height(fall, fall + 1);
            if (since < WINDUP) { return from * (1 + HEAVE * Math.sin(Math.PI / 2 * since / WINDUP)); }
            double down = (since - WINDUP) / (IMPACT - WINDUP);
            return Math.max(0, from * (1 + HEAVE) * (1 - down * down));
        }
        if (age >= RAISED) { return 1 + SWAY * Math.sin(Math.TAU * (age - RAISED) / 20); }
        double t = Mth.clamp((age - LOOSE) / (UP - LOOSE), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Someone who was in the air is reached by the ground on its way up. */
    public static Vec3 place(Rider rider, double lift, double age, double fall) {
        double up = Mth.clamp(height(Math.min(Math.min(age, fall), UP), Integer.MAX_VALUE), 0, 1);
        return rider.spot.add(0, lift * height(age, fall) + rider.above * (age >= fall + WINDUP ? 0 : 1 - up), 0);
    }

    // --- What it does ---

    private void begin() {
        for (var enemy : enemies) {
            enemy.stopRiding();
            enemy.ejectPassengers();
            CARRIED.put(enemy, this);
        }
        cast.sound(SoundEvents.ROOTED_DIRT_BREAK, middle(), 1, .5F);
        cast.sound(SoundEvents.BEACON_POWER_SELECT, middle(), .8F, .5F);
        send(0);
        MagicRuntime.scheduleWorld(cast.level, FALL + STILL + 1, age -> tick(age + 1), this::end);
    }

    private boolean tick(int age) {
        boolean anyone = false;
        for (var enemy : enemies) { anyone |= enemy.isAlive() && enemy.level() == cast.level; }
        // Without anyone to hold, or to hold them, it comes down before its time.
        if (age < fall && (!anyone || !cast.validCaster())) {
            fall = age;
            send(age);
        }
        if (age < fall + FREE) { carry(age); }
        else { release(); }
        if (age >= RAISED && age < fall && (age - RAISED) % SHOT == FLIGHT) {
            for (var enemy : enemies) { hurt(enemy, SPLINTER); }
        }
        if (age == LOOSE) { cast.sound(SoundEvents.MACE_SMASH_GROUND, middle(), .7F, .55F); }
        if (age == fall + IMPACT) { impact(); }
        return age < fall + STILL;
    }

    private void carry(int age) {
        for (int i = 0; i < riders.size(); i++) {
            var enemy = enemies.get(i);
            if (enemy.isRemoved() || enemy.level() != cast.level) { continue; }
            var rider = riders.get(i);
            var at = place(rider, lift, age, fall);
            enemy.resetFallDistance();
            if (enemy instanceof ServerPlayer player) {
                // Their own client moves them, a little later than here. It only has to be put right if it went somewhere else.
                boolean away = player.position().subtract(at).horizontalDistance() > .9 || player.getY() < rider.spot.y - 1
                        || player.getY() > rider.spot.y + rider.above + lift + 1.5;
                if (away) {
                    player.stopRiding();
                    player.connection.teleport(at.x, at.y, at.z, player.getYRot(), player.getXRot(), Set.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
                }
                continue;
            }
            if (enemy.isPassenger()) { enemy.stopRiding(); }
            enemy.setPos(at);
            enemy.setDeltaMovement(Vec3.ZERO);
        }
    }

    private boolean hurt(LivingEntity enemy, float amount) {
        return cast.validCaster() && cast.piercingDamage(enemy, amount, source(cast));
    }

    private static DamageSource source(Cast cast) {
        return new DamageSource(cast.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), cast.caster, cast.caster);
    }

    private void impact() {
        cast.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, middle(), 1.2F, .7F);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), middle(), .5F, .6F);
        for (int i = 0; i < riders.size(); i++) {
            var enemy = enemies.get(i);
            var rider = riders.get(i);
            if (i < 6) {
                var crack = new Weight.CrackedGround(cast, enemy);
                crack.strike(rider.spot, 7);
                cracks.add(crack);
            }
            if (enemy.level() == cast.level) {
                if (heavy && enemy.isAlive()) { Imbue.nail(cast, enemy, rider.spot); }
                hurt(enemy, heavy ? SLAM * 2 : SLAM);
            }
            // Whoever was standing right there feels it too.
            for (var near : cast.enemies(rider.spot, rider.reach() + 1.2)) {
                if (!carries(near) && cast.damage(near, SHOCK)) {
                    cast.push(near, near.position().subtract(rider.spot).multiply(1, 0, 1).normalize().scale(.35).add(0, .3, 0));
                }
            }
        }
    }

    private void release() {
        for (var enemy : enemies) {
            if (!CARRIED.remove(enemy, this) || enemy instanceof ServerPlayer) { continue; }
            enemy.setDeltaMovement(0, -.08, 0);
            enemy.resetFallDistance();
        }
    }

    private void end() {
        release();
        cracks.forEach(Weight.CrackedGround::heal);
    }

    public static void died(Entity entity) {
        // The body stays up there with the ground until it vanishes. This is only for the ones that come back at once.
        if (entity instanceof ServerPlayer) { CARRIED.remove(entity); }
    }

    static void stop(ServerLevel level) { CARRIED.values().removeIf(ground -> ground.cast.level == level); }

    private Vec3 middle() { return riders.stream().map(Rider::spot).reduce(Vec3.ZERO, Vec3::add).scale(1. / riders.size()); }
    private int age() { return (int) (cast.level.getGameTime() - start); }
    private RiseCue cue(int age) { return new RiseCue(id, cast.caster.getId(), age, fall, (float) lift, riders); }
    private void send(int age) { ArcaneVisuals.rise(cast, middle(), cue(age)); }
}
