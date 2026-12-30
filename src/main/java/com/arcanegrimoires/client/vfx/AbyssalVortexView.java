package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.AbyssalVortex;
import com.arcanegrimoires.net.ArcaneVisuals.VortexState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

final class AbyssalVortexView {
    private static final Vec3 EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    private static final double TURN = Math.PI * 2, HEIGHT = 16.4;

    private final Vec3 center;
    private final WhirlpoolSound sound;
    private int synchronizedAge, received;

    AbyssalVortexView(VortexState packet, int tick) {
        center = packet.center();
        sync(packet.age(), tick);
        sound = new WhirlpoolSound(center);
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    private static final class WhirlpoolSound extends AbstractSoundInstance {
        WhirlpoolSound(Vec3 center) {
            super(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, SoundSource.PLAYERS, RandomSource.create());
            x = center.x; y = center.y + 2; z = center.z;
            attenuation = Attenuation.LINEAR;
            looping = true;
            volume = 1.7F;
            pitch = .70F;
        }
    }

    void sync(int age, int tick) { synchronizedAge = age; received = tick; }
    float age(float tick) { return synchronizedAge + tick - received; }
    boolean finished(int tick) { return age(tick) >= AbyssalVortex.DURATION; }
    void close() { Minecraft.getInstance().getSoundManager().stop(sound); }

    private static float growth(float age) {
        if (age < AbyssalVortex.OPEN_TICKS) { return .1F + .9F * ProceduralPlayerPose.outCubic(age / AbyssalVortex.OPEN_TICKS); }
        if (age < AbyssalVortex.IMPLODE_TICK) { return 1; }
        return 1 - ProceduralPlayerPose.outCubic((age - AbyssalVortex.IMPLODE_TICK) / (AbyssalVortex.DURATION - AbyssalVortex.IMPLODE_TICK));
    }

    void render(AbyssWater water, int tick, float partial) {
        float age = age(tick + partial);
        if (age < 0 || age >= AbyssalVortex.DURATION || center.distanceToSqr(water.eye) > 84 * 84) { return; }
        water.lightAt(center.add(0, 4, 0));
        float growth = growth(age);
        if (growth > .008F) {
            ground(water, age, growth);
            funnel(water, age, growth);
            heart(water, age, growth);
        }
        if (age >= AbyssalVortex.IMPLODE_TICK) { geyser(water, age - AbyssalVortex.IMPLODE_TICK); }
    }

    /** The axis bends like a waterspout. */
    private Vec3 axis(double v, float age, double growth) {
        double bend = Math.sin(Math.PI * Math.min(1, v * .8)) * 1.1 * growth;
        return center.add(Math.cos(age * .11 + v * 2.2) * bend, HEIGHT * v * growth, Math.sin(age * .11 + v * 2.2) * bend);
    }

    private static double wide(double v, double growth) { return growth * (1.75 + 1.1 * Math.exp(-v * 14) + 1.6 * v + 5.4 * Math.pow(v, 3.2)); }

    private void funnel(AbyssWater water, float age, float growth) {
        AbyssWater.Patch outer = (u, v) -> {
            double a = u * TURN + v * 2.6, ridge = 1 + .055 * Math.sin(u * TURN * 4 + v * 13 - age * .55) + .03 * Math.sin(u * TURN * 7 - v * 21 + age * .4);
            return AbyssWater.around(axis(v, age, growth), wide(v, growth) * ridge, a);
        };
        Vec3 toward = water.eye.subtract(center).multiply(1, 0, 1).normalize();
        AbyssWater.Patch inner = (u, v) -> AbyssWater.around(axis(v, age, growth), wide(v, growth) * .66, u * TURN + v * 4.2);
        AbyssWater.Field body = (u, v) -> growth * AbyssWater.ease((1.02 - v) * 7);
        water.sheet(32, 18, inner, AbyssWater.WATER.tint(AbyssWater.ABYSS, AbyssWater.TEAL).tile(8, 7).flow(-.09, -.05).dense(.62, .90), body);
        water.sheet(48, 26, outer, AbyssWater.WATER.tint(AbyssWater.DEEP, AbyssWater.SHALLOW).tile(10, 9).flow(-.075, -.035).dense(.40, .94).lit(.8), body);
        // Foam climbs around it in long torn bands. The far side is only guessed through the water.
        for (int band = 0; band < 4; band++) {
            double phase = band / 4.0 - age * .036;
            for (int half = -1; half < 2; half += 2) {
                int turn = half;
                water.lace(48, (u, v) -> outer.at(phase + u * 1.05, Mth.clamp(.02 + .95 * u + turn * v * (.035 + .05 * u) * (.7 + .4 * Math.sin(u * 23)), 0, 1)), 15, -.06, (u, v) -> {
                    double a = (phase + u * 1.05) * TURN + (.02 + .95 * u) * 2.6;
                    double near = Math.cos(a) * toward.x + Math.sin(a) * toward.z;
                    return growth * AbyssWater.ease(u * 8) * AbyssWater.ease((1 - u) * 5) * (.14 + .80 * AbyssWater.ease(near * 2 + .5)) * (.72 + .28 * Math.sin(u * 17 + phase * 9));
                });
            }
        }
        water.lace(56, (u, v) -> outer.at(u, .985).add(0, growth * (.35 + .5 * Math.sin(u * TURN * 6 - age * .5) * .5 - 1.5 * v), 0), 24, -.10, (u, v) -> growth);
        water.lace(56, (u, v) -> AbyssWater.around(axis(1, age, growth).add(0, .25 * growth, 0), wide(1, growth) * (1 + .16 * v), u * TURN), 24, -.10, (u, v) -> growth);
        // Whatever it tears from the sea turns with it.
        for (int i = 0; i < 46; i++) {
            double t = Mth.frac(age * .014 * (.7 + .6 * AbyssWater.noise(i)) + AbyssWater.noise(i + 50)), a = i * AbyssWater.GOLDEN - age * (.36 - .16 * t);
            Vec3 p = AbyssWater.around(axis(t, age, growth), wide(t, growth) * (1.05 + .35 * AbyssWater.noise(i + 7)), a);
            water.sprite(p, growth * (.10 + .16 * AbyssWater.noise(i + 3)), i % 3 == 0 ? AbyssWater.BUBBLE : AbyssWater.DROP, i % 2 == 0 ? AbyssWater.FOAM : AbyssWater.SHALLOW, growth * AbyssWater.hill(t) * 1.6);
        }
        for (int i = 0; i < 14; i++) {
            double a = i * TURN / 14 - age * .10, t = Mth.frac(age * .02 + i * .31);
            Vec3 p = AbyssWater.around(axis(1, age, growth).add(0, (.4 + 1.6 * t) * growth, 0), wide(1, growth) * (.9 + .35 * t), a);
            water.sprite(p, growth * (1.0 + 1.3 * t), AbyssWater.VAPOUR, AbyssWater.FOAM, growth * AbyssWater.hill(t) * .42);
        }
    }

    /** What is caught inside: the light of the abyss and the eels that hunt in it. */
    private void heart(AbyssWater water, float age, float growth) {
        for (int i = 0; i < 5; i++) {
            double v = .12 + .19 * i, beat = .7 + .3 * Math.sin(age * .3 - i * 1.1);
            water.glow(axis(v, age, growth), wide(v, growth) * 1.15, i % 2 == 0 ? AbyssWater.SHALLOW : AbyssWater.LUMEN, growth * beat * .55);
        }
        for (int i = 0; i < 4; i++) {
            double base = .16 + .19 * i, phase = i * 1.9;
            AbyssLife.eel(water, t -> {
                double h = Mth.clamp(base + .05 * Math.sin(age * .1 + phase) - .055 * t + .012 * Math.sin(t * 10 - age * .6), .01, 1), r = wide(h, growth);
                return AbyssWater.around(axis(h, age, growth), r * 1.06, phase - age * .24 + t * 3.1 * growth / Math.max(.4, r));
            }, .20 * growth, age, growth);
        }
    }

    private void ground(AbyssWater water, float age, float growth) {
        double radius = AbyssalVortex.RADIUS * growth;
        Vec3 floor = center.add(0, .05, 0);
        water.seal(floor, EAST, SOUTH, radius * .98, -age * .035, growth);
        // Water that rushes over the floor towards the foot of the spout.
        AbyssWater.Patch pool = (u, v) -> {
            double r = Mth.lerp(v, radius, 1.4 * growth), a = u * TURN - age * .05 - v * v * 1.8;
            return AbyssWater.around(floor.add(0, .05 + growth * (.10 * Math.sin(u * TURN * 6 + v * 8 + age * .3) * (1 - v) + .9 * v * v * v), 0), r, a);
        };
        water.sheet(56, 8, pool, AbyssWater.WATER.tile(14, 3).flow(-.03, .05).dense(.34, .85).lit(.7), (u, v) -> growth * AbyssWater.ease(v * 5));
        for (int arm = 0; arm < 7; arm++) {
            double phase = arm / 7.0;
            for (int half = -1; half < 2; half += 2) {
                int turn = half;
                water.lace(18, (u, v) -> pool.at(phase + u * .16 + turn * v * .035 * (1 + .4 * Math.sin(u * 19 + phase * 30)), u).add(0, .05, 0), 5, .05, (u, v) -> growth * .85 * AbyssWater.ease(u * 3));
            }
        }
        water.ripple(floor.add(0, .04, 0), UP, radius * (1 - .8 * Mth.frac(age * .045)), 1.1, growth * AbyssWater.hill(Mth.frac(age * .045)) * .9);
        water.ripple(floor.add(0, .05, 0), UP, radius, .9, growth);
        for (int i = 0; i < 9; i++) {
            double t = Mth.frac(age * .05 + i / 9.0);
            water.sprite(AbyssWater.around(floor.add(0, .4 + 1.2 * t, 0), growth * (2.7 + 1.4 * t), i * 2.1 - age * .2), growth * (.7 + .8 * t), AbyssWater.VAPOUR, AbyssWater.FOAM, growth * AbyssWater.hill(t) * .5);
        }
    }

    /** The spout falls in on itself and the ground gives the water back. */
    private void geyser(AbyssWater water, float elapsed) {
        double t = Mth.clamp(elapsed / 10, 0, 1), fade = 1 - AbyssWater.ease((t - .45) / .55);
        Vec3 floor = center.add(0, .08, 0);
        water.crown(floor, UP, AbyssalVortex.IMPLOSION_RADIUS, 5.2, elapsed + .4, 11, 4, 1);
        water.crown(floor, UP, AbyssalVortex.IMPLOSION_RADIUS * .5, 9, elapsed - .5, 10, 9, .95);
        water.ripple(floor, UP, .4 + (AbyssalVortex.IMPLOSION_RADIUS + 1.2) * AbyssWater.out(t), 1.6, 1 - t);
        water.spout(floor, 1.05 * (1 - .45 * t), 11.5 * AbyssWater.out(t * 1.4), elapsed, fade, 4);
        water.glow(floor.add(0, 1.5, 0), 4.5 * (1 - t), AbyssWater.LUMEN, 1 - t);
        water.spray(floor.add(0, 1, 0), UP, 48, .62, 1.2, elapsed, 11, .17, 3);
    }
}
