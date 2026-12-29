package com.arcanegrimoires.client.vfx;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;

import java.util.HashMap;
import java.util.Map;

/**
 * Blocks that a technique has torn out: they are still in the world, where nothing changes, but the terrain is drawn as if they were
 * air, so that what is seen there is a real pit. The threads that build the terrain ask for this at any moment.
 */
public final class Hollow {
    /** Levels of light that each block of depth takes away. */
    private static final int SHADE = 3;
    private static final Map<Class<?>, LongSet> PITS = new HashMap<>();
    /** Never changed once it is here, only replaced. */
    private static volatile LongSet torn = LongSets.EMPTY_SET;
    private static volatile boolean seen;

    private Hollow() {}

    /** From the builders of terrain, which are the only ones that see the pit. */
    public static boolean missing(int x, int y, int z) {
        if (!at(x, y, z)) { return false; }
        return seen = true;
    }

    private static boolean at(int x, int y, int z) {
        var now = torn;
        return !now.isEmpty() && now.contains(BlockPos.asLong(x, y, z));
    }

    /** Whether whoever draws the terrain here knows about this. */
    static boolean seen() { return seen; }

    /** The world has no light inside its blocks, so it comes from the mouth of the pit. @return -1 if there is no pit here */
    public static int light(BlockAndTintGetter level, LightLayer layer, BlockPos pos) {
        int depth = depth(pos);
        return depth == 0 ? -1 : Math.max(0, level.getBrightness(layer, pos.above(depth)) - depth * SHADE);
    }

    private static int depth(BlockPos pos) {
        int depth = 0;
        while (depth < 16 && at(pos.getX(), pos.getY() + depth, pos.getZ())) { depth++; }
        return depth;
    }

    /** @param owner the technique that did it @param level where they are, or null if there is nothing left to draw */
    static void tear(Class<?> owner, ClientLevel level, LongSet mine) {
        if (mine.isEmpty()) { PITS.remove(owner); } else { PITS.put(owner, mine); }
        var blocks = new LongOpenHashSet();
        PITS.values().forEach(blocks::addAll);
        var before = torn;
        if (before.equals(blocks)) { return; }
        torn = blocks.isEmpty() ? LongSets.EMPTY_SET : blocks;
        var minecraft = Minecraft.getInstance();
        if (level == null || minecraft.level != level) { return; }
        before.forEach(block -> { if (!blocks.contains(block)) { redraw(minecraft.levelRenderer, block); } });
        blocks.forEach(block -> { if (!before.contains(block)) { redraw(minecraft.levelRenderer, block); } });
    }

    private static void redraw(LevelRenderer renderer, long block) {
        int x = BlockPos.getX(block), y = BlockPos.getY(block), z = BlockPos.getZ(block);
        renderer.setBlocksDirty(x, y, z, x, y, z);
    }
}
