package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.MeteorShower;
import com.arcanegrimoires.magic.MeteorShower.GateFrame;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** A furnace mouth opens overhead and spits slag that breaks apart where it lands. */
final class MeteorShowerView {
    private static final int CLOSE_TICKS = 18, IMPACT_TICKS = 26;
    private static final double GATE_RADIUS = 2.16;

    private MeteorShowerView() {}

    static final class Gate {
        private final int start;
        private GateFrame last;
        private int closed = -1;

        Gate(ArcaneVisuals.MeteorGate cue, int tick) {
            start = tick - cue.age();
            last = MeteorShower.frame(cue.feet(), cue.pitch(), cue.yaw());
            if (!cue.open()) { closed = tick; }
        }

        boolean open() { return closed < 0; }
        int closedAt() { return closed; }

        void close(int tick, GateFrame frame) {
            if (closed < 0) {
                last = frame;
                closed = tick;
            }
        }

        boolean finished(int tick) {
            return closed >= 0 ? tick - closed >= CLOSE_TICKS : tick - start > MeteorShower.CHANNEL_TICKS + CLOSE_TICKS;
        }

        void render(AshFire ash, Entity player, int tick, float partial) {
            if (open() && player != null) {
                last = MeteorShower.frame(player.getPosition(partial), player.getViewXRot(partial), player.getViewYRot(partial));
            }
            if (last.center().distanceToSqr(ash.eye) > 72 * 72) { return; }
            float age = tick - start + partial;
            if (open()) { furnace(ash, last, age); }
            else { collapse(ash, last, tick - closed + partial, age); }
        }
    }

    private static void furnace(AshFire ash, GateFrame gate, float age) {
        double opening = ease((age + .15) / 7), size = GATE_RADIUS * (.18 + .82 * opening);
        double sinceShot = age < MeteorShower.INTERVAL ? 9 : age % MeteorShower.INTERVAL;
        double recoil = 1 - smooth(sinceShot / 4.5);
        Vec3 center = gate.center(), right = gate.right(), up = gate.up(), out = gate.normal();
        ash.scorch(center.subtract(out.scale(.05)), right, up, size * 1.12, 5, .86 * opening);
        for (int arm = 0; arm < 9; arm++) {
            double turn = arm * TURN / 9 - age * .17;
            ash.strip(t -> ArcaneMesh.radial(center.add(out.scale(-.38 * t)), right, up, size * (.97 - .90 * t), turn + t * 2.5), 11,
                    t -> size * (.36 - .24 * t), t -> .30 + .52 * t + .10 * recoil, t -> opening * Math.min(1, t * 5 + .1) * .88);
        }
        ash.disc(center.subtract(out.scale(.1)), right, up, size * (.48 + .22 * recoil), .82 + .14 * recoil, opening * (.68 + .3 * recoil));
        ash.seal(center.add(out.scale(.04)), right, up, size * .98, age * 3.2, opening * .85);
        for (int i = 0; i < 20; i++) {
            double angle = i * TURN / 20 + age * .03;
            Vec3 radial = ArcaneMesh.radial(Vec3.ZERO, right, up, 1, angle);
            Vec3 lean = radial.add(ArcaneMesh.radial(Vec3.ZERO, right, up, .75, angle + TURN / 4)).add(0, .35, 0);
            ash.tongue(center.add(radial.scale(size * 1.02)), lean, (.42 + .42 * noise(i)) * (1 + .45 * recoil) * opening, .34, i, age, .84, .86 * opening);
        }
        for (int i = 0; i < 13; i++) {
            double angle = i * TURN / 13 - age * .055, orbit = size * (1.10 + .08 * Math.sin(age * .12 + i * 2)) + recoil * .12;
            Vec3 at = ArcaneMesh.radial(center, right, up, orbit, angle).add(out.scale(.12 * Math.sin(age * .1 + i)));
            ash.slag(at, (.23 + .19 * noise(i + 3)) * opening, i, age * .06 + i, .46 + .4 * recoil);
        }
        for (int i = 0; i < 14; i++) {
            double fall = Mth.frac(age * .042 + noise(i + 60));
            Vec3 at = ArcaneMesh.radial(center, right, up, size * (.5 + .55 * noise(i)), i * GOLDEN).add(out.scale(.5 * fall)).add(0, -2.1 * fall * fall, 0);
            if (i % 2 == 0) { ash.ember(at, .035 * (1 - fall), .9 - .4 * fall, opening * (1 - fall)); }
            else { ash.flake(at, .055 * (1 - fall) * opening, i, age, .8 - fall); }
        }
        if (recoil > .02) { ash.shock(center.add(out.scale(.3 + sinceShot * .22)), right, up, .35 + .22 * sinceShot, .35, .72, recoil * .9); }
    }

    /** The ring loses its hold: slag drops, fire folds inwards and smoke is left behind. */
    private static void collapse(AshFire ash, GateFrame gate, float age, float clock) {
        double fold = ease(age / 7), rest = 1 - age / CLOSE_TICKS, fire = 1 - smooth(age / 7);
        Vec3 center = gate.center();
        for (int i = 0; i < 12; i++) {
            Vec3 at = ArcaneMesh.radial(center, gate.right(), gate.up(), GATE_RADIUS * (.25 + .7 * noise(i)), i * GOLDEN).add(0, age * .035, 0);
            ash.puff(at, .3 + .5 * fold, i, .7 - age * .09, .55 * rest * Math.min(1, age * .5));
        }
        for (int arm = 0; arm < 9; arm++) {
            double turn = arm * TURN / 9 - clock * .17 - fold * 1.6;
            ash.strip(t -> ArcaneMesh.radial(center, gate.right(), gate.up(), GATE_RADIUS * (1 - fold) * (1 - .9 * t), turn + t * 2.5), 9,
                    t -> .6 * (1 - .6 * t) * fire, t -> .4 + .5 * t, t -> fire);
        }
        ash.glow(center, .4 + 1.1 * fire, .92, fire);
        for (int i = 0; i < 13; i++) {
            Vec3 from = ArcaneMesh.radial(center, gate.right(), gate.up(), GATE_RADIUS * 1.1, i * TURN / 13 - clock * .055);
            Vec3 at = fall(from, from.subtract(center).scale(.022).add(0, .04, 0), age, .017);
            ash.slag(at, (.23 + .19 * noise(i + 3)) * smooth(rest * 1.7), i, clock * .06 + i + age * .15, .5 * rest);
        }
    }

    /** {@code mouth} is where the slag left the gate; an impact uses it to keep drawing the last of the trail. */
    record Flight(ArcaneVisuals.MeteorFlight cue, int start, Vec3 mouth) {
        boolean finished(int tick) {
            return tick - start >= (cue.impact() ? IMPACT_TICKS : Math.ceil(MeteorShower.RANGE / MeteorShower.SPEED) + 1);
        }

        void render(AshFire ash, float time) {
            Vec3 axis = cue.direction().normalize();
            if (cue.impact()) {
                if (cue.point().distanceToSqr(ash.eye) < 90 * 90) {
                    if (mouth != null) {
                        Vec3 path = cue.point().subtract(mouth);
                        trail(ash, mouth, path.normalize(), path.length(), path.length() / MeteorShower.SPEED + time, cue.index());
                    }
                    impact(ash, cue.point().add(axis.scale(.05)), axis, time, cue.index());
                }
                return;
            }
            double travelled = MeteorShower.SPEED * Math.max(0, time - 1);
            Vec3 point = cue.point().add(axis.scale(travelled));
            if (point.distanceToSqr(ash.eye) > 90 * 90) { return; }
            trail(ash, cue.point(), axis, travelled, Math.max(0, time - 1), cue.index());
            body(ash, point, axis, time, cue.index());
        }
    }

    private static void body(AshFire ash, Vec3 point, Vec3 axis, float time, int index) {
        double size = ease((time + .5) / 2.3);
        Vec3 u = perpendicular(axis), v = axis.cross(u);
        double length = (2.5 + .3 * Math.sin(index + time * .9)) * size;
        ash.strip(t -> point.add(axis.scale(.30 - length * t)).add(u.scale(.12 * t * Math.sin(t * 7 - time))), 10,
                t -> .92 * size * Math.pow(1 - t, .7) * Math.min(1, .5 + t * 3), t -> .90 - .62 * t, t -> (1 - t * t) * .9);
        for (int i = 0; i < 5; i++) {
            double turn = i * TURN / 5 + time * .3 + index;
            Vec3 root = ArcaneMesh.radial(point.add(axis.scale(.16)), u, v, .22 * size, turn);
            ash.tongue(root, axis.scale(-1).add(ArcaneMesh.radial(Vec3.ZERO, u, v, .13, turn)), length * .72, .32 * size, i + index, time * 1.7, .86, .85);
        }
        ash.slag(point, .47 * size, index, time * .33, .62);
        ash.slag(ArcaneMesh.radial(point.add(axis.scale(.14)), u, v, .19 * size, index + time * .33), .31 * size, index + 20, time * .41, .72);
        ash.slag(ArcaneMesh.radial(point.subtract(axis.scale(.17)), u, v, .21 * size, index + 2.4 + time * .33), .27 * size, index + 40, -time * .37, .55);
        ash.glow(point.add(axis.scale(.2)), .62 * size, .78, .72);
    }

    private static void trail(AshFire ash, Vec3 from, Vec3 axis, double reach, double now, int index) {
        double step = .62;
        for (int i = 0; i * step < reach; i++) {
            double old = now - i * step / MeteorShower.SPEED, life = old / 15;
            if (life <= .05 || life >= 1) { continue; }
            int id = index * 60 + i;
            Vec3 at = from.add(axis.scale(i * step)).add(signed(id) * .02 * old, .014 * old, signed(id + 1) * .02 * old);
            ash.puff(at, .27 + .034 * old, id, .62 - old * .10, .36 * (1 - life));
            if (i % 3 == 1) { continue; }
            if (i % 3 == 0) { ash.flake(fall(at, new Vec3(signed(id + 2) * .02, 0, signed(id + 3) * .02), old, .006), .055 * (1 - life), id, now, .9 - life * 1.6); }
            else { ash.ember(fall(at, Vec3.ZERO, old, .005), .034 * (1 - life), .9 - .5 * life, 1 - life); }
        }
    }

    private static void impact(AshFire ash, Vec3 point, Vec3 normal, float time, int index) {
        double bloom = ease(time / 6), fade = 1 - smooth(time / 9), rest = 1 - time / IMPACT_TICKS;
        double radius = MeteorShower.IMPACT_RADIUS;
        Vec3 right = perpendicular(normal), up = right.cross(normal);
        ash.scorch(point.subtract(normal.scale(.03)), right, up, radius * (.35 + .45 * bloom), index, .80 * smooth(rest * 2.5));
        ash.cracks(point.subtract(normal.scale(.02)), right, up, .12, radius * (.3 + .55 * bloom), 7, index * 3, .10, .92 * rest, smooth(rest * 2));
        for (int i = 0; i < 9; i++) {
            Vec3 at = ArcaneMesh.radial(point, right, up, radius * (.25 + .55 * bloom) * (.6 + .4 * noise(i + index)), i * GOLDEN)
                    .add(normal.scale(.25 + time * .035 * (1 + noise(i))));
            ash.puff(at, .30 + .46 * bloom, i + index * 9, .85 - time * .10, .62 * rest);
        }
        ash.shock(point.add(normal.scale(.05)), right, up, .2 + radius * bloom, .62, .68, fade);
        ash.crown(point, right, up, normal, radius * (.10 + .42 * bloom), 10, 1.35 * fade + .05, .46 * fade + .03, .42 + .8 * bloom, time * 1.6, .94, fade);
        for (int i = 0; i < 3; i++) {
            ash.tongue(point, normal.add(ArcaneMesh.radial(Vec3.ZERO, right, up, .22, i * TURN / 3)), 1.9 * fade * (.4 + .6 * bloom), .62 * fade, i + index, time * 1.5, 1, fade);
        }
        ash.glow(point.add(normal.scale(.35)), .7 + .5 * bloom, .92, fade * fade);
        for (int i = 0; i < 11; i++) {
            double lift = .16 + .12 * noise(i + index);
            Vec3 speed = ArcaneMesh.radial(normal.scale(lift), right, up, .08 + .10 * noise(i * 3 + index), i * GOLDEN);
            double land = lift * normal.y / .017;
            double air = Math.min(time, land), slide = Math.max(0, time - land);
            Vec3 at = fall(point, speed, air, .017).add(speed.multiply(1, 0, 1).scale(ease(slide / 6) * 1.6)).add(0, slide > 0 ? .07 : 0, 0);
            ash.slag(at, (.13 + .13 * noise(i)) * smooth(rest * 2.2), i + index, air * .4, .85 * rest);
        }
    }
}
