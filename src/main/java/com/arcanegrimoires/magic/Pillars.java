package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Columns of the ground itself that some Roca Primordial techniques push up and others break to grow stronger.
 * Each one repeats, block by block, what lies under it: grass over dirt, sand, planks or bare stone.
 * Players see a crested model dressed in those blocks; what stands there is a leased, unseen barrier, so nothing can be
 * mined, blown up or duplicated and the terrain comes back even after a restart.
 */
public final class Pillars {
    public static final int LIMIT = 3, LIFE = 240, HEIGHT = 3, RISE = 6;
    static final int SYNC = 40, RISE_TIMEOUT = 40;
    private static final List<Pillar> ACTIVE = new ArrayList<>();
    private static final List<TagKey<Block>> COPIED = List.of(BlockTags.DIRT, BlockTags.SAND, BlockTags.BASE_STONE_OVERWORLD,
            BlockTags.BASE_STONE_NETHER, BlockTags.TERRACOTTA, BlockTags.STONE_BRICKS, BlockTags.PLANKS, BlockTags.LOGS,
            BlockTags.NYLIUM, BlockTags.WOOL, ConventionalBlockTags.CONCRETES);
    private static final Block[] COMMON = {Blocks.GRAVEL, Blocks.CLAY, Blocks.SNOW_BLOCK, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE,
            Blocks.CUT_SANDSTONE, Blocks.RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE, Blocks.COBBLESTONE,
            Blocks.MOSSY_COBBLESTONE, Blocks.COBBLED_DEEPSLATE, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES,
            Blocks.SMOOTH_STONE, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_DIORITE, Blocks.POLISHED_GRANITE, Blocks.BRICKS,
            Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.PACKED_ICE, Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.TUFF_BRICKS,
            Blocks.END_STONE_BRICKS, Blocks.NETHER_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS};
    private static final BlockState BODY = Blocks.BARRIER.defaultBlockState();
    private static long nextId;

    static final class Pillar {
        final long id = nextId++;
        final Cast cast;
        final BlockPos base;
        /** From the bottom up. */
        final List<BlockState> layers;
        final BlockState stone;
        final int height;
        final long start;
        int raised;

        Pillar(Cast cast, BlockPos base, int height) {
            this.cast = cast;
            this.base = base;
            this.height = height;
            layers = column(cast.level, base.below(), height);
            stone = layers.getFirst();
            start = cast.level.getGameTime();
        }

        boolean whole() {
            for (int i = 0; i < raised; i++) { if (!cast.level.getBlockState(base.above(i)).equals(BODY)) { return false; } }
            return true;
        }

        Vec3 foot() { return Vec3.atBottomCenterOf(base); }
        long remaining() { return start + LIFE - cast.level.getGameTime(); }
        boolean contains(BlockPos pos) {
            return pos.getX() == base.getX() && pos.getZ() == base.getZ()
                    && pos.getY() >= base.getY() && pos.getY() < base.getY() + raised;
        }
    }

    private Pillars() {}

    /** The rock a piece torn from this ground is made of: the ground itself, or the natural stone below it. */
    static BlockState rock(BlockGetter level, BlockPos ground) {
        for (int depth = 0; depth < 6; depth++) {
            BlockState rock = rockOf(level.getBlockState(ground.below(depth)));
            if (rock != null) { return rock; }
        }
        return (ground.getY() < 0 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState();
    }

    static BlockState rockOf(BlockState ground) {
        if (ground.is(Blocks.RED_SAND) || ground.is(Blocks.RED_SANDSTONE)) { return Blocks.RED_SANDSTONE.defaultBlockState(); }
        if (ground.is(Blocks.SAND) || ground.is(Blocks.SANDSTONE)) { return Blocks.SANDSTONE.defaultBlockState(); }
        for (Block block : new Block[]{Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.TUFF, Blocks.DEEPSLATE,
                Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK, Blocks.NETHERRACK, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.END_STONE}) {
            if (ground.is(block)) { return block.defaultBlockState(); }
        }
        return ground.is(BlockTags.TERRACOTTA) ? Blocks.TERRACOTTA.defaultBlockState() : null;
    }

    /** The blocks of a column pushed up from this ground, from the bottom up, as if the terrain had slid out of itself. */
    public static List<BlockState> column(BlockGetter level, BlockPos ground, int height) {
        var layers = new ArrayList<BlockState>();
        BlockState above = null;
        for (int depth = 0; depth < height; depth++) {
            BlockState copy = copyOf(level.getBlockState(ground.below(depth)), depth > 0);
            // Something that cannot be copied, like an ore or a chest, repeats its surroundings instead.
            if (copy == null) { copy = above != null ? copyOf(above, true) : rock(level, ground); }
            layers.addFirst(copy);
            above = copy;
        }
        return layers;
    }

    /** Common terrain and building blocks only: nothing worth duplicating, and nothing with contents. */
    static BlockState copyOf(BlockState state, boolean buried) {
        if (state.getBlock() instanceof SpreadingSnowyDirtBlock || state.is(Blocks.PODZOL) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND)) {
            boolean soil = buried || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND);
            return (soil ? Blocks.DIRT : state.getBlock()).defaultBlockState();
        }
        for (var tag : COPIED) { if (state.is(tag)) { return solid(state); } }
        for (Block block : COMMON) { if (state.is(block)) { return state; } }
        return rockOf(state);
    }

    private static BlockState solid(BlockState state) {
        return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !state.hasBlockEntity() ? state : null;
    }

    /** Loose blocks would fall if a blast took the ones below, so walls use the stone they compact into. */
    static BlockState firm(BlockState state) {
        return state.getBlock() instanceof FallingBlock ? java.util.Objects.requireNonNullElse(rockOf(state), Blocks.STONE.defaultBlockState()) : state;
    }

    static boolean vacant(Cast c, BlockPos pos) {
        var level = c.level;
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.mayInteract(c.player, pos)) { return false; }
        BlockState state = level.getBlockState(pos);
        return state.getFluidState().isEmpty() && (state.isAir() || state.canBeReplaced())
                && !TerrainLeases.of(level).contains(pos, state);
    }

    /** Someone who must never be shoved or walled in: the caster, their summons and their allies. */
    private static boolean friendInside(Cast c, AABB box) {
        return !c.level.getEntitiesOfClass(LivingEntity.class, box, e -> !e.isSpectator() && (!c.enemy(e) || c.allied(e))).isEmpty();
    }

    /** Starts a pillar whose lowest block is {@code base}. Returns false, changing nothing, when it does not fit. */
    static boolean raise(Cast c, BlockPos base) {
        if (!c.player.mayBuild() || !c.level.getBlockState(base.below()).isCollisionShapeFullBlock(c.level, base.below())) { return false; }
        int height = 0;
        while (height < HEIGHT && vacant(c, base.above(height))) { height++; }
        if (height < 2 || friendInside(c, new AABB(base).expandTowards(0, height - 1, 0))) { return false; }
        var own = ACTIVE.stream().filter(m -> m.cast.player == c.player).toList();
        if (own.size() >= LIMIT) { crumble(own.getFirst()); }
        var pillar = new Pillar(c, base.immutable(), height);
        ACTIVE.add(pillar);
        c.sound(SoundEvents.DEEPSLATE_BREAK, pillar.foot(), 1.3F, .55F);
        sync(pillar);
        MagicRuntime.scheduleWorld(c.level, RISE_TIMEOUT, age -> grow(pillar, age));
        return true;
    }

    /** The client slides the column out of the ground first; its solid body follows. */
    private static boolean grow(Pillar m, int age) {
        if (age < RISE) {
            if (age % 2 == 0) { dust(m.cast.level, m.stone, m.foot(), 10, .5); }
            for (int layer = 0; ACTIVE.contains(m) && layer < m.height; layer++) { shove(m, m.base.above(layer)); }
            return true;
        }
        while (ACTIVE.contains(m) && m.raised < m.height) {
            BlockPos pos = m.base.above(m.raised);
            if (shove(m, pos)) { return true; }
            BlockState layer = m.layers.get(m.raised);
            if (!vacant(m.cast, pos)) { return false; }
            TerrainLeases.of(m.cast.level).replace(m.cast.level, pos, BODY, (int) Math.max(1, m.remaining()), false);
            if (!m.cast.level.getBlockState(pos).equals(BODY)) { return false; }
            m.raised++;
            m.cast.sound(layer.getSoundType().getPlaceSound(), Vec3.atCenterOf(pos), 1, .6F + .1F * m.raised);
        }
        return false;
    }

    /** Pushes enemies out of the way. Returns whether anyone is still standing there. */
    private static boolean shove(Pillar m, BlockPos pos) {
        var inside = m.cast.level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), e -> !e.isSpectator());
        for (var body : inside) {
            if (!m.cast.enemy(body)) { continue; }
            Vec3 away = body.position().subtract(m.foot()).multiply(1, 0, 1);
            if (away.lengthSqr() < .001) { away = m.cast.forward; }
            m.cast.move(body, away.normalize().scale(.34).add(0, .2, 0));
        }
        return !inside.isEmpty();
    }

    private static void sync(Pillar m) {
        StoneCue.send(m.cast, Kind.PILLAR, m.id, m.foot(), Vec3.ZERO, m.stone, m.height, (int) m.remaining());
    }

    static void tick(ServerLevel level) {
        for (var m : List.copyOf(ACTIVE)) {
            if (m.cast.level != level) { continue; }
            long age = LIFE - m.remaining();
            boolean broken = age > RISE_TIMEOUT && m.raised == 0
                    || level.hasChunkAt(m.base) && !m.whole();
            if (age >= LIFE || broken || !m.cast.validCaster()) { crumble(m); }
            else if (age > 0 && age % SYNC == 0) { sync(m); }
        }
    }

    private static final int WORN = 0, BROKEN = 1, UPROOTED = 2;

    /** Takes the pillar away. Whoever breaks it on purpose decides what the blast does. */
    private static boolean remove(Pillar m, int how) {
        if (!ACTIVE.remove(m)) { return false; }
        var leases = TerrainLeases.of(m.cast.level);
        for (int i = 0; i < m.raised; i++) { leases.release(m.cast.level, m.base.above(i), BODY); }
        StoneCue.send(m.cast, Kind.SHATTER, m.id, m.foot(), Vec3.ZERO, m.stone, Math.max(1, m.raised), how);
        return true;
    }

    static void crumble(Pillar m) {
        if (!remove(m, WORN)) { return; }
        dust(m.cast.level, m.stone, m.foot().add(0, 1, 0), 30, .5);
        m.cast.sound(SoundEvents.DEEPSLATE_BREAK, m.foot(), .8F, .8F);
    }

    static boolean standing(Pillar m) { return ACTIVE.contains(m); }

    /** Pulls a pillar out whole. What becomes of it is up to whoever holds it. */
    static void uproot(Pillar m) { remove(m, UPROOTED); }

    /** Breaks a pillar and hurts the enemies around it. */
    static void detonate(Cast c, Pillar m, float damage, double radius) {
        if (!remove(m, BROKEN)) { return; }
        Vec3 heart = m.foot().add(0, m.height * .5, 0);
        dust(c.level, m.stone, heart, 90, .8);
        c.sound(SoundEvents.GENERIC_EXPLODE.value(), heart, 1, .85F);
        c.sound(SoundEvents.DEEPSLATE_BREAK, heart, 1.6F, .5F);
        for (var hit : c.enemies(m.foot(), radius)) {
            c.damage(hit, damage);
            c.push(hit, outward(m.foot(), hit, c.forward).scale(.55).add(0, .32, 0));
        }
    }

    static Vec3 outward(Vec3 center, LivingEntity hit, Vec3 fallback) {
        Vec3 away = hit.position().subtract(center).multiply(1, 0, 1);
        return away.lengthSqr() < .001 ? fallback : away.normalize();
    }

    /** The caster's own pillar at a point struck while travelling in a direction, or null. */
    static Pillar struck(ServerPlayer player, Vec3 point, Vec3 direction) {
        BlockPos pos = BlockPos.containing(point.add(direction.normalize().scale(.08)));
        return ACTIVE.stream().filter(m -> m.cast.player == player && m.cast.level == player.level() && m.contains(pos))
                .findFirst().orElse(null);
    }

    /** The caster's standing pillars within reach of a point, nearest first. */
    static List<Pillar> near(ServerPlayer player, Vec3 center, double radius) {
        return ACTIVE.stream().filter(m -> m.cast.player == player && m.cast.level == player.level() && m.raised > 0
                        && m.foot().distanceToSqr(center) <= radius * radius)
                .sorted(java.util.Comparator.comparingDouble(m -> m.foot().distanceToSqr(center))).toList();
    }

    static void dust(ServerLevel level, BlockState stone, Vec3 at, int count, double spread) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, stone), at.x, at.y, at.z, count, spread, spread, spread, .12);
    }

    static void clear(ServerPlayer player) {
        for (var m : List.copyOf(ACTIVE)) { if (m.cast.player == player) { crumble(m); } }
    }

    static void stop(MinecraftServer server) { ACTIVE.removeIf(m -> m.cast.level.getServer() == server); }
}
