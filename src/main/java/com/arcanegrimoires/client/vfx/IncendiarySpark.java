package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.FireSpells;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** Ash is drawn into the palm, pressed into a coal, and the coal spits three burning cinders. */
final class IncendiarySpark {
    static final int CHARGE_TICKS = 5, DURATION = 40;
    private static final int BOLTS = 3;
    private static final int MAX_STEPS = 15;
    private static final double TRAIL_TICKS = 3.1, BURST_TICKS = 13, FLAKE_TICKS = 11;

    private final Vec3 palm, projection, side, aim;
    private final ArcaneVisuals.SparkTrace[][] traces = new ArcaneVisuals.SparkTrace[BOLTS][MAX_STEPS];
    private final int[] steps = new int[BOLTS];

    IncendiarySpark(ArcaneVisuals.SpellCue cue) {
        aim = cue.facing();
        palm = cue.origin().add(aim.scale(.8)).add(0, -.31, 0);
        projection = aim.scale(.36).add(0, .12, 0);
        side = perpendicular(aim);
    }

    void accept(ArcaneVisuals.SparkTrace trace) {
        int bolt = trace.bolt();
        if (bolt < BOLTS && trace.step() == steps[bolt] && trace.step() < MAX_STEPS) {
            traces[bolt][steps[bolt]++] = trace;
        }
    }

    void render(AshFire ash, double age) {
        double press = smooth((age / CHARGE_TICKS - .55) / .45);
        Vec3 center = palm.add(projection.scale(1 - press));
        double last = CHARGE_TICKS + (BOLTS - 1) * FireSpells.SPARK_INTERVAL;
        if (age < last + 4) { coal(ash, center, age, 1 - smooth((age - last) / 4)); }
        for (int bolt = 0; bolt < BOLTS; bolt++) {
            double flight = age - CHARGE_TICKS - bolt * FireSpells.SPARK_INTERVAL;
            if (flight < 0) { continue; }
            if (flight < 4) { muzzle(ash, center, bolt, flight); }
            if (steps[bolt] != 0) { cinder(ash, bolt, flight); }
        }
    }

    private void coal(AshFire ash, Vec3 center, double age, double presence) {
        double charge = Mth.clamp(age / CHARGE_TICKS, 0, 1);
        Vec3 up = side.cross(aim).normalize();
        double open = ease(age / 1.8) * presence;
        ash.seal(center.add(aim.scale(.10)), side, up, (.27 + .16 * open) * (1 - .30 * smooth(charge)), age * 5.2, open * .9);
        for (int i = 0; i < 16; i++) {
            double travel = charge * 1.55 - noise(i) * .55;
            if (travel <= 0 || travel >= 1) { continue; }
            double pull = Math.pow(1 - travel, 1.5);
            Vec3 at = ArcaneMesh.radial(center, side, up, .92 * pull, i * GOLDEN + travel * 3.6)
                    .add(aim.scale(signed(i + 5) * .45 * pull));
            ash.flake(at, .042 * (1.1 - .5 * travel), i, age * 3, travel * travel);
        }
        double size = (.055 + .105 * ease(charge)) * (.35 + .65 * presence);
        ash.slag(center, size, 7, age * .55, .18 + .78 * charge * presence);
        ash.glow(center, size * (2.1 + 1.5 * charge), .52 + .20 * charge, .74 * charge * presence);
        for (int i = 0; i < 4; i++) {
            Vec3 lean = ArcaneMesh.radial(UP.scale(.8), side, up, .75, i * TURN / 4 + age * .4);
            ash.tongue(center, lean, .30 * charge * presence, .10, i + 3, age * 1.7, .92, .88 * presence);
        }
    }

    private void muzzle(AshFire ash, Vec3 center, int bolt, double age) {
        double bloom = ease(age / 2), fade = 1 - smooth(age / 4);
        Vec3 up = side.cross(aim).normalize();
        for (int i = 0; i < 6; i++) {
            Vec3 petal = ArcaneMesh.radial(aim.scale(.95), side, up, .72, i * TURN / 6 + bolt * .5);
            ash.tongue(center.add(aim.scale(.06)), petal, .20 + .40 * bloom, .12 * fade + .03, i + bolt * 7, age * 2, .95, fade);
        }
        ash.glow(center.add(aim.scale(.12)), .18 + .28 * bloom, .9, fade);
    }

    /** Position of a bolt {@code time} ticks after it left the hand. */
    private Vec3 along(int bolt, double time) {
        double at = Mth.clamp(time, 0, steps[bolt] - .0001);
        var segment = traces[bolt][(int) at];
        double part = at - (int) at;
        Vec3 center = segment.from().lerp(segment.to(), part);
        double free = Math.min(1, at * .8) * (segment.impact() ? 1 - part : 1);
        return ArcaneMesh.radial(center, side, side.cross(aim), .075 * free, at * 2.7 + bolt * TURN / BOLTS);
    }

    private void cinder(AshFire ash, int bolt, double age) {
        int known = steps[bolt];
        var end = traces[bolt][known - 1];
        double head = Math.min(age, known), tail = Math.max(0, age - TRAIL_TICKS);
        for (int i = 0; i < known * 3; i++) {
            double born = i / 3.0, life = (age - born) / FLAKE_TICKS;
            if (life <= 0 || life >= 1 || born > head) { continue; }
            int id = bolt * 50 + i;
            Vec3 drift = side.scale(signed(id) * .035).add(0, .012 + .03 * noise(id + 1), 0).add(aim.scale(.05 * noise(id + 2)));
            Vec3 at = fall(along(bolt, born), drift, age - born, .0045);
            if (i % 2 == 0) { ash.flake(at, .046 * (1 - life), id, age * 2, .9 - life * 1.5); }
            else { ash.ember(at, .024 * (1 - life), .8 - .4 * life, 1 - life); }
        }
        if (tail < head - .02) {
            double span = head - tail;
            ash.strip(t -> along(bolt, tail + span * t), 10, t -> .05 + .27 * Math.pow(t, 1.4), t -> .30 + .62 * t, t -> Math.pow(t, .8));
            for (int lick = 0; lick < 2; lick++) {
                int strand = lick;
                ash.strip(t -> ArcaneMesh.radial(along(bolt, tail + span * t), side, side.cross(aim), .13 * (1 - t) + .05,
                                (tail + span * t) * 3.4 + strand * Math.PI), 9, t -> .09 * Math.sin(Math.PI * Math.min(.94, t + .1)),
                        t -> .28 + .42 * t, t -> .8 * t);
            }
        }
        double contact = age - known;
        if (contact < 0) {
            Vec3 point = along(bolt, head);
            ash.slag(point, .15, bolt + 2, age * 1.3, .82);
            ash.glow(point, .36, .74, .85);
        } else if (end.impact() && contact < BURST_TICKS) {
            burst(ash, end.to(), bolt, contact);
        }
    }

    private void burst(AshFire ash, Vec3 point, int bolt, double age) {
        double bloom = ease(age / 5), fade = 1 - smooth(age / 8), rest = 1 - age / BURST_TICKS;
        Vec3 up = side.cross(aim).normalize();
        for (int i = 0; i < 4; i++) {
            Vec3 drift = side.scale(signed(i + bolt * 9) * .5).add(0, .30 + .4 * noise(i + bolt), 0).subtract(aim.scale(.3));
            ash.puff(point.add(drift.scale(.25 + bloom * .75)).add(0, age * .022, 0), .14 + .27 * bloom, i + bolt * 13,
                    .8 - age * .12, .64 * rest);
        }
        ash.shock(point.subtract(aim.scale(.05)), side, up, .12 + .68 * bloom, .30, .64, fade);
        for (int i = 0; i < 8; i++) {
            Vec3 petal = ArcaneMesh.radial(aim.scale(-.55), side, up, 1, i * TURN / 8 + bolt);
            ash.tongue(point.subtract(aim.scale(.04)), petal, .25 + .58 * bloom, .17 * fade + .02, i + bolt * 11, age * 1.8, .94, fade);
        }
        ash.glow(point.subtract(aim.scale(.08)), .32 + .34 * bloom, .9, fade * fade);
        for (int i = 0; i < 9; i++) {
            Vec3 speed = ArcaneMesh.radial(aim.scale(-.07), side, up, .05 + .07 * noise(i + bolt * 5), i * GOLDEN);
            Vec3 at = fall(point, speed, age, .006);
            if (i % 3 == 0) { ash.slag(at, .085 * rest, i, age * .5, .8 * rest); }
            else { ash.ember(at, .026 * rest, .9 - age * .04, rest); }
        }
    }
}
