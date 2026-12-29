package com.arcanegrimoires.client.vfx;

import java.util.Random;

/** Normalized positions. Keep the timing bar below the lowest pulsing node. */
public final class ChannelLayout {
    private static final double[][] HEIGHTS = {
        {.24, .60, .28, .58}, {.60, .25, .57, .23},
        {.53, .28, .24, .55}, {.29, .57, .61, .32},
        {.61, .41, .35, .22}, {.23, .31, .51, .60},
        {.42, .22, .60, .43}, {.40, .61, .24, .44}
    };
    private final int shape;
    private final double[] xs = new double[4], ys = new double[4];

    public ChannelLayout(int seed, int previous) {
        var rng = new Random(seed);
        int pick = rng.nextInt(HEIGHTS.length - (previous < 0 ? 0 : 1));
        shape = previous >= 0 && pick >= previous ? pick + 1 : pick;
        double shift = rng.nextDouble() * .04 - .02;
        for (int i = 0; i < 4; i++) {
            xs[i] = (i - 1.5) * .235 + (rng.nextDouble() - .5) * .045;
            ys[i] = HEIGHTS[shape][i] + shift + (rng.nextDouble() - .5) * .06;
        }
    }

    public int shape() { return shape; }
    public double x(int i) { return xs[i]; }
    public double y(int i) { return ys[i]; }
    public static double radius(double span, double height) {
        return Math.min(28, Math.min(span * .058, height * .086));
    }
}
