package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;

/** What lives in Manto de Neblina: jellyfish. */
final class AbyssLife {
    private AbyssLife() {}

    /** A ghost jellyfish that swims upwards with every beat. */
    static void jelly(AbyssWater water, Vec3 at, double size, double age, int seed, double alpha) {
        double beat = Math.sin(age * .13 + seed), squeeze = .86 + .16 * beat;
        int color = seed % 3 == 0 ? VIOLET : seed % 3 == 1 ? LUMEN : SHALLOW;
        Vec3 top = at.add(0, size * .25 * Math.sin(age * .13 + seed - 1), 0);
        water.sheet(16, 6, (u, v) -> {
            double a = u * TURN, b = v * 1.75, frill = v > .9 ? .07 * Math.sin(a * 8) : 0;
            return top.add(Math.cos(a) * Math.sin(b) * size * squeeze, (Math.cos(b) * .95 + frill) * size / squeeze, Math.sin(a) * Math.sin(b) * size * squeeze);
        }, new Look(color, FOAM, .24, .85, 3, 1, 0, .01, .7), (u, v) -> alpha);
        water.glow(top.add(0, size * .35, 0), size * .75, color, alpha * (.45 + .2 * beat));
        for (int i = 0; i < 6; i++) {
            double a = i * TURN / 6 + seed, r = size * (i % 2 == 0 ? .30 : .72) * squeeze, length = size * (i % 2 == 0 ? 2.6 : 1.9);
            int lane = i;
            water.thread(t -> top.add(Math.cos(a) * r * (1 + .2 * t) + size * .16 * t * Math.sin(age * .11 + lane + t * 4), -t * length + size * .1, Math.sin(a) * r * (1 + .2 * t) + size * .16 * t * Math.cos(age * .09 + lane * 2 + t * 4)),
                    7, t -> size * (lane % 2 == 0 ? .16 : .06), length / size, 0, t -> alpha * .75 * (1 - t));
        }
    }
}
