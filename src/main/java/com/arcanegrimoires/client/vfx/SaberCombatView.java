package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.SaberBossEntity;
import com.arcanegrimoires.boss.ExcaliburItem;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Saber uses the same additive lightning batch as the other world-space spells. */
record SaberCombatView(ArcaneVisuals.SaberCue cue, int start) {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int GOLD = 0xFFB329;
    private static final int PALE_GOLD = 0xFFE58A;
    private static final int WHITE = 0xFFF8DB;
    private static final int BLUE = 0x8EDCFF;

    private int duration() {
        return switch (cue.effect()) {
            case SLASH -> 12;
            case CHARGE -> SaberBossEntity.CHARGE_TICKS;
            case BEAM, PLAYER_BEAM -> 24;
            case DODGE -> 10;
            case DRAW -> SaberBossEntity.DRAW_TICKS;
            case SHEATHE -> SaberBossEntity.SHEATHE_TICKS;
            case DEFEAT -> 17;
        };
    }

    boolean finished(ClientLevel level, int tick) {
        if (tick - start >= duration()) return true;
        return cue.effect() == ArcaneVisuals.SaberEffect.CHARGE
                && level.getEntity(cue.boss()) instanceof SaberBossEntity saber
                && (!saber.isAlive() || tick - start > 4 && saber.action() != SaberBossEntity.Action.ULTIMATE);
    }

    void render(ArcaneMesh mesh, float time) {
        float age = time - start;
        if (age < 0 || age >= duration()) return;
        float t = age / duration();
        Vec3 axis = cue.axis().normalize();
        Vec3 side = side(axis);
        switch (cue.effect()) {
            case SLASH -> slash(mesh, side, axis, t);
            case CHARGE -> charge(mesh, cue.origin(), side, axis, age, t);
            case BEAM, PLAYER_BEAM -> beam(mesh, side, axis, age, t);
            case DODGE -> mesh.ring(cue.origin(), side, axis, .25 + t * .92, age * .2, 24, .028, BLUE, (1 - t) * .65F);
            case DRAW -> wind(mesh, cue.origin(), side, axis, age, .78F * Mth.sin(t * Mth.PI), 1);
            case SHEATHE -> wind(mesh, cue.origin(), side, axis, -age, .65F * (1 - t), .8 + .85 * t);
            case DEFEAT -> defeatDust(mesh, side, axis, age);
        }
    }

    private void defeatDust(ArcaneMesh mesh, Vec3 side, Vec3 forward, float age) {
        float strength = Mth.clamp(age / 2, 0, 1) * (1 - Mth.clamp((age - 9) / 8, 0, 1));
        for (int i = 0; i < 32; i++) {
            double rise = (age * (.047 + i % 5 * .011) + i * .618) % 1;
            double phase = i * 2.39996 + .22 * age + rise * 1.35;
            double radius = .17 + .21 * (i % 4) / 3 + .42 * rise;
            Vec3 center = cue.origin().add(0, .12 + rise * 1.78 + i % 3 * .12, 0);
            Vec3 spark = ArcaneMesh.radial(center, side, forward, radius, phase);
            float glow = strength * (float) Math.sin(Math.PI * rise);
            mesh.cross(spark, spark.add(0, .035 + rise * .073, 0), .018 + i % 3 * .006,
                    i % 5 == 0 ? WHITE : i % 2 == 0 ? GOLD : PALE_GOLD, glow * .9F);
        }
    }

    Vec3 shake(Vec3 position, float time) {
        float age = time - start;
        if ((cue.effect() != ArcaneVisuals.SaberEffect.BEAM && cue.effect() != ArcaneVisuals.SaberEffect.PLAYER_BEAM)
                || age < 0 || age > 17) return Vec3.ZERO;
        Vec3 offset = position.subtract(cue.origin());
        double closest = Mth.clamp(offset.dot(cue.axis()), 0, cue.length());
        double falloff = Mth.clamp(1 - offset.subtract(cue.axis().scale(closest)).length() / 19, 0, 1);
        double power = 4.2 * falloff * Math.exp(-age * .19);
        return new Vec3(Math.cos(age * 2.19) * power, Math.sin(age * 1.8) * power * .85, 0);
    }

    private void slash(ArcaneMesh mesh, Vec3 side, Vec3 axis, float t) {
        double radius = .55 + (cue.length() - .55) * ProceduralPlayerPose.outCubic(t);
        float alpha = (1 - t) * .8F;
        double tilt = (start % 2 == 0 ? -1 : 1) * .42;
        Vec3 edge = side.add(UP.scale(tilt)).normalize();
        Vec3 previous = null;
        for (int i = 0; i <= 26; i++) {
            double angle = -1.02 + 2.04 * i / 26;
            Vec3 point = ArcaneMesh.radial(cue.origin(), axis, edge, radius, angle);
            if (previous != null) {
                float taper = (float) Math.sin(Math.PI * (i - .5) / 26);
                mesh.line(previous, point, UP, .45 * taper, GOLD, alpha * .61F);
                mesh.line(previous, point, UP, .10 * taper, WHITE, alpha);
            }
            previous = point;
        }
    }

    static void playerCharge(ArcaneMesh mesh, Player player, float partial) {
        float age = player.getTicksUsingItem() + partial;
        float yaw = player.getViewYRot(partial) * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        charge(mesh, player.getPosition(partial), side(forward), forward, age,
                Mth.clamp(age / ExcaliburItem.FULL_CHARGE, 0, 1));
    }

    private static Vec3 side(Vec3 axis) {
        Vec3 side = axis.cross(UP).normalize();
        return side.lengthSqr() < .01 ? new Vec3(1, 0, 0) : side;
    }

    private static void charge(ArcaneMesh mesh, Vec3 origin, Vec3 side, Vec3 axis, float age, float t) {
        Vec3 feet = origin.add(0, .035, 0);
        float glow = Math.min(1, age / 12) * (.3F + .7F * t);
        mesh.ring(feet, side, axis, 1.05 + .75 * t, age * .09, 48, .08, GOLD, glow * .55F);
        mesh.ring(feet, side, axis, .84 + .65 * t, -age * .12, 36, .033, PALE_GOLD, glow * .8F);
        wind(mesh, feet, side, axis, age, glow, 1.15 + .62 * t);
        Vec3 crest = feet.add(0, 1.8 + 1.45 * t, 0);
        for (int i = 0; i < 13; i++) {
            double phase = (age * (.024 + .02 * t) + i / 13.0) % 1;
            double angle = age * .12 + i * 2.39996;
            Vec3 from = ArcaneMesh.radial(feet.lerp(crest, phase), side, axis, (1 - phase) * (1.42 + t * .6), angle);
            Vec3 to = from.lerp(crest, .12 + .14 * t);
            mesh.cross(from, to, .027 + .029 * t, i % 3 == 0 ? BLUE : PALE_GOLD,
                    glow * (float) Math.sin(phase * Math.PI));
        }
    }

    private static void wind(ArcaneMesh mesh, Vec3 floor, Vec3 side, Vec3 axis,
                             float age, float strength, double size) {
        for (int band = 0; band < 3; band++) {
            double offset = band * Mth.TWO_PI / 3;
            double phase = offset + age * .24 * (band == 1 ? -1 : 1);
            int tint = band == 1 ? PALE_GOLD : BLUE;
            mesh.ribbon(u -> ArcaneMesh.radial(floor.add(0, .10 + 1.8 * u, 0), side, axis,
                    size * (1.25 - .46 * u), phase + u * 4.2), 18, UP, .11, tint, WHITE, strength);
            mesh.ring(floor.add(0, .13 + band * .15, 0), side, axis, size * (1.12 + band * .18),
                    phase, 32, .033, tint, strength * .39F);
        }
    }

    private void beam(ArcaneMesh mesh, Vec3 side, Vec3 axis, float age, float t) {
        float power = (1 - t) * (1 - t * .45F);
        Vec3 origin = cue.origin();
        Vec3 beamUp = side.cross(axis).normalize();
        double rise = Mth.clamp((age + .5) / 2.5, 0, 1);
        double length = cue.length() * ProceduralPlayerPose.outCubic((float) rise);
        Vec3 end = origin.add(axis.scale(length));
        if (length > .05) {
            double radius = 2.25 * (.72 + .28 * power);
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 6;
                Vec3 outward = side.scale(Math.cos(a)).add(beamUp.scale(Math.sin(a)));
                lightBlade(mesh, origin, end, outward, radius * .75, radius, .40F * power);
            }
            mesh.cross(origin, end, 1.15 * power, PALE_GOLD, power * .76F);
            mesh.cross(origin, end, .52 * power, WHITE, power * .95F);
            for (int i = 0; i < 18; i++) {
                double a = i * 2.4 + age * .16;
                Vec3 offset = side.scale(Math.cos(a) * radius).add(beamUp.scale(Math.sin(a) * radius));
                double progress = (age * .092 + i / 18.0) % 1;
                Vec3 from = origin.add(axis.scale(length * progress)).add(offset.scale(.52 + (i % 3) * .18));
                Vec3 to = origin.add(axis.scale(length * Math.min(1, progress + .13))).add(offset);
                mesh.cross(from, to, .028 + .036 * power, i % 4 == 0 ? WHITE : GOLD, power * .62F);
            }
        }
        for (int wave = 0; wave < 6; wave++) {
            float waveAge = age - wave * 1.85F;
            double distance = waveAge * 2.95;
            if (distance < 0 || distance > length) continue;
            Vec3 point = origin.add(axis.scale(distance));
            double radius = .85 + waveAge * .19;
            mesh.ring(point, side, beamUp, radius, age * .2, 40, .14 * power, GOLD, .88F * power);
            mesh.ring(point, side, beamUp, radius * .98, -age * .17, 40, .046 * power, WHITE, .93F * power);
        }
        Vec3 floor = origin.add(0, -1.10, 0);
        mesh.ring(floor, side, UP.cross(side), .70 + age * .21, age * .18, 40, .11 * power, GOLD, power * .57F);
    }

    private static void lightBlade(ArcaneMesh mesh, Vec3 from, Vec3 to, Vec3 across,
                                   double startWidth, double endWidth, float opacity) {
        for (int sign : new int[]{-1, 1}) {
            mesh.gradient(from, to, to.add(across.scale(sign * endWidth)), from.add(across.scale(sign * startWidth)),
                    PALE_GOLD, opacity, GOLD, 0);
        }
    }
}
