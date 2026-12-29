package com.arcanegrimoires.magic;

/** The challenge is four independent two-bit draws. A wrong press also advances one node. */
public final class ChannelTrial {
    public static final int TICKS = 64, COUNT = 4, SLOT = 7;
    public enum Result {
        COLLAPSE(0, 0), UNSTABLE(1, 1), PERFECT(1.4F, 1.25);

        public final float damage;
        public final double radius;

        Result(float damage, double radius) {
            this.damage = damage;
            this.radius = radius;
        }
    }

    private final int pattern;
    private int cursor, hits;

    public ChannelTrial(int pattern) { this.pattern = pattern; }
    public int cursor() { return cursor; }
    public boolean finished(long remainingTicks) { return remainingTicks <= 0 || cursor == COUNT; }
    public int digit(int index) { return 1 + ((pattern >>> (2 * index)) & 3); }

    public boolean press(int index, int key) {
        if (index != cursor || cursor >= COUNT || key < 1 || key > 4) return false;
        boolean correct = key == digit(cursor++);
        if (correct) hits++;
        return correct;
    }

    public Result result() {
        return hits == COUNT ? Result.PERFECT : hits >= 2 ? Result.UNSTABLE : Result.COLLAPSE;
    }
}
