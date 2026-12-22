package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.FireSpells;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class IncendiarySpark {
    static final int CHARGE_TICKS = 5;
    private static final int BOLTS = 3;
    private static final int MAX_STEPS = 15;
    private static final double TURN = 2 * Math.PI;
    private static final double TRAIL_TICKS = 2.65;
    private static final int EMBER = 0xFF5B0A;
    private static final int AMBER = 0xFFBB35;
    private static final int HOT = 0xFFF2B6;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);

    private final Vec3 palm, projection, side, normal;
    private final ArcaneVisuals.SparkTrace[][] traces = new ArcaneVisuals.SparkTrace[BOLTS][MAX_STEPS];
    private final int[] steps = new int[BOLTS];

    IncendiarySpark(ArcaneVisuals.SpellCue cue) {
        Vec3 aim = cue.facing();
        palm = cue.origin().add(aim.scale(.8)).add(0, -.31, 0);
        projection = aim.scale(.36).add(0, .12, 0);
        Vec3 across = UP.cross(aim).normalize();
        side = across.lengthSqr() < .5 ? EAST : across;
        normal = side.cross(UP);
    }

    void accept(ArcaneVisuals.SparkTrace trace) {
        int bolt = trace.bolt();
        if (bolt < BOLTS && trace.step() == steps[bolt] && trace.step() < MAX_STEPS) {
            traces[bolt][steps[bolt]++] = trace;
        }
    }

    void render(ArcaneMesh mesh, double age, Vec3 camera) {
        double charge = Mth.clamp(age / CHARGE_TICKS, 0, 1);
        float gather = ProceduralPlayerPose.inOutSine((float) ((charge - .63) / .37));
        Vec3 center = palm.add(projection.scale(1 - gather));
        float opening = ProceduralPlayerPose.outCubic((float) (age / 1.45));
        float seal = opening * (1 - (float) Mth.clamp((age - CHARGE_TICKS) / 3.8, 0, 1));
        ArcaneMesh chargeMesh = mesh.twoSided();
        if (seal > .01F) {
            double radius = (.42 + .22 * opening) * (1 - .29 * gather);
            RunicSeal.incendiary(chargeMesh, center, side, UP, radius, age * 3.9, seal);
        }
        if (age < CHARGE_TICKS + 1.7) {
            drawCharge(chargeMesh, center, charge, age);
        }
        for (int bolt = 0; bolt < BOLTS; bolt++) {
            double flight = age - CHARGE_TICKS - bolt * FireSpells.SPARK_INTERVAL;
            if (flight >= 0 && steps[bolt] != 0) {
                drawFlight(mesh, bolt, flight, camera);
            }
        }
    }

    private void drawCharge(ArcaneMesh mesh, Vec3 center, double progress, double age) {
        float fade = (float) ((1 - Mth.clamp((age - CHARGE_TICKS) / 1.7, 0, 1)) * Mth.clamp(age * 2, 0, 1));
        for (int spark = 0; spark < BOLTS; spark++) {
            double offset = spark * TURN / BOLTS + Math.PI / 2;
            mesh.ribbon(t -> spiral(center, progress - (1 - t) * .43, offset), 12, normal, .064, EMBER, HOT, fade);
            mesh.ribbon(t -> spiral(center, progress - (1 - t) * .32 - .045, offset + .16 * (1 - t)),
                    8, normal, .027, EMBER, AMBER, fade * .66F);
            Vec3 head = spiral(center, progress, offset);
            glint(mesh, head, side, UP, .045 + .021 * (1 - progress), fade);
        }
        double gathering = Mth.clamp((progress - .63) / .37, 0, 1);
        if (gathering > 0) {
            glint(mesh, center, side, UP, .14 * gathering, fade);
            mesh.ring(center, side, UP, .04 + .16 * gathering, age, 24, .025, AMBER, fade * .54F);
            mesh.ring(center, normal, UP, .04 + .16 * gathering, -age, 20, .018, AMBER, fade * .48F);
        }
    }

    private Vec3 spiral(Vec3 center, double progress, double offset) {
        double radius = .52 * (1 - Math.pow(Math.max(0, progress), 1.46));
        double angle = offset + TURN * .93 * progress;
        return ArcaneMesh.radial(center, side, UP, radius, angle);
    }

    private void drawFlight(ArcaneMesh mesh, int bolt, double age, Vec3 camera) {
        var path = traces[bolt];
        int last = steps[bolt] - 1;
        double headAge = Math.min(age, last + 1);
        double tailAge = Math.max(0, age - TRAIL_TICKS);
        for (int step = (int) tailAge; step <= last && step < headAge; step++) {
            var segment = path[step];
            double from = Math.max(0, tailAge - step), to = Math.min(1, headAge - step);
            if (from < to) { helix(mesh, segment, from, to, age, camera); }
        }

        var head = path[Math.min(last, (int) headAge)];
        Vec3 point = head.from().lerp(head.to(), Mth.clamp(headAge - head.step(), 0, 1));
        Vec3 face = camera.subtract(point).normalize();
        Vec3 u = basis(face), v = face.cross(u);
        if (head.impact() && age >= head.step() + 1) {
            float burst = (float) ((age - head.step() - 1) / 3.5);
            if (burst < 1) {
                glint(mesh, point, u, v, .13 + .12 * burst, 1 - burst);
                mesh.ring(point, u, v, .12 + .32 * burst, bolt, 20, .039, AMBER, (1 - burst) * .84F);
            }
        } else {
            float opacity = (float) Mth.clamp(1 - (age - headAge) / TRAIL_TICKS, 0, 1);
            if (opacity > 0) { glint(mesh, point, u, v, .101, opacity); }
        }
    }

    private static void helix(ArcaneMesh mesh, ArcaneVisuals.SparkTrace trace, double start, double end, double age,
                              Vec3 camera) {
        Vec3 delta = trace.to().subtract(trace.from());
        if (delta.lengthSqr() < .0001) { return; }
        Vec3 axis = delta.normalize();
        Vec3 u = basis(axis), v = axis.cross(u);
        int subdivisions = Math.max(1, (int) Math.ceil(11 * (end - start)));
        Vec3 last = spiralTrail(trace, u, v, start);
        for (int i = 1; i <= subdivisions; i++) {
            double along = Mth.lerp(i / (double) subdivisions, start, end);
            Vec3 next = spiralTrail(trace, u, v, along);
            Vec3 eye = camera.subtract(next).normalize();
            double strength = Mth.clamp(1 - (age - trace.step() - along) / TRAIL_TICKS, 0, 1);
            float opacity = (float) strength;
            double width = .028 + .032 * strength;
            mesh.line(last, next, eye, width * 2.4, EMBER, opacity * .25F);
            mesh.line(last, next, eye, width, AMBER, opacity * .90F);
            mesh.line(last, next, eye, width * .33, HOT, opacity);
            last = next;
        }
    }

    private static Vec3 spiralTrail(ArcaneVisuals.SparkTrace segment, Vec3 u, Vec3 v, double position) {
        double phase = segment.step() + position;
        double launch = Mth.clamp(phase * 2.2, 0, 1);
        double termination = segment.impact() ? Math.min(1, (1 - position) * 2.6) : 1;
        return ArcaneMesh.radial(segment.from().lerp(segment.to(), position), u, v, .165 * launch * termination,
                phase * TURN * .79 + segment.bolt() * TURN / BOLTS);
    }

    private static Vec3 basis(Vec3 axis) {
        return axis.cross(Math.abs(axis.y) < .94 ? UP : EAST).normalize();
    }

    private static void glint(ArcaneMesh mesh, Vec3 center, Vec3 u, Vec3 v, double radius, float opacity) {
        mesh.glowDisc(center, u, v, 2.50 * radius, EMBER, opacity * .54F);
        mesh.glowDisc(center, u, v, 1.37 * radius, AMBER, opacity * .85F);
        mesh.glowDisc(center, u, v, .73 * radius, HOT, opacity);
    }
}
