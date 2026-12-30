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
    private static final int ROWS = 16;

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

    void render(TideBlocks water, int tick, float partial) {
        float age = age(tick + partial);
        if (age < 0 || age >= AbyssalVortex.DURATION || center.distanceToSqr(water.eye) > 84 * 84) { return; }
        water.lightAt(center.add(0, 4, 0));
        float growth = growth(age);
        if (growth > .008F) {
            ground(water, age, growth);
            funnel(water, age, growth);
        }
        if (age >= AbyssalVortex.IMPLODE_TICK) { geyser(water, age - AbyssalVortex.IMPLODE_TICK); }
    }

    /** The axis bends like a waterspout. */
    private Vec3 axis(double v, float age, double growth) {
        double bend = Math.sin(Math.PI * Math.min(1, v * .8)) * 1.1 * growth;
        return center.add(Math.cos(age * .11 + v * 2.2) * bend, HEIGHT * v * growth, Math.sin(age * .11 + v * 2.2) * bend);
    }

    private static double wide(double v, double growth) { return growth * (1.5 + 1.0 * Math.exp(-v * 14) + 1.6 * v + 5.4 * Math.pow(v, 3.2)); }

    /** Rings of blocks of water, one over the other. The low ones turn faster, and lines of foam climb around them. */
    private void funnel(TideBlocks water, float age, float growth) {
        int step = TideBlocks.beat(age, 2);
        double block = Math.max(.25, growth);
        for (int j = 0; j < ROWS; j++) {
            double v = (j + .5) / ROWS, radius = wide(v, growth), spin = age * (.30 - .20 * v) - j * .35, next = wide(v + 1.0 / ROWS, growth) - radius;
            int row = j;
            water.wheel(axis(v, age, growth), radius + Math.max(0, next) * .25, Math.max(.55 * block, next + .25), block * (HEIGHT / ROWS) * 1.02, block, spin, (i, y, count) -> {
                double turn = i / (double) count;
                // Some are missing, and not always the same ones.
                if (TideBlocks.noise(i, row, step / 3) < .10) { return null; }
                double stripe = Mth.frac(turn * 2 + row * .11);
                if (stripe < .16 || row == ROWS - 1 && i % 2 == 0) { return TideBlocks.FOAM; }
                return (stripe < .45 ? TideBlocks.PALE : stripe < .8 ? TideBlocks.WATER : TideBlocks.DARK).fade(.92);
            });
        }
        // The rim throws blocks out, and the spout carries what it tears from the ground.
        for (int i = 0; i < 18; i++) {
            double t = Mth.frac(age * .045 + i * .37), a = i * AbyssWater.GOLDEN + age * .10;
            Vec3 p = AbyssWater.around(axis(1, age, growth).add(0, growth * (.5 + 2.4 * t - 3.4 * t * t), 0), wide(1, growth) * (1 + .55 * t), a);
            water.cube(p, a + age * .1, .55 * growth * (1 - .75 * Math.floor(t * 4) / 4), i % 3 == 0 ? TideBlocks.WATER : TideBlocks.FOAM);
        }
        for (int i = 0; i < 40; i++) {
            double t = Mth.frac(age * .014 * (.7 + .6 * AbyssWater.noise(i)) + AbyssWater.noise(i + 50)), a = i * AbyssWater.GOLDEN + age * (.32 - .18 * t);
            Vec3 p = AbyssWater.around(axis(t, age, growth), wide(t, growth) * (1.16 + .35 * AbyssWater.noise(i + 7)), a);
            if (i % 4 == 0) { water.particle(p, .28 * growth, TideBlocks.BUBBLE, TideBlocks.WHITE, 1); } else {
                water.cube(p, a * 2, growth * (.14 + .22 * AbyssWater.noise(i + 3)), i % 8 == 1 ? TideBlocks.LIGHT : i % 2 == 0 ? TideBlocks.FOAM : TideBlocks.PALE);
            }
        }
    }

    /** The floor becomes water that runs in steps towards the foot of the spout, with arms of foam on it. */
    private void ground(TideBlocks water, float age, float growth) {
        double radius = AbyssalVortex.RADIUS * growth;
        int step = TideBlocks.beat(age, 2);
        water.pool(center, radius, TideBlocks.WATER.fade(.95), (x, z) -> {
            double r = Math.sqrt(x * x + z * z);
            return .125 + .0625 * Math.round(1.4 * Math.sin(r * 1.7 + step * .5)) + (r < 3.2 * growth ? .3 : 0) + (r > radius - 1.1 ? .125 : 0);
        }, (x, z) -> {
            double r = Math.sqrt(x * x + z * z);
            return r > radius - 1.1 || Mth.frac((Math.atan2(z, x) + r * .42 - step * .16) / TURN * 4) < .26 ? 1 : 0;
        });
        water.seal(center.add(0, .55, 0), EAST, SOUTH, radius * .98, age * .05, 1);
        for (int i = 0; i < 12; i++) {
            double t = Mth.frac(age * .06 + i / 12.0), a = i * 2.1 + age * .24;
            water.cube(AbyssWater.around(center.add(0, .35 + 1.5 * t - 1.6 * t * t, 0), growth * (2.4 + 2.2 * t), a), a, .5 * growth * (1 - .75 * Math.floor(t * 4) / 4), i % 2 == 0 ? TideBlocks.FOAM : TideBlocks.PALE);
        }
    }

    /** The spout falls in on itself and the ground gives the water back. */
    private void geyser(TideBlocks water, float elapsed) {
        double t = Mth.clamp(elapsed / 10, 0, 1);
        water.crown(center, AbyssalVortex.IMPLOSION_RADIUS, 5.2, elapsed + .4, 11, .75, 4);
        water.crown(center, AbyssalVortex.IMPLOSION_RADIUS * .5, 8, elapsed - .5, 10, .75, 9);
        water.ring(center.add(0, .04, 0), EAST, SOUTH, .4 + (AbyssalVortex.IMPLOSION_RADIUS + 1.2) * AbyssWater.out(t), 1.8, .5, .9 - .8 * t, TideBlocks.FOAM, 4);
        water.geyser(center, 1.05 * (1 - .45 * t), 12 * AbyssWater.out(t * 1.6) * (1 - AbyssWater.in((t - .5) / .5)), elapsed, .75, 1, 4);
        water.scatter(center.add(0, 1, 0), UP, 48, .72, 1.2, elapsed, 11, .5, 3);
    }
}
