package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.ExcaliburItem;
import com.arcanegrimoires.boss.SaberGust;
import com.arcanegrimoires.client.vfx.SaberView.Brush;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleUnaryOperator;

import static com.arcanegrimoires.client.vfx.SaberView.AMBER;
import static com.arcanegrimoires.client.vfx.SaberView.GOLD;
import static com.arcanegrimoires.client.vfx.SaberView.PALE;
import static com.arcanegrimoires.client.vfx.SaberView.SKY;
import static com.arcanegrimoires.client.vfx.SaberView.WHITE;
import static com.arcanegrimoires.client.vfx.SaberView.WIND;
import static com.arcanegrimoires.client.vfx.SaberView.ease;
import static com.arcanegrimoires.client.vfx.SaberView.outCubic;

/** What leaves Saber or whoever carries Excalibur: the gust, the beam and the light of Avalon where it is hit. */
record SaberCombatView(ArcaneVisuals.SaberCue cue, int start) {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** Ticks that the beam keeps its strength, and the whole of it. */
    private static final float STEADY = 13, BEAM = 26;
    private static final float DEFLECTED = 11, GUST_FADES = 9;
    /** The light is as wide as what it burns. */
    private static final double WIDE = 4.4;

    private float duration() {
        return switch (cue.effect()) {
            case GUST -> (float) (cue.length() / SaberGust.SPEED) + GUST_FADES;
            case BEAM, PLAYER_BEAM -> BEAM;
            case DEFLECT -> DEFLECTED;
        };
    }

    boolean finished(int tick) { return tick - start >= duration(); }

    void render(Brush brush, float time) {
        float age = time - start;
        if (age < 0 || age >= duration()) return;
        Vec3 axis = cue.axis().normalize(), side = SaberView.across(axis), up = side.cross(axis);
        switch (cue.effect()) {
            case GUST -> gust(brush, axis, side, up, age);
            case BEAM, PLAYER_BEAM -> beam(brush, axis, side, up, age);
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

    private void beam(Brush brush, Vec3 axis, Vec3 side, Vec3 up, float age) {
        float power = Math.min(1, .35F + age / 2) * (1 - ease((age - STEADY) / (BEAM - STEADY)));
        double length = cue.length() * outCubic((age + .7) / 3.2), beat = 1 + .06 * Math.sin(age * 2.3) + .04 * Math.sin(age * 5.1);
        if (length < .05 || power <= 0) return;
        Vec3 from = cue.origin(), to = from.add(axis.scale(length));
        double wide = WIDE * beat * (.35 + .65 * power);
        // It opens from the sword and swells in waves that run to the end.
        DoubleUnaryOperator shape = u -> wide * Math.min(1, .2 + u * length / 3.6) * (1 + .07 * Math.sin(u * length * 1.1 - age * 2.6));
        brush.paint().shaft(from, to, AMBER, 26, u -> 1.25 * shape.applyAsDouble(u), u -> .92 * power);
        brush.paint().glow(to, 3.4 * power * beat, AMBER, .8F * power);
        brush.shaft(from, to, GOLD, 26, u -> 1.6 * shape.applyAsDouble(u), u -> .5 * power);
        brush.shaft(from, to, PALE, 26, u -> .62 * shape.applyAsDouble(u), u -> .75 * power);
        brush.shaft(from, to, WHITE, 26, u -> .3 * shape.applyAsDouble(u), u -> power);
        brush.glow(from, 2 * power * beat, PALE, .8F * power);
        brush.glow(to, 3.2 * power * beat, GOLD, .8F * power);
        brush.glow(to, 1.5 * power * beat, WHITE, power);
        for (int i = 0; i < 3; i++) {
            double offset = i * Mth.TWO_PI / 3 + age * .55;
            brush.path(u -> {
                double angle = offset + u * length * .42;
                return from.add(axis.scale(length * u)).add(side.scale(Math.cos(angle) * wide * .46)).add(up.scale(Math.sin(angle) * wide * .46));
            }, 34, .3 * power, i == 0 ? WHITE : PALE, .7F * power, u -> Math.min(1, u * 5));
        }
        for (int wave = 0; wave < 9; wave++) {
            double at = (age * 1.9 + wave * 3.3) % Math.max(4, cue.length() + 2);
            if (at > length) continue;
            brush.ring(from.add(axis.scale(at)), side, up, wide * (.55 + .1 * (wave % 3)), .4 * power, wave % 2 == 0 ? WHITE : GOLD, .6F * power, 0, Mth.TWO_PI);
        }
        for (int i = 0; i < 46; i++) {
            double run = (AshFire.noise(i) + age * (.05 + .05 * AshFire.noise(i + 70))) % 1, angle = i * 2.39996, open = wide * (.42 + .5 * AshFire.noise(i + 140));
            Vec3 at = from.add(axis.scale(length * run)).add(side.scale(Math.cos(angle) * open)).add(up.scale(Math.sin(angle) * open));
            brush.stroke(at, at.add(axis.scale(1.2 + AshFire.noise(i + 210))), .07 + .05 * power, i % 4 == 0 ? WHITE : PALE, 0, .8F * power * (float) Math.sin(Math.PI * run));
        }
        Vec3 floor = from.add(0, -1.08, 0);
        brush.stroke(floor, floor.add(axis.scale(length)), 7 * power, GOLD, .3F * power, .34F * power);
        SaberView.ringOut(brush, floor, side, new Vec3(axis.x, 0, axis.z).normalize(), age / 12, .8, 5.5, PALE, .9F);
        SaberView.ringOut(brush, from.add(axis.scale(.4)), side, up, age / 9, .5, 3.4, WHITE, .9F);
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
        if (cue.effect() != ArcaneVisuals.SaberEffect.BEAM || age < 0 || age > BEAM) return 0;
        Vec3 offset = eye.subtract(cue.origin());
        double along = offset.dot(cue.axis()), away = offset.subtract(cue.axis().scale(Mth.clamp(along, 0, cue.length()))).length();
        if (along > cue.length() * outCubic((age + .7) / 3.2) + 1) return 0;
        return (float) Mth.clamp(1.7 - away / (WIDE * .62), 0, 1) * Math.min(1, age / 2 + .3F) * (1 - ease((age - STEADY) / (BEAM - STEADY)));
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

    // The player with Excalibur in the hand.

    static void playerCharge(ArcaneMesh mesh, Player player, float partial) {
        float age = player.getTicksUsingItem() + partial, t = Mth.clamp(age / ExcaliburItem.FULL_CHARGE, 0, 1);
        float yaw = player.getViewYRot(partial) * Mth.DEG_TO_RAD;
        Vec3 axis = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), side = SaberView.across(axis);
        Vec3 feet = player.getPosition(partial).add(0, .035, 0);
        float glow = Math.min(1, age / 12) * (.3F + .7F * t);
        mesh.ring(feet, side, axis, 1.05 + .75 * t, age * .09, 48, .08, GOLD, glow * .55F);
        mesh.ring(feet, side, axis, .84 + .65 * t, -age * .12, 36, .033, PALE, glow * .8F);
        wind(mesh, feet, side, axis, age, glow, 1.15 + .62 * t);
        Vec3 crest = feet.add(0, 1.8 + 1.45 * t, 0);
        for (int i = 0; i < 13; i++) {
            double phase = (age * (.024 + .02 * t) + i / 13.0) % 1;
            double angle = age * .12 + i * 2.39996;
            Vec3 from = ArcaneMesh.radial(feet.lerp(crest, phase), side, axis, (1 - phase) * (1.42 + t * .6), angle);
            Vec3 to = from.lerp(crest, .12 + .14 * t);
            mesh.cross(from, to, .027 + .029 * t, i % 3 == 0 ? SKY : PALE,
                    glow * (float) Math.sin(phase * Math.PI));
        }
    }

    private static void wind(ArcaneMesh mesh, Vec3 floor, Vec3 side, Vec3 axis,
                             float age, float strength, double size) {
        for (int band = 0; band < 3; band++) {
            double offset = band * Mth.TWO_PI / 3;
            double phase = offset + age * .24 * (band == 1 ? -1 : 1);
            int tint = band == 1 ? PALE : SKY;
            mesh.ribbon(u -> ArcaneMesh.radial(floor.add(0, .10 + 1.8 * u, 0), side, axis,
                    size * (1.25 - .46 * u), phase + u * 4.2), 18, UP, .11, tint, WHITE, strength);
            mesh.ring(floor.add(0, .13 + band * .15, 0), side, axis, size * (1.12 + band * .18),
                    phase, 32, .033, tint, strength * .39F);
        }
    }
}
