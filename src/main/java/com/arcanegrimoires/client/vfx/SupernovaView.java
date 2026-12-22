package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Supernova;
import com.arcanegrimoires.net.ArcaneVisuals.NovaCue;
import com.arcanegrimoires.net.ArcaneVisuals.NovaStage;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class SupernovaView {
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    private static final int RED = 0xF8250D, CRIMSON = 0xB81716, ORANGE = 0xFF720A, GOLD = 0xFFB82C, WHITE = 0xFFF2AC;
    private static final double TURN = Math.PI * 2;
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
        int limit = charging() ? Supernova.CHARGE - cue.charge() + 10 : cue.duration() + 5;
        return tick - start >= limit;
    }

    void render(ArcaneMesh glow, ArcaneMesh pigment, Vec3 camera, Entity caster, int tick, float partial) {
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
                float pressure = Mth.clamp(age / Supernova.PRESSURE, 0, 1);
                double squash = 1 - .58 * ProceduralPlayerPose.inOutSine(pressure);
                double radius = Supernova.COLOSSAL_RADIUS * (1 + .16 * Math.sin(pressure * Math.PI));
                Vec3 center = cue.target().add(0, radius * squash, 0);
                if (camera.distanceToSqr(cue.target()) > 112 * 112) { return; }
                sphere(mesh, pigment, camera, center, radius, squash, age + 131, 1);
                fissures(mesh, camera, age, pressure);
            }
            case BLAST -> {
                if (camera.distanceToSqr(cue.target()) < 112 * 112) { shockwave(mesh, camera, age); }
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
        Vec3 side = transverse(facing), up = side.cross(facing);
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
        Vec3 side = transverse(back), up = back.cross(side), view = camera.subtract(center).normalize();
        for (int ray = 0; ray < 5; ray++) {
            double turn = ray * TURN / 5 + age * .15;
            glow.ribbon(t -> ArcaneMesh.radial(center.add(back.scale(size * (.5 + 1.26 * t))), side, up,
                            size * (.59 - .42 * t), turn + t * 1.4), 14, view, size * .13, RED, GOLD, .61F);
        }
    }

    private void fissures(ArcaneMesh glow, Vec3 camera, float age, float pressure) {
        for (int ray = 0; ray < cue.vents().size(); ray++) {
            Vec3 vent = cue.vents().get(ray);
            float rise = ProceduralPlayerPose.outCubic((age - ray * .54F) / 7);
            if (rise <= 0) { continue; }
            Vec3 last = Supernova.fissurePoint(cue.target(), true, ray, 0).add(0, .09, 0);
            for (int segment = 1; segment <= Supernova.fissureLength(true) * rise; segment++) {
                Vec3 next = Supernova.fissurePoint(cue.target(), true, ray, segment)
                        .add(0, .10 + (vent.y - cue.target().y) * Math.min(1, segment / 7.0), 0);
                glow.line(last, next, UP, .73, RED, .67F);
                glow.line(last, next, UP, .15, WHITE, .92F);
                last = next;
            }
            Vec3 column = vent.add(0, Supernova.COLUMN_HEIGHT * rise, 0);
            Vec3 side = transverse(camera.subtract(vent).normalize());
            fireColumn(glow, vent, column, age, ray, rise);
            for (int flame = 0; flame < 5; flame++) {
                double turn = age * .26 + flame * TURN / 5 + ray;
                glow.ribbon(t -> ArcaneMesh.radial(vent.lerp(column, t), EAST, SOUTH,
                                (1.19 - .92 * t) * (1 + .18 * Math.sin(t * 17 + turn)), turn + t * 7.0),
                        18, side, .86 - flame * .10, flame % 2 == 0 ? RED : ORANGE, flame == 0 ? WHITE : GOLD,
                        rise * (.63F + .31F * pressure));
            }
            glow.glowDisc(vent.add(0, .08, 0), EAST, SOUTH, 2.23, GOLD, rise * .88F);
        }
    }

    private static void fireColumn(ArcaneMesh glow, Vec3 base, Vec3 top, float age, int vent, float rise) {
        for (int row = 0; row < 9; row++) {
            double low = row / 9.0, high = (row + 1) / 9.0;
            Vec3 from = base.lerp(top, low), to = base.lerp(top, high);
            float lower = rise * (float) Math.pow(1 - low, .54), upper = rise * (float) Math.pow(1 - high, .54);
            for (int side = 0; side < 12; side++) {
                double a = side * TURN / 12 + vent, b = a + TURN / 12;
                double r0 = (1.06 - .88 * low) * (.83 + .17 * Math.sin(low * 22 - age * .5));
                double r1 = (1.06 - .88 * high) * (.83 + .17 * Math.sin(high * 22 - age * .5));
                float ripple = .56F + .44F * Mth.sin((float) (a * 2 + age * .39 + low * 15));
                glow.gradient(ArcaneMesh.radial(from, EAST, SOUTH, r0, a), ArcaneMesh.radial(from, EAST, SOUTH, r0, b),
                        ArcaneMesh.radial(to, EAST, SOUTH, r1, b), ArcaneMesh.radial(to, EAST, SOUTH, r1, a),
                        row < 2 ? GOLD : ORANGE, lower * ripple * .52F, row < 2 ? ORANGE : RED, upper * ripple * .37F);
            }
        }
    }

    private void shockwave(ArcaneMesh glow, Vec3 camera, float age) {
        if (age >= cue.duration()) { return; }
        float phase = age / cue.duration(), fade = 1 - phase;
        double range = cue.colossal() ? Supernova.BLAST_RADIUS : 12;
        double radius = Math.max(.45, range * ProceduralPlayerPose.outCubic(phase));
        Vec3 center = cue.target().add(0, .3 + .28 * Math.sin(phase * Math.PI), 0);
        glow.ring(center, EAST, SOUTH, radius, age * .05, 96, 1.4, RED, fade * .57F);
        glow.ring(center.add(0, .21, 0), EAST, SOUTH, radius * .991, age * .05, 96, .30, WHITE, fade);
        glow.ring(center.add(0, .68, 0), EAST, SOUTH, radius * .74, -age * .095, 80, .35, GOLD, fade * .72F);
        Vec3 sight = camera.subtract(center).normalize(), side = transverse(sight);
        glow.glowDisc(center.add(0, radius * .27, 0), side, side.cross(sight), .75 + radius * .58, WHITE, fade * fade * fade);
        for (int ring = 0; ring < 7; ring++) {
            double latitude = ring * Math.PI / 15;
            double height = Math.sin(latitude) * radius * .58;
            glow.ring(center.add(0, height, 0), EAST, SOUTH, Math.cos(latitude) * radius * .90, ring * .29,
                    64, .54, ring < 3 ? GOLD : ORANGE, fade * fade * .58F);
        }
        for (int i = 0; i < (cue.colossal() ? 46 : 20); i++) {
            double angle = i * 2.39996, span = .33 + .13 * (i % 5);
            Vec3 tip = ArcaneMesh.radial(center.add(0, radius * (.047 + .043 * (i % 7)), 0), EAST, SOUTH, radius * span, angle);
            Vec3 tail = tip.lerp(center, .29);
            glow.cross(tail, tip, .13 + fade * .12, i % 3 == 0 ? WHITE : ORANGE, fade);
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

    private static Vec3 transverse(Vec3 direction) { return direction.cross(Math.abs(direction.y) > .94 ? EAST : UP).normalize(); }
}
