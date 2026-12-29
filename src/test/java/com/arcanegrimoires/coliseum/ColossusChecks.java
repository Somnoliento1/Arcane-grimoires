package com.arcanegrimoires.coliseum;

import com.arcanegrimoires.coliseum.ColossusPose.Act;
import net.minecraft.world.phys.Vec3;

final class ColossusChecks {
    private ColossusChecks() {}

    static void verify() {
        for (Act act : Act.values()) for (int side : new int[]{1, -1}) for (double aim = 3.4; aim <= 9; aim += .8) {
            Vec3[] before = null;
            int end = Math.min(act.ticks, 200);
            for (double tick = 0; tick <= end; tick += .5) {
                var pose = ColossusPose.of(act, tick, aim, side, tick);
                Vec3[] now = new Vec3[4];
                for (int arm : new int[]{1, -1}) {
                    var reach = pose.arm(arm);
                    String where = act + " " + tick + " arm " + arm;
                    near(reach.shoulder().distanceTo(reach.elbow()), ColossusPose.UPPER, where + " upper length");
                    near(reach.elbow().distanceTo(reach.wrist()), ColossusPose.FORE, where + " forearm length");
                    // The renderer rebuilds the arm from its turns. It has to land on the same hand.
                    Vec3 fore = turned(reach, new Vec3(0, -Math.cos(reach.elbowTurn()), -Math.sin(reach.elbowTurn())).scale(ColossusPose.FORE));
                    Vec3 drawn = reach.shoulder().add(turned(reach, new Vec3(0, -ColossusPose.UPPER, 0))).add(fore);
                    near(drawn.distanceTo(reach.wrist()), 0, where + " drawn hand");
                    now[arm > 0 ? 0 : 1] = reach.wrist();
                    now[arm > 0 ? 2 : 3] = reach.elbow();
                }
                if (before != null) for (int i = 0; i < 4; i++) check(now[i].distanceTo(before[i]) < (act == Act.EMERGE ? 5.5 : 5), act + " " + tick + " jumps " + now[i].distanceTo(before[i]));
                before = now;
            }
        }
        for (double aim = 3.4; aim <= 9; aim += .4) {
            Vec3 fist = ColossusEntity.place(ColossusPose.of(Act.SLAM, ColossusPose.SLAM_HIT, aim, 1, 0), ColossusPartEntity.Kind.HAND, 1);
            check(fist.y > -.8 && fist.y < 1.6 && Math.abs(-fist.z - aim) < 1.6, "the fist lands where it was aimed: " + aim + " " + fist);
        }
        var down = ColossusPose.of(Act.KNOCKOUT, 90, 6, 1, 0);
        Vec3 core = ColossusEntity.place(down, ColossusPartEntity.Kind.CORE, 0);
        check(down.ribs == 1 && core.y > 1 && core.y < 4 && core.z < -2.5, "the core is open and within reach of a sword " + core);
        check(ColossusPose.of(Act.IDLE, 0, 6, 1, 0).ribs == 0 && ColossusPose.of(Act.EMERGE, 0, 6, 1, 0).sink > 12, "closed and buried at first");
        for (int distance = 4; distance < 18; distance++) {
            int hits = 0;
            for (int tick = 0; tick < 40; tick++) if (ColossusEntity.waveCatches(tick, distance, 0)) hits++;
            check(hits > 0 && hits < 5, "the wave passes once and a jump clears it");
        }
        check(!ColossusEntity.waveCatches(10, 8, .8), "a jump clears the wave");
        Vec3 way = new Vec3(12, -7, 5), at = Vec3.ZERO, speed = ColossusBoulderEntity.launch(way);
        double best = 99;
        for (int tick = 0; tick < 60; tick++) { at = at.add(speed); speed = speed.add(0, -.05, 0); best = Math.min(best, at.distanceTo(way)); }
        check(best < .8, "the boulder reaches its mark " + best);
        check(ColossusEntity.CORE_SHARE > 1 && ColossusEntity.BODY_SHARE < ColossusEntity.ARM_SHARE && ColossusEntity.BLOW_LIMIT < .2F, "the core is the vital spot");
        check(ColiseumAltarEntity.COLOSSUS_DISTANCE > ColossusPose.SWEEP_REACH && ColiseumAltarEntity.COLOSSUS_DISTANCE + 4 < com.arcanegrimoires.worldgen.ColiseumShape.LONG, "it fits between the altar and the wall");
        System.out.println("Verificado el Coloso del Coliseo.");
    }

    private static Vec3 turned(ColossusPose.Arm arm, Vec3 v) {
        double c = Math.cos(arm.turnX()), s = Math.sin(arm.turnX());
        v = new Vec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
        c = Math.cos(arm.turnY()); s = Math.sin(arm.turnY());
        v = new Vec3(v.x * c + v.z * s, v.y, v.z * c - v.x * s);
        c = Math.cos(arm.turnZ()); s = Math.sin(arm.turnZ());
        return new Vec3(v.x * c - v.y * s, v.x * s + v.y * c, v.z);
    }

    private static void near(double got, double want, String what) { check(Math.abs(got - want) < 1.0E-3, what + " " + got); }
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
