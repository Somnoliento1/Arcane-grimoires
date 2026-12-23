package com.arcanegrimoires.mob;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Where the right palm is on each tick of the horned yeti's throw clip, in blocks: right, up, forward. */
final class HornedYetiGrip {
    /** Sampled from animation.horned_yeti.throw at the renderer's scale. Sample it again if that clip changes. */
    private static final double[][] PALM = {
            {0.21, 1.97, 3.53}, {0.24, 2.09, 3.54}, {0.30, 2.40, 3.55}, {0.42, 2.84, 3.51}, {0.59, 3.36, 3.37},
            {0.78, 3.87, 3.14}, {0.99, 4.30, 2.83}, {1.16, 4.62, 2.52}, {1.29, 4.81, 2.28}, {1.33, 4.93, 2.13},
            {1.42, 4.82, 2.22}, {1.32, 4.68, 2.36}, {1.20, 4.94, 2.14}, {1.32, 5.06, 1.99}, {1.46, 4.80, 2.23},
            {1.32, 4.68, 2.36}, {1.20, 4.94, 2.14}, {1.32, 5.06, 1.99}, {1.46, 4.80, 2.23}, {1.32, 4.68, 2.36},
            {1.20, 4.94, 2.14}, {1.33, 5.01, 2.04}, {1.37, 4.86, 2.19}, {1.46, 5.03, 1.91}, {1.70, 5.33, 1.15},
            {1.75, 5.52, 0.02}, {1.50, 5.42, -1.16}, {1.06, 5.07, -2.05}, {0.68, 4.69, -2.55}, {0.52, 4.52, -2.70},
            {0.52, 4.52, -2.70}, {0.52, 4.52, -2.70}, {1.25, 5.45, -1.31}, {1.27, 4.68, 2.73},
    };

    private HornedYetiGrip() {}

    static Vec3 offset(int tick, float bodyYaw) {
        double[] palm = PALM[Mth.clamp(tick, 0, PALM.length - 1)];
        float yaw = bodyYaw * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yaw), cos = Mth.cos(yaw);
        return new Vec3(-cos * palm[0] - sin * palm[2], palm[1], -sin * palm[0] + cos * palm[2]);
    }
}
