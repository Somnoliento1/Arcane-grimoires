package com.arcanegrimoires.magic;

import net.minecraft.world.phys.Vec3;

/** Shared geometry and timing for the decorative summons and their gameplay anchors. */
public final class EdenFlora {
    public static final int ROOT_DURATION = 50;
    public static final int ROOT_COOLDOWN = 120;
    public static final double SPORE_RADIUS = 6.5;
    public static final double SNARE_RADIUS = 3.5;

    public enum Kind {
        TREE, BUSH;

        public int variants() { return this == TREE ? 5 : 4; }
        public double height(int variant) { return this == TREE ? (variant == 4 ? 14 : 9 + variant) : (5 + variant) * .5; }
        public double footprint(int variant) { return this == TREE ? 3.7 + variant * .33 : 1.75 + variant * .22; }
    }

    public record Site(Kind kind, Vec3 position, int variant, int birth) {}
    public record Roots(Vec3 origin, Vec3 target, int targetId, int start) {}

    /**
     * What the garden is worth so far.
     * @param radius of the whole garden @param fruits the age in which each one began to ripen
     * @param harvest null until it is gathered @param wither the age in which the tree began to dry, or -1
     */
    public record Bounty(float radius, java.util.List<Integer> fruits, EdenHarvest.Plan harvest, int wither) {}

    private EdenFlora() {}
}
