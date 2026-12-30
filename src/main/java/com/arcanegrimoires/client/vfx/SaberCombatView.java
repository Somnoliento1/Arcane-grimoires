package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.SaberGust;
import com.arcanegrimoires.client.vfx.SaberView.Brush;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.SaberView.PALE;
import static com.arcanegrimoires.client.vfx.SaberView.SKY;
import static com.arcanegrimoires.client.vfx.SaberView.WHITE;
import static com.arcanegrimoires.client.vfx.SaberView.WIND;
import static com.arcanegrimoires.client.vfx.SaberView.ease;
import static com.arcanegrimoires.client.vfx.SaberView.outCubic;

/** What leaves Saber or whoever carries Excalibur: the gust, the beam and the light of Avalon where it is hit. */
record SaberCombatView(ArcaneVisuals.SaberCue cue, int start, ExcaliburPath path) {
    private static final float DEFLECTED = 11, GUST_FADES = 9;

    static SaberCombatView of(ArcaneVisuals.SaberCue cue, int start, ClientLevel level) {
        return new SaberCombatView(cue, start, cue.effect() == ArcaneVisuals.SaberEffect.BEAM || cue.effect() == ArcaneVisuals.SaberEffect.PLAYER_BEAM ? new ExcaliburPath(cue, level) : null);
    }

    private float duration() {
        return switch (cue.effect()) {
            case GUST -> (float) (cue.length() / SaberGust.SPEED) + GUST_FADES;
            case BEAM, PLAYER_BEAM -> ExcaliburPath.WHOLE + path.late;
            case DEFLECT -> DEFLECTED;
        };
    }

    void tick(ClientLevel level, int tick) { if (path != null) path.tick(level, tick - start); }

    /** What the beam breaks, which has to be there before its light. */
    void rubble(PoseStack stack, MultiBufferSource buffers, float time) { if (path != null) path.rubble(stack, buffers, time - start); }

    boolean finished(int tick) { return tick - start >= duration(); }

    void render(Brush brush, float time) {
        float age = time - start;
        if (age < 0 || age >= duration()) return;
        Vec3 axis = cue.axis().normalize(), side = SaberView.across(axis), up = side.cross(axis);
        switch (cue.effect()) {
            case GUST -> gust(brush, axis, side, up, age);
            case BEAM, PLAYER_BEAM -> path.render(brush, age, cue.effect() == ArcaneVisuals.SaberEffect.BEAM ? 1 : ExcaliburWielder.gathered(cue.boss()));
            case DEFLECT -> deflect(brush, side, up, age / DEFLECTED);
        }
    }

    /** A tunnel of wind that runs along the floor. */
    private void gust(Brush brush, Vec3 axis, Vec3 side, Vec3 up, float age) {
        double front = Math.min(cue.length(), age * SaberGust.SPEED), back = Math.max(0, front - 11);
        float fade = 1 - ease((age - (float) (cue.length() / SaberGust.SPEED)) / GUST_FADES);
        if (front <= .05) return;
        for (double at = .5; at < cue.length(); at += .75) {
            float since = age - (float) (at / SaberGust.SPEED);
            if (since < 0 || since > 7) continue;
            float left = (1 - since / 7) * Math.min(1, since * 2 + .4F);
            brush.ring(cue.origin().add(axis.scale(at)), side, up, .75 + SaberGust.RADIUS * .62 * ease(since / 4), .3 + .1 * since, at % 1.5 < .75 ? WIND : SKY, .42F * left, 0, Mth.TWO_PI);
        }
        for (int i = 0; i < 6; i++) {
            double offset = i * Mth.TWO_PI / 6 + age * .7;
            brush.path(u -> {
                double at = Mth.lerp(u, back, front), open = .5 + .95 * Math.sin(Math.PI * Math.min(1, .12 + u * .8)), angle = offset + at * .62;
                return cue.origin().add(axis.scale(at)).add(side.scale(Math.cos(angle) * open)).add(up.scale(Math.sin(angle) * open));
            }, 26, i % 2 == 0 ? .2 : .1, i % 2 == 0 ? SKY : WIND, fade * .75F, u -> Math.pow(u, .7) * (1 - .3 * u));
        }
        for (int i = 0; i < 22; i++) {
            double angle = i * 2.39996, open = .3 + 1.2 * AshFire.noise(i), from = Mth.lerp((AshFire.noise(i + 40) + age * .11) % 1, back, front);
            Vec3 lane = cue.origin().add(side.scale(Math.cos(angle) * open)).add(up.scale(Math.sin(angle) * open));
            brush.stroke(lane.add(axis.scale(from)), lane.add(axis.scale(Math.min(front, from + 2.4))), .06, WHITE, 0, fade * .5F);
        }
        Vec3 head = cue.origin().add(axis.scale(front));
        if (front < cue.length()) {
            brush.glow(head, 1.9, WIND, .5F);
            brush.ring(head, side, up, 1.15, .7, WHITE, .5F, 0, Mth.TWO_PI);
        } else {
            // Against the wall, or where the wind runs out.
            float spread = (age - (float) (cue.length() / SaberGust.SPEED)) / GUST_FADES;
            SaberView.ringOut(brush, head.subtract(axis.scale(.2)), side, up, spread, .8, 3.4, WIND, .7F);
        }
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 lane = cue.origin().add(0, -.98, 0).add(side.scale(sign * 1.35));
            brush.stroke(lane.add(axis.scale(back)), lane.add(axis.scale(front)), .5, WIND, 0, fade * .4F);
        }
    }

    private void deflect(Brush brush, Vec3 side, Vec3 up, float age) {
        Vec3 at = cue.origin();
        brush.glow(at, 1.2 * outCubic(age * 1.6), WHITE, .9F * (1 - age));
        for (int i = 0; i < 3; i++) SaberView.ringOut(brush, at, side, up, age * 1.35 - i * .16, .1, 1.05 + .25 * i, i == 1 ? PALE : SaberView.DEEP, 1);
        for (int i = 0; i < 6; i++) {
            // The six sides of the pattern of the scabbard.
            double angle = i * Mth.TWO_PI / 6, next = angle + Mth.TWO_PI / 6, open = .25 + .6 * outCubic(age);
            brush.stroke(ArcaneMesh.radial(at, side, up, open, angle), ArcaneMesh.radial(at, side, up, open, next), .09, SKY, 1 - age, 1 - age);
            Vec3 way = ArcaneMesh.radial(Vec3.ZERO, side, up, 1, angle + .5).add(cue.axis().scale(.9));
            brush.stroke(at.add(way.scale(.5 * outCubic(age))), at.add(way.scale(.95 * outCubic(age))), .05, WHITE, 0, 1 - age);
        }
    }

    /** How much of the light of the beam is on the eyes, from 0 to 1. */
    float glare(Vec3 eye, float time) {
        float age = time - start;
        if (cue.effect() != ArcaneVisuals.SaberEffect.BEAM || age < 0 || age > ExcaliburPath.BEAM) return 0;
        Vec3 offset = eye.subtract(cue.origin());
        double along = offset.dot(cue.axis()), away = offset.subtract(cue.axis().scale(Mth.clamp(along, 0, cue.length()))).length();
        if (along > cue.length() * outCubic((age + .7) / 3.2) + 1) return 0;
        return (float) Mth.clamp(1.7 - away / (ExcaliburPath.RADIUS * 1.22), 0, 1) * Math.min(1, age / 2 + .3F) * (1 - ease((age - ExcaliburPath.STEADY) / (ExcaliburPath.BEAM - ExcaliburPath.STEADY)));
    }

    Vec3 shake(Vec3 position, float time) {
        float age = time - start;
        boolean beam = cue.effect() == ArcaneVisuals.SaberEffect.BEAM || cue.effect() == ArcaneVisuals.SaberEffect.PLAYER_BEAM;
        if (!beam && cue.effect() != ArcaneVisuals.SaberEffect.GUST || age < 0 || age > 24) return Vec3.ZERO;
        Vec3 offset = position.subtract(cue.origin());
        double closest = Mth.clamp(offset.dot(cue.axis()), 0, cue.length());
        double falloff = Mth.clamp(1 - offset.subtract(cue.axis().scale(closest)).length() / (beam ? 19 : 7), 0, 1);
        double power = (beam ? 4.2 * Math.exp(-age * .11) : 1.6 * Math.exp(-age * .2)) * falloff;
        return new Vec3(Math.cos(age * 2.19) * power, Math.sin(age * 1.8) * power * .85, 0);
    }
}
