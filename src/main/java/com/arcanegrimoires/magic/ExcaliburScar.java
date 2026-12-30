package com.arcanegrimoires.magic;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the beam of Excalibur does to the world: a shallow furrow along the ground that it goes over, and a hole in every wall in its way.
 * As in Falla Continental it is made of leased air, so the terrain always comes back, block by block.
 */
public final class ExcaliburScar {
    /** How far from the middle of the beam it breaks: to the sides and up, down into the ground, and past a wall that stops it. */
    static final double HALF = 2.5, DOWN = 3.35, BEYOND = 3.2;
    /** Blocks of wall, one after another, that the light of a player goes through. */
    static final double PIERCES = 6;
    /** How far into the ground the middle of that light goes before it ends. */
    private static final double PLOUGHS = .9;
    /** Ticks that everything stays open, and that whoever stands in the way of a wall can hold it back. */
    public static final int OPEN = 100;
    private static final int PATIENCE = 500, NEAR = 2, EFFECTS = 5;
    private static final float HARDEST = 50;
    private static final BlockState GAP = Blocks.AIR.defaultBlockState();

    private static final class Cut {
        final BlockPos pos;
        final BlockState before;
        final boolean floor;
        final int opens;
        int closes;
        boolean open;

        Cut(BlockPos pos, BlockState before, boolean floor, int opens) {
            this.pos = pos;
            this.before = before;
            this.floor = floor;
            this.opens = opens;
        }
    }

    private final ServerLevel level;
    private final LivingEntity caster;
    private final Vec3 from, end;
    private final boolean pierces;
    private final Map<BlockPos, Cut> cuts = new HashMap<>();
    private long until;

    /** @param pierces whether it goes on behind the walls that it breaks, or they hold until the light goes out @param holds ticks until then */
    public ExcaliburScar(ServerLevel level, LivingEntity caster, Vec3 from, Vec3 aim, double range, boolean pierces, int late, int holds) {
        this.level = level;
        this.caster = caster;
        this.from = from;
        this.pierces = pierces;
        boolean allowed = caster instanceof ServerPlayer player ? player.mayBuild() : level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        Vec3 far = from.add(aim.scale(range));
        var hit = level.clip(new ClipContext(from, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        double s = from.distanceTo(hit.getLocation()), solid = 0;
        boolean wall = hit.getType() != HitResult.Type.MISS;
        // It goes through walls, and it ploughs the ground as long as it is not under it.
        double floor = Double.NaN;
        while (pierces && allowed && wall) {
            if (hit.getDirection() == Direction.UP) floor = hit.getLocation().y;
            boolean held = false;
            for (s += .05; s < range && solid < PIERCES; s += .1) {
                Vec3 at = from.add(aim.scale(s));
                BlockPos pos = BlockPos.containing(at);
                BlockState state = level.getBlockState(pos);
                if (state.getCollisionShape(level, pos).isEmpty()) break;
                boolean ground = pos.getY() < floor - .01;
                held = !breaks(pos, state) || ground && at.y < floor - PLOUGHS;
                if (held) break;
                if (!ground) solid += .1;
            }
            s = Math.min(s, range);
            if (held || s >= range || solid >= PIERCES) break;
            hit = level.clip(new ClipContext(from.add(aim.scale(s)), far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            s = Math.max(s, from.distanceTo(hit.getLocation()));
            wall = hit.getType() != HitResult.Type.MISS;
        }
        end = from.add(aim.scale(s));
        if (allowed && s > NEAR) plan(aim, s, wall, late, holds);
    }

    private void plan(Vec3 aim, double length, boolean wall, int late, int holds) {
        var box = new AABB(from, end).inflate(DOWN + 1);
        var lowest = new HashMap<Long, Integer>();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.getMinPosition()), BlockPos.containing(box.getMaxPosition()))) {
            Vec3 at = Vec3.atCenterOf(pos).subtract(from);
            if (!inside(at, aim, length, wall ? pierces ? 1.4 : BEYOND : 0, roughness(pos))) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !breaks(pos, state)) continue;
            double along = at.dot(aim);
            boolean holding = !pierces && wall && along > length - .6;
            int opens = holding ? late + holds : late + Mth.ceil(arrives(Mth.clamp(along / length, 0, 1)));
            // The ground is what is under the feet of whoever lets it go.
            cuts.put(pos.immutable(), new Cut(pos.immutable(), state, at.y + .5 < caster.getY() - from.y + .3, opens));
        }
        cuts.values().forEach(cut -> lowest.merge(column(cut.pos), cut.pos.getY(), Math::min));
        cuts.values().forEach(cut -> cut.closes = cut.opens + OPEN + 3 * (cut.pos.getY() - lowest.get(column(cut.pos))));
    }

    private static long column(BlockPos pos) { return BlockPos.asLong(pos.getX(), 0, pos.getZ()); }

    /** Whole columns are more or less stubborn, so that the edge is torn and nothing is left hanging. */
    private static double roughness(BlockPos pos) {
        long hash = (pos.getX() * 73428767L ^ pos.getZ() * 912931L) * 0x9E3779B97F4A7C15L;
        return (hash >>> 40 & 0xFFFF) / 65535.0;
    }

    /** @param at from where the beam starts @param beyond how far past its end it still breaks @param rough from 0 to 1, how much is left standing at the edge */
    static boolean inside(Vec3 at, Vec3 aim, double length, double beyond, double rough) {
        double along = at.dot(aim);
        if (along < NEAR || along > length + beyond) return false;
        Vec3 away = at.subtract(aim.scale(along)), side = Math.hypot(aim.x, aim.z) < .01 ? new Vec3(1, 0, 0) : new Vec3(-aim.z, 0, aim.x).normalize();
        double across = away.dot(side) / HALF, rise = away.dot(side.cross(aim)), high = rise / (rise < 0 ? DOWN : HALF), past = along > length ? (along - length) / beyond : 0;
        double size = Math.min(1, .3 + along / 7) * (1 - .2 * rough);
        return across * across + high * high + past * past <= size * size;
    }

    /** From 0 to 1 how much of its way the beam has done, some ticks after it leaves. */
    public static double reach(double age) {
        double left = 1 - Mth.clamp((age + .7) / 3.2, 0, 1);
        return 1 - left * left * left;
    }

    /** When it gets to a part of its way, from 0 to 1. */
    static double arrives(double share) { return Math.max(0, 3.2 * (1 - Math.cbrt(1 - share)) - .7); }

    private boolean breaks(BlockPos pos, BlockState state) {
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0 || hardness >= HARDEST || state.hasBlockEntity() || TerrainLeases.of(level).contains(pos, state)) return false;
        // A neighbouring liquid would pour in and keep the ground from coming back.
        if (!state.getFluidState().isEmpty()) return false;
        for (Direction side : Direction.values()) if (!level.getFluidState(pos.relative(side)).isEmpty()) return false;
        return !(caster instanceof ServerPlayer player) || level.mayInteract(player, pos)
                && PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos.immutable(), state, null);
    }

    public Vec3 end() { return end; }

    /** Whether nothing that holds the light is between the caster and somebody: the walls that it breaks only do if it does not go through them. */
    public boolean sees(LivingEntity target) {
        var view = new BlockGetter() {
            @Override public BlockEntity getBlockEntity(BlockPos pos) { return level.getBlockEntity(pos); }
            @Override public BlockState getBlockState(BlockPos pos) {
                var cut = cuts.get(pos);
                return cut == null ? level.getBlockState(pos) : pierces ? GAP : cut.before;
            }
            @Override public FluidState getFluidState(BlockPos pos) { return level.getFluidState(pos); }
            @Override public int getHeight() { return level.getHeight(); }
            @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
        };
        return view.clip(new ClipContext(caster.getEyePosition(), target.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster)).getType() == HitResult.Type.MISS;
    }

    public void open() {
        if (cuts.isEmpty()) return;
        until = level.getGameTime() + OPEN + PATIENCE + 100;
        MagicRuntime.scheduleWorld(level, OPEN + PATIENCE, this::tick, this::finish);
    }

    private boolean tick(int age) {
        var leases = TerrainLeases.of(level);
        var opening = new ArrayList<Cut>();
        var closing = new ArrayList<Cut>();
        cuts.values().removeIf(cut -> cut.closes < age && !cut.open && cut.opens < age);
        for (var cut : cuts.values()) {
            // What was there may have changed since the beam left.
            if (cut.opens == age && level.getBlockState(cut.pos).equals(cut.before) && leases.glacier(level, cut.pos, GAP, until)) {
                cut.open = true;
                opening.add(cut);
            } else if (cut.open && age >= cut.closes) closing.add(cut);
        }
        if (!opening.isEmpty()) tear(opening);
        if (!closing.isEmpty()) heal(closing);
        return cuts.values().stream().anyMatch(cut -> cut.open || cut.opens >= age);
    }

    private void tear(List<Cut> torn) {
        for (int i = 0; i < Math.min(EFFECTS, torn.size()); i++) {
            var cut = torn.get(i * torn.size() / Math.min(EFFECTS, torn.size()));
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, cut.pos, Block.getId(cut.before));
        }
        long walls = torn.stream().filter(cut -> !cut.floor).count();
        Vec3 at = Vec3.atCenterOf(torn.getFirst().pos);
        sound(SoundEvents.DEEPSLATE_BREAK, at, 1.8F, .5F);
        if (walls > 5) {
            sound(SoundEvents.GENERIC_EXPLODE.value(), at, 2, .75F);
            sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, at, 1.4F, .6F);
        }
    }

    /** From the bottom up. The ground lifts whoever is in the furrow, and a wall waits until they are gone. */
    private void heal(List<Cut> closing) {
        closing.sort(Comparator.comparingInt(cut -> cut.pos.getY()));
        int shown = 0;
        for (var cut : closing) {
            boolean busy = false;
            for (var body : level.getEntitiesOfClass(LivingEntity.class, new AABB(cut.pos), body -> !body.isSpectator() && !body.noPhysics && body.isAlive())) {
                double up = cut.pos.getY() + 1.02 - body.getY();
                if (cut.floor && level.noCollision(body, body.getBoundingBox().move(0, up, 0))) {
                    body.teleportTo(body.getX(), body.getY() + up, body.getZ());
                    body.resetFallDistance();
                } else busy = true;
            }
            if (busy) {
                cut.closes += 5;
                continue;
            }
            close(cut);
            if (shown++ < EFFECTS) Pillars.dust(level, cut.before, Vec3.atCenterOf(cut.pos), 4, .35);
        }
        if (shown > 0) sound(closing.getFirst().before.getSoundType().getPlaceSound(), Vec3.atCenterOf(closing.getFirst().pos), 1, .7F);
    }

    private void close(Cut cut) {
        cut.open = false;
        TerrainLeases.of(level).thawGlacier(level, cut.pos, until);
    }

    private void finish() { cuts.values().stream().filter(cut -> cut.open).toList().forEach(this::close); }

    private void sound(SoundEvent sound, Vec3 at, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
    }
}
