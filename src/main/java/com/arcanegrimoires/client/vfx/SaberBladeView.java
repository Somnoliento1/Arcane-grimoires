package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.SaberBossEntity.Action;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

/** Samples the actual GeckoLib sword transform after the entity is rendered. */
final class SaberBladeView {
    private static final int GOLD = 0xFFB029;
    private static final int WHITE = 0xFFF4CF;
    private static final int SKY = 0x8DDEFF;
    private static final float TRAIL_AGE = 5;

    private final Deque<Pose> poses = new ArrayDeque<>();
    private Action action;
    private float started;

    private record Pose(Vec3 heel, Vec3 tip, float scale, float time) {}

    void sample(Action next, Vec3 heel, Vec3 tip, float scale, float time) {
        if (action != next || stale(time)) {
            poses.clear();
            action = next;
            started = time;
        }
        Pose latest = poses.peekLast();
        if (latest != null && time - latest.time() < .35F) return;
        poses.addLast(new Pose(heel, tip, scale, time));
        while (poses.size() > 16 || time - poses.getFirst().time() > TRAIL_AGE) poses.removeFirst();
    }

    boolean stale(float time) {
        return poses.isEmpty() || time - poses.getLast().time() > TRAIL_AGE;
    }

    void render(ArcaneMesh mesh, Vec3 eye, float time) {
        if (stale(time)) return;
        Pose blade = poses.getLast();
        if (blade.tip().distanceToSqr(eye) > 64 * 64 || blade.scale() < .01F) return;
        float age = time - started;
        if (action == Action.DEFEAT) {
            defeatSparks(mesh, blade, age, time - blade.time());
            return;
        }
        float opacity = switch (action) {
            case DRAW -> blade.scale() * (1 - .82F * Mth.clamp((age - 29) / 12, 0, 1));
            case SHEATHE -> blade.scale() * .65F;
            case SLASH -> .75F + .22F * Mth.sin(age * .8F);
            case ULTIMATE -> .26F + .74F * Mth.clamp(age / 78, 0, 1);
            default -> 0;
        };
        opacity *= 1 - Mth.clamp((time - blade.time() - 1) / (TRAIL_AGE - 1), 0, 1);
        Vec3 edge = blade.tip().subtract(blade.heel());
        Vec3 side = edge.cross(new Vec3(0, 1, 0)).normalize();
        if (side.lengthSqr() < .01) side = new Vec3(1, 0, 0);
        Vec3 up = edge.normalize().cross(side);
        mesh.line(blade.heel(), blade.tip(), side, .39, GOLD, .49F * opacity);
        mesh.line(blade.heel(), blade.tip(), up, .39, GOLD, .49F * opacity);
        mesh.line(blade.heel(), blade.tip(), side, .19, WHITE, .64F * opacity);
        mesh.line(blade.heel(), blade.tip(), up, .19, WHITE, .64F * opacity);
        if (action == Action.SLASH || action == Action.ULTIMATE && age >= 83) {
            trail(mesh, time, opacity);
        } else {
            double phase = (time * .19) % 1;
            Vec3 glint = blade.heel().lerp(blade.tip(), phase);
            mesh.line(glint.subtract(side.scale(.22)), glint.add(side.scale(.22)), up, .03, SKY, opacity);
            mesh.cross(glint.subtract(up.scale(.16)), glint.add(up.scale(.16)), .034, WHITE, opacity);
        }
    }

    private static void defeatSparks(ArcaneMesh mesh, Pose blade, float age, float sinceSample) {
        float lingering = 1 - Mth.clamp(sinceSample / TRAIL_AGE, 0, 1);
        for (int i = 0; i < 14; i++) {
            double rise = (age * (.079 + i % 3 * .018) + i * .618) % 1;
            double angle = i * 2.39996 + age * .19;
            double spread = .06 + rise * .26;
            var point = blade.heel().lerp(blade.tip(), (i + .5) / 14)
                    .add(Math.cos(angle) * spread, rise * .61, Math.sin(angle) * spread);
            float glow = lingering * (float) Math.sin(Math.PI * rise);
            mesh.cross(point, point.add(0, .035 + rise * .07, 0), .022, i % 4 == 0 ? WHITE : GOLD, glow);
        }
    }

    private void trail(ArcaneMesh mesh, float time, float opacity) {
        Pose before = null;
        for (Pose after : poses) {
            if (before != null && after.tip().distanceToSqr(before.tip()) > .002) {
                float fade = opacity * Mth.clamp(1 - (time - after.time()) / TRAIL_AGE, 0, 1);
                mesh.gradient(before.heel().lerp(before.tip(), .30), after.heel().lerp(after.tip(), .30),
                        after.tip(), before.tip(), GOLD, 0, WHITE, .67F * fade);
                mesh.cross(before.tip(), after.tip(), .085, GOLD, fade);
            }
            before = after;
        }
    }
}
