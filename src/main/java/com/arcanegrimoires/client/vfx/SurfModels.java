package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.AbyssWater.Frame;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;
import static com.arcanegrimoires.client.vfx.TideBlocks.*;
import static com.arcanegrimoires.client.vfx.TideBlocks.WATER;
import static com.arcanegrimoires.client.vfx.TideBlocks.FOAM;

/** The board built in blender/abismo.py and the wave of blocks that breaks beside the one who rides it. */
final class SurfModels {
    /** Height of the deck over the ground while dashing. */
    static final float DASH_RISE = .94F;
    static final double BOARD_LENGTH = 1.22;
    /** Edge of the blocks of the wave, and how far it goes ahead and behind of the rider, in blocks of the game. */
    private static final double BLOCK = .375, FRONT = 3, BACK = -6.75;
    // Outline of a slice of the wave, from its foot over the face and the crest to its back. x goes away from the rider.
    private static final double[][] CALM = {{-1.7, 0}, {-1.1, .30}, {-.4, .78}, {.8, .84}, {1.5, .78}, {2.0, .56}, {2.4, .34}, {2.7, .14}, {2.9, 0}, {2.9, 0}, {2.9, 0}, {2.9, 0}};
    private static final double[][] CURL = {{-1.7, 0}, {-1.1, .30}, {-.4, .76}, {.7, .82}, {1.25, 1.3}, {1.35, 2.15}, {.55, 2.3}, {.45, 2.9}, {1.3, 3.2}, {2.1, 2.7}, {2.6, 1.4}, {3.0, 0}};

    private SurfModels() {}

    static void board(TideBlocks water, Vec3 at, Vec3 forward, double bank, double pitch, double alpha) {
        var frame = Frame.of(at, forward, UP, BOARD_LENGTH).nod(0, 0, pitch).roll(bank);
        water.model(AbyssModel.BOARD, "board", frame, alpha, false, p -> p);
        water.model(AbyssModel.BOARD, "rail", frame, alpha, true, p -> p);
    }

    /** How much the wave has broken at a distance ahead of the rider: it opens in front and falls apart far behind. */
    private static double curl(double z) { return ease((1.9 - z) / 1.6) * ease((z + 5.6) / 2.6); }
    private static double swell(double z) { return ease((3.1 - z) / 1.6) * ease((z + 6.9) / 3.2); }

    private static boolean inside(double[] x, double[] y, double px, double py) {
        boolean in = false;
        for (int i = 0, j = x.length - 1; i < x.length; j = i++) {
            if (y[i] > py != y[j] > py && px < (x[j] - x[i]) * (py - y[i]) / (y[j] - y[i]) + x[i]) { in = !in; }
        }
        return in;
    }

    /** @param grown from 0 to 1, how much of the wave has risen */
    static void wave(TideBlocks water, Vec3 at, Vec3 forward, double bank, double age, double grown) {
        // It moves by whole blocks: the picture of the wave changes every two ticks, while it runs with the rider.
        int step = beat(age, 2);
        double now = step * 2;
        var f = Frame.of(at, forward, UP, BLOCK).roll(bank * .35);
        int z0 = Mth.floor(BACK / BLOCK), z1 = Mth.ceil(FRONT / BLOCK), count = CURL.length;
        var xs = new double[z1 - z0][count];
        var ys = new double[z1 - z0][count];
        for (int k = z0; k < z1; k++) {
            double z = (k + .5) * BLOCK, c = curl(z) * grown, s = swell(z) * (.2 + .8 * grown) * (1 + .10 * Math.sin(z * 1.9 + now * .5));
            for (int i = 0; i < count; i++) {
                xs[k - z0][i] = Mth.lerp(c, CALM[i][0], CURL[i][0]);
                ys[k - z0][i] = Mth.lerp(c, CALM[i][1], CURL[i][1]) * s;
            }
        }
        water.cells(f, -5, 0, z0, 9, 9, z1, (x, y, z) -> {
            double px = (x + .5) * BLOCK, py = (y + .5) * BLOCK, c = curl((z + .5) * BLOCK) * grown;
            var outX = xs[z - z0];
            var outY = ys[z - z0];
            if (!inside(outX, outY, px, py)) { return null; }
            // Foam on the lip and at the foot, and flakes of it that go back over the water.
            boolean open = !inside(outX, outY, px, py + BLOCK), torn = noise(x, y, z + step) > .42;
            if (c > .35 && (py > 2.5 * c && open || px < .9 && py > 1.9) && torn || py < BLOCK && px < -1.1 && noise(x, 5, z + step) > .62) { return FOAM; }
            if (open && noise(x, y, z + step) > .95) { return FOAM; }
            return py > 1.9 ? PALE : py > .8 ? WATER : DARK;
        });
        // What falls from the lip, what the board throws and the foam that stays behind.
        for (int i = 0; i < 18; i++) {
            double run = age * (.05 + .03 * AbyssWater.noise(i)) + AbyssWater.noise(i + 90), t = Mth.frac(run), z = 1.2 - 4.6 * AbyssWater.noise(i * 3 + (int) run * 7);
            boolean lip = i % 3 != 0;
            double c = curl(z) * grown;
            Vec3 drop = f.at().add(f.way(lip ? .6 - .5 * t : -.5 - .9 * t, lip ? 2.6 * c + .5 * t - 2.4 * t * t : .5 + 1.4 * t - 2.1 * t * t, z - 1.2 * t));
            if (i % 4 == 0) { water.particle(drop, .16, SPLASH + i % 2, CLEAR, grown); } else { water.cube(new Frame(drop, f.x(), f.y(), f.z(), .18 * (1 - .7 * Math.floor(t * 4) / 4)), i % 2 == 0 ? FOAM : PALE); }
        }
        for (int side = -1; side < 2; side += 2) {
            for (int i = 0; i < 9; i++) {
                double t = Mth.frac(age * .10 + i / 9.0), out = .30 + 1.1 * t, edge = .26 * (1 - .8 * Math.floor(t * 4) / 4);
                water.cube(new Frame(f.at().add(f.way(side * out, side < 0 ? .78 - .5 * out : .92, -.9 - 4.2 * t)), f.x(), f.y(), f.z(), edge * grown), i % 3 == 0 ? PALE : FOAM);
            }
        }
    }
}
