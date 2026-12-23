package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.MagmaLash;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** A chain of slag held together by molten rock. It coils overhead, cracks and rains drops of magma. */
final class MagmaLashView {
    static final int DURATION = 24;
    private static final int LINKS = 22, SPLASH_TICKS = 16;
    private final Vec3 forward, right;
    private Vec3 capturedPalm, handOffset, flashPoint;
    private int capturedFrame = -1;
    private int handFrame = -1;

    MagmaLashView(Vec3 facing) {
        forward = facing.multiply(1, 0, 1).normalize();
        right = UP.cross(forward).scale(-1);
    }

    void capture(Vec3 palm, int frame) {
        capturedPalm = palm;
        capturedFrame = frame;
    }

    void captureFirstPerson(Vec3 offset, int frame) {
        handOffset = offset;
        handFrame = frame;
    }

    void render(AshFire ash, ArcaneScene.CastView cast, Entity caster, ClientLevel level, float partial, int frame) {
        float age = cast.age(partial), crack = age - MagmaLash.CRACK_TICKS;
        Minecraft game = Minecraft.getInstance();
        boolean firstPerson = caster != null && caster == game.getCameraEntity()
                && game.options.getCameraType().isFirstPerson();
        Vec3 palm;
        if (firstPerson && handFrame == frame - 1 && handOffset != null) { palm = ash.eye.add(handOffset); }
        else if (!firstPerson && capturedFrame == frame) { palm = capturedPalm; }
        else { palm = fallback(cast, caster, partial, age, firstPerson); }

        Coil coil = coil(palm, age);
        if (coil.presence > .02) {
            if (caster != null) {
                Vec3 limit = coil.root.add(coil.reach);
                Vec3 stop = level.clip(new ClipContext(coil.root, limit, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, caster)).getLocation();
                coil = coil.shorten(stop.distanceTo(coil.root));
            }
            smear(ash, palm, age);
            whip(ash, coil, age);
        }
        if (crack >= -.4F && flashPoint == null) { flashPoint = coil.root.add(coil.reach); }
        if (crack >= 0 && crack < SPLASH_TICKS && flashPoint != null) { splash(ash, flashPoint, crack); }
    }

    /** Shape of the whip at one instant. */
    private record Coil(Vec3 root, Vec3 reach, Vec3 across, double slack, double presence, double age) {
        Coil shorten(double length) { return new Coil(root, reach.normalize().scale(length), across, slack, presence, age); }

        Vec3 at(double t) {
            double wave = t * 8.2 - age * 1.16;
            double loose = Math.sin(Math.PI * Math.pow(t, .8)) * slack * Math.min(1, reach.length() * .6);
            return root.add(reach.scale(t)).add(across.scale(loose * Math.sin(wave)))
                    .add(0, loose * (.42 + .74 * Math.cos(wave + t * 2)), 0);
        }
    }

    private Coil coil(Vec3 palm, float age) {
        float crack = age - MagmaLash.CRACK_TICKS;
        double load = smooth(age / 4), snap = smooth((age - 3.8) / (MagmaLash.CRACK_TICKS - 3.8));
        double follow = smooth(crack / 3), retract = smooth((crack - 1.5) / 8);
        double sweep = 1.25 * load * (1 - snap) - .44 * follow;
        double pitch = 1.02 * load * (1 - snap) - .19 * follow;
        Vec3 axis = forward.scale(Math.cos(sweep)).add(right.scale(Math.sin(sweep)));
        Vec3 direction = axis.scale(Math.cos(pitch)).add(0, Math.sin(pitch), 0);
        double length = Mth.lerp(snap, .3 + 2.3 * load, MagmaLash.REACH) * (1 - retract);
        double presence = ease((age + .2) / 2) * (1 - smooth((crack - 6) / 4));
        return new Coil(palm.add(forward.scale(.09)), direction.scale(length), UP.cross(axis).scale(-1),
                (1.02 - .90 * snap) + .24 * Math.sin(Math.PI * retract), presence, age);
    }

    /** Sheet of heat left between consecutive positions while the whip is moving fast. */
    private void smear(AshFire ash, Vec3 palm, float age) {
        double speed = Math.sin(Math.PI * Mth.clamp((age - 3.4) / 6.4, 0, 1));
        if (speed < .03) { return; }
        int layers = 4, sections = 14;
        for (int layer = 0; layer < layers; layer++) {
            Coil now = coil(palm, age - layer * .22F), before = coil(palm, age - (layer + 1) * .22F);
            float strong = (float) (speed * (1 - layer / (double) layers) * .82), weak = (float) (speed * (1 - (layer + 1.0) / layers) * .82);
            int hot = heat(.58 - layer * .10), cold = heat(.48 - layer * .10);
            for (int i = 4; i < sections; i++) {
                double from = i / (double) sections, to = (i + 1.0) / sections;
                Vec3 a = now.at(from), b = now.at(to), c = before.at(to), d = before.at(from);
                if (a.distanceToSqr(d) > 9) { continue; }
                ash.pigment.shaded(a, hot, strong * (float) from, b, hot, strong * (float) to, c, cold, weak * (float) to, d, cold, weak * (float) from);
                ash.light.shaded(a, hot, strong * .5F * (float) from, b, hot, strong * .5F * (float) to,
                        c, cold, weak * .5F * (float) to, d, cold, weak * .5F * (float) from);
            }
        }
    }

    private void whip(AshFire ash, Coil coil, float age) {
        double length = coil.reach.length();
        if (length < .08) { return; }
        ash.strip(coil::at, 26, t -> (.34 - .20 * t) * coil.presence, t -> .60 + .10 * t, t -> .80 * coil.presence);
        ash.strip(coil::at, 26, t -> (.15 - .08 * t) * coil.presence, t -> 1 - .16 * t, t -> coil.presence);
        for (int link = 0; link < LINKS; link++) {
            double t = (link + .5) / LINKS;
            ash.slag(coil.at(t), (.175 - .105 * t) * Math.min(1, length / 2.4) * coil.presence, link, t * 9 + age * .11, .58 + .22 * Math.sin(link * 1.7 - age * .9));
        }
        for (int i = 0; i < 9; i++) {
            double t = .12 + .84 * i / 8;
            ash.tongue(coil.at(t), UP.add(coil.across.scale(.3 * signed(i))), .34 * coil.presence * (1.1 - .5 * t), .13, i, age * 1.5, .86, .75 * coil.presence);
        }
        for (int i = 0; i < 14; i++) {
            double cycle = Mth.frac(age * .115 + i * .618), drop = cycle * 8.6;
            Vec3 at = fall(coil.at(.15 + .82 * noise(i)), new Vec3(signed(i) * .02, .03, signed(i + 1) * .02), drop, .011);
            ash.ember(at, .036 * (1 - cycle * .7), .95 - .5 * cycle, coil.presence * (1 - cycle));
        }
        ash.glow(coil.at(1), .32, .92, .85 * coil.presence);
        ash.seal(coil.root, right, UP, .17 * coil.presence, age * 8, .8 * coil.presence);
    }

    private Vec3 fallback(ArcaneScene.CastView cast, Entity caster, float partial, float age, boolean firstPerson) {
        Vec3 eye = caster == null ? cast.cue.origin() : caster.getEyePosition(partial);
        float pitch = CastChoreography.lashArmPitch(cast, age);
        if (firstPerson) {
            Vec3 look = caster.getViewVector(partial);
            Vec3 side = look.cross(UP).normalize();
            Vec3 up = side.cross(look).normalize();
            return eye.add(look.scale(.61 - .065 * Math.abs(pitch)))
                    .add(side.scale(.46)).add(up.scale(-.43 + .11 * Math.abs(pitch)));
        }
        return eye.add(right.scale(.32)).add(0, -.23 - .55 * Math.cos(pitch), 0)
                .add(forward.scale(-.55 * Math.sin(pitch)));
    }

    private void splash(AshFire ash, Vec3 point, float age) {
        double bloom = ease(age / 5), fade = 1 - smooth(age / 8), rest = 1 - age / SPLASH_TICKS;
        Vec3 side = forward.cross(UP);
        for (int i = 0; i < 6; i++) {
            Vec3 drift = ArcaneMesh.radial(new Vec3(0, .25 + age * .03, 0), side, UP, .55 * bloom, i * GOLDEN);
            ash.puff(point.add(drift), .18 + .34 * bloom, i, .85 - age * .12, .60 * rest);
        }
        ash.shock(point, side, UP, .15 + 1.25 * bloom, .55, .70, fade);
        ash.shock(point.add(0, -.1, 0), side, forward, .15 + 1.55 * bloom, .42, .56, fade * .8);
        for (int i = 0; i < 11; i++) {
            Vec3 ray = ArcaneMesh.radial(forward.scale(.35 * signed(i + 3)), side, UP, 1, i * TURN / 11 + .3 * signed(i));
            ash.tongue(point, ray, (.35 + 1.05 * bloom) * (.7 + .5 * noise(i)), .26 * fade + .02, i, age * 1.8, 1, fade);
        }
        ash.glow(point, .5 + .5 * bloom, 1, fade * fade);
        for (int i = 0; i < 16; i++) {
            Vec3 speed = ArcaneMesh.radial(forward.scale(.05 * signed(i)).add(0, .07, 0), side, UP, .05 + .09 * noise(i + 6), i * GOLDEN);
            Vec3 at = fall(point, speed, age, .012);
            if (i % 2 == 0) { ash.slag(at, (.09 + .07 * noise(i)) * smooth(rest * 2), i, age * .5, .95 * rest); }
            else {
                Vec3 behind = fall(point, speed, Math.max(0, age - 1.8), .012);
                ash.strip(t -> behind.lerp(at, t), 2, t -> .02 + .05 * t, t -> .5 + .45 * t, t -> rest * t);
            }
        }
    }

    /** Dazed target: a crown of small coals that orbit and shed ash. */
    static void stunRing(AshFire ash, Entity entity, float partial, float remaining) {
        float age = MagmaLash.STUN_TICKS - remaining;
        double presence = Math.min(1, Math.min(remaining / 6, (age + 1) / 4));
        Vec3 center = entity.getPosition(partial).add(0, entity.getBbHeight() + .2 + .04 * Math.sin(age * .24), 0);
        double radius = Mth.clamp(entity.getBbWidth() * .6, .32, .8);
        for (int i = 0; i < 5; i++) {
            double turn = age * .19 + i * TURN / 5;
            ash.strip(t -> ArcaneMesh.radial(center, EAST, SOUTH, radius, turn - .85 * (1 - t)), 7, t -> .02 + .10 * t, t -> .25 + .6 * t, t -> presence * t);
            Vec3 coal = ArcaneMesh.radial(center, EAST, SOUTH, radius, turn).add(0, .03 * Math.sin(age * .4 + i), 0);
            ash.slag(coal, .11 * presence, i, age * .3, .75);
            double shed = Mth.frac(age * .06 + i * .2);
            ash.flake(coal.add(0, -.42 * shed, 0), .035 * (1 - shed) * presence, i, age, .7 - shed);
        }
    }
}
