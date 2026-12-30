package com.arcanegrimoires.client.vfx;

import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;

/** A board that goes back to the water: it sinks into its own splash. */
record BoardMeltView(Vec3 at, float yaw, int seed, int received) implements WaterRemnant {
    private static final int LIFE = 13;

    @Override public boolean finished(int tick) { return tick - received >= LIFE; }

    @Override public void render(AbyssWater water, int tick, float partial) {
        double age = tick - received + partial, t = age / LIFE;
        if (t < 0 || t >= 1 || at.distanceToSqr(water.eye) > 64 * 64) { return; }
        water.lightAt(at.add(0, .5, 0));
        Vec3 heading = Vec3.directionFromRotation(0, yaw), floor = at.add(0, .04, 0);
        SurfModels.board(water, at.add(0, .15 - .42 * in(t * 1.8), 0), heading, 0, -.35 * in(t * 1.8), SurfModels.BOARD_LENGTH, 1 - ease(t * 2.2));
        water.crown(floor, UP, 1.05, .85, age, LIFE, seed, .9);
        water.ripple(floor, UP, .55 + 1.15 * out(t), .34, .8 * (1 - t));
        for (int i = -1; i < 2; i++) { water.spray(floor.add(heading.scale(i * .6)), UP, 9, .19, 1.3, age, LIFE, .075, seed + i * 7); }
        water.bubbles(floor, .8, .9, 9, .05, .08, seed, 1 - t);
    }
}
