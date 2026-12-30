package com.arcanegrimoires.client.vfx;

import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;

/** A board that goes back to the water: it sinks into its own splash. */
record BoardMeltView(Vec3 at, float yaw, int seed, int received) implements WaterRemnant {
    private static final int LIFE = 13;

    @Override public boolean finished(int tick) { return tick - received >= LIFE; }

    @Override public void render(TideBlocks water, int tick, float partial) {
        double age = tick - received + partial, t = age / LIFE;
        if (t < 0 || t >= 1 || at.distanceToSqr(water.eye) > 64 * 64) { return; }
        water.lightAt(at.add(0, .5, 0));
        Vec3 heading = Vec3.directionFromRotation(0, yaw), floor = at.add(0, .04, 0);
        SurfModels.board(water, at.add(0, .15 - .42 * in(t * 1.8), 0), heading, 0, -.35 * in(t * 1.8), t < .5 ? 1 : 0);
        water.crown(floor, 1.0, 1.1, age, LIFE, .25, seed);
        water.ring(floor, EAST, SOUTH, .5 + 1.3 * out(t), .5, .25, .8 - .7 * t, TideBlocks.FOAM, seed);
        water.bubbles(floor, .8, .9, 7, .05, .10, seed, 1);
    }
}
