package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.SolarPillar;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** A small sun is forged above six seals and then poured down through them. */
final class SolarPillarView {
    /** Smoke and falling ash that outlive the spell; the damage is over by then. */
    private static final int AFTERMATH_TICKS = 34;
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

    /** The spell ended normally: only the smoke is left. */
    void expire(int tick) {
        if (phase(confirmedAge) != 2) {
            confirmedAge = SolarPillar.DURATION;
            syncTick = tick;
        }
        lastPacket = tick;
    }

    boolean stale(int tick) {
        int elapsed = tick - syncTick + confirmedAge;
        return tick - lastPacket > 34 + AFTERMATH_TICKS || phase(confirmedAge) != 2 && tick - lastPacket > 34
                || elapsed >= SolarPillar.DURATION + AFTERMATH_TICKS;
    }

    private float visualAge(float tick) {
        return phase(confirmedAge) == 2 ? confirmedAge + Math.max(0, tick - syncTick) : age(tick);
    }

    private static int phase(int age) {
        return age < SolarPillar.CHARGE_TICKS ? 0 : age < SolarPillar.COLLAPSE_TICK ? 1 : 2;
    }

    void render(AshFire ash, float tick) { paint(ash, visualAge(tick)); }

    void paint(AshFire ash, float age) {
        if (ash.eye.distanceToSqr(center) > 96 * 96) { return; }
        float release = age - SolarPillar.CHARGE_TICKS, collapse = age - SolarPillar.COLLAPSE_TICK;
        for (int ring = 0; ring < SolarPillar.RINGS; ring++) {
            float sealAge = age - SolarPillar.FIRST_SEAL - ring * SolarPillar.SEAL_INTERVAL;
            double fall = Math.pow(Mth.clamp((collapse - (SolarPillar.RINGS - ring) * .35) / 7.5, 0, 1), 2);
            if (sealAge > 0 && fall < .98) { seal(ash, ring, age, sealAge, fall, release); }
        }
        if (release < 0) {
            sun(ash, age, 1);
            forge(ash, age);
            omen(ash, age);
        } else if (collapse < 0) {
            sun(ash, age, 1);
            pillar(ash, release, 1);
        } else {
            double thin = 1 - smooth(collapse / 4);
            if (thin > .01) {
                sun(ash, age, thin);
                pillar(ash, release, thin);
            }
            detonation(ash, collapse);
        }
    }

    private static double sunRadius(float age) {
        double grown = .35 + 1.75 * smooth(age / (SolarPillar.CHARGE_TICKS - 20.0));
        double swallow = smooth((age - SolarPillar.CHARGE_TICKS + 14) / 13), burst = ease((age - SolarPillar.CHARGE_TICKS) / 4);
        return grown * (1 - .58 * swallow) + 2.0 * burst;
    }

    /** Strength of the beat that each new seal sends through the whole construction. */
    private static double pulse(float age) {
        float since = age - SolarPillar.FIRST_SEAL;
        return since < 0 || since > SolarPillar.SEAL_INTERVAL * SolarPillar.RINGS ? 0
                : 1 - smooth((since % SolarPillar.SEAL_INTERVAL) / 12);
    }

    private void sun(AshFire ash, float age, double presence) {
        double arrive = ease(age / 14) * presence, beat = pulse(age);
        double radius = sunRadius(age) * arrive * (1 + .12 * beat);
        Vec3 at = center.add(0, SolarPillar.ringHeight(0) + 3.1, 0);
        double charge = Mth.clamp(age / SolarPillar.CHARGE_TICKS, 0, 1);
        ash.glow(at, radius * 3.1, .62, .66 * arrive);
        ash.corona(at, radius, 1, 18, radius * (.75 + .5 * charge), age, .82, .90 * arrive);
        ash.star(at, radius, 1, age, .52 * (1 - charge * 1.25), .70 + .28 * charge, 1, 14);
        for (int arc = 0; arc < 5; arc++) {
            double turn = arc * TURN / 5 + age * .021, tilt = signed(arc) * .7, span = .85 + .3 * noise(arc + 2);
            Vec3 u = new Vec3(Math.cos(turn), tilt, Math.sin(turn)).normalize(), v = perpendicular(u);
            ash.strip(t -> ArcaneMesh.radial(at, u, v, radius * (1 + .55 * Math.sin(t * Math.PI)), (t - .5) * span * 2), 10,
                    t -> radius * .17 * (.5 + Math.sin(t * Math.PI)), t -> .72 - .2 * Math.sin(t * Math.PI), t -> .9 * arrive);
        }
    }

    private void seal(AshFire ash, int ring, float age, float sealAge, double fall, float release) {
        double opening = ease(sealAge / 15), lively = release >= 0 ? 1 : .62 + .38 * (1 - smooth(sealAge / 20));
        double height = SolarPillar.ringHeight(ring) * (1 - fall) + .15 * Math.sin(age * .09 + ring) * (1 - fall);
        double radius = (6.25 - ring * .87) * (.30 + .70 * opening) * (1 - .80 * fall);
        double spin = age * (ring % 2 == 0 ? 2.1 : -2.55) * (release >= 0 ? 1.8 : 1) + ring * 26, alpha = opening * (1 - fall);
        Vec3 at = center.add(0, height, 0);
        ash.seal(at, EAST, SOUTH, radius, spin, alpha);
        ash.shock(at, EAST, SOUTH, radius * 1.02, .55 + .25 * lively, .60 + .10 * lively, alpha * (.45 + .4 * lively));
        double strike = 1 - smooth(sealAge / 16);
        if (strike > .01) { ash.shock(at, EAST, SOUTH, radius + 2.2 * (1 - strike), .7, .72, strike); }
        int flames = 17 - ring;
        for (int i = 0; i < flames; i++) {
            double angle = i * TURN / flames + spin * .037;
            Vec3 out = ArcaneMesh.radial(Vec3.ZERO, EAST, SOUTH, 1, angle);
            Vec3 lean = out.scale(.55).add(ArcaneMesh.radial(Vec3.ZERO, EAST, SOUTH, ring % 2 == 0 ? -.6 : .6, angle + TURN / 4)).add(0, .85, 0);
            ash.tongue(at.add(out.scale(radius)), lean, (.60 + .55 * noise(i + ring * 9)) * (.75 + .7 * lively) * alpha, .40, i + ring * 20, age, .80, .85 * alpha);
        }
        for (int i = 0; i < 6; i++) {
            Vec3 coal = ArcaneMesh.radial(at, EAST, SOUTH, radius * 1.09, i * TURN / 6 - spin * .022)
                    .add(0, .13 * Math.sin(age * .12 + i * 2) - fall * noise(i) * 2, 0);
            ash.slag(coal, .42 * alpha, i + ring * 7, age * .05 + i, .42 + .42 * lively);
        }
    }

    /** Fire drawn upwards through the seals to feed the sun. */
    private void forge(AshFire ash, float age) {
        double power = Mth.clamp(age / SolarPillar.CHARGE_TICKS, 0, 1), beat = pulse(age);
        double top = SolarPillar.ringHeight(0) + 3.1, hush = 1 - smooth((age - SolarPillar.CHARGE_TICKS + 12) / 11);
        int streams = 2 + (int) (power * 4);
        for (int i = 0; i < streams; i++) {
            double lowest = Math.max(0, top - 3 - 18.5 * power);
            double turn = i * TURN / streams + age * .045;
            ash.strip(t -> ArcaneMesh.radial(center.add(0, Mth.lerp(t, lowest, top), 0), EAST, SOUTH,
                            (2.5 - .9 * power) * Math.sin(Math.PI * (.12 + .86 * t)), turn + t * 8.5), 26,
                    t -> (.20 + .22 * power + .16 * beat) * (.4 + .8 * t), t -> .40 + .34 * t + .12 * Math.sin(t * 20 - age * .5),
                    t -> hush * (.34 + .56 * power) * Math.min(1, Math.min(t * 5, (1 - t) * 9)));
        }
        for (int i = 0; i < 16 + power * 40; i++) {
            double life = Mth.frac(age * (.012 + .006 * noise(i)) + noise(i + 200)), pull = 1 - life;
            Vec3 at = ArcaneMesh.radial(center.add(0, .2 + (top - .2) * Math.pow(life, 1.25), 0), EAST, SOUTH,
                    5.8 * Math.pow(pull, .8) * (.45 + .55 * noise(i + 3)) + .2, i * GOLDEN + life * 5.5);
            double size = Math.sin(Math.PI * Math.min(1, life + .05)) * (.6 + .4 * hush);
            if (i % 3 == 0) { ash.ember(at, .075, .62 + .3 * life, size); }
            else { ash.flake(at, .15 * size, i, age, life * 1.15 - .1); }
        }
    }

    /** Warns on the ground, at the exact radius that will burn. */
    private void omen(AshFire ash, float age) {
        double power = Mth.clamp(age / SolarPillar.CHARGE_TICKS, 0, 1), arrive = ease(age / 20), beat = pulse(age);
        double reach = SolarPillar.BEAM_RADIUS;
        ash.scorch(center.add(0, .01, 0), EAST, SOUTH, reach * (1.0 + .35 * power), 3, .60 * arrive);
        ash.cracks(center.add(0, .02, 0), EAST, SOUTH, .15, reach * (.35 + .85 * power), 10, 41, .10 + .05 * power, .45 + .5 * power, arrive);
        ash.shock(center.add(0, .05, 0), EAST, SOUTH, reach, .30 + .22 * beat, .55 + .2 * power, arrive * (.60 + .4 * beat));
        ash.disc(center.add(0, .04, 0), EAST, SOUTH, reach * power, .56 + .3 * power, .20 + .62 * power * power);
        int lit = (int) (power * 18);
        for (int i = 0; i < 18; i++) {
            Vec3 at = ArcaneMesh.radial(center, EAST, SOUTH, reach, i * TURN / 18);
            if (i <= lit) { ash.tongue(at, UP, .35 + .75 * power + .25 * beat, .28, i + 7, age, .82, .88 * arrive); }
        }
    }

    private void pillar(AshFire ash, float age, double presence) {
        double reach = SolarPillar.BEAM_RADIUS, bottom = center.y + (1 - ease(age / 3.2)) * 18;
        double top = center.y + SolarPillar.ringHeight(0) + 3.1, flare = 1 + .55 * (1 - smooth((age - 2) / 9));
        double breathe = 1 + .05 * Math.sin(age * .9) + .03 * Math.sin(age * 1.7);
        double body = presence * breathe;
        tube(ash, bottom, top, reach * .98 * body, age, presence);
        ash.strip(t -> new Vec3(center.x, Mth.lerp(t, bottom, top), center.z), 16,
                t -> reach * 1.36 * body * flare * (1 + .10 * Math.sin(t * 24 + age * 1.3)), t -> 1, t -> presence * .96);
        for (int i = 0; i < 5; i++) {
            double turn = i * TURN / 5 - age * .30;
            ash.strip(t -> ArcaneMesh.radial(new Vec3(center.x, Mth.lerp(t, bottom, top), center.z), EAST, SOUTH,
                            reach * (1.06 + .30 * Math.sin(t * 11 - age * .5 + turn)) * body, turn + t * 9), 26,
                    t -> .62, t -> .66 - .14 * Math.sin(t * 19 + age), t -> presence * .92 * Math.min(1, (1 - t) * 6));
        }
        if (age < 2.6) { return; }
        double landed = age - 2.6, wash = ease(landed / 9);
        for (int i = 0; i < 22; i++) {
            double life = Mth.frac(landed * .034 + noise(i + 200));
            if (landed * .034 < life) { continue; }
            Vec3 at = ArcaneMesh.radial(center.add(0, .3 + 1.5 * life * life, 0), EAST, SOUTH, reach + 4.6 * ease(life), i * GOLDEN);
            ash.puff(at, .5 + 1.1 * life, i, .8 - life * 1.7, .60 * (1 - life) * Math.min(1, life * 8) * presence);
        }
        for (int wave = 0; wave < 3; wave++) {
            double life = Mth.frac(landed / 21 + wave / 3.0);
            if (landed / 21 + wave / 3.0 >= 1 || wave == 0) {
                ash.shock(center.add(0, .08 + wave * .02, 0), EAST, SOUTH, reach + 5.6 * ease(life), 1.3, .72 - .15 * life, (1 - smooth(life)) * presence);
            }
        }
        ash.disc(center.add(0, .10, 0), EAST, SOUTH, reach * (1.5 + .9 * (1 - smooth(landed / 8))), .95, .95 * presence);
        ash.crown(center, EAST, SOUTH, UP, reach * (1 + .22 * wash), 20, (2.4 + 1.8 * (1 - smooth(landed / 8))) * presence, .95, .62, age * 1.4, .94, .92 * presence);
        for (int i = 0; i < 20; i++) {
            double life = Mth.frac(landed * .019 + noise(i + 200));
            Vec3 at = ArcaneMesh.radial(center.add(0, .4 + 12 * life * life, 0), EAST, SOUTH, reach * (1.35 + .65 * noise(i)) * (1 - .3 * life), i * GOLDEN + life * 4 + age * .06);
            double size = Math.sin(Math.PI * Math.min(1, life + .04)) * presence;
            if (i % 2 == 0) { ash.slag(at, (.26 + .24 * noise(i + 4)) * size, i, age * .12 + i, .62); }
            else { ash.flake(at, .16 * size, i, age * 1.8, 1 - life); }
        }
    }

    /** Falling curtain of flame around the white heart of the pillar. */
    private void tube(AshFire ash, double bottom, double top, double radius, float age, double alpha) {
        int levels = 18, sides = 22;
        Vec3[][] grid = new Vec3[levels + 1][sides + 1];
        int[][] tone = new int[levels + 1][sides + 1];
        for (int y = 0; y <= levels; y++) {
            double t = y / (double) levels, height = Mth.lerp(t, bottom, top);
            for (int k = 0; k <= sides; k++) {
                double angle = k % sides * TURN / sides;
                double flow = .5 + .28 * Math.sin(angle * 3 + height * .9 + age * .95) + .22 * Math.sin(angle * 5 - height * 1.5 - age * .7);
                grid[y][k] = ArcaneMesh.radial(new Vec3(center.x, height, center.z), EAST, SOUTH, radius * (.90 + .20 * flow), angle);
                tone[y][k] = heat(.42 + .40 * flow);
            }
        }
        for (int y = 0; y < levels; y++) {
            for (int k = 0; k < sides; k++) {
                Vec3 a = grid[y][k], b = grid[y][k + 1], c = grid[y + 1][k + 1], d = grid[y + 1][k];
                ash.pigment.coloredQuad(a, b, c, d, tone[y][k], tone[y][k + 1], tone[y + 1][k + 1], tone[y + 1][k], (float) alpha * .62F);
            }
        }
    }

    private void detonation(AshFire ash, float age) {
        double burst = ease(age / 9), fade = 1 - smooth(age / 11), rest = 1 - Mth.clamp((age - 4) / (AFTERMATH_TICKS + 4), 0, 1);
        for (int i = 0; i < 44; i++) {
            double level = noise(i + 9), spread = 1.2 + (9.5 - 4.5 * level) * ease(age / 16) * (.55 + .45 * noise(i));
            Vec3 at = ArcaneMesh.radial(center.add(0, .5 + level * 6.5 * burst + age * .055 * (1 + level), 0), EAST, SOUTH, spread, i * GOLDEN);
            ash.puff(at, .8 + 1.7 * burst, i, 1.05 - age * .075, .74 * Math.min(1, age * .5) * rest);
        }
        if (fade > .01) {
            ash.star(center, .6 + 6.8 * burst, .82, age * 5, .35 * smooth((age - 4) / 6), 1 - .35 * smooth(age / 9), .96 * fade, 16);
            ash.glow(center.add(0, 1.5, 0), 4 + 7 * burst, .95, fade * fade);
        }
        ash.shock(center.add(0, .25, 0), EAST, SOUTH, 1 + 13.4 * burst, 3.2, .74, fade);
        ash.shock(center.add(0, .9, 0), EAST, SOUTH, 1 + 9.6 * burst, 1.8, .60, fade * .8);
        ash.crown(center, EAST, SOUTH, UP, 1 + 8.6 * burst, 24, 3.4 * fade, 1.25 * fade, .85, age * 1.4, .92, fade);
        for (int i = 0; i < 46; i++) {
            double lift = .22 + .38 * noise(i + 5);
            Vec3 speed = ArcaneMesh.radial(new Vec3(0, lift, 0), EAST, SOUTH, .16 + .30 * noise(i), i * GOLDEN);
            Vec3 at = fall(center, speed, age, .019);
            if (at.y > center.y - .3 && i % 2 == 0) { ash.slag(at, (.26 + .3 * noise(i + 8)) * smooth(rest * 2), i, age * .3, .9 * rest); }
            Vec3 loose = center.add(speed.multiply(20, 14, 20).scale(ease(age / 20))).add(.4 * Math.sin(age * .1 + i), -.045 * Math.max(0, age - 8), 0);
            if (loose.y > center.y - .5) { ash.flake(loose, .17 * smooth(rest * 2.4) * Math.min(1, age * .3), i + 90, age, rest * 1.3 - .5); }
        }
    }

    Vec3 shake(Vec3 viewer, float age) {
        float time = age - SolarPillar.COLLAPSE_TICK;
        if (time < 0 || time >= 10) { return Vec3.ZERO; }
        double falloff = Math.max(0, 1 - viewer.distanceTo(center) / 44);
        double force = falloff * (1 - time / 10) * 2.7;
        return new Vec3(force * Math.sin(time * 1.62) * .52, force * Math.cos(time * 2.15), 0);
    }
}
