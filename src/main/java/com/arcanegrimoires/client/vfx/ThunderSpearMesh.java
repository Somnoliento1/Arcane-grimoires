package com.arcanegrimoires.client.vfx;

import net.minecraft.world.phys.Vec3;

/** A javelin of crimson crystal with a jagged head and current running along the shaft. */
final class ThunderSpearMesh {
    static final double LENGTH = 2.15;
    private static final int BODY = 0x7A1020, EDGE = 0xFF6470;

    private ThunderSpearMesh() {}

    static void draw(CrimsonBolt bolt, Vec3 tip, Vec3 heading, double roll, double scale, float alpha, float time, long seed) {
        if (alpha <= .01F) { return; }
        Vec3 h = heading.normalize(), base = CrimsonBolt.side(h), turned = h.cross(base);
        Vec3 x = base.scale(Math.cos(roll)).add(turned.scale(Math.sin(roll)));
        Vec3 y = h.cross(x);
        var solid = bolt.solid();
        var glow = bolt.glow().twoSided();
        // Head: a long blade, and two pairs of barbs swept back like a bolt.
        blade(solid, glow, tip, h, x, y, .92 * scale, .125 * scale, .045 * scale, alpha);
        for (int i = 0; i < 2; i++) {
            Vec3 root = tip.subtract(h.scale((.62 + .34 * i) * scale));
            for (int side = -1; side <= 1; side += 2) {
                Vec3 out = x.scale(side * (.3 - .08 * i)).subtract(h.scale(.42)).scale(scale);
                Vec3 end = root.add(out);
                blade(solid, glow, end, out.normalize(), x.cross(y).cross(out).normalize(), y, out.length(), .055 * scale, .03 * scale, alpha);
            }
        }
        // Shaft: three crystals out of line, so it looks like a frozen discharge.
        Vec3 a = tip.subtract(h.scale(.8 * scale));
        for (int i = 0; i < 3; i++) {
            double next = i == 2 ? 0 : (i % 2 == 0 ? .05 : -.045);
            Vec3 b = tip.subtract(h.scale((.8 + (LENGTH - .8) * (i + 1) / 3) * scale)).add(x.scale(next * scale));
            VolumeMesh.crystal(solid, glow, b.subtract(h.scale(.05 * scale)), a.add(h.scale(.07 * scale)), (.05 - .008 * i) * scale, 4, roll, BODY, EDGE, alpha);
            a = b;
        }
        Vec3 tail = tip.subtract(h.scale(LENGTH * scale));
        for (int i = 0; i < 2; i++) {
            bolt.strand(CrimsonBolt.path(tail, tip.subtract(h.scale(.12 * scale)), seed * 37 + bolt.beat * 5 + i, .055, false), .011 * scale, alpha * .85F, 0, .5);
        }
        bolt.flare(tip.subtract(h.scale(.5 * scale)), .55 * scale, CrimsonBolt.CRIMSON, alpha * .4F);
    }

    /** Flat rhombus with a ridge: four faces that catch the light differently. */
    private static void blade(ArcaneMesh solid, ArcaneMesh glow, Vec3 tip, Vec3 h, Vec3 x, Vec3 y, double length, double width, double depth, float alpha) {
        Vec3 waist = tip.subtract(h.scale(length * .68)), end = tip.subtract(h.scale(length));
        Vec3 left = waist.subtract(x.scale(width)), right = waist.add(x.scale(width));
        Vec3 up = waist.add(y.scale(depth)), down = waist.subtract(y.scale(depth));
        int bright = VolumeMesh.blend(BODY, EDGE, .55), mid = VolumeMesh.blend(BODY, EDGE, .25), low = VolumeMesh.blend(BODY, 0x14020A, .35);
        solid.quad(tip, left, up, tip, mid, alpha);
        solid.quad(tip, up, right, tip, bright, alpha);
        solid.quad(tip, right, down, tip, mid, alpha);
        solid.quad(tip, down, left, tip, low, alpha);
        solid.quad(end, up, left, end, low, alpha);
        solid.quad(end, right, up, end, mid, alpha);
        solid.quad(end, down, right, end, low, alpha);
        solid.quad(end, left, down, end, BODY, alpha);
        double line = Math.max(.008, width * .16);
        glow.cross(tip, left, line, CrimsonBolt.ROSE, alpha * .9F);
        glow.cross(tip, right, line, CrimsonBolt.ROSE, alpha * .9F);
        glow.cross(tip, up.lerp(end, .3), line, CrimsonBolt.HOT, alpha * .7F);
    }
}
