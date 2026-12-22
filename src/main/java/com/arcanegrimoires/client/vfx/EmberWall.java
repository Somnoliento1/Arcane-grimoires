package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.FireSpells;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class EmberWall {
    static final int FLASH_TICKS = 9;
    private static final int RED = 0xE8360F, ORANGE = 0xFF711D, GOLD = 0xFFBB46, WHITE = 0xFFF2AD;
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    private static final double TURN = Math.PI * 2;

    private record FlamePoint(Vec3 position, int color, float alpha) {}

    private final Vec3 base, front, across;

    EmberWall(ArcaneVisuals.SpellCue cue) {
        base = cue.target();
        front = normal(cue.facing());
        across = front.cross(UP);
    }

    void render(ArcaneMesh glow, ArcaneMesh dark, float age, Vec3 camera) {
        float life = 1 - ProceduralPlayerPose.inOutSine((age - (FireSpells.WALL_TICKS - 5)) / 5);
        if (life <= .005F) { return; }
        ArcaneMesh fire = glow.twoSided();
        float opening = ProceduralPlayerPose.outCubic((age + .45F) / 3);
        float rise = ProceduralPlayerPose.expo(age / 6);
        fissure(fire, dark, age, opening, life);
        if (rise > 0) {
            boolean nearby = base.distanceToSqr(camera) < 24 * 24;
            curtains(fire, age, rise, life, nearby ? 32 : 18, nearby ? 10 : 6);
            hotBase(fire, age, rise, life);
            embers(glow, age, camera, rise, life);
        }
    }

    private void fissure(ArcaneMesh glow, ArcaneMesh dark, float age, float opening, float life) {
        Vec3 previous = null;
        for (int cut = 0; cut <= 20; cut++) {
            double x = (cut / 10.0 - 1) * 2 * opening;
            double z = Math.sin(cut * 3.66) * .075 + Math.sin(cut * 1.51) * .066;
            Vec3 next = local(x, .018, z);
            if (previous != null) {
                dark.line(previous, next, UP, .25, 0x351608, life * opening * .83F);
                glow.line(previous.add(0, .004, 0), next.add(0, .004, 0), UP, .23, RED, life * opening * .35F);
                glow.line(previous.add(0, .009, 0), next.add(0, .009, 0), UP, .068, GOLD, life * opening * .94F);
                glow.line(previous.add(0, .013, 0), next.add(0, .013, 0), UP, .025, WHITE, life * opening);
            }
            previous = next;
        }

        float presence = life * opening * (.43F + .39F * (1 - ProceduralPlayerPose.inOutSine((age - 6) / 11)));
        for (int seal = -1; seal <= 1; seal++) {
            Vec3 position = local(1.37 * seal * opening, .028, 0);
            RunicSeal.incendiary(glow, position, across, front, (seal == 0 ? .35 : .255) * opening,
                    age * (seal == 0 ? -1.4 : 1.6), presence);
        }
    }

    private void curtains(ArcaneMesh glow, float age, float rise, float life, int columns, int rows) {
        for (int layer = -1; layer <= 1; layer++) {
            FlamePoint[] previous = null;
            for (int column = 0; column <= columns; column++) {
                double x = column * 4.0 / columns - 2;
                FlamePoint[] points = new FlamePoint[rows + 1];
                for (int row = 0; row <= rows; row++) {
                    double height = row / (double) rows;
                    points[row] = flame(x, height, age, layer, rise, life);
                    if (previous != null && row > 0) {
                        FlamePoint a = previous[row - 1], b = points[row - 1], c = points[row], d = previous[row];
                        glow.gradient(a.position, b.position, c.position, d.position,
                                a.color, (a.alpha + b.alpha) * .5F, c.color, (c.alpha + d.alpha) * .5F);
                    }
                }
                previous = points;
            }
        }
    }

    private void hotBase(ArcaneMesh glow, float age, float rise, float life) {
        for (int side = -1; side <= 1; side += 2) {
            Vec3 lastBase = null, lastTip = null;
            for (int segment = 0; segment <= 24; segment++) {
                double x = segment / 6.0 - 2;
                double wave = .5 + .5 * Math.sin(x * 7.4 - age * .66 + side * 1.3);
                double y = (.18 + .32 * wave * wave) * rise;
                Vec3 basePoint = local(x, .022, side * (.15 + .027 * wave));
                Vec3 tip = local(x, y, side * (.11 + .13 * wave));
                if (lastBase != null) {
                    glow.gradient(lastBase, basePoint, tip, lastTip, WHITE, life * .86F, GOLD, 0);
                    glow.line(lastBase.add(0, .018, 0), basePoint.add(0, .018, 0), UP, .085, WHITE, life * .8F);
                }
                lastBase = basePoint;
                lastTip = tip;
            }
        }
    }

    private FlamePoint flame(double x, double t, double age, int layer, float rise, float life) {
        double tongue = .62 * Math.sin(x * 7.9 + layer * 1.8 - age * .30)
                + .38 * Math.sin(x * 16.8 - layer * .89 + age * .56);
        double crown = Mth.clamp(.82 + .23 * tongue + .075 * Math.sin(age * .46 + x * 2.9), .59, 1);
        double y = 3 * crown * t * rise;
        double flicker = Math.sin(x * 11.3 + layer * 2.5 - y * 5.8 + age * .73);
        double billow = Math.sin(x * 3.2 + layer * .98 - y * 2.75 + age * .44);
        double z = layer * (.09 + .13 * t) + (.04 + .12 * t) * billow;
        double swing = .09 * t * Math.sin(age * .57 - y * 3.1 + layer + x * 4.7);
        double edge = .76 + .24 * Mth.clamp((2 - Math.abs(x)) * 5, 0, 1);
        double baseLight = Math.max(0, 1 - t * 3.7);
        double stream = .46 + .45 * Math.pow(.5 + .5 * flicker, 1.35);
        double opacity = edge * stream * Mth.clamp((1 - t) * 2.6, 0, 1) * (layer == 0 ? .65 : .38);
        int upper = VolumeMesh.blend(RED, ORANGE, .38 + .32 * (1 - t) + .15 * flicker);
        int color = VolumeMesh.blend(upper, WHITE, baseLight * .93);
        return new FlamePoint(local(Mth.clamp(x + swing, -2, 2), y, z), color, (float) (opacity * life));
    }

    private void embers(ArcaneMesh glow, float age, Vec3 camera, float rise, float life) {
        for (int ember = 0; ember < 28; ember++) {
            double duration = 18 + (ember * 7 % 15);
            double elapsed = age - (ember * 5 % 26) * .38;
            if (elapsed < 0) { continue; }
            double progress = elapsed / duration - Math.floor(elapsed / duration);
            double x = -1.93 + 3.86 * (ember * 11 % 29) / 28.0;
            double y = .11 + progress * (3.35 + (ember % 5) * .25) * rise;
            double drift = Math.sin(age * .15 + ember * 3.91);
            Vec3 point = local(x + progress * drift * .32, y, progress * (.28 * drift + .15));
            float alpha = life * rise * (float) Math.pow(Math.sin(progress * Math.PI), .62);
            Vec3 n = camera.subtract(point).normalize();
            Vec3 u = basis(n), v = n.cross(u);
            glow.glowDisc(point, u, v, .082 + (ember % 3) * .023, ORANGE, alpha * .68F);
            glow.line(point.add(0, -.12, 0), point, n, .018, WHITE, alpha * .86F);
        }
    }

    static void flash(ArcaneMesh mesh, Vec3 point, Vec3 facing, Vec3 camera, float age) {
        float t = Mth.clamp(age / FLASH_TICKS, 0, 1);
        float fade = 1 - t;
        double expansion = ProceduralPlayerPose.outCubic(t);
        Vec3 across = normal(facing).cross(UP);
        Vec3 face = camera.subtract(point).normalize();
        Vec3 u = basis(face), v = face.cross(u);
        mesh.glowDisc(point, u, v, .37 + .21 * expansion, ORANGE, fade * .93F);
        mesh.glowDisc(point, u, v, .18 + .12 * expansion, WHITE, fade * fade);
        ArcaneMesh ring = mesh.twoSided();
        double radius = .10 + .46 * expansion;
        ring.ring(point, across, UP, radius, t * 2, 24, .034, GOLD, fade * .88F);
        for (int spark = 0; spark < 9; spark++) {
            double a = spark * TURN / 9 + .38 * Math.sin(spark * 3.76);
            Vec3 ray = ArcaneMesh.radial(point, across, UP, radius * (1.12 + (spark % 3) * .16), a);
            Vec3 inner = ray.lerp(point, .23 * fade);
            mesh.line(inner, ray, face, .04, WHITE, fade);
        }
    }

    private Vec3 local(double x, double y, double z) { return base.add(across.scale(x)).add(front.scale(z)).add(0, y, 0); }

    private static Vec3 normal(Vec3 direction) {
        Vec3 horizontal = direction.multiply(1, 0, 1).normalize();
        return horizontal.lengthSqr() < .5 ? SOUTH : horizontal;
    }

    private static Vec3 basis(Vec3 axis) { return (Math.abs(axis.y) < .9 ? UP : EAST).cross(axis).normalize(); }
}
