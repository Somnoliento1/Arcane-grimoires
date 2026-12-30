package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;

/**
 * Salto Sísmico: the landing lifts the ground into a ring that rolls outwards over the terrain. The caster's pillars it
 * reaches burst, and the quake stays where each of them stood.
 */
public final class SeismicLeap {
    /** The ring is cut into sectors that climb and fall with the ground on their own. */
    public static final int SECTORS = 24, STEPS = 20, QUAKE_TICKS = 100, PULSE = 20;
    public static final double STRIDE = .45, REACH = STEPS * STRIDE, QUAKE_RADIUS = 3.5;
    static final float WAVE_DAMAGE = 6, QUAKE_DAMAGE = 3;
    private static final double CLIMB = 1.05, DROP = 3;

    private SeismicLeap() {}

    public static void cast(Cast c) {
        if (!c.player.onGround()) {
            c.fail("message.arcane_grimoires.ground");
            return;
        }
        Vec3 from = c.player.position();
        c.move(c.player, c.forward.scale(0.27).add(0, 0.92, 0));
        var stone = Pillars.rock(c.level, BlockPos.containing(from).below());
        StoneCue.send(c, Kind.ECHO, c.visualSequence, from, new Vec3(2, 0, 0), stone, 0, 0);
        Pillars.dust(c.level, stone, from.add(0, .8, 0), 30, .35);
        c.sound(SoundEvents.DEEPSLATE_BREAK, from, 1, 0.7F);
        c.later(90, age -> {
            if (age < 5 || !c.player.onGround()) {
                c.player.resetFallDistance();
                return true;
            }
            land(c, c.player.position());
            return false;
        });
    }

    private static void land(Cast c, Vec3 center) {
        var level = c.level;
        var stone = Pillars.rock(level, BlockPos.containing(center).below());
        double[][] ground = trace(level, center);
        StoneCue.send(c, Kind.WAVE, c.visualSequence, center, Vec3.ZERO, stone, 0, 0);
        c.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 1, 0.6F);
        c.sound(SoundEvents.DEEPSLATE_BREAK, center, 1.6F, 0.5F);
        Pillars.dust(level, stone, center.add(0, .9, 0), 40, .4);
        var struck = new HashSet<Integer>();
        c.later(STEPS + 1, age -> {
            double front = age * STRIDE;
            for (var pillar : Pillars.near(c.player, center, front + .6)) {
                if (!swept(ground, center, pillar.foot(), 2)) { continue; }
                Pillars.detonate(c, pillar, StoneHammer.ECHO_DAMAGE, StoneHammer.ECHO_RADIUS);
                quake(c, pillar);
            }
            for (var hit : c.enemies(center, front + .6)) {
                if (struck.contains(hit.getId()) || !swept(ground, center, hit.position(), 2)) { continue; }
                struck.add(hit.getId());
                c.damage(hit, WAVE_DAMAGE);
                c.push(hit, Pillars.outward(center, hit, c.forward).scale(.35).add(0, .42, 0));
                hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 90, 2));
            }
            if (age % 2 == 0) { spray(c, center, ground, age); }
            if (age % 5 == 2) { c.sound(SoundEvents.ROOTED_DIRT_BREAK, center, 1.6F, .5F + age * .01F); }
            return true;
        });
    }

    /** Earth torn loose along the front, in the colours of whatever it is rolling over. */
    private static void spray(Cast c, Vec3 center, double[][] ground, int step) {
        for (int sector = (step / 2) % 2; sector < SECTORS; sector += 2) {
            double y = ground[sector][step];
            if (Double.isNaN(y)) { continue; }
            Vec3 at = point(center, sector, step, y);
            Pillars.dust(c.level, c.level.getBlockState(BlockPos.containing(at.x, y - .5, at.z)), at.add(0, .8, 0), 3, .25);
        }
    }

    /** The quake that stays where a pillar stood: it shakes, hurts and slows whoever remains on top of it. */
    private static void quake(Cast c, Pillars.Pillar pillar) {
        Vec3 heart = pillar.foot();
        // The first jolt waits for the invulnerability left by the blast to end.
        c.later(QUAKE_TICKS + 1, age -> {
            if (age % PULSE == 0) {
                int left = QUAKE_TICKS - age;
                StoneCue.send(c, Kind.QUAKE, pillar.id, heart, new Vec3(QUAKE_RADIUS, 0, 0), pillar.stone, left, 0);
                if (age > 0) { jolt(c, pillar, heart); }
            }
            if (age % 4 == 0) {
                double angle = age * 2.4, r = QUAKE_RADIUS * (.25 + .7 * (age % 7) / 7);
                Pillars.dust(c.level, pillar.stone, heart.add(Math.cos(angle) * r, .6, Math.sin(angle) * r), 6, .22);
            }
            if (age % 10 == 0) { c.sound(SoundEvents.DEEPSLATE_STEP, heart, 1.4F, .5F); }
            return true;
        });
    }

    private static void jolt(Cast c, Pillars.Pillar pillar, Vec3 heart) {
        c.sound(SoundEvents.DEEPSLATE_BREAK, heart, 1.1F, .55F);
        Pillars.dust(c.level, pillar.stone, heart.add(0, 1, 0), 26, .6);
        for (var hit : c.enemies(heart, QUAKE_RADIUS)) {
            if (Math.abs(hit.getY() - heart.y) > 2) { continue; }
            c.damage(hit, QUAKE_DAMAGE);
            c.push(hit, new Vec3(0, .16, 0));
            hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
        }
    }

    /** Whether the wave really rolls past a point instead of being stopped by a wall or a cliff on the way. */
    static boolean swept(double[][] ground, Vec3 center, Vec3 at, double above) {
        double dx = at.x - center.x, dz = at.z - center.z, distance = Math.sqrt(dx * dx + dz * dz);
        int sector = Math.floorMod((int) Math.round(Math.atan2(dz, dx) / (Math.PI * 2) * SECTORS), SECTORS);
        double y = ground[sector][Math.min(STEPS, (int) Math.round(distance / STRIDE))];
        return !Double.isNaN(y) && at.y - y < above && at.y - y > -1.6;
    }

    public static Vec3 point(Vec3 center, int sector, double step, double y) {
        double angle = sector * Math.PI * 2 / SECTORS;
        return new Vec3(center.x + Math.cos(angle) * step * STRIDE, y, center.z + Math.sin(angle) * step * STRIDE);
    }

    /** Height of the ground under every sector at every step, or NaN from the point where a wall or a cliff stops it. */
    public static double[][] trace(BlockGetter level, Vec3 center) {
        var ground = new double[SECTORS][STEPS + 1];
        for (int sector = 0; sector < SECTORS; sector++) {
            double y = center.y;
            for (int step = 0; step <= STEPS; step++) {
                if (!Double.isNaN(y)) {
                    Vec3 at = point(center, sector, step, y);
                    y = surface(level, at.x, y, at.z);
                }
                ground[sector][step] = y;
            }
        }
        return ground;
    }

    /** The floor the wave can roll onto from a height: one block up or a few down. */
    public static double surface(BlockGetter level, double x, double y, double z) {
        for (int pos = (int) Math.floor(y + CLIMB); pos >= Math.floor(y - DROP) - 1; pos--) {
            double top = top(level, BlockPos.containing(x, pos, z));
            if (top <= 0) { continue; }
            return pos + top > y + CLIMB || pos + top < y - DROP ? Double.NaN : pos + top;
        }
        return Double.NaN;
    }

    /** The pillars themselves do not hold the wave back. */
    private static double top(BlockGetter level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.is(Blocks.BARRIER)) { return 0; }
        return Math.max(0, state.getCollisionShape(level, pos).max(Direction.Axis.Y));
    }
}
