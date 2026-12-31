package com.arcanegrimoires.ritual;

import net.minecraft.world.phys.Vec3;

/** One clock for entity motion, particle cues, camera and the server's binding lock. */
public final class RitualSequence {
    public static final int REVEAL = 120, SURPRISE = 210, SECOND_REVEAL = 228, RETURN = 22;
    /** Counted from the reveal of each book. Until IGNITE a glint looks for its gem; there the gem wakes up. */
    public static final int IGNITE = 24, FLIGHT = 46, OPEN = 63, BURST = 73, DELIVERED = 90;
    /** The glint gives one whole turn to the ring, slower and slower. */
    private static final int GEMS = RitualOrder.SIZE;
    private RitualSequence() {}

    public static int duration(boolean dual) { return (dual ? SECOND_REVEAL : REVEAL) + DELIVERED + RETURN; }
    public static int discardTime(int slot, int winner) {
        if (slot == winner) return Integer.MAX_VALUE;
        return 52 + 6 * (slot < winner ? slot : slot - 1);
    }

    public static float visibility(int slot, int winner, float age) {
        return slot == winner ? 1 - ease(age, REVEAL + DELIVERED - 11, 11) : ease(discardTime(slot, winner) - age, 0, 8);
    }

    public static float ease(float age, float start, float length) {
        float t = Math.clamp((age - start) / length, 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    /** Where the glint is, in gems walked since the one that will wake up; negative while nothing searches. */
    public static float search(float elapsed) {
        if (elapsed < 0) return -1;
        float left = 1 - Math.clamp(elapsed / IGNITE, 0F, 1F);
        // Past the last gem the glint keeps going, so that its trail fades out.
        return GEMS * (1 - left * left) + Math.max(0, elapsed - IGNITE) * .4F;
    }

    public static double rotation(float age) {
        double t = Math.clamp(age / (double) REVEAL, 0, 1);
        // Two revolutions, with zero angular velocity at both ends.
        return Math.TAU * 2 * (t - Math.sin(Math.TAU * t) / Math.TAU);
    }

    public static Vec3 orbit(Vec3 front, int relativeSlot, float age) {
        double a = rotation(age) + Math.TAU * relativeSlot / RitualOrder.SIZE;
        double r = 3.8 - 1.6 * ease(age, 102, 18);
        double y = 1.46 + .23 * Math.sin(a * 2) - .65 * (1 - ease(age, 0, 16));
        if (relativeSlot == 0) y += 1.24 * ease(age, 106, 14);
        return front.scale(Math.cos(a) * r).add(-front.z * Math.sin(a) * r, y, front.x * Math.sin(a) * r);
    }

    public static Vec3 delivery(Vec3 front, boolean second, float elapsed) {
        double travel = ease(elapsed, FLIGHT, 24);
        // The caster floats one block above the seal during both portraits.
        double angle = second ? -.68 : 0;
        double side = 2.2 * Math.sin(angle) * (1 - travel) + (second ? -.4 : .4) * Math.sin(Math.PI * travel);
        double height = 2.70 - .35 * travel + .32 * Math.sin(Math.PI * travel);
        if (second) height -= 2.5 * (1 - ease(elapsed, -14, 14));
        double absorb = ease(elapsed, DELIVERED - 11, 11);
        return front.scale(2.2 * Math.cos(angle) * (1 - travel) + 1.1 * travel - .94 * absorb)
                .add(-front.z * side, height - .19 * absorb, front.x * side);
    }
}
