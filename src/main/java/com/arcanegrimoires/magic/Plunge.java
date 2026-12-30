package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.PlungeCue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Presión de 100G: for a group of enemies, down is wherever the caster looks. They fall sideways, or up to
 * the ceiling, until something stops them, and there the weight keeps crushing them until the end. Where there is nothing to fall
 * against, a slab of ground stands up in front of them, which only the clients draw: the blocks of the world are never touched.
 *
 * The whole way of every fall is known from the first moment, so the server and all clients move the bodies on their own.
 */
public final class Plunge {
    private static final double RANGE = 27, RADIUS = 7, REACH = 18, CEILING = 16, DEPTH = 40, OPEN_SKY = 10, OVER_THE_EDGE = 14;
    private static final int MOST = 16;
    /** Ticks in which the ground lets go of them, and how fast they fall afterwards, in blocks per tick squared: gravity is .08. */
    public static final int YANK = 4;
    public static final double PULL = .055;
    /** How many times stronger everything is with the gravity of Puño Soberano. */
    public static final float HEAVY = 2;
    /** Ticks that they are crushed, and between one bite of the weight and the next. */
    public static final int CRUSH = 100, BEAT = 10;
    /** Ticks that the slab takes to stand up and to lie down again, as in the Blender file. */
    public static final int STAND = 14, LIE = 12;
    private static final int GET_UP = 12;
    /** Blocks between two heights of a way, how high they can be dragged over a step, and how far from the first one the slab stands up. */
    private static final double STRIDE = .5, STEP = 1.25, AHEAD = 6;
    private static final float WEIGHT = 2, CLASH = 3, RUN_OVER = 4, HARDEST = 12;
    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, ArcaneGrimoires.id("plunge"));

    /**
     * One fall.
     * @param way where down is for it @param far blocks until something stops it
     * @param wall towards what it is crushed against, or null when nothing stops it
     * @param pile how many others are already there under it
     * @param rise how much higher than at the start it is, every half block of the way
     * @param pull how fast it falls, in blocks per tick squared
     */
    public record Body(int entity, Vec3 from, Vec3 way, float far, Direction wall, int pile, float[] rise, float width, float height, float pull) {
        /** Tick in which it hits. */
        public int hit() { return YANK + Mth.ceil(Math.sqrt(2 * far / pull)); }
        /** Without anything to stop it, it hangs from the sky or is thrown over an edge. */
        public boolean hangs() { return wall == null && way.y > .5; }
        public double along(double age) {
            double t = Math.max(0, age - YANK);
            return Math.min(far, pull / 2 * t * t);
        }
        public Vec3 place(double age) {
            double along = along(age);
            return from.add(way.scale(along)).add(0, height(along), 0);
        }
        private double height(double along) {
            if (rise.length == 0) { return 0; }
            double at = Math.min(along / STRIDE, rise.length - 1);
            int i = Math.min((int) at, Math.max(0, rise.length - 2));
            return rise.length == 1 ? rise[0] : Mth.lerp(at - i, rise[i], rise[i + 1]);
        }
    }

    /**
     * Ground that stands up like a trapdoor to stop them.
     * @param toward from the enemies to it @param plane where it stands, counted that way
     * @param left first and @param right last column, counted to the right of that way @param tall blocks @param ground its height there
     */
    public record Slab(Direction toward, int plane, int left, int right, int tall, double ground) {
        public static Vec3 at(Direction toward, double ahead, double aside, double y) {
            var side = toward.getClockWise();
            return new Vec3(toward.getStepX() * ahead + side.getStepX() * aside, y, toward.getStepZ() * ahead + side.getStepZ() * aside);
        }
        public BlockPos cell(int row, int column, double y) { return BlockPos.containing(at(toward, plane + row + .5, column + .5, y)); }
    }

    private static final Map<Entity, Plunge> CARRIED = new IdentityHashMap<>();
    /** The same for the client that shares this process, or is on its own. */
    private static final Set<Entity> CARRIED_HERE = Collections.newSetFromMap(new WeakHashMap<>());
    private static long nextId;

    private final long id = ++nextId;
    private final Cast cast;
    private final List<LivingEntity> enemies;
    private final boolean heavy;
    private List<Body> bodies = List.of();
    private List<Slab> slabs = List.of();
    private final Set<Entity> runOver = new HashSet<>();
    private final Map<Entity, Cracks> cracks = new IdentityHashMap<>();
    private long start;
    private int end;

    private Plunge(Cast cast, List<LivingEntity> enemies, boolean heavy) {
        this.cast = cast;
        this.heavy = heavy;
        this.enemies = enemies;
    }

    public static void cast(Cast c) {
        var roof = roof(c);
        Vec3 center = roof == null ? c.aimGround(RANGE) : roof;
        var near = c.enemies(center, RADIUS).stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(center))).toList();
        var enemies = near.stream().filter(Plunge::free).limit(MOST).toList();
        var rooted = Weight.once(near.stream().filter(Weight::rooted).toList());
        if (enemies.isEmpty() && rooted.isEmpty()) { c.fail("message.arcane_grimoires.plunge.target"); return; }
        boolean heavy = Imbue.spend(c, center, RADIUS);
        // These do not fall anywhere. Only the weight reaches them.
        var bites = new float[CRUSH / BEAT];
        Arrays.fill(bites, heavy ? WEIGHT * HEAVY : WEIGHT);
        Weight.endure(c, rooted, source(c), YANK, BEAT, bites);
        c.focusVisual(center);
        if (enemies.isEmpty()) { return; }
        var plunge = new Plunge(c, enemies, heavy);
        for (var enemy : enemies) {
            enemy.stopRiding();
            enemy.ejectPassengers();
            CARRIED.put(enemy, plunge);
        }
        plunge.begin(c.look, roof != null);
        MagicRuntime.scheduleWorld(c.level, plunge.end + 2, age -> plunge.tick(), plunge::finish);
    }

    /** Looking at a ceiling is enough to throw them there, even from far away. @return the ground under that point, or null if it is not a ceiling */
    private static Vec3 roof(Cast c) {
        if (c.target(RANGE) != null) { return null; }
        var seen = clip(c, c.eye, c.eye.add(c.look.scale(RANGE)));
        if (seen.getType() == HitResult.Type.MISS || seen.getDirection() != Direction.DOWN) { return null; }
        var under = seen.getLocation().add(0, -.1, 0);
        var ground = clip(c, under, under.add(0, -CEILING - 2, 0));
        return ground.getType() == HitResult.Type.MISS ? null : ground.getLocation();
    }

    private static BlockHitResult clip(Cast c, Vec3 from, Vec3 to) {
        return c.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.caster));
    }

    private static boolean free(LivingEntity enemy) {
        return !(enemy instanceof ArmorStand) && !Weight.rooted(enemy) && !Weight.carried(enemy) && !BubblePrison.active(enemy);
    }

    /** Whether nothing else can move this entity. Players too: what their client says about where they are does not count meanwhile. */
    public static boolean holds(Entity entity) { return (entity.level().isClientSide ? CARRIED_HERE : CARRIED.keySet()).contains(entity); }

    public static boolean carries(Entity entity) { return CARRIED.containsKey(entity); }

    public static void carryHere(Entity entity, boolean carried) {
        if (carried) { CARRIED_HERE.add(entity); }
        else { CARRIED_HERE.remove(entity); }
    }

    public static void dropHere() { CARRIED_HERE.clear(); }

    /** What someone who starts seeing this entity now has missed, or null. */
    public static PlungeCue snapshot(Entity entity) {
        var plunge = CARRIED.get(entity);
        return plunge == null ? null : plunge.cue();
    }

    // --- Where they will fall ---

    private void begin(Vec3 look, boolean roof) {
        start = cast.level.getGameTime();
        Vec3 way = roof || look.y > .75 ? new Vec3(0, 1, 0) : look.y < -.8 ? new Vec3(0, -1, 0) : look.multiply(1, 0, 1).normalize();
        var falls = new ArrayList<Body>();
        var raised = new ArrayList<Slab>();
        if (way.y == 0) { sideways(enemies, way, falls, raised); }
        else { for (var enemy : enemies) { falls.add(straight(enemy, way)); } }
        bodies = pile(falls);
        slabs = List.copyOf(raised);
        end = bodies.stream().mapToInt(body -> body.hit() + (body.wall != null ? CRUSH : body.hangs() ? CRUSH / 2 : 0)).max().orElse(0);
        for (var enemy : enemies) { if (cast.player != null) { MagicRuntime.pin(cast.player, enemy, end); } }
        cast.sound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), middle(), .9F, .6F);
        cast.sound(SoundEvents.BEACON_DEACTIVATE, middle(), .7F, 1.5F);
        send();
    }

    /** Up or down. */
    private Body straight(LivingEntity enemy, Vec3 way) {
        double limit = way.y > 0 ? CEILING : DEPTH;
        double far = clear(enemy, way, limit);
        boolean stopped = far < limit;
        return body(enemy, way, stopped ? far : way.y > 0 ? OPEN_SKY : OVER_THE_EDGE, stopped ? way.y > 0 ? Direction.UP : Direction.DOWN : null, new float[0]);
    }

    private double clear(LivingEntity enemy, Vec3 way, double limit) {
        var box = enemy.getBoundingBox().deflate(.01);
        double far = 0;
        while (far < limit && empty(enemy, box.move(way.scale(far + .25)))) { far += .25; }
        if (far >= limit) { return limit; }
        for (double part = .125; part > .01; part /= 2) { if (empty(enemy, box.move(way.scale(far + part)))) { far += part; } }
        return far;
    }

    private void sideways(List<LivingEntity> all, Vec3 way, List<Body> falls, List<Slab> raised) {
        var toward = Direction.getNearest(way.x, 0, way.z);
        double slant = way.x * toward.getStepX() + way.z * toward.getStepZ();
        var ways = new IdentityHashMap<LivingEntity, Way>();
        double front = Double.NEGATIVE_INFINITY;
        for (var enemy : all) {
            var found = drag(enemy, way, REACH);
            ways.put(enemy, found);
            if (found.wall == null) { front = Math.max(front, ahead(enemy, toward) + enemy.getBbWidth() / 2); }
        }
        int plane = Mth.ceil(front + AHEAD);
        var stands = new ArrayList<Slab>();
        for (var enemy : all) {
            var found = ways.get(enemy);
            if (found.wall != null) { falls.add(body(enemy, way, found)); continue; }
            double far = (plane - .02 - enemy.getBbWidth() / 2 - ahead(enemy, toward)) / slant;
            found = drag(enemy, way, far);
            var slab = found.wall == null ? stand(enemy, found, way, toward, plane) : null;
            if (slab == null) { falls.add(body(enemy, way, found.wall != null ? found : found.cut(OVER_THE_EDGE))); continue; }
            stands.add(slab);
            falls.add(body(enemy, way, found.far, toward, found.rise));
        }
        stands.sort(Comparator.comparingInt(Slab::left));
        for (var slab : stands) {
            var last = raised.isEmpty() ? null : raised.getLast();
            if (last == null || slab.left > last.right + 1 || Math.abs(slab.ground - last.ground) > 1.1) { raised.add(slab); continue; }
            raised.set(raised.size() - 1, new Slab(toward, plane, last.left, Math.max(last.right, slab.right), Math.max(last.tall, slab.tall), last.ground));
        }
    }

    private static double ahead(LivingEntity enemy, Direction toward) { return enemy.getX() * toward.getStepX() + enemy.getZ() * toward.getStepZ(); }

    /** The piece of ground that can stop this one, or null if there is no ground there. */
    private Slab stand(LivingEntity enemy, Way found, Vec3 way, Direction toward, int plane) {
        var stop = enemy.position().add(way.scale(found.far));
        double feet = enemy.getY() + (found.rise.length == 0 ? 0 : found.rise[found.rise.length - 1]);
        var side = toward.getClockWise();
        double aside = stop.x * side.getStepX() + stop.z * side.getStepZ(), wide = Math.max(1.2, enemy.getBbWidth() / 2 + .5);
        int left = Mth.floor(aside - wide), right = Mth.floor(aside + wide), tall = Mth.clamp(Mth.ceil(enemy.getBbHeight() + 1.6), 3, 6);
        int cells = 0, solid = 0;
        double ground = Double.NaN;
        for (int column = left; column <= right; column++) {
            for (int row = 0; row < tall; row++, cells++) {
                double top = surface(cast.level, Slab.at(toward, plane + row + .5, column + .5, feet));
                if (Double.isNaN(top)) { continue; }
                solid++;
                if (row == 0 && (Double.isNaN(ground) || column == Mth.floor(aside))) { ground = top; }
            }
        }
        return solid < cells * .6 || Double.isNaN(ground) ? null : new Slab(toward, plane, left, right, tall, ground);
    }

    /** Height of the ground near there, or NaN. */
    private static double surface(Level level, Vec3 at) {
        var pos = new BlockPos.MutableBlockPos(Mth.floor(at.x), Mth.floor(at.y + 1.2), Mth.floor(at.z));
        for (int i = 0; i < 5; i++, pos.move(0, -1, 0)) {
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (!shape.isEmpty()) { return i == 0 ? Double.NaN : pos.getY() + shape.max(Direction.Axis.Y); }
        }
        return Double.NaN;
    }

    private record Way(double far, Direction wall, float[] rise) {
        Way cut(double limit) { return new Way(Math.min(far, limit), wall, rise); }
    }

    private Body body(LivingEntity enemy, Vec3 way, Way found) { return body(enemy, way, found.far, found.wall, found.rise); }

    private Body body(LivingEntity enemy, Vec3 way, double far, Direction wall, float[] rise) {
        return new Body(enemy.getId(), enemy.position(), way, (float) far, wall, 0, rise, enemy.getBbWidth(), enemy.getBbHeight(), (float) (heavy ? PULL * HEAVY : PULL));
    }

    /** Follows the ground, over the steps and down the slopes, until something too high for that is in the way. */
    private Way drag(LivingEntity enemy, Vec3 way, double limit) {
        var box = enemy.getBoundingBox().deflate(.01);
        var heights = new ArrayList<Double>(List.of(0.));
        double y = 0, far = 0;
        Direction wall = null;
        while (far < limit) {
            double next = Math.min(limit, far + STRIDE), up = 0;
            while (up <= STEP && !(empty(enemy, box.move(way.x * next, y + up, way.z * next)) && empty(enemy, box.move(way.x * far, y + up, way.z * far)))) { up += .25; }
            if (up > STEP) {
                double part = STRIDE / 2;
                next = far;
                for (; part > .01; part /= 2) { if (next + part <= limit && empty(enemy, box.move(way.x * (next + part), y, way.z * (next + part)))) { next += part; } }
                far = next;
                wall = blocked(enemy, box.move(way.x * far, y, way.z * far), way);
                break;
            }
            far = next;
            y += up;
            if (up == 0) {
                // It is dragged along the ground, but whatever drops too much is flown over.
                double gap = 0;
                while (gap < STEP + .1 && empty(enemy, box.move(way.x * far, y - gap - .125, way.z * far))) { gap += .125; }
                if (gap <= STEP) { y -= Math.min(gap, .5); }
            }
            heights.add(y);
        }
        heights.add(y);
        // Up before the step and not on it, and without corners.
        int count = Mth.ceil(far / STRIDE) + 1;
        var raised = new double[count];
        for (int i = 0; i < count; i++) {
            raised[i] = Double.NEGATIVE_INFINITY;
            for (int j = Math.max(0, i - 1); j <= i + 2; j++) { raised[i] = Math.max(raised[i], heights.get(Math.min(j, heights.size() - 1))); }
        }
        // Nothing holds it down any more, so it hits the wall a little above the ground.
        double lift = 0;
        while (lift < .8 && empty(enemy, box.move(way.x * far, y + lift + .2, way.z * far)) && empty(enemy, box.move(way.x * far * .6, raised[(int) (count * .6)] + lift + .2, way.z * far * .6))) { lift += .2; }
        var rise = new float[count];
        for (int i = 0; i < count; i++) {
            double before = raised[Math.max(0, i - 1)], after = raised[Math.min(count - 1, i + 1)], t = Mth.clamp((i / (count - 1.) - .25) / .75, 0, 1);
            rise[i] = (float) ((i == 0 ? Math.max(0, raised[0]) * .5 : Math.max(raised[i], (before + raised[i] * 2 + after) / 4)) + lift * t * t * (3 - 2 * t));
        }
        if (count > 0) { rise[0] = 0; }
        return new Way(far, wall, rise);
    }

    /** Which side of the body is stopped. */
    private Direction blocked(LivingEntity enemy, AABB box, Vec3 way) {
        var main = Direction.getNearest(way.x, 0, way.z);
        var x = Direction.fromAxisAndDirection(Direction.Axis.X, way.x < 0 ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
        var z = Direction.fromAxisAndDirection(Direction.Axis.Z, way.z < 0 ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
        boolean byX = !empty(enemy, box.move(x.getStepX() * .08, 0, 0)), byZ = !empty(enemy, box.move(0, 0, z.getStepZ() * .08));
        return byX == byZ ? main : byX ? x : z;
    }

    private boolean empty(LivingEntity enemy, AABB box) { return cast.level.noBlockCollision(enemy, box); }

    /** The ones that would end in the same place end on top of each other. */
    private static List<Body> pile(List<Body> falls) {
        var out = new ArrayList<Body>();
        falls.sort(Comparator.comparingDouble(Body::far));
        for (var body : falls) {
            int under = 0;
            double thick = 0;
            var there = body.from.add(body.way.scale(body.far)).add(0, body.height(body.far), 0);
            for (var other : out) {
                if (body.wall == null || other.wall != body.wall) { continue; }
                var apart = there.subtract(other.place(999));
                double across = body.wall.getAxis() == Direction.Axis.Y ? apart.horizontalDistance() : Math.max(Math.abs(apart.y) * .6, Math.abs(body.wall.getAxis() == Direction.Axis.X ? apart.z : apart.x));
                double deep = Math.abs(apart.get(body.wall.getAxis()));
                if (across < (body.width + other.width) * .38 && deep < 1.5) { under++; thick = Math.max(thick, other.pile * .45 + .45); }
            }
            out.add(under == 0 ? body : new Body(body.entity, body.from, body.way, (float) Math.max(0, body.far - thick), body.wall, under, body.rise, body.width, body.height, body.pull));
        }
        return List.copyOf(out);
    }

    // --- What happens to them ---

    private boolean held(LivingEntity enemy) { return CARRIED.get(enemy) == this && enemy.isAlive() && !enemy.isRemoved() && enemy.level() == cast.level; }

    private boolean tick() {
        int age = age();
        if (!cast.validCaster() || enemies.stream().noneMatch(this::held)) {
            if (age < end) { end = age; send(); }
            return false;
        }
        if (age >= end) { return false; }
        for (var body : bodies) {
            if (!(cast.level.getEntity(body.entity) instanceof LivingEntity enemy) || CARRIED.get(enemy) != this || enemy.isRemoved()) { continue; }
            carry(enemy, body, age);
            int since = age - body.hit();
            if (since < 0) { runOver(body, age); }
            else if (since == 0) { hit(enemy, body); }
            if (body.wall != null && since > 0 && since % BEAT == 0) {
                hurt(enemy, WEIGHT);
                var crack = cracks.get(enemy);
                if (crack != null) { crack.draw(4 + since / (2 * BEAT)); }
                if (since % (2 * BEAT) == 0) { cast.sound(SoundEvents.DEEPSLATE_BREAK, enemy.position(), .7F, .6F); }
            }
            if (since >= 0 && body.wall == null && !body.hangs()) { let(enemy, body.way.scale(.7)); }
        }
        return true;
    }

    private void carry(LivingEntity enemy, Body body, int age) {
        enemy.resetFallDistance();
        if (enemy.isPassenger()) { enemy.stopRiding(); }
        enemy.setPos(body.place(age));
        enemy.setDeltaMovement(Vec3.ZERO);
    }

    private void hit(LivingEntity enemy, Body body) {
        if (body.wall == null) { return; }
        hurt(enemy, Math.min(HARDEST, 2 + .7F * body.far));
        var at = body.place(body.hit());
        boolean hard = body.far > 3;
        cast.sound(hard ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND, at, .9F, .8F);
        if (body.pile > 0) {
            for (var other : bodies) {
                if (other.pile < body.pile && other.wall == body.wall && other.place(999).distanceToSqr(at) < 4 && cast.level.getEntity(other.entity) instanceof LivingEntity under && held(under)) { hurt(under, CLASH); }
            }
            return;
        }
        // The slab is not in the world, so its cracks are drawn with it.
        var touched = at.add(0, body.wall.getAxis() == Direction.Axis.Y ? 0 : body.height / 2, 0).add(Vec3.atLowerCornerOf(body.wall.getNormal()).scale((body.wall == Direction.UP ? body.height : body.wall == Direction.DOWN ? 0 : body.width / 2) + .3));
        var pos = BlockPos.containing(touched);
        if (cast.level.getBlockState(pos).isAir()) { return; }
        var crack = new Cracks(pos, body.wall.getAxis(), Mth.clamp(Mth.ceil(body.width / 2), 1, 2));
        crack.draw(hard ? 5 : 3);
        cracks.put(enemy, crack);
        cast.particles(new BlockParticleOption(ParticleTypes.BLOCK, cast.level.getBlockState(pos)), touched.subtract(Vec3.atLowerCornerOf(body.wall.getNormal()).scale(.4)), 26, .4, .25);
    }

    /** Whoever is in the way of one that falls. */
    private void runOver(Body body, int age) {
        if (age <= YANK + 3) { return; }
        var at = body.place(age);
        for (var near : cast.enemies(at.add(0, body.height / 2, 0), body.width / 2 + 1.1)) {
            if (carries(near) || !runOver.add(near)) { continue; }
            if (cast.damage(near, heavy ? RUN_OVER * HEAVY : RUN_OVER)) { cast.push(near, body.way.scale(.8).add(0, .35, 0)); }
        }
    }

    /** Crushed by its own weight. */
    static DamageSource source(Cast cast) {
        return new DamageSource(cast.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), cast.caster, cast.caster);
    }

    private void hurt(LivingEntity enemy, float amount) {
        if (cast.validCaster()) { cast.piercingDamage(enemy, heavy ? amount * HEAVY : amount, source(cast)); }
    }

    private void let(LivingEntity enemy, Vec3 speed) {
        if (!CARRIED.remove(enemy, this)) { return; }
        enemy.resetFallDistance();
        enemy.setDeltaMovement(speed);
    }

    private void finish() {
        for (var body : bodies) {
            if (!(cast.level.getEntity(body.entity) instanceof LivingEntity enemy) || CARRIED.get(enemy) != this) { continue; }
            let(enemy, body.wall == null ? Vec3.ZERO : Vec3.atLowerCornerOf(body.wall.getNormal()).scale(-.08));
            if (cast.player != null && enemy.isAlive() && body.wall != null) { MagicRuntime.pin(cast.player, enemy, GET_UP); }
        }
        CARRIED.values().removeIf(other -> other == this);
        healAll();
    }

    private void healAll() {
        cracks.values().forEach(crack -> crack.draw(-1));
        cracks.clear();
    }

    public static void died(Entity entity) {
        // The body stays where it is until it vanishes. This is only for the ones that come back at once.
        if (entity instanceof ServerPlayer) { CARRIED.remove(entity); }
    }

    static void stop(ServerLevel level) {
        CARRIED.values().removeIf(plunge -> plunge.cast.level == level);
    }

    private Vec3 middle() {
        return bodies.isEmpty() ? cast.caster.position() : bodies.stream().map(Body::from).reduce(Vec3.ZERO, Vec3::add).scale(1. / bodies.size());
    }
    private int age() { return (int) (cast.level.getGameTime() - start); }
    private PlungeCue cue() { return new PlungeCue(id, cast.caster.getId(), age(), end, bodies, slabs); }
    private void send() { ArcaneVisuals.plunge(cast, middle(), cue()); }

    /** Cracks drawn over a wall, a floor or a ceiling. The blocks themselves are never touched. */
    private final class Cracks {
        private static int nextId = Integer.MIN_VALUE / 4;
        private final BlockPos center;
        private final Direction.Axis axis;
        private final int reach, id;

        Cracks(BlockPos center, Direction.Axis axis, int reach) {
            this.center = center;
            this.axis = axis;
            this.reach = reach;
            id = nextId;
            nextId += (reach * 2 + 1) * (reach * 2 + 1);
        }

        void draw(int depth) {
            int next = id;
            for (int a = -reach; a <= reach; a++) {
                for (int b = -reach; b <= reach; b++, next++) {
                    var pos = switch (axis) {
                        case X -> center.offset(0, a, b);
                        case Y -> center.offset(a, 0, b);
                        case Z -> center.offset(a, b, 0);
                    };
                    int crack = depth < 0 ? -1 : Math.min(9, depth - 2 * (Math.abs(a) + Math.abs(b)) + (int) (Mth.getSeed(pos) & 1));
                    if (depth < 0 || crack >= 0 && !cast.level.getBlockState(pos).isAir()) { cast.level.destroyBlockProgress(next, pos, crack); }
                }
            }
        }
    }
}
