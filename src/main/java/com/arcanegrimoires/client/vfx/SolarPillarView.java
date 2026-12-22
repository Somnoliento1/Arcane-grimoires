package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.SolarPillar;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class SolarPillarView {
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    private static final int EMBER = 0xFF5410, ORANGE = 0xFF8915, GOLD = 0xFFBF39, WHITE = 0xFFF3BD;
    private static final double TURN = Math.PI * 2;
    private final Vec3 center;
    private int confirmedAge;
    private int syncTick;
    private int lastPacket;

    SolarPillarView(Vec3 center) { this.center = center; }

    void sync(int age, int tick) {
        if (lastPacket == 0 || phase(age) != phase(confirmedAge) || Math.abs(age - age(tick)) > 2) {
            confirmedAge = age;
            syncTick = tick;
        }
        lastPacket = tick;
    }

    float age(float tick) {
        int limit = phase(confirmedAge) == 0 ? SolarPillar.CHARGE_TICKS
                : phase(confirmedAge) == 1 ? SolarPillar.COLLAPSE_TICK : SolarPillar.DURATION;
        return Math.min(limit - .01F, confirmedAge + Math.max(0, tick - syncTick));
    }

    boolean stale(int tick) { return tick - lastPacket > 34 || tick - syncTick + confirmedAge >= SolarPillar.DURATION + 3; }

    private static int phase(int age) {
        return age < SolarPillar.CHARGE_TICKS ? 0 : age < SolarPillar.COLLAPSE_TICK ? 1 : 2;
    }

    void render(ArcaneMesh glow, ArcaneMesh pigment, Vec3 camera, float age) {
        if (camera.distanceToSqr(center) > 96 * 96) { return; }
        var mesh = glow.twoSided();
        float release = age - SolarPillar.CHARGE_TICKS;
        float collapse = age - SolarPillar.COLLAPSE_TICK;
        if (collapse < 0) {
            for (int ring = 0; ring < SolarPillar.RINGS; ring++) {
                float sealAge = age - SolarPillar.FIRST_SEAL - ring * SolarPillar.SEAL_INTERVAL;
                if (sealAge > 0) { seal(mesh, pigment, camera, ring, age, sealAge, 0, release >= 0); }
            }
            if (release < 0) { gather(mesh, age); }
            else { beam(mesh, camera, release); }
            return;
        }
        for (int ring = 0; ring < SolarPillar.RINGS; ring++) {
            float fall = ProceduralPlayerPose.cubic((collapse + (ring * .3F)) / 7.5F);
            if (fall < .98F) { seal(mesh, pigment, camera, ring, age, 20, fall, true); }
        }
        shockwave(mesh, camera, collapse);
    }

    private void seal(ArcaneMesh mesh, ArcaneMesh pigment, Vec3 camera, int ring, float age, float sealAge, float fall,
                      boolean charged) {
        float opening = ProceduralPlayerPose.outCubic(sealAge / 17);
        double height = SolarPillar.ringHeight(ring) * (1 - fall);
        Vec3 at = center.add(0, height + .15 * Math.sin(age * .09 + ring) * (1 - fall), 0);
        double radius = (6.25 - ring * .87) * (.38 + .62 * opening) * (1 - .92 * fall);
        double spin = age * (ring % 2 == 0 ? 2.1 : -2.55) + ring * 26;
        float pulse = .82F + .18F * Mth.sin(age * .16F + ring);
        float alpha = opening * (1 - fall) * (charged ? 1 : pulse);
        double turn = spin * .037;
        Vec3 backing = at.add(0, Math.copySign(.026, at.y - camera.y), 0);
        pigment.ring(backing, EAST, SOUTH, radius, turn, 64, .16, 0xAE2708, alpha * .86F);
        pigment.ring(backing, EAST, SOUTH, radius * .83, -turn, 56, .12, 0xA43407, alpha * .75F);
        RunicSeal.solar(mesh, at, EAST, SOUTH, radius, spin, alpha * .78F);
        mesh.ring(at, EAST, SOUTH, radius * 1.035, turn, 64, .057, ORANGE, alpha * .57F);
        for (int i = 0; i < 12; i++) {
            double angle = turn + i * TURN / 12;
            Vec3 tip = radial(at, radius * 1.085, angle);
            Vec3 inner = radial(at, radius * .965, angle);
            mesh.line(inner, tip, UP, .033, GOLD, alpha * .74F);
        }
        mesh.glowDisc(at, EAST, SOUTH, radius * .55, ORANGE, alpha * (charged ? .23F : .12F));
    }

    private void gather(ArcaneMesh mesh, float age) {
        float power = Math.min(1, age / SolarPillar.CHARGE_TICKS);
        for (int ring = 1; ring < SolarPillar.RINGS; ring++) {
            float opening = ProceduralPlayerPose.outCubic((age - SolarPillar.FIRST_SEAL - ring * SolarPillar.SEAL_INTERVAL) / 18);
            if (opening <= 0) { break; }
            Vec3 from = center.add(0, SolarPillar.ringHeight(ring - 1), 0);
            Vec3 to = center.add(0, SolarPillar.ringHeight(ring), 0);
            mesh.cross(from, to, .10 + power * .15, GOLD, opening * .46F);
        }
        for (int i = 0; i < 7 + power * 43; i++) {
            int ring = i % SolarPillar.RINGS;
            float sealAge = age - SolarPillar.FIRST_SEAL - ring * SolarPillar.SEAL_INTERVAL;
            if (sealAge < -20) {
                if (i >= 7) { continue; }
                ring = 0;
            }
            double travel = Mth.frac(age * (.024 + .002 * (i % 5)) + i * .618034);
            double spin = i * 2.39996 + travel * (ring % 2 == 0 ? 3.6 : -3.6);
            double radius = (6.75 - ring * .84) * Math.pow(1 - travel, 1.35);
            Vec3 ringCenter = center.add(0, SolarPillar.ringHeight(ring) + .6 - travel * .6, 0);
            Vec3 tip = radial(ringCenter, radius, spin);
            Vec3 tail = radial(ringCenter.add(0, .11, 0), radius + .22 + power * .26, spin - .12);
            float alpha = (float) Math.sin(Math.PI * travel) * (.62F + power * .38F);
            mesh.cross(tail, tip, .092, ORANGE, alpha * .56F);
            mesh.cross(tail.lerp(tip, .52), tip, .045, WHITE, alpha);
        }
    }

    private void beam(ArcaneMesh mesh, Vec3 camera, float age) {
        float alpha = .82F + .18F * Mth.sin(age * .87F);
        float ignite = ProceduralPlayerPose.outCubic((age + .25F) / 3);
        double height = SolarPillar.BEAM_HEIGHT;
        tube(mesh, height, .78 + .10 * ignite, age, WHITE, 1.0F, false);
        tube(mesh, height, 1.35 + .23 * ignite, age, GOLD, .43F * alpha, true);
        tube(mesh, height, SolarPillar.BEAM_RADIUS, age, EMBER, .31F * alpha, true);
        Vec3 billboard = camera.subtract(center.add(0, height * .4, 0)).normalize();
        for (int i = 0; i < 3; i++) {
            double phase = i * TURN / 3 - age * .28;
            mesh.ribbon(t -> radial(center.add(0, height * t, 0),
                    1.50 + .55 * Math.sin(t * Math.PI) + .17 * Math.sin(t * 22 - age * .4), t * 18 + phase),
                    32, billboard, .28, EMBER, GOLD, alpha * .86F);
        }
        mesh.glowDisc(center.add(0, .085, 0), EAST, SOUTH, 4.4 + .38 * Math.sin(age * .25), GOLD, .9F * alpha);
        mesh.ring(center.add(0, .12, 0), EAST, SOUTH, SolarPillar.BEAM_RADIUS, age * .14, 56, .12, WHITE, .86F);
        if (age < 5) { mesh.glowDisc(center.add(0, .18, 0), EAST, SOUTH, 5.5, WHITE, 1 - age / 5); }
    }

    private void tube(ArcaneMesh mesh, double height, double radius, float age, int color, float opacity, boolean veil) {
        final int levels = 10, sides = 28;
        for (int y = 0; y < levels; y++) {
            double low = height * y / levels, high = height * (y + 1) / levels;
            Vec3 foot = center.add(0, low, 0), top = center.add(0, high, 0);
            double lowRadius = radius * (.92 + .085 * Math.sin(low * .55 - age * .44));
            double highRadius = radius * (.92 + .085 * Math.sin(high * .55 - age * .44));
            for (int s = 0; s < sides; s++) {
                double a = s * TURN / sides, b = (s + 1) * TURN / sides;
                float lowAlpha = opacity, highAlpha = opacity;
                if (veil) {
                    lowAlpha *= .52F + .48F * (float) Math.abs(Math.sin(a * 4 + low * .23 - age * .15));
                    highAlpha *= .52F + .48F * (float) Math.abs(Math.sin(a * 4 + high * .23 - age * .15));
                }
                mesh.gradient(radial(foot, lowRadius, a), radial(foot, lowRadius, b),
                        radial(top, highRadius, b), radial(top, highRadius, a), color, lowAlpha, color, highAlpha);
            }
        }
    }

    private void shockwave(ArcaneMesh mesh, Vec3 camera, float age) {
        float fade = 1 - Mth.clamp(age / 10, 0, 1);
        double sweep = .65 + 13.4 * ProceduralPlayerPose.outCubic(age / 10);
        Vec3 plane = center.add(0, .24 + .12 * Math.sin(age * .36), 0);
        mesh.ring(plane, EAST, SOUTH, sweep, age * .1, 80, .59, ORANGE, fade * .35F);
        mesh.ring(plane, EAST, SOUTH, sweep, age * .1, 80, .14, WHITE, fade);
        mesh.ring(plane.add(0, .18, 0), EAST, SOUTH, sweep * .73, -age * .11, 64, .19, GOLD, fade * .68F);
        Vec3 sight = camera.subtract(center).normalize(), side = UP.cross(sight).normalize();
        mesh.glowDisc(center.add(0, .34, 0), side, sight.cross(side).normalize(), 2.6 + sweep * .49, GOLD, fade * fade);
        mesh.glowDisc(plane, EAST, SOUTH, 2.8 + sweep * .56, WHITE, fade * fade);
        float bloom = fade * fade * fade;
        for (int layer = 0; layer < 5; layer++) {
            double latitude = (layer + .45) * Math.PI / 11;
            Vec3 round = center.add(0, Math.sin(latitude) * sweep * .43, 0);
            mesh.ring(round, EAST, SOUTH, Math.cos(latitude) * sweep * .84, age * .11, 44,
                    .37 + layer * .07, layer > 2 ? WHITE : GOLD, bloom * (.66F - layer * .07F));
        }
        for (int i = 0; i < 40; i++) {
            double turn = i * 2.39996;
            double height = .17 + (i % 7) * .15;
            Vec3 tip = radial(plane.add(0, height * sweep * .39, 0), sweep * (.37 + i % 5 * .123), turn);
            Vec3 back = radial(plane.add(0, height * sweep * .28, 0), sweep * (.29 + i % 5 * .114), turn);
            mesh.cross(back, tip, .13 - .06 * (1 - fade), i % 3 == 0 ? WHITE : ORANGE, fade);
        }
    }

    Vec3 shake(Vec3 viewer, float age) {
        float time = age - SolarPillar.COLLAPSE_TICK;
        if (time < 0 || time >= 10) { return Vec3.ZERO; }
        double falloff = Math.max(0, 1 - viewer.distanceTo(center) / 44);
        double force = falloff * (1 - time / 10) * 2.7;
        return new Vec3(force * Math.sin(time * 1.62) * .52, force * Math.cos(time * 2.15), 0);
    }

    private static Vec3 radial(Vec3 center, double radius, double angle) {
        return ArcaneMesh.radial(center, EAST, SOUTH, radius, angle);
    }
}
