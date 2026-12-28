package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Pillars of local rock that some Roca Primordial techniques leave behind and others break to grow stronger.
 * The blocks are real and leased, so the terrain comes back even after a restart.
 */
public final class Monoliths {
    public static final int LIMIT = 3, LIFE = 240, HEIGHT = 3, LAYER_TICKS = 2;
    static final int SYNC = 40, RISE_TIMEOUT = 40;
    private static final List<Monolith> ACTIVE = new ArrayList<>();
    private static long nextId;

    static final class Monolith {
        final long id = nextId++;
        final Cast cast;
        final BlockPos base;
        final BlockState stone;
        final int height;
        final long start;
        int raised;

        Monolith(Cast cast, BlockPos base, BlockState stone, int height) {
            this.cast = cast;
            this.base = base;
            this.stone = stone;
            this.height = height;
            start = cast.level.getGameTime();
        }

        Vec3 foot() { return Vec3.atBottomCenterOf(base); }
        long remaining() { return start + LIFE - cast.level.getGameTime(); }
        boolean contains(BlockPos pos) {
            return pos.getX() == base.getX() && pos.getZ() == base.getZ()
                    && pos.getY() >= base.getY() && pos.getY() < base.getY() + raised;
        }
    }

    private Monoliths() {}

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

    /** Starts a monolith whose lowest block is {@code base}. Returns false, changing nothing, when it does not fit. */
    static boolean raise(Cast c, BlockPos base, BlockState stone) {
        if (!c.player.mayBuild() || !c.level.getBlockState(base.below()).isCollisionShapeFullBlock(c.level, base.below())) { return false; }
        int height = 0;
        while (height < HEIGHT && vacant(c, base.above(height))) { height++; }
        if (height < 2 || friendInside(c, new AABB(base).expandTowards(0, height - 1, 0))) { return false; }
        var own = ACTIVE.stream().filter(m -> m.cast.player == c.player).toList();
        if (own.size() >= LIMIT) { crumble(own.getFirst()); }
        var monolith = new Monolith(c, base.immutable(), stone, height);
        ACTIVE.add(monolith);
        c.sound(SoundEvents.DEEPSLATE_BREAK, monolith.foot(), 1.3F, .55F);
        sync(monolith);
        MagicRuntime.scheduleWorld(c.level, RISE_TIMEOUT, age -> grow(monolith, age));
        return true;
    }

    private static boolean grow(Monolith m, int age) {
        if (!ACTIVE.contains(m) || m.raised >= m.height) { return false; }
        if (age < m.raised * LAYER_TICKS) { return true; }
        BlockPos pos = m.base.above(m.raised);
        var inside = m.cast.level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), e -> !e.isSpectator());
        if (!inside.isEmpty()) {
            for (var body : inside) {
                if (!m.cast.enemy(body)) { continue; }
                Vec3 away = body.position().subtract(m.foot()).multiply(1, 0, 1);
                if (away.lengthSqr() < .001) { away = m.cast.forward; }
                m.cast.move(body, away.normalize().scale(.34).add(0, .2, 0));
            }
            return true;
        }
        if (!vacant(m.cast, pos)) { return false; }
        TerrainLeases.of(m.cast.level).replace(m.cast.level, pos, m.stone, (int) Math.max(1, m.remaining()), false);
        if (!m.cast.level.getBlockState(pos).equals(m.stone)) { return false; }
        m.raised++;
        dust(m.cast.level, m.stone, Vec3.atCenterOf(pos), 12, .42);
        m.cast.sound(SoundEvents.STONE_PLACE, Vec3.atCenterOf(pos), 1, .6F + .1F * m.raised);
        return m.raised < m.height;
    }

    private static void sync(Monolith m) {
        StoneCue.send(m.cast, Kind.MONOLITH, m.id, m.foot(), Vec3.ZERO, m.stone, m.height, (int) m.remaining());
    }

    static void tick(ServerLevel level) {
        for (var m : List.copyOf(ACTIVE)) {
            if (m.cast.level != level) { continue; }
            long age = LIFE - m.remaining();
            boolean broken = age > RISE_TIMEOUT && m.raised == 0
                    || m.raised > 0 && !level.getBlockState(m.base).equals(m.stone) && level.hasChunkAt(m.base);
            if (age >= LIFE || broken || !m.cast.validCaster()) { crumble(m); }
            else if (age > 0 && age % SYNC == 0) { sync(m); }
        }
    }

    /** Takes the pillar away. Whoever breaks it on purpose decides what the blast does. */
    private static boolean remove(Monolith m, boolean detonated) {
        if (!ACTIVE.remove(m)) { return false; }
        var leases = TerrainLeases.of(m.cast.level);
        for (int i = 0; i < m.raised; i++) { leases.release(m.cast.level, m.base.above(i), m.stone); }
        StoneCue.send(m.cast, Kind.SHATTER, m.id, m.foot(), Vec3.ZERO, m.stone, Math.max(1, m.raised), detonated ? 1 : 0);
        return true;
    }

    static void crumble(Monolith m) {
        if (!remove(m, false)) { return; }
        dust(m.cast.level, m.stone, m.foot().add(0, 1, 0), 30, .5);
        m.cast.sound(SoundEvents.DEEPSLATE_BREAK, m.foot(), .8F, .8F);
    }

    /** Breaks a monolith and hurts the enemies around it. */
    static void detonate(Cast c, Monolith m, float damage, double radius) {
        if (!remove(m, true)) { return; }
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

    /** The caster's own monolith at a point struck while travelling in a direction, or null. */
    static Monolith struck(ServerPlayer player, Vec3 point, Vec3 direction) {
        BlockPos pos = BlockPos.containing(point.add(direction.normalize().scale(.08)));
        return ACTIVE.stream().filter(m -> m.cast.player == player && m.cast.level == player.level() && m.contains(pos))
                .findFirst().orElse(null);
    }

    /** The caster's standing monoliths within reach of a point, nearest first. */
    static List<Monolith> near(ServerPlayer player, Vec3 center, double radius) {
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
