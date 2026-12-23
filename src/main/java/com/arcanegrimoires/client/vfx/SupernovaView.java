package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Supernova;
import com.arcanegrimoires.net.ArcaneVisuals.NovaCue;
import com.arcanegrimoires.net.ArcaneVisuals.NovaStage;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** A crust of ash swells around a star, breaks once it turns colossal, and ends as a mushroom cloud. */
final class SupernovaView {
    /** The mushroom cloud and the ash rain keep playing after the damage of the blast. */
    private static final int AFTERMATH_TICKS = 74;
    private final NovaCue cue;
    private final int start;

    SupernovaView(NovaCue cue, int start) { this.cue = cue; this.start = start; }

    boolean charging() { return cue.stage() == NovaStage.CHARGE; }

    float poseAge(float now) {
        if (charging()) { return Math.min(Supernova.CHARGE - .01F, cue.charge() + now - start); }
        if (cue.stage() == NovaStage.FLIGHT) { return Supernova.CHARGE + now - start; }
        return Supernova.CHARGE + 20;
    }

    boolean finished(int tick) {
        int limit = charging() ? Supernova.CHARGE - cue.charge() + 10 : cue.duration() + (cue.stage() == NovaStage.BLAST ? AFTERMATH_TICKS : 5);
        return tick - start >= limit;
    }

    void render(AshFire ash, Entity caster, int tick, float partial) {
        float age = tick - start + partial;
        switch (cue.stage()) {
            case CHARGE -> {
                Vec3 feet = caster == null ? cue.origin() : caster.getPosition(partial);
                float charge = poseAge(tick + partial);
                double radius = Supernova.chargeRadius(charge);
                Vec3 center = feet.add(0, 2.8 + radius, 0);
                if (center.distanceToSqr(ash.eye) > 112 * 112) { return; }
                charge(ash, feet, center, radius, charge);
            }
            case FLIGHT -> flight(ash, age);
            case PRESSURE -> {
                if (ash.eye.distanceToSqr(cue.target()) > 112 * 112) { return; }
                pressure(ash, age);
            }
            case BLAST -> {
                if (ash.eye.distanceToSqr(cue.target()) < 128 * 128) { blast(ash, age); }
            }
            default -> {}
        }
    }

    private static double crust(double charge) {
        return .92 - .34 * smooth(charge / Supernova.COLOSSAL_AT) - .58 * smooth((charge - Supernova.COLOSSAL_AT) / 7);
    }

    private static void charge(AshFire ash, Vec3 feet, Vec3 center, double radius, float age) {
        double arrive = ease(age / 10), broken = age - Supernova.COLOSSAL_AT, star = smooth(broken / 9);
        double heart = 1 + .03 * Math.sin(age * .5) + .02 * Math.sin(age * 1.13);
        double size = radius * arrive * heart;
        ash.glow(center, size * (1.65 + .35 * star), .52 + .20 * star, .62 * arrive);
        ash.corona(center, size, 1, 20, size * (.34 + .26 * star) + .3, age, .74 + .18 * star, .90 * arrive);
        ash.star(center, size, 1, age, crust(age), .72 + .26 * star, 1, 22);
        disk(ash, center, size, age, arrive, star);
        siphon(ash, feet, center, size, age, arrive);
        if (broken >= 0 && broken < 22) { shed(ash, center, radius, broken); }
    }

    /** Accretion disk: soot and slag orbiting on a tilted plane. */
    private static void disk(AshFire ash, Vec3 center, double radius, double age, double presence, double star) {
        Vec3 normal = new Vec3(.30 * Math.sin(age * .012), 1, .34).normalize(), u = perpendicular(normal), v = normal.cross(u);
        int sides = 44;
        double inner = radius * 1.22, outer = radius * (1.75 + .16 * star);
        for (int i = 0; i < sides; i++) {
            double a = i * TURN / sides, b = (i + 1) * TURN / sides;
            float left = (float) (presence * (.52 + .40 * Math.sin(a * 3 - age * .16))), right = (float) (presence * (.52 + .40 * Math.sin(b * 3 - age * .16)));
            int hot = heat(.60 + .16 * star), cold = VolumeMesh.blend(SMOKE, heat(.3), .45);
            Vec3 middleA = ArcaneMesh.radial(center, u, v, (inner * 2 + outer) / 3, a), middleB = ArcaneMesh.radial(center, u, v, (inner * 2 + outer) / 3, b);
            Vec3 innerA = ArcaneMesh.radial(center, u, v, inner, a), innerB = ArcaneMesh.radial(center, u, v, inner, b);
            Vec3 outerA = ArcaneMesh.radial(center, u, v, outer, a), outerB = ArcaneMesh.radial(center, u, v, outer, b);
            ash.pigment.shaded(innerA, hot, 0, innerB, hot, 0, middleB, hot, right, middleA, hot, left);
            ash.pigment.shaded(middleA, hot, left, middleB, hot, right, outerB, cold, 0, outerA, cold, 0);
            ash.light.shaded(innerA, hot, 0, innerB, hot, 0, middleB, hot, right * .45F, middleA, hot, left * .45F);
        }
        for (int i = 0; i < 34; i++) {
            double lane = noise(i), orbit = radius * (1.28 + .52 * lane), turn = i * GOLDEN + age * (.105 - .045 * lane);
            Vec3 at = ArcaneMesh.radial(center, u, v, orbit, turn).add(normal.scale(signed(i + 3) * .06 * radius));
            if (i % 2 == 0) { ash.slag(at, (.05 + .07 * noise(i + 6)) * radius * presence + .05, i, age * .08 + i, .40 + .35 * star); }
            else { ash.flake(at, (.035 + .03 * noise(i)) * radius * presence + .04, i, age, .6 * (1 - lane)); }
        }
    }

    /** Fire pulled out of the caster's hands and ash pulled out of the air. */
    private static void siphon(AshFire ash, Vec3 feet, Vec3 center, double radius, double age, double presence) {
        Vec3 hands = feet.add(0, 2.35, 0), pole = center.add(0, -radius * .92, 0);
        for (int i = 0; i < 6; i++) {
            double turn = i * TURN / 6 + age * .16;
            ash.strip(t -> ArcaneMesh.radial(hands.lerp(pole, t), EAST, SOUTH, (.16 + .34 * radius * t) * (1 + .2 * Math.sin(t * 9 - age * .6)), turn + t * 2.6), 10,
                    t -> .10 + .10 * radius * t, t -> .92 - .28 * t, t -> presence * .92);
        }
        ash.glow(hands, .5, .92, .8 * presence * ash.near(hands));
        for (int i = 0; i < 46; i++) {
            double life = Mth.frac(age * (.017 + .012 * noise(i)) + noise(i + 200)), pull = Math.pow(1 - life, 1.35);
            double latitude = signed(i + 4) * 1.15, turn = i * GOLDEN + life * 3.1;
            Vec3 out = new Vec3(Math.cos(turn) * Math.cos(latitude), Math.sin(latitude), Math.sin(turn) * Math.cos(latitude));
            Vec3 at = center.add(out.scale(radius * .98 + (2.5 + radius * 1.5) * pull));
            double size = Math.sin(Math.PI * Math.min(1, life + .06)) * presence;
            if (i % 4 == 0) { ash.ember(at, .05 + .010 * radius, .5 + .45 * life, size); }
            else { ash.flake(at, (.08 + .020 * radius) * size, i, age, life * 1.2 - .15); }
        }
    }

    /** At the colossal threshold the crust is thrown off in plates. */
    private static void shed(AshFire ash, Vec3 center, double radius, double age) {
        double rest = 1 - age / 22, fade = 1 - smooth(age / 11), swell = ease(age / 11);
        Vec3 view = ash.eye.subtract(center).normalize(), u = perpendicular(view), v = view.cross(u);
        ash.shock(center, u, v, radius * (1.05 + 1.25 * swell), radius * .4, .78, fade);
        ash.shock(center, EAST, SOUTH, radius * (1.05 + 1.7 * swell), radius * .5, .64, fade);
        for (int i = 0; i < 44; i++) {
            double latitude = Math.asin(signed(i + 2)), turn = i * GOLDEN;
            Vec3 out = new Vec3(Math.cos(turn) * Math.cos(latitude), Math.sin(latitude), Math.sin(turn) * Math.cos(latitude));
            Vec3 at = center.add(out.scale(radius * 1.03 + 9 * ease(age / 18) * (.4 + .6 * noise(i)))).add(0, -.016 * age * age, 0);
            ash.slag(at, (.35 + .55 * noise(i + 8)) * smooth(rest * 2), i, age * .14 + i, .30 + .4 * rest);
        }
    }

    private Vec3 course(double progress, double radius) {
        return cue.origin().lerp(cue.target().add(0, radius, 0), progress)
                .add(0, Math.sin(progress * Math.PI) * (cue.colossal() ? 2.1 : 1.4), 0);
    }

    private void flight(AshFire ash, float age) {
        double radius = cue.colossal() ? Supernova.COLOSSAL_RADIUS : Supernova.MEDIUM_RADIUS;
        double progress = Mth.clamp(age / cue.duration(), 0, 1), clock = age + cue.charge();
        double size = Mth.lerp(ease(age / 7), Supernova.chargeRadius(cue.charge()), radius);
        Vec3 center = course(progress, radius);
        if (center.distanceToSqr(ash.eye) > 112 * 112) { return; }
        Vec3 back = course(progress - .02, radius).subtract(course(progress + .02, radius)).normalize();
        Vec3 side = perpendicular(back), up = back.cross(side);
        for (int i = 1; i < 14; i++) {
            double old = i * 1.15;
            if (old > age) { break; }
            Vec3 at = course((age - old) / cue.duration(), radius).add(new Vec3(signed(i), signed(i + 1), signed(i + 2)).scale(size * .30));
            ash.puff(at, size * (.42 + .035 * i), i, .75 - i * .07, .58 * (1 - i / 14.0));
        }
        for (int ray = 0; ray < 11; ray++) {
            double turn = ray * TURN / 11 + age * .14;
            Vec3 root = ArcaneMesh.radial(center.add(back.scale(size * .12)), side, up, size * .84, turn);
            ash.tongue(root, back.add(ArcaneMesh.radial(Vec3.ZERO, side, up, .12, turn)), size * (1.7 + .5 * noise(ray)), size * .58, ray, clock * .8, .84, .88);
        }
        ash.glow(center, size * 1.7, .66, .62);
        ash.star(center, size, 1 - .06 * progress, clock, crust(cue.charge()), cue.colossal() ? .98 : .82, 1, 22);
        for (int i = 0; i < 26; i++) {
            double life = Mth.frac(age * .06 + noise(i + 200));
            Vec3 at = ArcaneMesh.radial(center.add(back.scale(size * (.4 + 2.6 * life))), side, up, size * (.9 + .5 * noise(i)), i * GOLDEN + life);
            ash.slag(at, size * .075 * (1 - life), i, age * .2 + i, .8 - .4 * life);
        }
    }

    private void pressure(AshFire ash, float age) {
        double load = Mth.clamp(age / Supernova.PRESSURE, 0, 1), hit = ease(age / 5);
        double implode = smooth((age - Supernova.PRESSURE + 6) / 6);
        double squash = 1 - .46 * smooth(age / 9) + .14 * Math.sin(age * .8) * (1 - load);
        double radius = Supernova.COLOSSAL_RADIUS * (1 + .13 * Math.sin(load * Math.PI)) * (1 - .62 * implode);
        Vec3 ground = cue.target(), center = ground.add(0, radius * squash * .92 + 2.5 * implode, 0);
        for (int i = 0; i < 30; i++) {
            Vec3 at = ArcaneMesh.radial(ground.add(0, .8 + age * .06 * noise(i), 0), EAST, SOUTH, 8 + 12 * hit * (.7 + .3 * noise(i + 2)), i * TURN / 30);
            ash.puff(at, 1.5 + 1.8 * hit, i, .7 - load * .8, .60 * (1 - load * .7));
        }
        ash.shock(ground.add(0, .3, 0), EAST, SOUTH, 6 + 17 * ease(age / 12), 4, .72, 1 - smooth(age / 13));
        ash.shock(ground.add(0, .4, 0), EAST, SOUTH, 24 * (1 - implode) + 2, 5, .80, .8 * Math.sin(Math.PI * implode));
        fissures(ash, age, load);
        ash.glow(center, radius * (1.7 + .5 * implode), .70 + .25 * load, .66);
        ash.corona(center, radius, squash, 24, radius * .42, age * 1.6 + 60, .92, .92);
        ash.star(center, radius, squash, age * 1.8 + 131, 0, .92 + .08 * load, 1, 24);
        ash.crown(ground, EAST, SOUTH, UP, Supernova.COLOSSAL_RADIUS * .92 * (1 - .5 * implode), 26, 4.6 * hit * (1 - implode), 2.3, .9, age * 1.2, .90, .9);
        for (int i = 0; i < 40; i++) {
            double life = Mth.frac(age * .045 + noise(i + 200));
            Vec3 at = ArcaneMesh.radial(ground.add(0, 15 * life * life, 0), EAST, SOUTH, 21 - 13 * life * (.5 + load), i * GOLDEN + life * 1.5);
            ash.slag(at, (.35 + .5 * noise(i + 3)) * Math.sin(Math.PI * Math.min(1, life + .05)), i, age * .1 + i, .65);
        }
    }

    private void fissures(AshFire ash, float age, double load) {
        for (int ray = 0; ray < cue.vents().size(); ray++) {
            Vec3 vent = cue.vents().get(ray);
            double rise = ease((age - ray * .54) / 7);
            if (rise <= 0) { continue; }
            Vec3 last = Supernova.fissurePoint(cue.target(), true, ray, 0).add(0, .09, 0);
            for (int segment = 1; segment <= Supernova.fissureLength(true) * rise; segment++) {
                Vec3 next = Supernova.fissurePoint(cue.target(), true, ray, segment)
                        .add(0, .10 + (vent.y - cue.target().y) * Math.min(1, segment / 7.0), 0);
                ash.fracture(last, next, UP, .62, .92 - segment * .022, .96);
                last = next;
            }
            double beat = 1 + .16 * Math.exp(-(age % 10) * .4) * Math.cos(age % 10);
            double height = Supernova.COLUMN_HEIGHT * rise * beat;
            for (int puff = 0; puff < 4; puff++) {
                double life = Mth.frac(age * .045 + puff * .25 + ray * .13);
                ash.puff(vent.add(signed(ray + puff) * life, height * (.75 + .5 * life), signed(ray * 3 + puff) * life), .8 + 1.5 * life, ray * 5 + puff, .5 - life, .5 * rise * (1 - life));
            }
            for (int flame = 0; flame < 5; flame++) {
                Vec3 root = ArcaneMesh.radial(vent, EAST, SOUTH, flame == 0 ? 0 : .85, flame * TURN / 4 + age * .2);
                ash.tongue(root, UP.add(ArcaneMesh.radial(Vec3.ZERO, EAST, SOUTH, flame == 0 ? 0 : .07, flame * TURN / 4)),
                        height * (flame == 0 ? 1 : .62), flame == 0 ? 2.3 : 1.5, ray * 7 + flame, age * 1.3, flame == 0 ? 1 : .88, rise * (.80 + .2 * load));
            }
            ash.disc(vent.add(0, .08, 0), EAST, SOUTH, 2.3, .9, rise * .9);
            for (int i = 0; i < 4; i++) {
                double life = Mth.frac(age * .05 + i * .25 + ray * .3), time = life * 20;
                Vec3 speed = ArcaneMesh.radial(new Vec3(0, .78 + .2 * noise(i + ray), 0), EAST, SOUTH, .16, i * GOLDEN + ray);
                ash.slag(fall(vent, speed, time, .042), .42 * rise * (1 - life * .5), i + ray * 4, age * .3, .85);
            }
        }
    }

    private void blast(AshFire ash, float age) {
        double scale = cue.colossal() ? 1 : 12.0 / Supernova.BLAST_RADIUS;
        double length = cue.duration(), whole = length + AFTERMATH_TICKS;
        double burst = ease(age / 10), fade = 1 - smooth(age / 17), front = ease(age / length);
        double rest = 1 - smooth((age - whole * .52) / (whole * .48));
        Vec3 ground = cue.target();
        cloud(ash, ground, scale, age, rest);
        if (age < 18) {
            Vec3 heart = ground.add(0, (2 + 5 * burst) * scale, 0);
            ash.star(heart, (3 + 17.5 * burst) * scale, .86, age * 4, .42 * smooth((age - 5) / 9), 1 - .30 * smooth((age - 3) / 12), fade > .97 ? 1 : fade * .97, 24);
            ash.glow(heart, (12 + 22 * burst) * scale, 1, (1 - smooth(age / 9)));
        }
        double wave = 1 - smooth(age / length);
        ash.shock(ground.add(0, .5 * scale, 0), EAST, SOUTH, 1 + (Supernova.BLAST_RADIUS - 1) * scale * front, 6.5 * scale, .76, wave);
        ash.shock(ground.add(0, 2.2 * scale, 0), EAST, SOUTH, 1 + 24 * scale * front, 4 * scale, .60, wave * .8);
        ash.shock(ground.add(0, 12 * scale, 0), EAST, SOUTH, 2 + 21 * scale * ease((age - 2) / 16), 3 * scale, .56, (1 - smooth((age - 2) / 17)) * (age > 2 ? .85 : 0));
        if (wave > .02) {
            ash.crown(ground, EAST, SOUTH, UP, 1 + 27 * scale * front, 38, 7 * scale * wave, 3.1 * scale * wave, .85, age * 1.2, .90, wave);
        }
        for (int i = 0; i < 60; i++) {
            double lift = .75 + .95 * noise(i + 5);
            Vec3 speed = ArcaneMesh.radial(new Vec3(0, lift, 0), EAST, SOUTH, .45 + .95 * noise(i + 90), i * GOLDEN).scale(scale);
            Vec3 at = fall(ground.add(speed.multiply(5, 0, 5)), speed, age, .029 * scale);
            if (at.y < ground.y - 1) { continue; }
            double size = (.6 + 1.0 * noise(i + 8)) * scale * smooth((1 - age / 70) * 2);
            ash.slag(at, size, i, age * .16 + i, .92 - age * .011);
            if (i % 3 == 0 && age < 45) {
                Vec3 behind = fall(ground.add(speed.multiply(5, 0, 5)), speed, Math.max(0, age - 4.5), .029 * scale);
                ash.strip(t -> behind.lerp(at, t), 4, t -> (.15 + .95 * t) * scale, t -> .25 + .5 * t, t -> t * .85 * (1 - age / 45));
            }
        }
        ashfall(ash, ground, scale, age, rest);
    }

    /** Rising stem, rolling cap and base surge, lit from inside until they cool to ash. */
    private static void cloud(AshFire ash, Vec3 ground, double scale, float age, double rest) {
        double arrive = Math.min(1, age / 5), climb = ease((age - 1) / 46), glow = 1 - smooth((age - 4) / 40);
        for (int i = 0; i < 40; i++) {
            double reach = (7 + 23 * ease(age / 34) * (.55 + .45 * noise(i + 2))) * scale;
            Vec3 at = ArcaneMesh.radial(ground.add(0, (1 + 1.8 * noise(i) + age * .025) * scale, 0), EAST, SOUTH, reach, i * GOLDEN);
            ash.puff(at, (2.1 + 2.7 * ease(age / 30)) * scale, i, glow * .8, .52 * arrive * rest);
        }
        double top = (6 + 25 * climb) * scale;
        for (int i = 0; i < 26; i++) {
            double t = i / 25.0, waist = (2.6 + 3.4 * Math.pow(1 - t, 2) + 1.4 * t) * scale;
            Vec3 at = ArcaneMesh.radial(ground.add(0, top * t, 0), EAST, SOUTH, waist * .62 * noise(i + 4), i * GOLDEN + age * .02);
            ash.puff(at, waist * (.85 + .3 * noise(i)), i + 60, glow * (1.05 - .3 * t), .74 * arrive * rest);
        }
        for (int i = 0; i < 54; i++) {
            double roll = noise(i + 300) * TURN + age * .055, turn = i * GOLDEN + age * .006;
            double tube = (2.4 + 2.9 * climb) * scale, ring = (3.2 + 7.2 * climb) * scale;
            double across = ring + tube * Math.cos(roll);
            Vec3 at = ArcaneMesh.radial(ground.add(0, top + tube * .85 * Math.sin(roll), 0), EAST, SOUTH, across * (.35 + .65 * Math.sqrt(noise(i + 11))), turn);
            double under = .5 - .5 * Math.sin(roll);
            ash.puff(at, (2.2 + 2.3 * climb) * scale * (.8 + .4 * noise(i + 3)), i + 100, glow * (.55 + .55 * under), .80 * arrive * rest);
        }
        ash.glow(ground.add(0, top, 0), 13 * scale, .55, .55 * glow * arrive);
    }

    private static void ashfall(AshFire ash, Vec3 ground, double scale, float age, double rest) {
        double arrive = smooth((age - 8) / 16);
        if (arrive < .02) { return; }
        for (int i = 0; i < 170; i++) {
            double drop = Mth.frac(age * (.007 + .005 * noise(i + 1)) + noise(i + 2)), sway = Math.sin(age * .07 + i);
            Vec3 at = ArcaneMesh.radial(ground.add(sway * .6, (30 * (1 - drop)) * scale + .1, .6 * Math.cos(age * .06 + i * 2)), EAST, SOUTH,
                    Supernova.BLAST_RADIUS * scale * Math.sqrt(noise(i)), i * GOLDEN);
            double size = arrive * rest * Math.min(1, drop * 8);
            if (i % 6 == 0) { ash.ember(at, .10 * Math.max(.6, scale), .62, size); }
            else { ash.flake(at, (.13 + .13 * noise(i + 6)) * size * Math.max(.6, scale), i, age, .75 - age * .014); }
        }
    }

    Vec3 shake(Vec3 position, float tick) {
        if (cue.stage() != NovaStage.BLAST) { return Vec3.ZERO; }
        float elapsed = tick - start;
        if (elapsed >= cue.duration()) { return Vec3.ZERO; }
        double range = cue.colossal() ? 72 : 37;
        double falloff = Math.max(0, 1 - position.distanceTo(cue.target()) / range);
        double power = (cue.colossal() ? 7.5 : 2.6) * falloff * Math.exp(-elapsed * .125);
        return new Vec3(Math.sin(elapsed * 1.8) * power * .69, Math.cos(elapsed * 2.21) * power, 0);
    }
}
