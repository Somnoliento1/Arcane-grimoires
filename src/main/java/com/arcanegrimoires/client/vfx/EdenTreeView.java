package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.EdenGarden;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The seed, magic circle and light effects around the Sacred Tree. */
final class EdenTreeView {
    static final double HEIGHT = 85;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    private static final int BARK = 0x36271B;
    private static final int BARK_LIGHT = 0x635038;
    private static final int FOREST = 0x214B20;
    private static final int LEAF = 0x408F34;
    private static final int EMERALD = 0x27C757;
    private static final int MINT = 0xB1FF9B;
    private static final int GOLD = 0xFFA627;
    private static final int LIGHT_GOLD = 0xFFDD79;
    private static final double GOLDEN_ANGLE = 2.399963;

    private EdenTreeView() {}

    static Vec3 seedPosition(Vec3 origin, Vec3 center, float age) {
        double travel = Mth.clamp(age / 11, 0, 1);
        return origin.lerp(center.add(0, .15, 0), travel).add(0, Math.sin(travel * Math.PI) * .59, 0);
    }

    static void render(ArcaneMesh glow, ArcaneMesh body, Vec3 eye, Vec3 origin, Vec3 center, float age, float withering, double radius) {
        if (age < 0) return;
        float decay = Mth.clamp(withering / EdenGarden.TREE_WITHER, 0, 1);
        float branchOpacity = 1 - ease(decay * 1.33F);
        float field = ease((age - 11) / 24);
        float fade = 1 - ease(decay);
        if (field > .005F) seal(glow, center.add(0, .055, 0), age, field, fade, radius);
        if (age < 32) seed(glow, body, eye, origin, center, age);
        if (age >= 13 && age < 29) rootLight(glow, center, age);

        float shine = branchOpacity * ease((age - 52) / 19);
        if (shine > .005F) {
            heart(glow, center, eye, age, shine);
            spores(glow, center, eye, age, shine);
        }
        rings(glow, center, age, fade);
        if (decay > 0 && decay < 1) dissolve(glow, eye, center, decay);
    }

    private static Vec3 polar(double angle, double radius, double height) {
        return new Vec3(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    private static void rootLight(ArcaneMesh glow, Vec3 center, float age) {
        float spread = ease((age - 13) / 13);
        float alpha = spread * (1 - ease((age - 23) / 6));
        for (int i = 0; i < 7; i++) {
            double angle = i * GOLDEN_ANGLE;
            Vec3 before = center.add(polar(angle, .27, .04));
            for (int j = 1; j <= 5; j++) {
                double step = j / 5.0;
                Vec3 point = center.add(polar(angle + .32 * Math.sin(step * 3 + i),
                        .27 + step * spread * (1.4 + .30 * (i % 3)), .04 + .035 * Math.sin(Math.PI * step)));
                glow.line(before, point, UP, .037 * (1.2 - step), i % 3 == 0 ? LIGHT_GOLD : EMERALD, alpha);
                before = point;
            }
        }
    }

    private static void seed(ArcaneMesh glow, ArcaneMesh body, Vec3 eye, Vec3 origin, Vec3 center, float age) {
        Vec3 p = seedPosition(origin, center, age);
        float open = ease((age - 11) / 12);
        float shell = 1 - ease((age - 23) / 8);
        float form = ease((age + 1) / 5);
        Vec3 across = eye.subtract(p).cross(UP).normalize();
        if (across.lengthSqr() < .01) across = EAST;
        glow.glowDisc(p, across, UP, (.36 + .25 * open) * form, EMERALD, shell * .62F);
        glow.glowDisc(p, across, UP, (.22 + .17 * open) * form, LIGHT_GOLD, shell * .91F);
        double rotation = age < 11 ? age * .28 : 3.08;
        Vec3 axis = polar(rotation, 1, 0);
        Vec3 width = new Vec3(-axis.z, 0, axis.x);
        for (int part : new int[]{-1, 1}) {
            Vec3 half = p.add(width.scale(part * .30 * open)).add(0, -.07 * open, 0);
            double tilt = .85 * open;
            Vec3 away = width.scale(part * Math.cos(tilt)).add(0, Math.sin(tilt), 0);
            Vec3 top = UP.scale(Math.cos(tilt)).subtract(width.scale(part * Math.sin(tilt)));
            for (int slice = 0; slice < 10; slice++) {
                double from = -1 + slice * .20;
                double to = -1 + (slice + 1) * .20;
                for (int panel = 0; panel < 5; panel++) {
                    double a = Math.PI * panel / 5;
                    double b = Math.PI * (panel + 1) / 5;
                    Vec3 first = shellPoint(half, axis, away, top, from, a, form);
                    Vec3 second = shellPoint(half, axis, away, top, from, b, form);
                    Vec3 third = shellPoint(half, axis, away, top, to, b, form);
                    Vec3 fourth = shellPoint(half, axis, away, top, to, a, form);
                    body.coloredQuad(first, second, third, fourth, BARK_LIGHT, BARK, BARK_LIGHT, GOLD, shell * .96F);
                    if (panel == 0) glow.line(first.add(top.scale(.013)), fourth.add(top.scale(.013)),
                            top, .025 * form, LIGHT_GOLD, shell * .84F);
                }
            }
        }
        float pulse = ease((age - 11) / 9) * (1 - ease((age - 23) / 9));
        if (pulse > 0) {
            glow.ring(center.add(0, .06, 0), EAST, SOUTH, (.13 + 1.36 * open), 0, 30, .048, LIGHT_GOLD, pulse);
        }
        float sprout = ease((age - 18) / 11);
        if (sprout > 0) {
            float light = 1 - ease((age - 28) / 4);
            Vec3 shoot = center.add(.06 * sprout, .82 * sprout, .12 * sprout);
            glow.cross(center, shoot, .09 * sprout, EMERALD, light * .84F);
            for (int side : new int[]{-1, 1}) {
                Vec3 tip = shoot.add(width.scale(side * .39 * sprout)).add(0, .16 * sprout, 0);
                Vec3 elbow = shoot.lerp(tip, .55);
                glow.coloredQuad(shoot, elbow.add(axis.scale(-.15 * sprout)), tip, elbow.add(axis.scale(.13 * sprout)),
                        FOREST, LEAF, MINT, EMERALD, light * .89F);
            }
        }
    }

    private static Vec3 shellPoint(Vec3 shell, Vec3 axis, Vec3 away, Vec3 top, double t, double angle, float form) {
        double bulge = Math.sqrt(Math.max(0, 1 - t * t)) * form;
        return shell.add(axis.scale(t * .43 * form)).add(away.scale(.26 * Math.sin(angle) * bulge))
                .add(top.scale(.20 * Math.cos(angle) * bulge));
    }

    private static void heart(ArcaneMesh glow, Vec3 center, Vec3 eye, float age, float alpha) {
        Vec3 core = center.add(-.5, 57.5, .3);
        Vec3 view = eye.subtract(core).normalize();
        Vec3 across = view.cross(UP).normalize();
        if (across.lengthSqr() < .01) across = EAST;
        Vec3 vertical = across.cross(view).normalize();
        float pulse = .91F + .09F * Mth.sin(age * .105F);
        Vec3 radiance = core.add(view.scale(7));
        glow.glowDisc(core, across, vertical, 23 * pulse, GOLD, alpha * .60F);
        glow.glowDisc(radiance, across, vertical, 14.2 * pulse, GOLD, alpha * .66F);
        glow.glowDisc(radiance, across, vertical, 7.0 * pulse, LIGHT_GOLD, alpha * .79F);
        glow.glowDisc(radiance, across, vertical, 2.7 * pulse, 0xFFF4AC, alpha * .84F);
    }

    private static void spores(ArcaneMesh glow, Vec3 center, Vec3 eye, float age, float alpha) {
        for (int i = 0; i < 82; i++) {
            double t = (i * .618033 + age * (.0022 + (i % 4) * .00041)) % 1;
            double initialHeight = 54 + (i % 13) * 2.24;
            Vec3 p = center.add(polar(i * GOLDEN_ANGLE + .17 * Math.sin(t * 7 + i),
                    4.3 + (i % 10) * 2.45 + 2.9 * t, initialHeight - (35 + i % 9 * 2) * t));
            Vec3 tangent = eye.subtract(p).cross(UP).normalize();
            float flicker = (float) Math.sin(Math.PI * t) * alpha;
            glow.glowDisc(p, tangent, UP, .12 + .049 * (i % 4), i % 5 == 0 ? MINT : LIGHT_GOLD, .72F * flicker);
        }
    }

    private static void dissolve(ArcaneMesh glow, Vec3 eye, Vec3 center, float decay) {
        for (int i = 0; i < 154; i++) {
            boolean crown = i < 92;
            float wake = (i % 19) * .027F + (crown ? 0 : .20F);
            float rise = Mth.clamp((decay - wake) / (1 - wake), 0, 1);
            if (rise <= 0) continue;
            double width = crown ? 5 + (i % 23) : 1.2 + (i % 7) * .81;
            double height = crown ? 47 + (i % 24) * 1.42 : (i % 32) * 1.22;
            Vec3 point = center.add(polar(i * GOLDEN_ANGLE + rise * .45, width + rise * (crown ? 3.1 : 1.45),
                    height + rise * (6 + i % 7)));
            Vec3 across = eye.subtract(point).cross(UP).normalize();
            float alpha = (float) Math.sin(Math.PI * rise) * (.76F - .21F * decay);
            glow.glowDisc(point, across, UP, .14 + (i % 4) * .09, i % 3 == 0 ? MINT : LIGHT_GOLD, alpha);
        }
    }

    private static void rings(ArcaneMesh mesh, Vec3 center, float age, float fade) {
        for (int i = 0; i < 4; i++) {
            float open = ease((age - 30 - i * 5) / 13);
            if (open < .005F) continue;
            double radius = (4.7 + i * .68) * open;
            Vec3 hub = center.add(com.arcanegrimoires.magic.EdenTree.trunkCenter(8.7 + i * 9.9));
            double turn = age * (i % 2 == 0 ? .042 : -.030) + i * .4;
            mesh.ring(hub, EAST, SOUTH, radius, turn, 60, .18, EMERALD, fade * open * .36F);
            mesh.ring(hub, EAST, SOUTH, radius, turn, 60, .049, MINT, fade * open * .66F);
            for (int mark = 0; mark < 12; mark++) {
                double angle = turn + mark * Math.TAU / 12;
                mesh.line(hub.add(polar(angle, radius - .13, 0)), hub.add(polar(angle, radius + .26, 0)),
                        UP, .10, LIGHT_GOLD, fade * open * .55F);
            }
        }
    }

    private static void seal(ArcaneMesh mesh, Vec3 center, float age, float grow, float alpha, double reach) {
        double radius = reach * grow;
        mesh.ring(center, EAST, SOUTH, radius, 0, 136, .34, EMERALD, alpha * grow * .16F);
        mesh.ring(center, EAST, SOUTH, radius, 0, 136, .057, MINT, alpha * grow * .74F);
        mesh.ring(center, EAST, SOUTH, radius * .955, 0, 120, .043, EMERALD, alpha * grow * .57F);
        mesh.ring(center, EAST, SOUTH, 5.55 * grow, -.014 * age, 54, .055, LIGHT_GOLD, alpha * grow * .51F);
        for (int i = 0; i < 24; i++) {
            double a = i * Math.TAU / 24;
            Vec3 outer = center.add(polar(a, radius * .995, 0));
            Vec3 inner = center.add(polar(a, radius * .927, 0));
            mesh.line(outer, inner, UP, .063, LIGHT_GOLD, alpha * grow * .67F);
            mesh.line(inner, center.add(polar(a + .031, radius * .955, 0)), UP, .047, EMERALD, alpha * grow * .61F);
            mesh.line(inner, center.add(polar(a - .031, radius * .955, 0)), UP, .047, EMERALD, alpha * grow * .61F);
        }
    }

    private static float ease(float t) { return ProceduralPlayerPose.inOutSine(t); }
}
