package com.arcanegrimoires.magic;

import net.minecraft.world.phys.Vec3;

public final class ExcaliburScarChecks {
    private ExcaliburScarChecks() {}

    public static void verify() {
        Vec3 east = new Vec3(1, 0, 0);
        check(!ExcaliburScar.inside(new Vec3(1, -1.9, 0), east, 28, 0, 0), "the ground under whoever lets it go stays");
        // The sword is 1.44 over the ground: the middles of the blocks under it are 1.94, 2.94, 3.94... below the beam.
        for (double rough = 0; rough <= 1; rough += .25) {
            check(ExcaliburScar.inside(new Vec3(14, -1.94, 0), east, 28, 0, rough), "the furrow is open");
            check(!ExcaliburScar.inside(new Vec3(14, -3.94, 0), east, 28, 0, rough), "the furrow is not deep");
            check(!ExcaliburScar.inside(new Vec3(14, -2.94, 2), east, 28, 0, rough), "its sides are steps, and anybody can walk out");
            check(ExcaliburScar.inside(new Vec3(14, .5, 1), east, 28, 0, rough), "a wall opens as wide as the light");
        }
        check(!ExcaliburScar.inside(new Vec3(28.6, 0, 0), east, 28, 0, 0), "it ends where the beam does");
        check(ExcaliburScar.inside(new Vec3(30, 0, 0), east, 28, ExcaliburScar.BEYOND, 0), "a wall that stops it breaks too");
        for (double share = 0; share <= 1; share += .05) check(share < .56 || Math.abs(ExcaliburScar.reach(ExcaliburScar.arrives(share)) - share) < 1e-6, "the blocks go when the light comes");
        System.out.println("Verificado el surco de Excalibur: poco profundo, con salida, y al paso del rayo.");
    }

    private static void check(boolean passes, String what) { if (!passes) throw new AssertionError("Excalibur: " + what); }
}
