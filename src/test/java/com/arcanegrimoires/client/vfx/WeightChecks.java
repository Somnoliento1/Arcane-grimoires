package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Weight;
import net.minecraft.util.Mth;

public final class WeightChecks {
    private WeightChecks() {}

    public static void verify() {
        require(Weight.COLLAPSE > 5 && Weight.COLLAPSE < Weight.KNEEL && Weight.KNEEL < Weight.HEAVY, "one knee, then both hands, then up but heavy");
        // Legs from a baby's to a golem's, all the way down from standing: the foot must stay where it is put.
        for (float leg = 4; leg <= 16; leg += 2) {
            for (float kneel = 0; kneel <= 1; kneel += .05F) {
                float hips = leg * Mth.lerp(kneel, 1, WeightPose.KNEELING_HIPS);
                reaches(leg / 2, leg / 2, hips - .15F * kneel * leg, .8F * kneel * leg, 1);
                reaches(leg / 2, leg / 2, hips, -.42F * kneel * leg, 1);
            }
        }
        reaches(5, 4, 7, -2, -1);
        // A target out of reach only straightens the limb.
        var stretched = WeightPose.Limb.reach(6, 6, 30, 0, 1);
        require(Math.abs(stretched.bend()) < .1F && Math.abs(stretched.upper()) < .1F, "limbs never stretch");
        // The kneeling shin lies on the ground behind the knee.
        var kneeling = WeightPose.Limb.reach(6, 6, 12 * WeightPose.KNEELING_HIPS - 1.8F, 9.6F, 1);
        require(kneeling.lower() > 1.2F && 6 * Math.cos(kneeling.upper()) > 4, "shin flat and thigh upright on the kneeling side");
    }

    private static void reaches(float first, float second, float down, float back, int fold) {
        var limb = WeightPose.Limb.reach(first, second, down, back, fold);
        double y = first * Math.cos(limb.upper()) + second * Math.cos(limb.lower());
        double z = first * Math.sin(limb.upper()) + second * Math.sin(limb.lower());
        require(Math.hypot(y - down, z - back) < .02, "limb ends at " + y + " " + z + " instead of " + down + " " + back);
        require(limb.bend() * fold > -1e-3, "joint folds the wrong way");
    }

    private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
