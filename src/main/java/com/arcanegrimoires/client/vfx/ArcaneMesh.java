package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

public final class ArcaneMesh {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private final PoseStack stack;
    private final VertexConsumer vertices;
    private final boolean twoSided;

    public ArcaneMesh(PoseStack stack, VertexConsumer vertices) {
        this(stack, vertices, false);
    }

    private ArcaneMesh(PoseStack stack, VertexConsumer vertices, boolean twoSided) {
        this.stack = stack;
        this.vertices = vertices;
        this.twoSided = twoSided;
    }

    ArcaneMesh twoSided() { return new ArcaneMesh(stack, vertices, true); }

    public void ring(Vec3 center, Vec3 u, Vec3 v, double radius, double angle, int sides, double width, int color, float alpha) {
        Vec3 before = radial(center, u, v, radius, angle);
        for (int i = 1; i <= sides; i++) {
            Vec3 after = radial(center, u, v, radius, angle + Mth.TWO_PI * i / sides);
            line(before, after, u.cross(v), width, color, alpha);
            before = after;
        }
    }

    public void circle(Vec3 center, double radius, double angle, int sides, int color, float alpha) {
        ring(center, new Vec3(1, 0, 0), new Vec3(0, 0, 1), radius, angle, sides, 0.035, color, alpha);
    }

    public void sphere(Vec3 center, double radius, double rotation, int color, int accent, float alpha) {
        for (int i = -2; i <= 2; i++) {
            double lat = i * .52;
            circle(center.add(0, Math.sin(lat) * radius, 0), Math.cos(lat) * radius, rotation, 26, color, alpha);
        }
        for (int i = 0; i < 4; i++) {
            double angle = rotation + i * Math.PI / 4;
            ring(center, UP, new Vec3(Math.cos(angle), 0, Math.sin(angle)), radius, angle, 26, .024, accent, alpha * .7F);
        }
    }

    public void ribbon(DoubleFunction<Vec3> path, int points, Vec3 normal, double width, int base, int glow, float alpha) {
        List<Vec3> controls = new ArrayList<>(points + 1);
        for (int i = 0; i <= points; i++) { controls.add(path.apply(i / (double) points)); }
        for (int i = 0; i < points; i++) {
            Vec3 a = controls.get(Math.max(0, i - 1)), b = controls.get(i);
            Vec3 c = controls.get(i + 1), d = controls.get(Math.min(points, i + 2));
            Vec3 prev = b;
            for (int j = 1; j <= 3; j++) {
                double t = j / 3.0;
                Vec3 next = catmull(a, b, c, d, t);
                double part = (i + t) / points;
                double strip = (.52 + .48 * Math.sin(part * Math.PI)) * width;
                float opacity = alpha * (float) (.42 + .58 * Math.sin(part * Math.PI));
                line(prev, next, normal, strip, base, opacity * .62F);
                line(prev, next, normal, strip * .24, glow, opacity);
                prev = next;
            }
        }
    }

    private static Vec3 catmull(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double t) {
        return b.scale(2).add(c.subtract(a).scale(t))
                .add(a.scale(2).add(b.scale(-5)).add(c.scale(4)).subtract(d).scale(t*t))
                .add(a.scale(-1).add(b.scale(3)).add(c.scale(-3)).add(d).scale(t*t*t)).scale(.5);
    }

    public void cross(Vec3 from, Vec3 to, double width, int color, float alpha) {
        line(from, to, UP, width, color, alpha);
        line(from, to, new Vec3(0, 0, 1), width, color, alpha);
    }

    public void line(Vec3 from, Vec3 to, Vec3 normal, double width, int color, float alpha) {
        Vec3 direction = to.subtract(from);
        if (direction.lengthSqr() < 1.0E-8) { return; }
        Vec3 side = direction.cross(normal).normalize();
        if (side.lengthSqr() < .01) { side = direction.cross(new Vec3(1, 0, 0)).normalize(); }
        Vec3 offset = side.scale(width * .5);
        quad(from.subtract(offset), from.add(offset), to.add(offset), to.subtract(offset), color, alpha);
    }

    public void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float alpha) {
        vertex(a, color, alpha);
        vertex(b, color, alpha);
        vertex(c, color, alpha);
        vertex(d, color, alpha);
        if (twoSided) {
            vertex(d, color, alpha);
            vertex(c, color, alpha);
            vertex(b, color, alpha);
            vertex(a, color, alpha);
        }
    }

    void gradient(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int bottom, float bottomAlpha, int top, float topAlpha) {
        vertex(a, bottom, bottomAlpha);
        vertex(b, bottom, bottomAlpha);
        vertex(c, top, topAlpha);
        vertex(d, top, topAlpha);
        if (twoSided) {
            vertex(d, top, topAlpha);
            vertex(c, top, topAlpha);
            vertex(b, bottom, bottomAlpha);
            vertex(a, bottom, bottomAlpha);
        }
    }

    void coloredQuad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int colorA, int colorB, int colorC, int colorD, float alpha) {
        vertex(a, colorA, alpha);
        vertex(b, colorB, alpha);
        vertex(c, colorC, alpha);
        vertex(d, colorD, alpha);
        if (twoSided) {
            vertex(d, colorD, alpha);
            vertex(c, colorC, alpha);
            vertex(b, colorB, alpha);
            vertex(a, colorA, alpha);
        }
    }

    /** One quad with an independent color and opacity at every corner. */
    void shaded(Vec3 a, int colorA, float alphaA, Vec3 b, int colorB, float alphaB,
                Vec3 c, int colorC, float alphaC, Vec3 d, int colorD, float alphaD) {
        vertex(a, colorA, alphaA);
        vertex(b, colorB, alphaB);
        vertex(c, colorC, alphaC);
        vertex(d, colorD, alphaD);
        if (twoSided) {
            vertex(d, colorD, alphaD);
            vertex(c, colorC, alphaC);
            vertex(b, colorB, alphaB);
            vertex(a, colorA, alphaA);
        }
    }

    void glowDisc(Vec3 center, Vec3 u, Vec3 v, double radius, int color, float alpha) {
        int sides = 12;
        Vec3 before = center.add(u.scale(radius));
        for (int i = 1; i <= sides; i++) {
            Vec3 after = radial(center, u, v, radius, Math.PI * 2 * i / sides);
            vertex(center, color, alpha);
            vertex(before, color, 0);
            vertex(after, color, 0);
            vertex(center, color, alpha);
            if (twoSided) {
                vertex(center, color, alpha);
                vertex(after, color, 0);
                vertex(before, color, 0);
                vertex(center, color, alpha);
            }
            before = after;
        }
    }

    private void vertex(Vec3 p, int color, float alpha) {
        vertices.addVertex(stack.last().pose(), (float) p.x, (float) p.y, (float) p.z)
                .setColor(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (255 * Mth.clamp(alpha, 0, 1)));
    }

    public static Vec3 radial(Vec3 center, Vec3 u, Vec3 v, double radius, double angle) {
        return center.add(u.scale(radius * Math.cos(angle))).add(v.scale(radius * Math.sin(angle)));
    }
}
