package com.arcanegrimoires.duel;

import java.util.Locale;

/**
 * The poses a guardian can hold. Each one is a clip of guardian.animation.json, whose blow falls on the tick {@code impact}.
 * scripts/guardian_assets.py writes the clips with the same numbers.
 */
public enum Act {
    IDLE(0, 0), ENTER(44, 30), SLASH(18, 9), BACKHAND(18, 9), SLAM(26, 14), THRUST(20, 10), CAST(24, 12), RAISE(34, 18),
    CHANNEL(40, 0), LEAP(32, 24), STAGGER(40, 0), BOW(44, 0), DEFEAT(56, 0);

    public final int ticks, impact;
    public final String clip = name().toLowerCase(Locale.ROOT);

    Act(int ticks, int impact) {
        this.ticks = ticks;
        this.impact = impact;
    }

    /** Poses that breathe for as long as they are held. */
    public boolean loops() { return this == CHANNEL || this == STAGGER; }

    private static final Act[] ALL = values();

    public static Act at(int index) { return ALL[Math.floorMod(index, ALL.length)]; }
}
