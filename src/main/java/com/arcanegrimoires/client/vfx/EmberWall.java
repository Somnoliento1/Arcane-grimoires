package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.FireSpells;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** A rampart of live coals. It climbs out of the ground from the center and finally crumbles into ash. */
final class EmberWall {
    static final int FLASH_TICKS = 13;
    /** Purely visual collapse that starts once the wall stops burning and blocking. */
    static final int CRUMBLE_TICKS = 18;
    private static final int COLUMNS = 9, ROWS = 4;
    private static final double BLOCK = .44, HEIGHT = 3;

    private final Vec3 base, front, across;

    EmberWall(ArcaneVisuals.SpellCue cue) {
        base = cue.target();
        front = normal(cue.facing());
        across = front.cross(UP);
    }

    void render(AshFire ash, float age) {
        double ruin = age - FireSpells.WALL_TICKS;
        if (ruin >= CRUMBLE_TICKS) { return; }
        double life = 1 - smooth((ruin + 3) / 8), rest = 1 - Mth.clamp(ruin / CRUMBLE_TICKS, 0, 1);
        double opening = ease((age + .4) / 4);
        fissure(ash, age, opening, rest);
        smoke(ash, age, ruin, rest);
        coals(ash, age, ruin);
        if (life > .01) { flames(ash, age, life); }
        embers(ash, age, life);
    }

    private void fissure(AshFire ash, float age, double opening, double rest) {
        double heat = (.86 + .10 * Math.sin(age * .21)) * rest;
        Vec3 last = null;
        for (int cut = 0; cut <= 16; cut++) {
            double x = (cut / 8.0 - 1) * 2.1 * opening;
            Vec3 next = local(x, .018, Math.sin(cut * 3.66) * .09 + Math.sin(cut * 1.51) * .07);
            if (last != null) {
                double taper = 1 - .82 * Math.pow(Math.abs(cut - .5 - 8) / 8, 3);
                ash.fracture(last, next, UP, .26 * taper, heat, rest);
                if (cut % 3 == 1 && cut > 2 && cut < 15) {
                    double hand = cut % 2 == 0 ? 1 : -1, reach = (.45 + .4 * noise(cut)) * opening;
                    Vec3 elbow = next.add(front.scale(hand * reach * .55)).add(across.scale(.16 * signed(cut + 3)));
                    ash.fracture(next, elbow, UP, .08, heat * .85, rest);
                    ash.fracture(elbow, elbow.add(front.scale(hand * reach * .5)).add(across.scale(.22 * signed(cut + 7))), UP,
                            .04, heat * .62, rest);
                }
            }
            last = next;
        }
        double surge = 1 - smooth((age - 2) / 10);
        ash.shock(base.add(0, .05, 0), across, front, .3 + 2.7 * ease(age / 9), .8, .64, surge);
        ash.seal(base.add(0, .035, 0), across, front, 1.15 * opening, age * 1.2, (.30 + .6 * surge) * rest);
    }

    private double top(int column) { return .56 + .44 * noise(column * 5 + 2) - .10 * Math.abs(column - (COLUMNS - 1) * .5) / 4; }

    private void coals(AshFire ash, float age, double ruin) {
        for (int column = 0; column < COLUMNS; column++) {
            double x = (column / (COLUMNS - 1.0) - .5) * 3.62;
            double delay = Math.abs(x) * 1.5;
            double rise = overshoot((age - delay) / 7);
            int blocks = Math.max(2, (int) Math.round(ROWS * top(column)));
            for (int row = 0; row < blocks; row++) {
                int id = column * 13 + row * 5;
                double size = BLOCK * (1.05 - .10 * row) * (.88 + .22 * noise(id));
                double height = (row + .42) * BLOCK * .96 - (1 - rise) * (blocks + .6) * BLOCK;
                double pulse = .5 + .5 * Math.sin(age * .13 + x * 1.7 - row * .9);
                double warmth = .44 + .20 * pulse + .30 * (1 - smooth((age - 5) / 16)) - row * .03;
                Vec3 at = local(x + .05 * signed(id + 1), height, .11 * signed(id + 2));
                double turn = .32 * signed(id + 3), roll = .10 * signed(id + 4), scale = 1;
                if (ruin > 0) {
                    double loose = Math.max(0, ruin - (blocks - row) * 1.1 - noise(id) * 2);
                    Vec3 push = front.scale(signed(id + 8) * .075).add(across.scale(signed(id + 9) * .035)).add(0, .03, 0);
                    at = fall(at, push, loose, .021);
                    at = new Vec3(at.x, Math.max(base.y + size * .3, at.y), at.z);
                    roll += loose * .17 * signed(id + 6);
                    warmth *= 1 - .055 * ruin;
                    scale = 1 - smooth((ruin - 7 - 3 * noise(id)) / 8);
                }
                if (height < -size || scale < .03) { continue; }
                Vec3 x1 = across.scale(Math.cos(turn)).add(front.scale(Math.sin(turn)));
                Vec3 z0 = across.scale(-Math.sin(turn)).add(front.scale(Math.cos(turn)));
                Vec3 xAxis = x1.scale(Math.cos(roll)).add(UP.scale(Math.sin(roll)));
                Vec3 yAxis = x1.scale(-Math.sin(roll)).add(UP.scale(Math.cos(roll)));
                double half = size * .5 * scale;
                ash.block(at, xAxis, yAxis, z0, half, half, half * .86, id, warmth, 3);
            }
        }
    }

    private void flames(AshFire ash, float age, double life) {
        boolean close = base.distanceToSqr(ash.eye) < 26 * 26;
        int count = close ? 13 : 8;
        for (int layer = 0; layer < 3; layer++) {
            for (int i = 0; i < count; i++) {
                int id = layer * 31 + i;
                double x = ((i + .5) / count - .5) * 3.8 + .10 * signed(id);
                double rise = ease((age - Math.abs(x) * 1.5 - layer) / 8) * life;
                double burst = 1 + .35 * (1 - smooth((age - 4) / 10));
                double depth = (layer - 1) * .25;
                double foot = layer == 1 ? .55 : .02;
                double height = layer == 1 ? HEIGHT - .75 : (1.35 + .8 * noise(id + 4));
                height *= .74 + .26 * Math.sin(age * .11 + id * 1.9);
                ash.tongue(local(x, foot, depth), UP.add(front.scale(depth * .35)), height * rise * burst,
                        layer == 1 ? .62 : .44, id, age, layer == 1 ? .82 : .95, (layer == 1 ? .74 : .82) * Math.min(1, rise * 1.5));
            }
        }
    }

    private void smoke(AshFire ash, float age, double ruin, double rest) {
        double arrive = ease((age - 4) / 10);
        for (int i = 0; i < 9; i++) {
            double phase = Mth.frac(age * .021 + i * .618);
            Vec3 at = local(signed(i + 3) * 1.8 + .3 * Math.sin(age * .05 + i), 2.2 + 1.9 * phase, signed(i + 9) * .3);
            ash.puff(at, .28 + .42 * phase, i, .32 * (1 - phase * 2), .40 * Math.sin(Math.PI * phase) * arrive * rest);
        }
        if (ruin > 0) {
            double spread = ease(ruin / 12);
            for (int i = 0; i < 14; i++) {
                Vec3 at = local((i / 13.0 - .5) * 4.2, .25 + ruin * .035 * (1 + noise(i)), signed(i + 30) * 1.1 * spread);
                ash.puff(at, .32 + .5 * spread, i + 40, .5 - ruin * .07, .62 * rest * Math.min(1, ruin * .4));
            }
        }
    }

    private void embers(AshFire ash, float age, double life) {
        for (int i = 0; i < 30; i++) {
            double span = 20 + i * 7 % 15, elapsed = age - i * .5;
            if (elapsed < 0) { continue; }
            double progress = Mth.frac(elapsed / span);
            double sway = Math.sin(age * .13 + i * 3.91);
            Vec3 at = local(-1.95 + 3.9 * noise(i + 11) + progress * sway * .5, .4 + progress * 3.7, progress * (.6 * signed(i) + .25 * sway));
            double alpha = life * Math.pow(Math.sin(progress * Math.PI), .6);
            if (i % 3 == 0) { ash.flake(at, .06 * alpha, i, age * 1.6, .95 - progress * 1.5); }
            else { ash.ember(at, .030, .92 - .5 * progress, alpha); }
        }
    }

    /** An arrow burning up against the wall. */
    static void flash(AshFire ash, Vec3 point, Vec3 facing, float age) {
        double t = age / FLASH_TICKS, bloom = ease(t * 1.8), fade = 1 - smooth(t * 1.4), rest = 1 - t;
        Vec3 forward = normal(facing), across = forward.cross(UP);
        for (int i = 0; i < 3; i++) {
            ash.puff(point.add(across.scale(signed(i) * .3)).add(0, .1 + age * .03 + i * .1, 0), .12 + .2 * bloom, i, .7 - t, .5 * rest);
        }
        ash.shock(point, across, UP, .10 + .62 * bloom, .30, .72, fade);
        for (int i = 0; i < 7; i++) {
            ash.tongue(point, ArcaneMesh.radial(Vec3.ZERO, across, UP, 1, i * TURN / 7 + .4), .2 + .4 * bloom, .13 * fade + .01, i,
                    age * 2, 1, fade);
        }
        ash.glow(point, .3 + .2 * bloom, .95, fade * fade);
        for (int i = 0; i < 7; i++) {
            Vec3 speed = ArcaneMesh.radial(Vec3.ZERO, across, UP, .03 + .05 * noise(i), i * GOLDEN).add(forward.scale(signed(i + 4) * .03));
            ash.flake(fall(point, speed, age, .005), .055 * rest, i, age * 3, rest);
        }
    }

    private static double overshoot(double value) {
        double t = Mth.clamp(value, 0, 1) - 1;
        return 1 + 2.4 * t * t * t + 1.4 * t * t;
    }

    private Vec3 local(double x, double y, double z) { return base.add(across.scale(x)).add(front.scale(z)).add(0, y, 0); }

    private static Vec3 normal(Vec3 direction) {
        Vec3 horizontal = direction.multiply(1, 0, 1).normalize();
        return horizontal.lengthSqr() < .5 ? SOUTH : horizontal;
    }
}
