package com.arcanegrimoires.experimental;

import net.minecraft.util.RandomSource;

public enum WyvernVariant {
    ASH("ash", 1F),
    CRIMSON("crimson", 1.14F),
    MOSS("moss", .84F),
    AZURE("azure", 1.06F);

    private static final WyvernVariant[] ALL = values();
    public final String id;
    public final float scale;

    WyvernVariant(String id, float scale) {
        this.id = id;
        this.scale = scale;
    }

    public static WyvernVariant fromId(String id) {
        for (var variant : ALL) if (variant.id.equals(id)) return variant;
        return ASH;
    }

    static WyvernVariant byIndex(int index) {
        return index >= 0 && index < ALL.length ? ALL[index] : ASH;
    }

    // Each natural flock draws its colours without replacement.
    static WyvernVariant[] flock(RandomSource random) {
        var available = ALL.clone();
        var result = new WyvernVariant[2 + random.nextInt(ALL.length - 1)];
        for (int i = 0; i < result.length; i++) {
            int j = i + random.nextInt(ALL.length - i);
            result[i] = available[j];
            available[j] = available[i];
        }
        return result;
    }
}
