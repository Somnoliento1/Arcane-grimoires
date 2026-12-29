package com.arcanegrimoires.mob;

public final class YetiLootChecks {
    private YetiLootChecks() {}

    public static void verify() {
        check(GlacierBreaker.damageAt(0) == GlacierBreaker.SLAM_DAMAGE, "full damage underfoot");
        check(Math.abs(GlacierBreaker.damageAt(GlacierBreaker.RADIUS) - GlacierBreaker.SLAM_DAMAGE * .4) < .001, "rim damage");
        check(GlacierBreaker.damageAt(GlacierBreaker.RADIUS + .01) == 0, "nothing past the rim");
        System.out.println("Verificado el golpe del Rompeglaciares.");
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
