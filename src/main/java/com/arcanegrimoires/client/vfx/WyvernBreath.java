package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.experimental.WyvernRiding;
import com.arcanegrimoires.experimental.WyvernVariant;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A continuous jet, drawn in entity-local world axes in the additive lightning pass. */
public final class WyvernBreath {
    private record Palette(int core, int middle, int edge) {}
    private static final Palette LIGHTNING = new Palette(0xE6FCFF, 0x5ADFFF, 0x136CFF);
    private static final Palette FIRE = new Palette(0xFFF098, 0xFF730E, 0xE21002);
    private static final Palette VENOM = new Palette(0xDCFF71, 0x60EA16, 0x018A39);
    private static final Palette FROST = new Palette(0xEFFFFF, 0x72F7FF, 0x837AFF);

    public record Mouth(Vec3 position, Vec3 forward) {
        // The two matrices map authored model coordinates into the same space as the jet.
        public static Mouth sample(Matrix4fc head, Matrix4fc jaw) {
            Vec3 upper = new Vec3(head.transformPosition(new Vector3f(0, 33.3F / 16, -47.8F / 16)));
            Vec3 lower = new Vec3(jaw.transformPosition(new Vector3f(0, 34F / 16, -48.5F / 16)));
            Vec3 inside = new Vec3(head.transformPosition(new Vector3f(0, 33.5F / 16, -35F / 16)));
            Vec3 source = upper.lerp(lower, .46);
            return new Mouth(source, source.subtract(inside).normalize());
        }
    }

    // Match the tangent between the teeth, then bend smoothly onto the damage ray.
    // The correction vanishes entirely at the impact; no previous world position is retained.
    private record Jet(Vec3 mouth, Vec3 axis, Vec3 bend, double transition) {
        Vec3 point(double d) {
            double weight = Math.max(0, 1 - d / transition);
            return mouth.add(axis.scale(d)).add(bend.scale(d * weight * weight));
        }
    }
    private static final int SIDES = 12;
    private static final float RELEASE = WyvernRiding.Attack.BREATH.hit;
    private static final Vec3 UP = new Vec3(0, 1, 0), X = new Vec3(1, 0, 0);

    private WyvernBreath() {}

    public static void render(ArcaneMesh mesh, Mouth source, Vec3 end, Vec3 view, float time, float scale,
                              boolean riding, WyvernVariant variant) {
        Vec3 mouth = source.position();
        Palette palette = switch (variant) {
            case ASH -> LIGHTNING;
            case CRIMSON -> FIRE;
            case MOSS -> VENOM;
            case AZURE -> FROST;
        };
        float charge = WyvernRiding.envelope(time, 16, RELEASE, 53, 57);
        if (charge <= 0) return;
        Vec3 right = perpendicular(view), up = view.cross(right).normalize();
        float flicker = .93F + .07F * Mth.sin(time * 2.48F);
        float energy = charge * flicker * (riding ? .62F : 1F);
        double glow = scale * (.19 + .53 * charge);
        mesh.glowDisc(mouth, right, up, glow * 2.15, palette.edge, energy * .57F);
        mesh.glowDisc(mouth, right, up, glow, palette.middle, energy * .97F);
        mesh.glowDisc(mouth, right, up, glow * .52, palette.core, energy);
        if (time < RELEASE) {
            // Ionized threads spiral into the throat during the intake.
            for (int i = 0; i < 7; i++) {
                double angle = time * .27 + i * 2.39996;
                double radius = scale * (1 - Mth.frac(time * .094 + i * .37));
                Vec3 tip = ArcaneMesh.radial(mouth, right, up, radius, angle);
                Vec3 tail = ArcaneMesh.radial(mouth, right, up, radius + .25, angle - .29);
                mesh.line(tip, tail, view, .033, palette.middle, energy * .8F);
            }
            return;
        }
        double distance = end.distanceTo(mouth);
        if (distance < .08) return;
        Vec3 axis = end.subtract(mouth).scale(1 / distance);
        Vec3 u = perpendicular(axis), v = axis.cross(u);
        Jet jet = new Jet(mouth, axis, source.forward().subtract(axis), Math.min(distance, 5.5 * scale));
        float burst = WyvernRiding.envelope(time, RELEASE - .45F, RELEASE + .55F, 54, 57);
        float intensity = burst * (riding ? .55F : 1F);
        int sections = Mth.clamp((int) Math.ceil(distance * 2.25), 6, 40);
        // Keep a closed white core when viewed down the barrel. The turbulent outer
        // lobes advect along the stream instead of flickering randomly between frames.
        Vec3[][] last = new Vec3[3][SIDES], next = new Vec3[3][SIDES];
        for (int i = 0; i <= sections; i++) {
            double t = (double) i / sections, d = distance * t;
            double wave = 2.8 * d - 1.87 * time;
            double base = (.105 * scale + .085 * d) * (.53 + .47 * burst);
            double rad = base * (1 + .095 * Math.sin(wave) + .064 * Math.cos(wave * 1.73));
            double flutter = rad * Math.min(1, d * d) * Math.min(1, distance - d);
            Vec3 center = jet.point(d)
                    .add(u.scale(.083 * flutter * Math.sin(wave * .52)))
                    .add(v.scale(.094 * flutter * Math.cos(wave * .68)));
            float fade = (float) (1 - .31 * t * t);
            for (int j = 0; j < SIDES; j++) {
                double angle = j * Math.TAU / SIDES + .18 * Math.sin(d * .83 - time * .37);
                double noise = .22 * Math.cos(angle * 3 + wave) + .17 * Math.sin(angle * 5 - wave * .57);
                Vec3 spoke = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
                next[0][j] = center.add(spoke.scale(rad * (.43 + .22 * noise)));
                next[1][j] = center.add(spoke.scale(rad * (.82 + .59 * noise)));
                next[2][j] = center.add(spoke.scale(rad * (1.18 + noise)));
            }
            if (i > 0) {
                for (int j = 0; j < SIDES; j++) {
                    int k = (j + 1) % SIDES;
                    float shimmer = (float) (.78 + .22 * Math.sin(wave + j * 2.4));
                    band(mesh, last[0], next[0], j, k, palette.core, intensity * .77F * fade);
                    band(mesh, last[1], next[1], j, k, palette.middle, intensity * .43F * fade * shimmer);
                    band(mesh, last[2], next[2], j, k, palette.edge, intensity * .32F * fade * shimmer);
                }
            }
            if (i % 2 == 0) {
                // Compress only the longitudinal part of the halo near the hit plane.
                double flatten = 1 - Math.min(1, (distance - d) / (rad * 2.35));
                Vec3 across = right.subtract(axis.scale(flatten * right.dot(axis)));
                Vec3 vertical = up.subtract(axis.scale(flatten * up.dot(axis)));
                mesh.glowDisc(center, across, vertical, rad * 2.35, palette.edge, intensity * .14F);
                mesh.glowDisc(center, across, vertical, rad * 1.25, palette.middle, intensity * .23F);
            }
            var swap = last;
            last = next;
            next = swap;
        }

        // Ragged, tapered tongues and small flashes peel away from the main jet.
        for (int i = 0; i < 33; i++) {
            double f = Mth.frac(time * (.061 + .004 * (i % 5)) + i * .618034);
            double theta = 2.39996 * i + .32 * time;
            double d = distance * f;
            double radius = (.10 * scale + .085 * d) * (1.02 + .18 * (i % 4));
            Vec3 p = ArcaneMesh.radial(jet.point(d), u, v, radius, theta);
            double reach = Math.min(d, .27 + radius * 1.45);
            Vec3 q = ArcaneMesh.radial(jet.point(d - reach), u, v, radius * .53, theta - .36);
            Vec3 side = axis.cross(p.subtract(q)).normalize().scale(radius * .18);
            float opacity = intensity * (float) Math.sin(f * Math.PI);
            mesh.gradient(q.subtract(side), q.add(side), p, p, palette.middle, opacity * .58F, palette.core, 0);
            switch (variant) {
                case ASH -> mesh.line(q, p, view, .034, palette.core, opacity * .65F);
                case CRIMSON -> {
                    Vec3 flame = p.add(UP.scale(.38 * radius));
                    mesh.gradient(q.subtract(side), q.add(side), flame, flame, palette.middle, opacity, palette.edge, .1F * opacity);
                    mesh.glowDisc(flame, right, up, .075, palette.core, opacity);
                }
                case MOSS -> {
                    if (i % 2 == 0) mesh.glowDisc(p, right, up, .28 + radius * .55, palette.edge, opacity * .48F);
                    mesh.ring(p, right, up, .03 + .07 * f, theta, 7, .019, palette.middle, opacity * .64F);
                }
                case AZURE -> {
                    Vec3 shard = up.scale(.13 * radius);
                    mesh.quad(q.lerp(p, .58), p.add(shard), p.add(axis.scale(.16)), p.subtract(shard),
                            palette.core, opacity * .83F);
                }
            }
            mesh.glowDisc(p, right, up, .14 + .22 * radius, palette.middle, opacity * .48F);
        }
        Vec3 impact = end.subtract(axis.scale(.07));
        mesh.glowDisc(impact, u, v, Math.min(2.5, .3 + distance * .18), palette.middle, intensity * .72F);
        mesh.glowDisc(impact, u, v, Math.min(1.1, .2 + distance * .07), palette.core, intensity * .93F);
    }

    private static Vec3 perpendicular(Vec3 direction) {
        return direction.cross(Math.abs(direction.y) > .95 ? X : UP).normalize();
    }

    private static void band(ArcaneMesh mesh, Vec3[] a, Vec3[] b, int j, int k, int color, float energy) {
        mesh.quad(a[j], a[k], b[k], b[j], color, energy);
    }
}
