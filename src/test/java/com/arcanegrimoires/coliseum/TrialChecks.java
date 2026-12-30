package com.arcanegrimoires.coliseum;

public final class TrialChecks {
    private TrialChecks() {}

    public static void verify() {
        check(ColiseumAltarEntity.fighters(1, 1) == 4 && ColiseumAltarEntity.fighters(2, 1) == 3, "waves for one player");
        check(ColiseumAltarEntity.fighters(1, 0) == 4, "nobody counts as one");
        check(ColiseumAltarEntity.fighters(2, 4) == 6 && ColiseumAltarEntity.fighters(1, 40) == 10 && ColiseumAltarEntity.fighters(3, 40) == 1, "waves for a group");
        check(GladiatorNetEntity.holdTicks(false, false) > GladiatorNetEntity.holdTicks(false, true), "bosses get out sooner");
        check(GladiatorNetEntity.holdTicks(true, false) < GladiatorNetEntity.holdTicks(false, false), "players get out sooner");
        check(GladiatorNetItem.COOLDOWN_TICKS > GladiatorNetEntity.HOLD_TICKS + GladiatorNetEntity.GRACE_TICKS, "no endless hold");
        ColossusChecks.verify();
        System.out.println("Verificadas las oleadas del Coliseo y la Red del Gladiador.");
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
