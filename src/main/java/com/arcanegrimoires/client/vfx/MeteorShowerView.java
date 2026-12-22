package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.MeteorShower;
import com.arcanegrimoires.magic.MeteorShower.GateFrame;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class MeteorShowerView {
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0);
    private static final int RED = 0xF94409, ORANGE = 0xFF8215, GOLD = 0xFFB82E, WHITE = 0xFFF4CA;
    private static final double TURN = Math.PI * 2;
    private static final int CLOSE_TICKS = 9;
    private static final int IMPACT_TICKS = 11;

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

        void close(int tick, GateFrame frame) {
            if (closed < 0) {
                last = frame;
                closed = tick;
            }
        }

        boolean finished(int tick) {
            return closed >= 0 ? tick - closed >= CLOSE_TICKS : tick - start > MeteorShower.CHANNEL_TICKS + CLOSE_TICKS;
        }

        void render(ArcaneMesh glow, ArcaneMesh solid, Vec3 camera, Entity player, int tick, float partial) {
            if (open() && player != null) {
                last = MeteorShower.frame(player.getPosition(partial), player.getViewXRot(partial), player.getViewYRot(partial));
            }
            if (last.center().distanceToSqr(camera) > 72 * 72) { return; }
            var mesh = glow.twoSided();
            if (!open()) {
                scatter(mesh, last, tick - closed + partial);
                return;
            }
            float age = tick - start + partial;
            float arrival = ProceduralPlayerPose.outCubic((age + .15F) / 5);
            double size = 2.16 * (.36 + .64 * arrival);
            double spin = age * 4.45;
            Vec3 center = last.center(), right = last.right(), up = last.up();
            Vec3 inset = center.add(last.normal().scale(Math.copySign(.027, center.subtract(camera).dot(last.normal()))));
            solid.ring(inset, right, up, size, spin * .037, 64, .11, 0xAA2408, arrival * .87F);
            solid.ring(inset, right, up, size * .83, -spin * .037, 56, .085, 0x9E3208, arrival * .71F);
            RunicSeal.solar(mesh, center, right, up, size, spin, arrival * .84F);
            mesh.ring(center, right, up, size * 1.08, -.11 * age, 48, .031, ORANGE, arrival * .62F);
            float castPulse = 1 - Math.min(1, (age % MeteorShower.INTERVAL) / 3.5F);
            mesh.glowDisc(center, right, up, .73 + castPulse * .23, RED, arrival * (.22F + .42F * castPulse));
            for (int ember = 0; ember < 9; ember++) {
                double phase = ember * TURN / 9 + age * .115;
                Vec3 head = ArcaneMesh.radial(center, right, up, size * .893, phase);
                Vec3 tail = ArcaneMesh.radial(center, right, up, size * .903, phase - .15);
                mesh.line(tail, head, last.normal(), .052, GOLD, arrival * .84F);
            }
        }
    }

    record Flight(ArcaneVisuals.MeteorFlight cue, int start) {
        boolean finished(int tick) {
            return tick - start >= (cue.impact() ? IMPACT_TICKS : Math.ceil(MeteorShower.RANGE / MeteorShower.SPEED) + 1);
        }

        void render(ArcaneMesh glow, ArcaneMesh solid, Vec3 camera, float time) {
            Vec3 axis = cue.direction().normalize();
            Vec3 point = cue.impact() ? cue.point()
                    : cue.point().add(axis.scale(MeteorShower.SPEED * Math.max(0, time - 1)));
            if (point.distanceToSqr(camera) > 90 * 90) { return; }
            Vec3 right = transverse(axis), up = right.cross(axis);
            var mesh = glow.twoSided();
            if (cue.impact()) {
                impact(mesh, camera, point.add(axis.scale(.055)), right, up, axis, time);
                return;
            }
            float emergence = ProceduralPlayerPose.outCubic((time + .5F) / 2.3F);
            rock(solid, mesh, point, axis, right, up, cue.index() * .73 + time * .24, emergence);
            flame(mesh, point, camera, axis, right, up, time, cue.index(), emergence);
        }
    }

    private static void rock(ArcaneMesh solid, ArcaneMesh glow, Vec3 point, Vec3 axis, Vec3 right, Vec3 up,
                             double spin, float size) {
        Vec3 tip = point.add(axis.scale(.21 * size));
        Vec3 base = point.add(axis.scale(-.19 * size));
        Vec3[] ridge = new Vec3[6];
        Vec3[] rear = new Vec3[6];
        int[] basalt = {0x302221, 0x49332A, 0x1F1B20, 0x5B3C31, 0x302027, 0x443036};
        for (int i = 0; i < ridge.length; i++) {
            double angle = spin + i * TURN / ridge.length;
            double radius = size * (.194 + .030 * Math.sin(i * 7.23 + .7));
            ridge[i] = ArcaneMesh.radial(point.add(axis.scale(.044 * Math.cos(i * 2) * size)), right, up, radius, angle);
            rear[i] = ArcaneMesh.radial(base, right, up, radius * .62, angle + .25);
        }
        for (int i = 0; i < ridge.length; i++) {
            int next = (i + 1) % ridge.length;
            solid.quad(tip, ridge[i], ridge[next], tip, basalt[(i + 1) % basalt.length], 1);
            solid.quad(ridge[i], rear[i], rear[next], ridge[next], basalt[i], 1);
            solid.quad(base, rear[next], rear[i], base, 0x251A1B, 1);
            if (i % 2 == 0) {
                Vec3 root = tip.lerp(ridge[i], .39).add(axis.scale(.016));
                Vec3 joint = tip.lerp(ridge[i].lerp(ridge[next], .36), .75).add(axis.scale(.018));
                Vec3 end = ridge[i].lerp(ridge[next], .56).add(axis.scale(.023));
                glow.cross(root, joint, .022 * size, WHITE, .96F);
                glow.cross(joint, end, .017 * size, GOLD, .92F);
                glow.cross(end, end.lerp(rear[next], .55), .014 * size, RED, .89F);
            }
        }
    }

    private static void flame(ArcaneMesh mesh, Vec3 point, Vec3 camera, Vec3 axis, Vec3 right, Vec3 up, float time,
                              int index, float strength) {
        Vec3 nose = point.add(axis.scale(.235 * strength));
        Vec3 sight = camera.subtract(nose).normalize(), side = transverse(sight);
        mesh.glowDisc(nose, side, side.cross(sight), .38 * strength, ORANGE, .81F);
        mesh.glowDisc(nose.add(axis.scale(.059)), side, side.cross(sight), .21 * strength, WHITE, 1);
        double length = (1.66 + .28 * Math.sin(index + time * .45)) * strength;
        for (int strand = 0; strand < 6; strand++) {
            double phase = strand * TURN / 6 - time * .27 + index;
            mesh.ribbon(t -> ArcaneMesh.radial(nose.subtract(axis.scale(length * t)), right, up,
                            strength * (.10 + .26 * Math.sin(Math.PI * Math.pow(t, .55))) * (1 - .83 * t),
                            phase + t * (2.6 + .32 * Math.sin(time * .22))),
                    8, sight, .21 * strength, strand % 2 == 0 ? RED : ORANGE, GOLD, .68F * strength);
        }
        for (int i = 0; i < 9; i++) {
            double t = ((time * .13 + i * .618) % 1), angle = index + i * 2.4 + t * 2.2;
            Vec3 mark = ArcaneMesh.radial(nose.subtract(axis.scale(length * (t + .15))), right, up, .18 + .34 * t, angle);
            mesh.cross(mark.subtract(axis.scale(.14 + .13 * t)), mark, .027, i % 3 == 0 ? GOLD : RED,
                    strength * (float) Math.sin(Math.PI * t));
        }
    }

    private static void impact(ArcaneMesh mesh, Vec3 camera, Vec3 point, Vec3 right, Vec3 up, Vec3 normal, float time) {
        float life = time / IMPACT_TICKS;
        if (life >= 1) { return; }
        float fade = 1 - life;
        double radius = .19 + MeteorShower.IMPACT_RADIUS * ProceduralPlayerPose.outCubic(life);
        mesh.ring(point, right, up, radius, time * .14, 40, .25, RED, fade * .56F);
        mesh.ring(point.add(normal.scale(.026)), right, up, radius, time * .14, 40, .061, GOLD, fade);
        Vec3 sight = camera.subtract(point).normalize(), side = transverse(sight);
        mesh.glowDisc(point, side, side.cross(sight), .32 + radius * .39, GOLD, fade * fade * .91F);
        for (int i = 0; i < 18; i++) {
            double angle = i * 2.39996;
            double radial = radius * (.41 + (i % 5) * .17);
            Vec3 center = point.add(normal.scale(.045 + Math.sin(life * Math.PI) * (.11 + (i % 4) * .22)));
            Vec3 back = ArcaneMesh.radial(center, right, up, Math.max(0, radial - .17 - life * .20), angle);
            Vec3 tip = ArcaneMesh.radial(center, right, up, radial, angle);
            mesh.cross(back, tip, .064 * fade, i % 4 == 0 ? WHITE : ORANGE, fade);
        }
    }

    private static void scatter(ArcaneMesh mesh, GateFrame frame, float age) {
        float fade = 1 - age / CLOSE_TICKS;
        if (fade <= 0) { return; }
        Vec3 center = frame.center();
        mesh.glowDisc(center, frame.right(), frame.up(), .49 + .08 * age, ORANGE, fade * fade * .84F);
        for (int i = 0; i < 24; i++) {
            double angle = i * 2.39996;
            double radius = 1.95 + age * (.053 + (i % 5) * .019);
            Vec3 base = center.add(frame.normal().scale(.015 * age * (i % 6 - 2)))
                    .add(0, -.005 * age * age, 0);
            Vec3 a = ArcaneMesh.radial(base, frame.right(), frame.up(), radius - .16 - age * .015, angle - .06);
            Vec3 b = ArcaneMesh.radial(base, frame.right(), frame.up(), radius, angle);
            mesh.cross(a, b, .057 * fade, i % 3 == 0 ? WHITE : ORANGE, fade);
        }
    }

    private static Vec3 transverse(Vec3 direction) {
        return direction.cross(Math.abs(direction.y) > .92 ? EAST : UP).normalize();
    }
}
