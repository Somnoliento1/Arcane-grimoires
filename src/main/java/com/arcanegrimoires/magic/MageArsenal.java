package com.arcanegrimoires.magic;

import net.minecraft.util.RandomSource;

/** Three distinct spell slots. The ultimate is rolled separately from the weighted draw. */
public final class MageArsenal {
    public static final int ULTIMATE = 1 << 7;
    private static final int OFFENSIVE = (1 << 0) | (1 << 3) | (1 << 4) | (1 << 6) | ULTIMATE;
    private static final int[] WEIGHTS = {32, 24, 21, 18, 7, 5, 3};

    private MageArsenal() {}

    public static int roll(RandomSource random) {
        int mask = random.nextInt(100) == 0 ? ULTIMATE : 0;
        while (Integer.bitCount(mask) < 3) {
            boolean needsDamage = Integer.bitCount(mask) == 2 && (mask & OFFENSIVE) == 0;
            int total = 0;
            for (int slot = 0; slot < WEIGHTS.length; slot++) {
                if (eligible(mask, slot, needsDamage)) total += WEIGHTS[slot];
            }
            int roll = random.nextInt(total);
            for (int slot = 0; slot < WEIGHTS.length; slot++) {
                if (!eligible(mask, slot, needsDamage)) continue;
                roll -= WEIGHTS[slot];
                if (roll < 0) { mask |= 1 << slot; break; }
            }
        }
        return mask;
    }

    private static boolean eligible(int mask, int slot, boolean needsDamage) {
        int bit = 1 << slot;
        return (mask & bit) == 0 && (!needsDamage || (OFFENSIVE & bit) != 0);
    }

    public static boolean valid(int mask) {
        return (mask & ~0xFF) == 0 && Integer.bitCount(mask) == 3 && (mask & OFFENSIVE) != 0;
    }
}
