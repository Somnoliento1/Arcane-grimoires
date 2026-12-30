package com.arcanegrimoires.client.vfx;

import net.minecraft.world.phys.Vec3;

/** The end of a bubble, whether it protected someone or held them: its blocks fly apart. {@code cell} is the edge of each one. */
record BubblePopView(Vec3 center, double wide, double tall, double cell, int seed, int received) implements WaterRemnant {
    private static final int LIFE = 10;

    @Override public boolean finished(int tick) { return tick - received >= LIFE; }

    @Override public void render(TideBlocks water, int tick, float partial) {
        if (center.distanceToSqr(water.eye) > 64 * 64) { return; }
        water.lightAt(center).burst(center, cell, wide, tall, tick - received + partial, LIFE, seed, TideBlocks.PALE);
    }
}
