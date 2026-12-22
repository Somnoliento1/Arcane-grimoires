package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class ParadoxView {
    static final int DURATION = 40;
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 NORTH = new Vec3(0, 0, -1);
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int GOLD = 0xFFDA80, EMERALD = 0x29CB91, MINT = 0xBCFFE1, WHITE = 0xFAFFF3;
    private static final double TURN = Math.PI * 2;

    private ParadoxView() {}

    static void render(ArcaneMesh glow, Entity player, Vec3 eye, Vec3 right, Vec3 up, float age, float partial) {
        if (age < 0 || age >= DURATION || !player.isAlive() || player.distanceToSqr(eye) > 48 * 48) { return; }
        Vec3 feet = player.getPosition(partial);
        Vec3 chest = feet.add(0, player.getBbHeight() * .70, 0);
        float incantation = ProceduralPlayerPose.outCubic((age + 1) / 8);
        float fade = 1 - ProceduralPlayerPose.inOutSine((age - 24) / 16);
        float nearCamera = (float) Mth.clamp(chest.distanceTo(eye) / 2, .34, 1);
        floor(glow, feet.add(0, .055, 0), age, 1.76 * incantation, fade * incantation);
        spiral(glow, feet, right, up, player.getBbHeight(), age, fade * nearCamera);
        flash(glow, chest, right, up, age, nearCamera);
    }

    private static void floor(ArcaneMesh glow, Vec3 center, float age, double radius, float alpha) {
        glow.glowDisc(center, EAST, NORTH, radius * 1.10, EMERALD, alpha * .29F);
        glow.ring(center, EAST, NORTH, radius, 0, 64, .15, EMERALD, alpha * .28F);
        glow.ring(center, EAST, NORTH, radius, 0, 64, .038, GOLD, alpha * .96F);
        glow.ring(center, EAST, NORTH, radius * .91, 0, 60, .019, EMERALD, alpha * .86F);
        glow.ring(center, EAST, NORTH, radius * .71, 0, 56, .022, GOLD, alpha * .78F);
        for (int mark = 0; mark < 12; mark++) {
            double angle = mark * TURN / 12 - age * .035;
            Vec3 radial = NORTH.scale(Math.cos(angle)).add(EAST.scale(Math.sin(angle)));
            Vec3 tangent = EAST.scale(Math.cos(angle)).subtract(NORTH.scale(Math.sin(angle)));
            ClockDial.numeral(glow, mark, center.add(radial.scale(radius * .81)), tangent, radial, UP,
                    radius, GOLD, MINT, alpha * .90F);
        }
        for (int gear = 0; gear < 4; gear++) {
            Vec3 at = ArcaneMesh.radial(center, EAST, NORTH, radius * .48, age * .049 + gear * Math.PI / 2);
            ClockDial.gear(glow, at, EAST, NORTH, UP, radius * .18, age * .16 + gear, MINT, alpha * .89F);
        }
        ClockDial.hand(glow, center.add(0, .014, 0), EAST, NORTH, UP, radius * .66, -age * .29, .045, WHITE, EMERALD, alpha);
        ClockDial.hand(glow, center.add(0, .016, 0), EAST, NORTH, UP, radius * .49, -age * .086 + 1.4, .055, GOLD, EMERALD, alpha);
    }

    private static void spiral(ArcaneMesh glow, Vec3 feet, Vec3 right, Vec3 up, double height, float age, float fade) {
        double rise = ProceduralPlayerPose.outCubic(age / 16);
        float alpha = fade * (float) rise;
        Vec3 normal = right.cross(up);
        for (int lane = 0; lane < 2; lane++) {
            double phase = age * .129 + lane * Math.PI;
            glow.ribbon(t -> coil(feet, height, phase, t * rise), 16, normal, .087,
                    lane == 0 ? EMERALD : GOLD, lane == 0 ? MINT : WHITE, alpha * .88F);
            for (int spark = 0; spark < 11; spark++) {
                double t = (age * .043 + spark / 11.0) % 1 * rise;
                Vec3 mote = coil(feet, height, phase + Math.sin(spark * 11.4) * .34, t);
                float flicker = (float) (.55 + .45 * Math.sin(age * .79 + spark));
                glow.glowDisc(mote, right, up, .059 + (spark % 3) * .018, spark % 3 == 0 ? GOLD : MINT, alpha * flicker);
            }
        }
    }

    private static Vec3 coil(Vec3 feet, double height, double phase, double t) {
        double radius = 1.23 - .82 * t;
        double angle = phase + t * TURN * 1.44;
        return feet.add(Math.cos(angle) * radius, .12 + (height + .58) * t, Math.sin(angle) * radius);
    }

    private static void flash(ArcaneMesh glow, Vec3 chest, Vec3 right, Vec3 up, float age, float opacity) {
        float bloom = Math.max(0, 1 - Math.abs(age - 10) / 8);
        if (bloom <= 0) { return; }
        Vec3 center = chest.add(right.cross(up).scale(.41));
        double size = .21 + .23 * bloom;
        glow.glowDisc(center, right, up, size * 1.9, MINT, bloom * opacity * .81F);
        glow.glowDisc(center, right, up, size * .78, WHITE, bloom * opacity);
        Vec3 normal = right.cross(up);
        for (int ray = 0; ray < 8; ray++) {
            double angle = ray * TURN / 8 + age * .035;
            double length = size * (ray % 2 == 0 ? 1.25 : .65);
            Vec3 tip = ArcaneMesh.radial(center, right, up, length, angle);
            glow.line(center, tip, normal, .041, ray % 2 == 0 ? WHITE : GOLD, bloom * opacity * .85F);
        }
    }
}
