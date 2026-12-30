package com.arcanegrimoires.client.vfx;

/** What a technique of the water leaves behind for a moment once it is over. Nothing depends on it. */
interface WaterRemnant {
    boolean finished(int tick);
    void render(AbyssWater water, int tick, float partial);
}
