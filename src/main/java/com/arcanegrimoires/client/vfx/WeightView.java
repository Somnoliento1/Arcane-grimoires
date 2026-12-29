package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Weight;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The gravity that presses on a victim of Pulso de Peso: rings and streaks that fall on it for as long as it kneels. */
final class WeightView {
    private static final int SHADE = 0x1B0F2B, VIOLET = 0xAE78ED, PALE = 0xE6D2FF;
    private static final int FALL = 15, RINGS = 3, STREAKS = 14;
    private static final Vec3 EAST = new Vec3(1, 0, 0), NORTH = new Vec3(0, 0, -1);

    private WeightView() {}

    static boolean visible() { return !WeightPose.BURDENS.isEmpty(); }

    /** @param glow and shade draw both sides */
    static void render(ArcaneMesh glow, ArcaneMesh shade, Level level, Entity viewer, Vec3 eye, float partial) {
        WeightPose.BURDENS.forEach((victim, burden) -> {
            if (!burden.crushed || !(victim instanceof LivingEntity living) || !WeightPose.crushed(living) || victim.level() != level || !victim.isAlive() || victim.isRemoved()) { return; }
            var feet = victim.getPosition(partial);
            if (feet.distanceToSqr(eye) > 64 * 64) { return; }
            float age = (float) (victim.tickCount + partial - burden.changed);
            float strength = Mth.clamp(age / 3, 0, 1) * Mth.clamp((Weight.KNEEL + 2 - age) / 7, 0, 1);
            if (strength > 0) { press(glow, shade, feet, victim.getBbWidth(), victim.getBbHeight(), victim.getId(), age, strength, victim == viewer); }
        });
    }

    private static void press(ArcaneMesh glow, ArcaneMesh shade, Vec3 feet, float width, float height, int seed, float age, float strength, boolean inside) {
        // Wide enough not to cut through the victim's own eyes.
        double reach = inside ? 1.6 : width * .5 + .42, top = height + .9;
        shade.glowDisc(feet.add(0, .025, 0), EAST, NORTH, reach * 1.75, SHADE, strength * .62F);
        if (!inside) { column(glow, feet, reach * .92, top, strength); }

        for (int i = 0; i < RINGS; i++) {
            double turns = (age - i * FALL / (double) RINGS) / FALL;
            if (turns < 0) { continue; }
            double fall = turns % 1, y = top * (1 - fall * fall);
            float alpha = strength * (float) Math.min(1, fall * 5);
            double radius = reach * (1.22 - .22 * fall), spin = seed + i * 2.1 + age * .05;
            shade.ring(feet.add(0, y + .03, 0), EAST, NORTH, radius, spin, 28, .11 + .11 * fall, VIOLET, alpha * .7F);
            glow.ring(feet.add(0, y + .035, 0), EAST, NORTH, radius, spin, 28, .03, PALE, alpha * .8F);
            // Where the last one hit the ground.
            if (turns >= 1 && fall < .6) {
                double spread = fall / .6;
                shade.ring(feet.add(0, .04, 0), EAST, NORTH, reach + spread * (.5 + width * .5), spin, 28, .13 * (1 - spread * .6), VIOLET,
                        strength * (float) Math.pow(1 - spread, 1.6) * .85F);
            }
        }
        for (int i = 0; i < STREAKS; i++) {
            double lane = noise(seed + i * 17), turns = age / (6 + 4 * lane) + noise(seed + i * 5), fall = turns % 1;
            double angle = (i + noise(seed + i * 31 + (int) turns)) * Math.PI * 2 / STREAKS, radius = reach * (.75 + .5 * lane);
            double low = Math.max(.03, top * (1 - fall * fall)), high = Math.min(top + .3, low + .25 + height * .3 * fall);
            var foot = ArcaneMesh.radial(feet, EAST, NORTH, radius, angle);
            glow.cross(foot.add(0, high, 0), foot.add(0, low, 0), .022, i % 3 == 0 ? PALE : VIOLET, strength * (float) Math.sin(Math.PI * fall) * .7F);
        }
    }

    private static void column(ArcaneMesh glow, Vec3 feet, double radius, double top, float strength) {
        int sides = 20;
        var before = feet.add(radius, .02, 0);
        for (int i = 1; i <= sides; i++) {
            var after = ArcaneMesh.radial(feet, EAST, NORTH, radius, Math.PI * 2 * i / sides).add(0, .02, 0);
            glow.gradient(before, after, after.add(0, top * .8, 0), before.add(0, top * .8, 0), VIOLET, strength * .2F, VIOLET, 0);
            before = after;
        }
    }

    private static double noise(int n) {
        double wave = Math.sin(n * 12.9898) * 43758.5453;
        return wave - Math.floor(wave);
    }
}
