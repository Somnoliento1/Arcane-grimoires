package com.arcanegrimoires.worldgen;

import net.minecraft.util.Mth;

/** Noise that depends only on the seed and the position, so every chunk of a ruin agrees with its neighbours. */
public record RuinNoise(long seed) {
    /** Even noise from 0 to 1, one value per position. */
    public double grain(int x, int y, int z, int salt) {
        long h = seed + salt * 0x9E3779B97F4A7C15L + x * 0x632BE59BD9B4E019L + y * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
    }

    /** The same noise blended over patches of this size. */
    public double patch(int x, int y, int z, int size, int salt) {
        int cx = Math.floorDiv(x, size), cy = Math.floorDiv(y, size), cz = Math.floorDiv(z, size);
        double fx = Mth.smoothstep(Math.floorMod(x, size) / (double) size), fy = Mth.smoothstep(Math.floorMod(y, size) / (double) size),
                fz = Mth.smoothstep(Math.floorMod(z, size) / (double) size);
        return Mth.lerp3(fx, fy, fz, grain(cx, cy, cz, salt), grain(cx + 1, cy, cz, salt), grain(cx, cy + 1, cz, salt), grain(cx + 1, cy + 1, cz, salt),
                grain(cx, cy, cz + 1, salt), grain(cx + 1, cy, cz + 1, salt), grain(cx, cy + 1, cz + 1, salt), grain(cx + 1, cy + 1, cz + 1, salt));
    }
}
