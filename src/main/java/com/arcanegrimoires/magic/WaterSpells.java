package com.arcanegrimoires.magic;


public final class WaterSpells {
    private WaterSpells() {}

    public static void surf(Cast c) { SurfMagic.dash(c); }

    public static void shell(Cast c) { WaterShell.body(c); }

    public static void bubble(Cast c) {
        BubblePrison.cast(c);
    }

    public static void dragon(Cast c) {
        LeviathanBite.cast(c);
    }

    public static void mist(Cast c) {
        MistCurtain.cast(c);
    }

    public static void vortex(Cast c) {
        AbyssalVortex.cast(c);
    }

    public static void flood(Cast c) {
        LeviathanDeluge.cast(c);
    }
}

