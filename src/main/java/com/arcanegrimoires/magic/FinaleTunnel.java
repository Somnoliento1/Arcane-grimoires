package com.arcanegrimoires.magic;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

/** Tunnel opened by the finale of the twin swords, one slice per tick and asking permission for every block. */
public final class FinaleTunnel {
    public static final double RADIUS = 2.5, SAFE_DISTANCE = 2.5;
    public static final int MAX_PER_TICK = 48, DEFAULT_MAX = 700;
    private static final double OVERLAP = .15;
    static final float MAX_HARDNESS = 50;
    private static final int BREAK_EFFECTS = 4;
    private static final int FLAGS = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;
    private static GameRules.Key<GameRules.BooleanValue> breaksBlocks;
    private static GameRules.Key<GameRules.IntegerValue> maxBlocks;

    private final ServerPlayer player;
    private final ServerLevel level;
    private final Set<BlockPos> visited = new HashSet<>();
    private int left;

    FinaleTunnel(ServerPlayer player) {
        this.player = player;
        level = player.serverLevel();
        boolean allowed = level.getGameRules().getBoolean(breaksBlocks) && player.mayBuild();
        left = allowed ? level.getGameRules().getInt(maxBlocks) : 0;
    }

    public static void registerRules() {
        breaksBlocks = GameRuleRegistry.register("steelFinaleBreaksBlocks", GameRules.Category.PLAYER, GameRuleFactory.createBooleanRule(true));
        maxBlocks = GameRuleRegistry.register("steelFinaleMaxBlocks", GameRules.Category.PLAYER, GameRuleFactory.createIntRule(DEFAULT_MAX, 0));
    }

    /** The finale never loads chunks: it ends where the loaded world does. */
    static boolean loaded(ServerLevel level, Vec3 point) {
        double margin = RADIUS + 1;
        return level.hasChunksAt(BlockPos.containing(point.subtract(margin, margin, margin)), BlockPos.containing(point.add(margin, margin, margin)));
    }

    void carve(Vec3 from, Vec3 to) {
        if (left <= 0) { return; }
        var slice = new ArrayList<BlockPos>();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(new AABB(from, to).inflate(RADIUS).getMinPosition()),
                BlockPos.containing(new AABB(from, to).inflate(RADIUS).getMaxPosition()))) {
            if (inside(from, to, Vec3.atCenterOf(pos)) && !visited.contains(pos)) { slice.add(pos.immutable()); }
        }
        // If the limit is reached, the core of the tunnel goes first.
        slice.sort(Comparator.comparingDouble(pos -> distanceSqr(from, to, Vec3.atCenterOf(pos))));
        int broken = 0;
        for (BlockPos pos : slice) {
            if (broken >= MAX_PER_TICK || left <= 0) { return; }
            visited.add(pos);
            BlockState state = level.getBlockState(pos);
            if (!breakable(pos, state)) { continue; }
            if (!level.setBlock(pos, state.getFluidState().createLegacyBlock(), FLAGS)) { continue; }
            if (broken++ < BREAK_EFFECTS) { level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state)); }
            left--;
        }
    }

    /** Flat slice of the tunnel; it overlaps the next one a little so a turn leaves no gaps. */
    static boolean inside(Vec3 from, Vec3 to, Vec3 point) {
        double along = along(from, to, point);
        return along >= -OVERLAP && along <= 1 + OVERLAP && distanceSqr(from, to, point) <= RADIUS * RADIUS;
    }

    private static double along(Vec3 from, Vec3 to, Vec3 point) {
        Vec3 path = to.subtract(from);
        return point.subtract(from).dot(path) / path.lengthSqr();
    }

    private static double distanceSqr(Vec3 from, Vec3 to, Vec3 point) {
        return from.add(to.subtract(from).scale(along(from, to, point))).distanceToSqr(point);
    }

    /** Portals and bedrock have negative hardness. */
    static boolean yields(float hardness) { return hardness >= 0 && hardness < MAX_HARDNESS; }

    private boolean breakable(BlockPos pos, BlockState state) {
        return !state.isAir() && !state.liquid() && !state.hasBlockEntity() && yields(state.getDestroySpeed(level, pos))
                && player.getBoundingBox().distanceToSqr(Vec3.atCenterOf(pos)) > SAFE_DISTANCE * SAFE_DISTANCE
                && level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)
                && !TerrainLeases.of(level).contains(pos, state)
                && level.mayInteract(player, pos)
                && PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, null);
    }
}
