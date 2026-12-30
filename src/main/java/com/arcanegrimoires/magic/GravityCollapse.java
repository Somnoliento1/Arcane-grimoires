package com.arcanegrimoires.magic;

import com.arcanegrimoires.coliseum.ColossusPartEntity;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.CollapseCue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Colapso Gravitacional Supremo: the caster puts both hands forward and closes them, and the gravity at both sides of the enemies
 * closes with them. Everyone nearby is dragged in between and crushed, and a last movement of the hands throws them all against the
 * ground. It is one scene from the beginning to the end, and what the ultimate's trial gave goes into its damage and its reach.
 *
 * As in Plunge, the whole way of every body is known from the first moment, so the server and all clients move them on their own.
 */
public final class GravityCollapse {
    /** Ticks of the scene, as in the Blender file: the ground lets go, the hands begin to close, both halves touch the enemies, the
     *  palms meet, the hands go up, they come down, the enemies leave, and they hit the ground. */
    public static final int GRAB = 12, CLOSE = 26, TOUCH = 56, MEET = 78, LIFT = 83, DROP = 87, LET = 90, SLAM = 95;
    /** How long the caster cannot do anything else, the whole scene, and how long the enemies lie on the ground afterwards. */
    public static final int BUSY = 106, SCENE = 116, DOWN = 36;
    /** Ticks before the halves touch them in which everyone is already in its place. */
    public static final int READY = 4;
    private static final int GET_UP = 12, MOST = 32;
    private static final double RANGE = 33, RADIUS = 24, BLAST = 12, HIGH = 4.2, NEAR = 7, FAR = 13, JOLT = .9;
    /** Everything it does, and the bites that it takes while they are crushed, which never kill. */
    private static final float DAMAGE = 31, BITE = 3;

    /**
     * One of the enemies.
     * @param from its feet at the start @param slot its feet between the two halves @param land and where it hits the ground
     * @param over how much higher it goes on its way, to pass over something
     */
    public record Body(int entity, Vec3 from, Vec3 slot, Vec3 land, float over, float width, float height) {
        /** Not everyone leaves the ground at once. */
        private double late() { return (entity & 3) * .8; }
        /** From 0, where it was, to 1, between the two halves. */
        public double gathered(double age) { return ease((age - GRAB - 2 - late()) / (TOUCH - READY - GRAB - 2 - late())); }

        /** @param core the middle of all of them */
        public Vec3 place(Vec3 core, double age) {
            if (age >= SLAM) { return land; }
            double go = gathered(age);
            var at = from.add(0, JOLT * ease((age - GRAB - late()) / 6), 0).lerp(slot, go).add(0, over * Math.sin(Math.PI * go), 0);
            if (age <= TOUCH) { return at; }
            // They are pressed together, raised, and thrown down.
            at = core.add(slot.subtract(core).scale(1 - .2 * ease((age - TOUCH) / (MEET - TOUCH)))).add(0, raise(age), 0);
            double fall = fall(age);
            return fall <= 0 ? at : at.lerp(land, fall);
        }
    }

    /** How much the hands raise them before the end. */
    public static double raise(double age) { return .5 * ease((age - LIFT) / (DROP - LIFT)); }
    /** From 0, up there, to 1, on the ground. */
    public static double fall(double age) { double t = Mth.clamp((age - LET) / (SLAM - LET), 0, 1); return t * t; }

    private static final Map<Entity, GravityCollapse> CARRIED = new IdentityHashMap<>();
    /** The same for the client that shares this process, or is on its own. */
    private static final Set<Entity> CARRIED_HERE = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<ServerPlayer, GravityCollapse> CASTING = new IdentityHashMap<>();
    private static long nextId;

    private final long id = ++nextId;
    private final Cast cast;
    private final Vec3 from, floor, core;
    private final boolean solid;
    private final List<Body> bodies;
    /** The ones that cannot be dragged, but notice it all the same. */
    private final List<LivingEntity> rest;
    /** Of those, the one the scene is about when there is nobody to drag, and where it stands. */
    private final LivingEntity rooted;
    private final Vec3 footing;
    private final Map<LivingEntity, Float> bitten = new HashMap<>();
    private final long start;
    private int end = SLAM + DOWN;

    private GravityCollapse(Cast cast, Vec3 floor, boolean solid, Vec3 core, List<Body> bodies, List<LivingEntity> rest, LivingEntity rooted) {
        this.cast = cast;
        this.floor = floor;
        this.solid = solid;
        this.core = core;
        this.bodies = bodies;
        this.rest = rest;
        this.rooted = rooted;
        footing = rooted == null ? null : rooted.position();
        from = cast.player.position();
        start = cast.level.getGameTime();
    }

    public static void cast(Cast c) {
        var aimed = c.aimGround(RANGE);
        var enemies = new ArrayList<>(c.enemies(aimed, RADIUS));
        enemies.removeIf(enemy -> enemy instanceof ArmorStand);
        if (enemies.isEmpty()) { c.fail("message.arcane_grimoires.collapse.target"); return; }
        enemies.sort(Comparator.comparingDouble(enemy -> enemy.distanceToSqr(aimed)));
        var all = Weight.once(enemies);
        var free = all.stream().filter(GravityCollapse::free).limit(MOST).toList();
        var scene = new Gather(c, aimed, free, free.isEmpty() ? all.stream().filter(Weight::rooted).findFirst().orElse(null) : null).scene(all);
        for (var body : scene.bodies) {
            if (!(c.level.getEntity(body.entity) instanceof LivingEntity enemy)) { continue; }
            enemy.stopRiding();
            enemy.ejectPassengers();
            CARRIED.put(enemy, scene);
            MagicRuntime.pin(c.player, enemy, scene.end);
        }
        stop(c.player);
        CASTING.put(c.player, scene);
        MagicRuntime.scheduleWorld(c.level, scene.end + 2, age -> scene.tick(), scene::finish);
        c.focusVisual(scene.floor);
        scene.send();
    }

    // --- Who takes part ---

    private static boolean free(LivingEntity enemy) {
        return !Weight.rooted(enemy) && !Weight.carried(enemy) && !BubblePrison.active(enemy) && !casting(enemy) && !Imbue.striking(enemy);
    }

    /** Whether nothing else can move this entity. */
    public static boolean holds(Entity entity) { return (entity.level().isClientSide ? CARRIED_HERE : CARRIED.keySet()).contains(entity); }
    public static boolean carries(Entity entity) { return CARRIED.containsKey(entity); }
    public static void carryHere(Entity entity, boolean carried) {
        if (carried) { CARRIED_HERE.add(entity); }
        else { CARRIED_HERE.remove(entity); }
    }
    public static void dropHere() { CARRIED_HERE.clear(); }

    /** Whether this player is in the middle of the scene. */
    public static boolean casting(LivingEntity player) {
        var scene = player instanceof ServerPlayer ? CASTING.get(player) : null;
        return scene != null && scene.age() < BUSY;
    }

    /** What someone who starts seeing this entity now has missed, or null. */
    public static CollapseCue snapshot(Entity entity) {
        var scene = CARRIED.get(entity);
        if (scene == null && entity instanceof ServerPlayer) { scene = CASTING.get(entity); }
        return scene == null || scene.cast.level != entity.level() ? null : scene.cue();
    }

    // --- Where everyone goes ---

    /** Looks for a place in front of the caster, and packs the enemies there. */
    private static final class Gather {
        private final Cast c;
        private final List<LivingEntity> enemies;
        private final Vec3 forward, side;
        private Vec3 floor, core;
        private boolean solid;
        /** A place between the two halves: aside, ahead and up from the middle, and how far it is. */
        private record Seat(double aside, double ahead, double up, double cost) {}
        private static final List<Seat> SEATS = seats();
        private final List<double[]> taken = new ArrayList<>(), landed = new ArrayList<>();
        /** Someone who cannot be brought, when there is nobody else: gravity goes there. */
        private final LivingEntity rooted;

        Gather(Cast c, Vec3 aimed, List<LivingEntity> enemies, LivingEntity rooted) {
            this.c = c;
            this.enemies = enemies;
            var toward = aimed.subtract(c.player.position()).multiply(1, 0, 1);
            forward = toward.lengthSqr() < 2 ? c.forward : toward.normalize();
            side = new Vec3(-forward.z, 0, forward.x);
            double big = enemies.stream().mapToDouble(LivingEntity::getBbHeight).max().orElse(1.95) / 2;
            double reach = Math.max(big, Math.sqrt(enemies.stream().mapToDouble(e -> e.getBbWidth() * e.getBbHeight()).sum() * .3));
            this.rooted = rooted instanceof ColossusPartEntity part ? part.owner() : rooted;
            if (this.rooted == null) { find(aimed, toward.length(), reach); return; }
            core = this.rooted.getBoundingBox().getCenter();
            var under = ray(core, core.subtract(0, 14, 0));
            solid = under.getType() != HitResult.Type.MISS;
            floor = solid ? under.getLocation() : this.rooted.position();
        }

        private static List<Seat> seats() {
            var list = new ArrayList<Seat>();
            for (int x = -5; x <= 5; x++) {
                for (int z = -16; z <= 16; z++) {
                    for (int y = -16; y <= 16; y++) {
                        double aside = x * .33, ahead = z * .3, up = y * .3;
                        list.add(new Seat(aside, ahead, up, aside * aside * 1.3 + ahead * ahead * 1.6 + up * up * .75));
                    }
                }
            }
            list.sort(Comparator.comparingDouble(Seat::cost));
            return List.copyOf(list);
        }

        /** Close enough to see the hands and the enemies together, if there is room for it. */
        private void find(Vec3 aimed, double far, double reach) {
            var feet = c.player.position();
            double wish = Mth.clamp(far, NEAR + Math.max(0, reach - 1.5), Math.max(FAR, NEAR + reach));
            for (double away : new double[]{wish, far, wish * .8, wish * .62, 3.5}) {
                double guess = Mth.lerp(far < 1 ? 0 : Math.min(1, away / far), feet.y, aimed.y);
                var over = feet.add(forward.scale(away)).with(net.minecraft.core.Direction.Axis.Y, guess + 3);
                BlockHitResult hit = null;
                for (double up = 0; up <= 2 && hit == null; up += 1.5) {
                    var down = ray(over.subtract(0, up, 0), over.subtract(0, 14, 0));
                    if (!down.isInside() && down.getType() != HitResult.Type.MISS) { hit = down; }
                }
                if (hit == null) { continue; }
                var place = rise(hit.getLocation(), reach);
                if (ray(c.eye, place).getType() != HitResult.Type.MISS) { continue; }
                floor = hit.getLocation();
                core = place;
                solid = true;
                return;
            }
            // Nowhere better than right there, over the void or behind something.
            var under = ray(aimed.add(0, .5, 0), aimed.subtract(0, 14, 0));
            solid = under.getType() != HitResult.Type.MISS;
            floor = solid ? under.getLocation() : aimed;
            core = rise(floor, reach);
        }

        private Vec3 rise(Vec3 ground, double reach) {
            double high = Math.max(HIGH, reach + 1.6);
            var up = ray(ground.add(0, .3, 0), ground.add(0, high + reach + .3, 0));
            if (up.getType() != HitResult.Type.MISS) { high = Math.max(1.1, Math.min(high, up.getLocation().y - ground.y - Math.min(reach, 1.6) - .15)); }
            return ground.add(0, high, 0);
        }

        private BlockHitResult ray(Vec3 a, Vec3 b) { return c.level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player)); }
        private Vec3 at(Vec3 middle, double aside, double ahead) { return middle.add(side.scale(aside)).add(forward.scale(ahead)); }

        GravityCollapse scene(List<LivingEntity> all) {
            var bodies = new ArrayList<Body>();
            var rest = new ArrayList<>(all);
            var sorted = new ArrayList<>(enemies);
            sorted.sort(Comparator.comparingDouble(e -> -e.getBbWidth() * e.getBbHeight()));
            for (var enemy : sorted) {
                var body = seat(enemy, sorted.size() == 1);
                if (body != null) { bodies.add(body); rest.remove(enemy); }
            }
            // The view needs to know how big it is, even if nobody is going to move it.
            if (rooted != null) {
                var feet = rooted.position();
                bodies.add(new Body(-1, feet, feet, feet, 0, rooted.getBbWidth(), rooted.getBbHeight()));
            }
            return new GravityCollapse(c, floor, solid, core, List.copyOf(bodies), List.copyOf(rest), rooted);
        }

        private Body seat(LivingEntity enemy, boolean alone) {
            double w = enemy.getBbWidth(), h = enemy.getBbHeight();
            int tries = 0;
            for (var seat : SEATS) {
                // The biggest one goes in the middle.
                if (taken.stream().anyMatch(o -> Math.abs(o[0] - seat.aside) < (o[3] + w) * .42 && Math.abs(o[1] - seat.ahead) < (o[3] + w) * .4 && Math.abs(o[2] - seat.up) < (o[4] + h) * .38)) { continue; }
                var feet = at(core, seat.aside, seat.ahead).add(0, seat.up - h / 2, 0);
                if (feet.y < floor.y + .1 && !alone) { continue; }
                if (feet.y < floor.y) { feet = new Vec3(feet.x, floor.y + .02, feet.z); }
                if (!empty(enemy, feet, .12)) { if (alone && ++tries > 200) { return null; } continue; }
                for (float over : new float[]{0, 1.5F, 3.5F, 7, 12}) {
                    if (!clear(enemy, new Body(enemy.getId(), enemy.position(), feet, floor, over, (float) w, (float) h))) { continue; }
                    var body = new Body(enemy.getId(), enemy.position(), feet, land(enemy, seat), over, (float) w, (float) h);
                    taken.add(new double[]{seat.aside, seat.ahead, seat.up, w, h});
                    return body;
                }
                if (++tries > 3) { return null; }
            }
            return null;
        }

        /** Whoever was higher falls further from the middle, and nobody ends inside another one while there is room for it. */
        private Vec3 land(LivingEntity enemy, Seat seat) {
            int odd = (enemy.getId() & 1) * 2 - 1;
            double aside = seat.aside * 1.5 + seat.up * .75 * (seat.aside == 0 ? odd : Math.signum(seat.aside)), ahead = seat.ahead * 1.25;
            Vec3 good = null;
            for (int i = 0; i < 48; i++) {
                double away = .24 * Math.sqrt(i) * (1 + enemy.getBbWidth() * .4), turn = i * 2.4 * odd, x = aside + Math.cos(turn) * away, z = ahead + Math.sin(turn) * away;
                var spot = at(floor, x, z);
                if (solid) {
                    var down = ray(spot.add(0, 1.3, 0), spot.subtract(0, 1.6, 0));
                    if (down.getType() == HitResult.Type.MISS || down.isInside() || !empty(enemy, down.getLocation(), .06)) { continue; }
                    spot = down.getLocation();
                }
                if (good == null) { good = spot; }
                if (landed.stream().allMatch(o -> Math.hypot(o[0] - x, o[1] - z) > (o[2] + enemy.getBbWidth()) * .55)) { good = spot; landed.add(new double[]{x, z, enemy.getBbWidth()}); break; }
            }
            return good == null ? floor : good;
        }

        private boolean empty(LivingEntity enemy, Vec3 feet, double less) {
            return c.level.noBlockCollision(enemy, box(enemy, feet).deflate(less));
        }
        private static AABB box(LivingEntity enemy, Vec3 feet) { return enemy.getBoundingBox().move(feet.subtract(enemy.position())); }

        private boolean clear(LivingEntity enemy, Body body) {
            for (double age = GRAB + 3; age < TOUCH; age += 1.5) { if (!empty(enemy, body.place(core, age), Math.min(.25, body.width * .3))) { return false; } }
            return true;
        }
    }

    // --- What happens to them ---

    private boolean tick() {
        int age = age();
        if (age < SLAM && (!cast.validCaster() || CASTING.get(cast.player) != this)) { cancel(age); }
        if (age >= end) { return false; }
        sounds(age);
        if (casting(cast.player)) { cast.player.resetFallDistance(); }
        for (var body : bodies) {
            var enemy = held(body);
            if (enemy == null) { continue; }
            enemy.resetFallDistance();
            if (enemy.isPassenger()) { enemy.stopRiding(); }
            enemy.setPos(body.place(core, age));
            enemy.setDeltaMovement(Vec3.ZERO);
            if (age == TOUCH + 4 || age == TOUCH + 10 || age == TOUCH + 16) { bite(enemy); }
        }
        if (rooted != null && !rooted.isRemoved() && age > GRAB && age <= SLAM) {
            // It cannot be crushed, but it does not walk out of there either.
            rooted.setPos(footing);
            rooted.setDeltaMovement(Vec3.ZERO);
        }
        if (age == TOUCH - 8) {
            // Whoever cannot be dragged there notices the weight where it is.
            for (var enemy : rest) { if (cast.enemy(enemy) && !Weight.rooted(enemy) && !carries(enemy)) { Weight.crush(cast, enemy); } }
        }
        if (age == SLAM) { slam(); }
        return true;
    }

    private LivingEntity held(Body body) {
        return cast.level.getEntity(body.entity) instanceof LivingEntity enemy && CARRIED.get(enemy) == this && !enemy.isRemoved() ? enemy : null;
    }

    private void bite(LivingEntity enemy) {
        float amount = Math.min(BITE, (enemy.getHealth() + enemy.getAbsorptionAmount() - 1) / Math.max(.01F, cast.scaledDamage(1)));
        if (amount > .1F && cast.piercingDamage(enemy, amount, Plunge.source(cast))) { bitten.merge(enemy, amount, Float::sum); }
    }

    private void slam() {
        var hit = new LinkedHashSet<>(rest);
        for (var body : bodies) {
            var enemy = held(body);
            if (enemy != null) { hit.add(enemy); }
        }
        if (solid) { hit.addAll(cast.enemies(floor, BLAST)); }
        for (var enemy : Weight.once(hit)) {
            if (!enemy.isAlive() || enemy.isRemoved() || enemy.level() != cast.level) { continue; }
            enemy.invulnerableTime = 0;
            cast.magicDamage(enemy, DAMAGE - bitten.getOrDefault(enemy, 0F));
        }
        if (!solid) {
            for (var body : bodies) { let(held(body), new Vec3(0, -2.05, 0)); }
        }
    }

    private void sounds(int age) {
        var player = cast.player.position();
        switch (age) {
            case 7 -> cast.sound(SoundEvents.MACE_SMASH_AIR, player, .8F, .6F);
            case GRAB -> {
                cast.sound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), floor, 1.2F, .5F);
                cast.sound(SoundEvents.BEACON_DEACTIVATE, player, 1, .7F);
            }
            case CLOSE -> cast.sound(SoundEvents.CONDUIT_ACTIVATE, player, .9F, .5F);
            case TOUCH -> {
                cast.sound(SoundEvents.HEAVY_CORE_PLACE, core, 1.6F, .5F);
                cast.sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, core, 1.1F, .5F);
            }
            case TOUCH + 4, TOUCH + 10, TOUCH + 16 -> {
                cast.sound(SoundEvents.DEEPSLATE_BREAK, core, 1.1F, .5F);
                cast.sound(SoundEvents.HEAVY_CORE_HIT, core, 1.3F, .55F + .02F * (age - TOUCH));
            }
            case MEET -> {
                cast.sound(SoundEvents.WARDEN_SONIC_BOOM, core, 1.1F, .75F);
                cast.sound(SoundEvents.MACE_SMASH_GROUND, player, .9F, .7F);
            }
            case LIFT + 2 -> cast.sound(SoundEvents.MACE_SMASH_AIR, player, 1, .75F);
            case DROP + 1 -> cast.sound(SoundEvents.PLAYER_ATTACK_SWEEP, player, 1, .5F);
            case SLAM -> {
                if (!solid) { return; }
                cast.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, floor, 2.2F, .5F);
                cast.sound(SoundEvents.GENERIC_EXPLODE.value(), floor, 1.8F, .55F);
                cast.sound(SoundEvents.ANVIL_LAND, floor, .5F, .5F);
            }
            default -> {
                // A heart that beats faster the closer the hands are.
                if (age > CLOSE && age < MEET && (age - CLOSE) % (age < TOUCH ? 10 : 6) == 0) { cast.sound(SoundEvents.WARDEN_HEARTBEAT, player, 1.2F, .7F + .3F * (age - CLOSE) / (MEET - CLOSE)); }
            }
        }
    }

    private void let(LivingEntity enemy, Vec3 speed) {
        if (enemy == null || !CARRIED.remove(enemy, this)) { return; }
        enemy.resetFallDistance();
        enemy.setDeltaMovement(speed);
    }

    /** It ends before its time. Everyone falls from where it is. */
    private void cancel(int age) {
        if (age >= end) { return; }
        end = age;
        for (var body : bodies) { let(held(body), Vec3.ZERO); }
        CASTING.values().removeIf(other -> other == this);
        send();
    }

    private void finish() {
        for (var body : bodies) {
            var enemy = held(body);
            let(enemy, Vec3.ZERO);
            if (enemy != null && enemy.isAlive()) { MagicRuntime.pin(cast.player, enemy, GET_UP); }
        }
        CARRIED.values().removeIf(other -> other == this);
        CASTING.values().removeIf(other -> other == this);
    }

    /** The caster is gone, or cannot go on. */
    public static void stop(ServerPlayer player) {
        var scene = CASTING.get(player);
        if (scene == null) { return; }
        if (scene.age() < SLAM) { scene.cancel(scene.age()); }
        else { CASTING.remove(player); }
    }

    public static void died(Entity entity) {
        // The body stays where it is until it vanishes. This is only for the ones that come back at once.
        if (entity instanceof ServerPlayer player) { CARRIED.remove(player); stop(player); }
    }

    static void stop(ServerLevel level) {
        CARRIED.values().removeIf(scene -> scene.cast.level == level);
        CASTING.values().removeIf(scene -> scene.cast.level == level);
    }

    private static double ease(double t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private int age() { return (int) (cast.level.getGameTime() - start); }
    private CollapseCue cue() { return new CollapseCue(id, cast.player.getId(), age(), end, from, floor, core, solid, (float) cast.radiusScale(), bodies); }
    private void send() { ArcaneVisuals.collapse(cast, floor, cue()); }
}
