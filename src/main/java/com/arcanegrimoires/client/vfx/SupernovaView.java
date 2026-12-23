package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Supernova;
import com.arcanegrimoires.net.ArcaneVisuals.NovaCue;
import com.arcanegrimoires.net.ArcaneVisuals.NovaStage;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** A ball of plasma grows over the caster, is thrown, and ends as a mushroom cloud. */
final class SupernovaView {
    /** The mushroom cloud and the ash rain keep playing after the damage of the blast. */
    private static final int AFTERMATH_TICKS = 74;
    private static final int RED = 0xF8250D, CRIMSON = 0xB81716, ORANGE = 0xFF720A, GOLD = 0xFFB82C, WHITE = 0xFFF2AC;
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
        int limit = switch (cue.stage()) {
            case CHARGE -> Supernova.CHARGE - cue.charge() + 10;
            case BLAST -> cue.duration() + AFTERMATH_TICKS;
            // Digging the crater can delay the blast on a busy server; hold the star in place until it arrives.
            case FLIGHT, PRESSURE -> cue.duration() + 30;
            default -> cue.duration() + 5;
        };
        return tick - start >= limit;
    }

    void render(AshFire ash, ArcaneMesh glow, ArcaneMesh pigment, Vec3 camera, Entity caster, int tick, float partial) {
        float age = tick - start + partial;
        var mesh = glow.twoSided();
        switch (cue.stage()) {
            case CHARGE -> {
                Vec3 feet = caster == null ? cue.origin() : caster.getPosition(partial);
                float charge = poseAge(tick + partial);
                double radius = Supernova.chargeRadius(charge);
                Vec3 center = feet.add(0, 2.8 + radius, 0);
                if (center.distanceToSqr(camera) > 112 * 112) { return; }
                sphere(mesh, pigment, camera, center, radius, 1, charge, 1);
                gather(mesh, feet, center, radius, charge);
            }
            case FLIGHT -> {
                double radius = cue.colossal() ? Supernova.COLOSSAL_RADIUS : Supernova.MEDIUM_RADIUS;
                float progress = Mth.clamp(age / cue.duration(), 0, 1);
                double blend = ProceduralPlayerPose.outCubic(age / 7);
                double size = Mth.lerp(blend, Supernova.chargeRadius(cue.charge()), radius);
                Vec3 goal = cue.target().add(0, radius, 0);
                Vec3 center = cue.origin().lerp(goal, progress).add(0, Math.sin(progress * Math.PI) * (cue.colossal() ? 2.1 : 1.4), 0);
                if (center.distanceToSqr(camera) > 112 * 112) { return; }
                sphere(mesh, pigment, camera, center, size, 1 - .07 * progress, age + cue.charge(), 1);
                wake(mesh, camera, center, center.subtract(goal).normalize(), size, age);
            }
            case PRESSURE -> {
                if (camera.distanceToSqr(cue.target()) > 112 * 112) { return; }
                pressure(ash, mesh, pigment, age);
            }
            case BLAST -> {
                if (camera.distanceToSqr(cue.target()) < 128 * 128) { blast(ash, age); }
            }
            default -> {}
        }
    }

    private static void sphere(ArcaneMesh glow, ArcaneMesh solid, Vec3 camera, Vec3 center, double radius,
                               double squash, float age, float alpha) {
        int around = 44, bands = 24;
        Vec3 facing = camera.subtract(center).normalize();
        var grid = new Vec3[bands + 1][around];
        var palette = new int[bands + 1][around];
        for (int row = 0; row <= bands; row++) {
            double latitude = -Math.PI / 2 + row * Math.PI / bands;
            for (int k = 0; k < around; k++) {
                double theta = k * TURN / around;
                grid[row][k] = surface(center, radius * .981, squash, latitude, theta);
                palette[row][k] = plasma(latitude, theta, age);
            }
        }
        for (int j = 0; j < bands; j++) {
            for (int k = 0; k < around; k++) {
                int next = (k + 1) % around;
                solid.coloredQuad(grid[j][k], grid[j][next], grid[j + 1][next], grid[j + 1][k],
                        palette[j][k], palette[j][next], palette[j + 1][next], palette[j + 1][k], alpha * .95F);
            }
        }

        for (int spiral = 0; spiral < 10; spiral++) {
            double turn = spiral * TURN / 10 + age * (spiral % 2 == 0 ? .093 : -.078);
            int strand = spiral;
            glow.ribbon(t -> {
                double latitude = (t - .5) * Math.PI * .87 + Math.sin(t * 11 + turn) * .13;
                double angle = turn + t * (strand % 2 == 0 ? 4.3 : -4.5) + Math.sin(t * 14 + age * .22) * .22;
                double width = radius * (1.016 + .048 * Math.sin(angle * 5 + t * 17 - age * .15));
                return surface(center, width, squash, latitude, angle);
            }, 27, facing, Math.max(.07, radius * .052), spiral % 2 == 0 ? RED : ORANGE, spiral % 3 == 0 ? WHITE : GOLD, alpha * .86F);
        }
        Vec3 side = perpendicular(facing), up = side.cross(facing);
        Vec3 uncovered = center.add(facing.x * radius * 1.02, facing.y * radius * squash * 1.02, facing.z * radius * 1.02);
        glow.glowDisc(uncovered, side, up, radius * .81, GOLD, alpha * .64F);
        glow.glowDisc(uncovered.add(facing.scale(.035)), side, up, radius * .48, WHITE, alpha);
        for (int emitter = 0; emitter < 5; emitter++) {
            double angle = age * .10 + emitter * 2.39996;
            Vec3 at = surface(center, radius * 1.05, squash, Math.sin(angle) * .76, angle);
            Vec3 tip = surface(center, radius * (1.16 + .065 * Math.sin(angle * 2)), squash, Math.sin(angle + .31) * .77, angle + .33);
            VolumeMesh.arc(glow, at, tip, (int) age / 3 * 131 + emitter, Math.max(.024, radius * .014), RED, GOLD, alpha * .57F);
        }
    }

    private static int plasma(double latitude, double theta, double age) {
        double turbulence = Math.sin(theta * 4 + age * .13 + latitude * 5) * .56
                + Math.sin(theta * 7 - latitude * 13 - age * .23) * .44;
        double flow = .5 + .5 * Math.sin(theta * 6 + latitude * 10 + age * .205 + turbulence * 2.6);
        double filament = Math.pow(flow, 5);
        int heat = VolumeMesh.blend(CRIMSON, ORANGE, .24 + .70 * flow);
        return VolumeMesh.blend(heat, WHITE, filament * .87);
    }

    private static Vec3 direction(double latitude, double angle) {
        return new Vec3(Math.cos(angle) * Math.cos(latitude), Math.sin(latitude), Math.sin(angle) * Math.cos(latitude));
    }

    private static Vec3 surface(Vec3 center, double radius, double squash, double latitude, double angle) {
        return center.add(direction(latitude, angle).multiply(radius, radius * squash, radius));
    }

    private static void gather(ArcaneMesh glow, Vec3 feet, Vec3 center, double radius, float age) {
        Vec3 hand = feet.add(0, 2.51, 0);
        for (int i = 0; i < 5; i++) {
            double turn = i * TURN / 5 + age * .23;
            Vec3 from = ArcaneMesh.radial(hand, EAST, SOUTH, .49 + .13 * Math.sin(turn * 2), turn);
            Vec3 end = surface(center, radius * 1.045, 1, -1.01 + .11 * Math.sin(turn * 2), turn);
            VolumeMesh.arc(glow, from, end, (int) age / 3 * 11 + i * 131, .049, RED, WHITE, .85F);
        }
        for (int i = 0; i < 15; i++) {
            double phase = Mth.frac(age * .044 + i * .618), turn = i * 2.39996 + phase * 2.85;
            Vec3 cap = hand.lerp(center, phase * .93);
            Vec3 at = ArcaneMesh.radial(cap, EAST, SOUTH, (.7 + radius * .42) * (1 - phase), turn);
            glow.cross(at.add(0, -.27, 0), at, .062, i % 4 == 0 ? WHITE : ORANGE, (float) Math.sin(phase * Math.PI));
        }
    }

    private static void wake(ArcaneMesh glow, Vec3 camera, Vec3 center, Vec3 back, double size, float age) {
        Vec3 side = perpendicular(back), up = back.cross(side), view = camera.subtract(center).normalize();
        for (int ray = 0; ray < 5; ray++) {
            double turn = ray * TURN / 5 + age * .15;
            glow.ribbon(t -> ArcaneMesh.radial(center.add(back.scale(size * (.5 + 1.26 * t))), side, up,
                            size * (.59 - .42 * t), turn + t * 1.4), 14, view, size * .13, RED, GOLD, .61F);
        }
    }

    private void pressure(AshFire ash, ArcaneMesh glow, ArcaneMesh pigment, float age) {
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
        sphere(glow, pigment, ash.eye, center, radius, squash, age + 131, 1);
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
