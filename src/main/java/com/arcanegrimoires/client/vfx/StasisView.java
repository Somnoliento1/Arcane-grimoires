package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.TimeSpells;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class StasisView {
    private static final int COLLAPSE_TICKS = 11;
    private static final int LAYERS = 5;
    private static final int WAVE_TICKS = 43;
    private static final int SILVER = 0xD4EDFF, BLUE = 0x578ED0, WHITE = 0xFAFDFF;
    private final int start;
    private final float size;
    private Vec3 center;
    private int releaseAt;
    private int lastHit = Integer.MIN_VALUE / 2;
    private int hits;

    StasisView(ArcaneVisuals.Stasis cue, int tick) {
        start = tick - cue.age();
        releaseAt = start + TimeSpells.STASIS_TICKS;
        center = cue.center();
        size = cue.size();
    }

    void accept(ArcaneVisuals.Stasis cue, int tick) {
        center = cue.center();
        if (cue.stage() == ArcaneVisuals.StasisStage.HIT) {
            lastHit = tick;
            hits++;
        } else if (cue.stage() == ArcaneVisuals.StasisStage.RELEASE) {
            releaseAt = Math.min(tick, releaseAt);
        }
    }

    boolean suspended(int tick) { return tick < releaseAt; }

    boolean finished(int tick) { return tick >= releaseAt + COLLAPSE_TICKS; }

    void render(ArcaneMesh glow, ArcaneMesh solid, Entity target, Vec3 eye, Vec3 right, Vec3 up, int tick, float partial) {
        float now = tick + partial;
        boolean collapsing = now >= releaseAt;
        if (target != null && target.isAlive() && !collapsing) {
            center = target.getPosition(partial).add(0, target.getBbHeight() * .5, 0);
        } else if (target != null && !target.isAlive() && !collapsing) {
            return;
        }
        if (center.distanceToSqr(eye) > 56 * 56) { return; }

        double age = Math.min(now, releaseAt) - start;
        float collapse = Mth.clamp((now - releaseAt) / COLLAPSE_TICKS, 0, 1);
        double contraction = Math.pow(1 - collapse, 2.6);
        float hit = Math.max(0, 1 - (now - lastHit) / 5);
        Vec3 toward = right.cross(up);
        for (int layer = 0; layer < LAYERS; layer++) {
            double emitted = age - layer * 8;
            if (emitted < 0) { continue; }
            double phase = (emitted % WAVE_TICKS) / WAVE_TICKS;
            double roll = age * .051 + layer * .44 + phase * 1.7;
            double opacity = Math.min(1, phase * 11) * Math.min(1, (1 - phase) * 4.6);
            float alpha = (float) (opacity * (1 - collapse));
            double radius = size * (.23 + 1.53 * phase) * contraction;
            if (radius < .06 || alpha < .01F) { continue; }

            var tilted = right.scale(.97).add(toward.scale(.24 * Math.sin(roll + layer))).normalize();
            Vec3 x = tilted.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
            Vec3 y = up.scale(Math.cos(roll)).subtract(tilted.scale(Math.sin(roll)));
            double orbit = .38 * size * phase * contraction;
            Vec3 dial = center.add(right.scale(Math.cos(roll) * orbit)).add(up.scale(Math.sin(roll) * orbit))
                    .add(toward.scale(size * (.33 + phase * .91) * contraction));
            face(glow, dial, x, y, radius, age, hit, alpha, layer);
        }
        if (collapsing) { shatter(glow, solid, right, up, toward, collapse); }
    }

    private void face(ArcaneMesh glow, Vec3 dial, Vec3 x, Vec3 y, double radius, double age, float hit, float alpha, int layer) {
        Vec3 normal = x.cross(y);
        double stroke = Math.max(.012, radius * .021);
        glow.glowDisc(dial, x, y, radius * 1.08, BLUE, alpha * (.08F + .11F * hit));
        glow.ring(dial, x, y, radius, 0, 56, stroke * 3.5, BLUE, alpha * .47F);
        glow.ring(dial, x, y, radius, 0, 56, stroke, SILVER, alpha * .9F);
        glow.ring(dial, x, y, radius * .92, 0, 52, stroke * .62, SILVER, alpha * .61F);
        glow.ring(dial, x, y, radius * .68, 0, 44, stroke * .6, BLUE, alpha * .68F);
        for (int hour = 0; hour < 12; hour++) {
            double angle = hour * Math.PI / 6;
            Vec3 radial = y.scale(Math.cos(angle)).add(x.scale(Math.sin(angle)));
            Vec3 tangent = x.scale(Math.cos(angle)).subtract(y.scale(Math.sin(angle)));
            ClockDial.numeral(glow, hour, dial.add(radial.scale(radius * .80)), tangent, radial, normal, radius, WHITE, SILVER, alpha);
            Vec3 mark = ArcaneMesh.radial(dial, x, y, radius * .95, Math.PI / 2 - angle);
            glow.line(mark, mark.add(radial.scale(radius * .028)), normal, stroke * .80, WHITE, alpha * .8F);
        }

        ClockDial.hand(glow, dial, x, y, normal, radius * .64, age * .154 + hits * .92 + layer * .29, stroke, WHITE, BLUE, alpha);
        ClockDial.hand(glow, dial, x, y, normal, radius * .43, age * .038 + hits * .32 + layer * .18, stroke * 1.43, WHITE, BLUE, alpha);
        glow.glowDisc(dial, x, y, radius * (.12 + .15 * hit), WHITE, alpha * (.53F + .36F * hit));
        if (hit > 0) {
            glow.ring(dial, x, y, radius * (1 + (1 - hit) * .18), 0, 44, stroke * (1 + hit * 3), WHITE, alpha * hit * .86F);
        }
    }

    private void shatter(ArcaneMesh glow, ArcaneMesh solid, Vec3 right, Vec3 up, Vec3 toward, float progress) {
        float fade = 1 - progress;
        double spread = 1 - Math.pow(fade, 3);
        glow.glowDisc(center.add(toward.scale(size * .64)), right, up, size * (.94 + spread), WHITE, fade * fade * .66F);
        for (int shard = 0; shard < 14; shard++) {
            double angle = shard * 2.39996;
            Vec3 axis = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)))
                    .add(toward.scale(Math.sin(shard * 4.3) * .63)).normalize();
            double length = size * (.17 + .19 * Math.abs(Math.sin(shard * 7.1))) * fade;
            Vec3 point = center.add(axis.scale(size * (.18 + spread * (1.15 + .52 * Math.abs(Math.cos(shard * 8.2))))));
            VolumeMesh.crystal(solid, glow, point, point.add(axis.scale(length)), length * .31, 4, angle + progress * 4, BLUE, WHITE, fade);
        }
    }
}
