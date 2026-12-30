package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Falla Continental: the ground splits open ahead of the caster, whoever stands there falls in, and the two sides slam
 * shut on them. Every one of the caster's pillars it reaches bursts and tears another crack out to both sides.
 * The hole is made of leased air, so the terrain always comes back, block by block.
 */
public final class ContinentalFault {
    public static final int LENGTH = 30, BRANCH = 8, DEPTH = 4;
    /** The length after a perfect channel, which also widens every crack. */
    public static final int LONGEST = (int) (LENGTH * ChannelTrial.Result.PERFECT.radius);
    /** When the fist hits, when the first step opens, how long everything stays open, and how long the walls take to meet. */
    public static final int STRIKE = 18, LEAD = 24, HOLD = 36, JAWS = 4;
    /** Steps that close in the same tick. */
    static final int ZIP = 3;
    public static final double HALF = 1.5, BRANCH_HALF = 1.05;
    static final float OPEN_DAMAGE = 8, CRUSH_DAMAGE = 28, EDGE_DAMAGE = 10;
    static final double PILLAR_REACH = 3, EDGE = 1.7;
    /** Obstacles in a row, like the trunk of a tree, that the crack runs under before it gives up. */
    private static final int BLOCKED = 3, SHORTEST = 4, CLEARED = 5;
    private static final BlockState GAP = Blocks.AIR.defaultBlockState(), EMBER = Blocks.MAGMA_BLOCK.defaultBlockState();
    private static final Block[] LOOSE = {Blocks.GRAVEL, Blocks.CLAY, Blocks.SNOW_BLOCK, Blocks.SANDSTONE, Blocks.RED_SANDSTONE,
            Blocks.DIRT_PATH, Blocks.FARMLAND, Blocks.END_STONE, Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK};

    /** One block of advance along a crack. */
    static final class Step {
        final Vec3 at, heading;
        final double half;
        final int open, shut;
        /** The columns it owns, with the height of their floor. */
        final Map<BlockPos, Double> columns = new HashMap<>();
        final List<Dug> dug = new ArrayList<>();
        boolean opened, closed;

        Step(Vec3 at, Vec3 heading, double half, int open, int shut) {
            this.at = at;
            this.heading = heading;
            this.half = half;
            this.open = open;
            this.shut = shut;
        }

        Vec3 right() { return new Vec3(-heading.z, 0, heading.x); }

        /** How far from the middle of the crack a point is, sideways. */
        double aside(Vec3 point) { return point.subtract(at).dot(right()); }
    }

    private record Dug(BlockPos pos, BlockState spell) {}

    private final Cast cast;
    private final List<Step> steps = new ArrayList<>();
    private final int trunk;
    private final Set<Long> owned = new HashSet<>();
    private final Set<Integer> shaken = new HashSet<>(), crushed = new HashSet<>(), grazed = new HashSet<>();
    private int cracks;
    private boolean struck;
    private int now;

    private ContinentalFault(Cast cast, List<Vec3> path) {
        this.cast = cast;
        trunk = path.size();
        // A longer crack keeps opening while the first stretch waits, so it always shuts at the same moment.
        int shut = LEAD + Math.min(trunk, LENGTH) + HOLD;
        add(path, cast.forward, cast.radius(HALF), 0, 1, shut);
    }

    public static void cast(Cast c) {
        Vec3 start = c.player.position().add(c.forward.scale(2.2));
        var path = trace(c.level, start, c.forward, (int) c.radius(LENGTH), c.visualSequence);
        if (path.size() < SHORTEST) {
            c.fail("message.arcane_grimoires.stone.ground");
            return;
        }
        c.focusVisual(path.get(path.size() / 2));
        var fault = new ContinentalFault(c, path);
        fault.uproot();
        c.sound(SoundEvents.ROOTED_DIRT_STEP, start, 1.2F, .5F);
        c.schedule(LEAD + LENGTH + HOLD + LONGEST, fault::tick, fault::finish, false);
    }

    /** The line it follows over the terrain: never quite straight, and it ends at a cliff or a wall. */
    static List<Vec3> trace(BlockGetter level, Vec3 start, Vec3 heading, int length, long seed) {
        var path = new ArrayList<Vec3>();
        Vec3 right = new Vec3(-heading.z, 0, heading.x);
        double phase = Math.floorMod(seed, 97) * .7, y = start.y;
        int blocked = 0;
        for (int i = 0; i < length && blocked <= BLOCKED; i++) {
            Vec3 at = start.add(heading.scale(i)).add(right.scale(bend(i, phase) - bend(0, phase)));
            double floor = SeismicLeap.surface(level, at.x, y, at.z);
            if (Double.isNaN(floor)) { blocked++; }
            else {
                blocked = 0;
                y = floor;
            }
            path.add(new Vec3(at.x, y, at.z));
        }
        return path.subList(0, path.size() - blocked);
    }

    private static double bend(int step, double phase) { return .75 * Math.sin(step * .42 + phase) + .35 * Math.sin(step * .93 + phase * 1.7); }

    /** Narrow where it starts and where it dies. */
    static double half(int step, int length, double widest) {
        return widest * Math.min(1, .45 + .25 * Math.min(step, length - 1 - step));
    }

    private void add(List<Vec3> path, Vec3 way, double widest, int from, int pace, int shut) {
        long id = cast.visualSequence * 16 + cracks++;
        for (int i = 0; i < path.size(); i++) {
            Vec3 heading = path.get(Math.min(path.size() - 1, i + 1)).subtract(path.get(Math.max(0, i - 1))).multiply(1, 0, 1);
            heading = heading.lengthSqr() < .01 ? way : heading.normalize();
            var step = new Step(path.get(i), heading, half(i, path.size(), widest), from == 0 ? LEAD + i * pace : from + i * pace, shut + i / ZIP);
            steps.add(step);
            BlockState stone = Pillars.rock(cast.level, BlockPos.containing(step.at.x, step.at.y - .5, step.at.z));
            StoneCue.send(cast, Kind.RIFT, id, step.at, new Vec3(heading.x, step.half, heading.z), stone, step.open - now, step.shut - now);
        }
    }

    /** The grass around the caster lies down before the blow and stands up again when the ground closes. */
    private void uproot() {
        if (!cast.player.mayBuild()) { return; }
        var first = steps.getFirst();
        BlockPos feet = cast.player.blockPosition();
        for (var pos : BlockPos.betweenClosed(feet.offset(-CLEARED, -1, -CLEARED), feet.offset(CLEARED, 2, CLEARED))) {
            Vec3 off = Vec3.atBottomCenterOf(pos).subtract(cast.player.position());
            BlockState plant = cast.level.getBlockState(pos);
            if (off.horizontalDistance() > CLEARED || off.dot(cast.forward) < -1 || !plant.getFluidState().isEmpty() || !(plant.getBlock() instanceof BushBlock)
                    || plant.hasBlockEntity() || !cast.level.mayInteract(cast.player, pos)
                    || !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(cast.level, cast.player, pos.immutable(), plant, null)) { continue; }
            swap(first, pos.immutable(), GAP);
        }
    }

    private boolean tick(int age) {
        now = age;
        if (age >= STRIKE && !struck) { strike(); }
        boolean active = false;
        for (var step : List.copyOf(steps)) {
            if (!step.opened && age >= step.open) { open(step); }
            if (step.opened && !step.closed && age >= step.shut) { close(step, true); }
            active |= !step.closed;
        }
        if (age % 10 == 5) { scorch(); }
        if (age % 5 == 0) { beat(-2, age); }
        return active;
    }

    /** The caster's fist reaches the ground, and the crack runs out of it. */
    private void strike() {
        struck = true;
        Vec3 fist = cast.player.position().add(cast.forward.scale(.9));
        BlockState ground = Pillars.rock(cast.level, BlockPos.containing(fist.x, fist.y - .5, fist.z));
        StoneCue.send(cast, Kind.ECHO, cast.visualSequence, fist, new Vec3(3, 0, 0), ground, 0, 0);
        Pillars.dust(cast.level, cast.level.getBlockState(BlockPos.containing(fist.x, fist.y - .5, fist.z)), fist.add(0, .2, 0), 40, .8);
        cast.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, fist, 1.6F, .7F);
        cast.sound(SoundEvents.DEEPSLATE_BREAK, fist, 1.8F, .5F);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), fist, .8F, .5F);
    }

    /** Cast.enemies widens every reach by itself, and the crack already is as wide as this cast makes it. */
    private double reach(Step step, double beyond) { return step.half / cast.radiusScale() + beyond; }

    private void open(Step step) {
        step.opened = true;
        int index = steps.indexOf(step);
        claim(step);
        if (index < trunk) {
            for (var pillar : Pillars.near(cast.player, step.at, cast.radius(PILLAR_REACH))) { fork(step, index, pillar); }
        }
        for (var hit : cast.enemies(step.at, reach(step, 1.6))) {
            if (TectonicPrison.jailed(hit) || !shaken.add(hit.getId())) { continue; }
            cast.damage(hit, OPEN_DAMAGE);
            // The edge gives way towards the middle.
            Vec3 in = step.right().scale(-Math.clamp(step.aside(hit.position()), -1, 1) * .34);
            cast.move(hit, new Vec3(in.x, -.1, in.z));
        }
        for (var friend : inside(step, .1)) {
            if (friend instanceof LivingEntity body && !cast.enemy(body)) {
                double side = step.aside(body.position()) < 0 ? -1 : 1;
                cast.move(body, step.right().scale(side * .55).add(0, .4, 0));
            }
        }
        if (cast.player.mayBuild()) { for (var column : step.columns.keySet()) { dig(step, column); } }
        BlockState stone = cast.level.getBlockState(BlockPos.containing(step.at.x, step.at.y - DEPTH - .5, step.at.z));
        Pillars.dust(cast.level, stone.isAir() ? Blocks.DIRT.defaultBlockState() : stone, step.at.add(0, .5, 0), 16, .7);
        cast.level.sendParticles(ParticleTypes.LAVA, step.at.x, step.at.y - 1, step.at.z, 1, .5, .4, .5, 0);
        if (index % 3 == 0) {
            cast.sound(SoundEvents.DEEPSLATE_BREAK, step.at, 1.7F, .5F);
            cast.sound(SoundEvents.ROOTED_DIRT_BREAK, step.at, 1.6F, .5F);
        }
        if (index % 6 == 0) { cast.sound(SoundEvents.GENERIC_EXPLODE.value(), step.at, .8F, .55F); }
    }

    /** Takes the columns under this stretch that no other one has. */
    private void claim(Step step) {
        for (double along = -.25; along <= .75; along += .5) {
            for (double side = -step.half; side <= step.half + .01; side += step.half / 4) {
                Vec3 at = step.at.add(step.heading.scale(along)).add(step.right().scale(side));
                BlockPos column = BlockPos.containing(at.x, 0, at.z);
                if (owned.contains(column.asLong())) { continue; }
                double floor = SeismicLeap.surface(cast.level, column.getX() + .5, step.at.y, column.getZ() + .5);
                if (Double.isNaN(floor)) { continue; }
                owned.add(column.asLong());
                step.columns.put(column.atY((int) Math.ceil(floor - 1.001)), floor);
            }
        }
    }

    /** A pillar gives in, and what it held back runs out to both sides. */
    private void fork(Step from, int index, Pillars.Pillar pillar) {
        Vec3 foot = pillar.foot();
        Pillars.detonate(cast, pillar, StoneHammer.ECHO_DAMAGE, StoneHammer.ECHO_RADIUS);
        if (cracks > 14) { return; }
        for (int side = -1; side <= 1; side += 2) {
            Vec3 way = from.right().scale(side).add(from.heading.scale(.45)).normalize();
            Vec3 start = new Vec3(foot.x, from.at.y, foot.z).add(way.scale(.8));
            var path = trace(cast.level, start, way, (int) cast.radius(BRANCH), pillar.id * 7 + side);
            if (path.size() < 3) { continue; }
            add(path, way, cast.radius(BRANCH_HALF), now + 2, 1, from.shut + 1);
        }
    }

    /** Opens a column from the top. Whatever grows on it is put away first and comes back last. */
    private void dig(Step step, BlockPos top) {
        if (!loose(top)) { return; }
        var plants = new ArrayList<BlockPos>();
        for (int up = 1; up <= 3; up++) {
            BlockPos above = top.above(up);
            BlockState state = cast.level.getBlockState(above);
            if (state.isAir()) { break; }
            if (up == 3 || !state.getFluidState().isEmpty() || !(state.canBeReplaced() || state.getBlock() instanceof BushBlock || state.is(Blocks.SNOW))) { return; }
            plants.addFirst(above);
        }
        for (var plant : plants) { swap(step, plant, GAP); }
        int depth = 0;
        while (depth < DEPTH && (depth == 0 || loose(top.below(depth))) && swap(step, top.below(depth), GAP)) { depth++; }
        BlockPos floor = top.below(DEPTH);
        if (depth == DEPTH && Math.abs(step.aside(Vec3.atCenterOf(floor))) < .95 && loose(floor)) { swap(step, floor, EMBER); }
    }

    private boolean swap(Step step, BlockPos pos, BlockState spell) {
        // Quietly, so nothing around it falls, flows or pops off while the ground is away.
        if (!TerrainLeases.of(cast.level).glacier(cast.level, pos, spell, cast.level.getGameTime() + Math.max(20, step.shut - now + 40))) { return false; }
        step.dug.add(new Dug(pos.immutable(), spell));
        return true;
    }

    /** Natural ground only: it never takes a build apart, not even for a moment. */
    private boolean loose(BlockPos pos) {
        ServerLevel level = cast.level;
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.mayInteract(cast.player, pos)) { return false; }
        BlockState state = level.getBlockState(pos);
        if (!natural(state) || TerrainLeases.of(level).contains(pos, state)) { return false; }
        // A neighbouring liquid would pour in and keep the ground from coming back.
        for (Direction side : Direction.values()) { if (!level.getFluidState(pos.relative(side)).isEmpty()) { return false; } }
        return PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, cast.player, pos, state, null);
    }

    static boolean natural(BlockState state) {
        if (state.hasBlockEntity()) { return false; }
        for (var tag : List.of(BlockTags.DIRT, BlockTags.SAND, BlockTags.BASE_STONE_OVERWORLD, BlockTags.BASE_STONE_NETHER, BlockTags.TERRACOTTA,
                BlockTags.NYLIUM, ConventionalBlockTags.ORES)) { if (state.is(tag)) { return true; } }
        for (Block block : LOOSE) { if (state.is(block)) { return true; } }
        return false;
    }

    /** Everyone whose body is in the way of these columns, from the bottom of the crack to a little above its edge. */
    private List<Entity> inside(Step step, double above) {
        var found = new ArrayList<Entity>();
        var reach = new AABB(step.at, step.at).inflate(step.half + 2, 0, step.half + 2).expandTowards(0, above, 0).expandTowards(0, -DEPTH - 1.2, 0);
        for (var body : cast.level.getEntities((Entity) null, reach, e -> !e.isSpectator() && !e.isPassenger() && !e.noPhysics)) {
            var box = body.getBoundingBox();
            for (var column : step.columns.entrySet()) {
                BlockPos top = column.getKey();
                if (box.intersects(top.getX(), column.getValue() - DEPTH - .4, top.getZ(), top.getX() + 1, column.getValue() + above, top.getZ() + 1)) {
                    found.add(body);
                    break;
                }
            }
        }
        return found;
    }

    /** The coals at the bottom keep whoever fell in burning. */
    private void scorch() {
        for (var step : steps) {
            if (!step.opened || step.closed) { continue; }
            for (var body : inside(step, -1)) { if (body instanceof LivingEntity victim) { cast.ignite(victim, 2); } }
            if (steps.indexOf(step) % 3 == now / 10 % 3) {
                cast.level.sendParticles(ParticleTypes.FLAME, step.at.x, step.at.y - DEPTH + .4, step.at.z, 3, .5, .15, .5, .03);
                cast.level.sendParticles(ParticleTypes.LARGE_SMOKE, step.at.x, step.at.y - 1, step.at.z, 1, .5, .4, .5, .01);
            }
        }
    }

    /** The ground comes back from the bottom up and spits out whoever was in it. */
    private void close(Step step, boolean slam) {
        step.closed = true;
        var caught = inside(step, 1);
        var leases = TerrainLeases.of(cast.level);
        for (var dug : step.dug.reversed()) { leases.release(cast.level, dug.pos, dug.spell); }
        for (var body : caught) {
            if (body instanceof LivingEntity living && TectonicPrison.jailed(living)) { continue; }
            boolean swallowed = swallowed(step, body);
            double top = step.at.y;
            for (var column : step.columns.entrySet()) {
                BlockPos at = column.getKey();
                if (body.getBoundingBox().intersects(at.getX(), column.getValue() - DEPTH - 1, at.getZ(), at.getX() + 1, column.getValue() + 1, at.getZ() + 1)) {
                    top = Math.max(top, column.getValue());
                }
            }
            if (body.getY() < top - .05) {
                body.teleportTo(body.getX(), top + .05, body.getZ());
                body.resetFallDistance();
            }
            if (slam && swallowed && body instanceof LivingEntity victim && cast.enemy(victim) && crushed.add(victim.getId())) {
                cast.damage(victim, CRUSH_DAMAGE);
                cast.move(victim, step.right().scale(step.aside(victim.position()) < 0 ? -.2 : .2).add(0, .62, 0));
            }
        }
        if (!slam) { return; }
        for (var hit : cast.enemies(step.at, reach(step, EDGE))) {
            if (crushed.contains(hit.getId()) || hit.getY() < step.at.y - .6 || overGap(hit) || TectonicPrison.jailed(hit) || !grazed.add(hit.getId())) { continue; }
            cast.damage(hit, EDGE_DAMAGE);
            cast.push(hit, step.right().scale(step.aside(hit.position()) < 0 ? -.5 : .5).add(0, .4, 0));
        }
        int index = steps.indexOf(step);
        Pillars.dust(cast.level, cast.level.getBlockState(BlockPos.containing(step.at.x, step.at.y - .5, step.at.z)), step.at.add(0, .4, 0), 26, .6);
        if (index % 4 == 0) {
            cast.sound(SoundEvents.GENERIC_EXPLODE.value(), step.at, 1.3F, .6F);
            cast.sound(SoundEvents.ANVIL_LAND, step.at, .35F, .5F);
            cast.sound(SoundEvents.DEEPSLATE_BREAK, step.at, 2, .5F);
        }
    }

    /** Down in the crack or hanging over it, not just with a foot past its edge. */
    private static boolean swallowed(Step step, Entity body) {
        BlockPos at = body.blockPosition();
        return body.getY() < step.at.y - .6 || step.columns.keySet().stream().anyMatch(column -> column.getX() == at.getX() && column.getZ() == at.getZ());
    }

    /** Whoever is still above another stretch gets the full bite when that one closes. */
    private boolean overGap(LivingEntity body) {
        return steps.stream().anyMatch(step -> step.opened && !step.closed && swallowed(step, body) && inside(step, 1).contains(body));
    }

    /** If the caster is gone the ground closes gently. */
    private void finish() {
        boolean cut = false;
        for (var step : steps) {
            if (step.closed) { continue; }
            cut = true;
            if (step.opened || !step.dug.isEmpty()) { close(step, false); }
        }
        if (!cut) { return; }
        beat(-1, now);
    }

    /** One word for every crack at once: keep to this clock, or close. */
    private void beat(int word, int age) {
        StoneCue.send(cast, Kind.RIFT, cast.visualSequence * 16, steps.get(trunk / 2).at, Vec3.ZERO, Blocks.STONE.defaultBlockState(), word, age);
    }
}
