package com.arcanegrimoires.client.vfx;

import net.minecraft.world.phys.Vec3;

/** The end of a bubble, whether it protected someone or held them. */
record BubblePopView(Vec3 center, double wide, double tall, int seed, int received) implements WaterRemnant {
    private static final AbyssWater.Look FILM = AbyssWater.WATER.tint(0x1C8FBC, 0xA6F4FF).dense(.24, .92).tile(4, 2).flow(.010, -.016).lit(.7);

    private int life() { return wide > .8 ? 10 : 8; }

    @Override public boolean finished(int tick) { return tick - received >= life(); }

    @Override public void render(AbyssWater water, int tick, float partial) {
        if (center.distanceToSqr(water.eye) > 64 * 64) { return; }
        water.lightAt(center).pop(center, wide, tall, tick - received + partial, life(), seed, FILM);
    }
}
