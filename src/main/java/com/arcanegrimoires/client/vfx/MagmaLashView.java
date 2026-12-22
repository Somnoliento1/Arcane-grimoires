package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.MagmaLash;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

final class MagmaLashView {
    static final int DURATION = 18;
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    private static final int FLAME = 0xFF5410, AMBER = 0xFFAA26, CORE = 0xFFF4B0;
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

    void render(ArcaneMesh glow, ArcaneScene.CastView cast, Entity caster, ClientLevel level, Vec3 camera,
                float partial, int frame) {
        float age = cast.age(partial), crack = age - MagmaLash.CRACK_TICKS;
        float load = ProceduralPlayerPose.inOutSine(age / 4);
        float snap = ProceduralPlayerPose.inOutSine((age - 3.8F) / (MagmaLash.CRACK_TICKS - 3.8F));
        float retract = ProceduralPlayerPose.inOutSine((crack - 1) / 8);
        float opacity = ProceduralPlayerPose.outCubic((age + .2F) / 2) * (1 - retract);
        var mesh = glow.twoSided();
        Minecraft game = Minecraft.getInstance();
        boolean firstPerson = caster != null && caster == game.getCameraEntity()
                && game.options.getCameraType().isFirstPerson();
        Vec3 palm;
        if (firstPerson && handFrame == frame - 1 && handOffset != null) { palm = camera.add(handOffset); }
        else if (!firstPerson && capturedFrame == frame) { palm = capturedPalm; }
        else { palm = fallback(cast, caster, partial, age, firstPerson); }
        Vec3 seal = palm.add(forward.scale(.09));
        RunicSeal.incendiary(mesh, seal, right, UP, .11 + .07 * load, age * 8, opacity * .84F);

        double sweep = .95 * load * (1 - snap) - .44 * ProceduralPlayerPose.inOutSine(crack / 3);
        Vec3 axis = forward.scale(Math.cos(sweep)).add(right.scale(Math.sin(sweep)));
        Vec3 across = UP.cross(axis).scale(-1);
        double pitch = .67 * load * (1 - snap) - .19 * ProceduralPlayerPose.inOutSine(crack / 3);
        Vec3 direction = axis.scale(Math.cos(pitch)).add(UP.scale(Math.sin(pitch)));
        double reach = Mth.lerp(snap, .26 + 1.42 * load, MagmaLash.REACH) * (1 - retract);
        Vec3 limit = seal.add(direction.scale(reach));
        Vec3 tip = caster == null ? limit : level.clip(new ClipContext(seal, limit, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster)).getLocation();
        double slack = (1.08 - .93 * snap) + .20 * Math.sin(Math.PI * retract);

        if (opacity > .015F && reach > .08) {
            Vec3 billboard = camera.subtract(seal.lerp(tip, .5)).normalize();
            mesh.ribbon(t -> wave(seal, tip, across, t, age, slack), 18, billboard, .175,
                    FLAME, CORE, opacity);
            mesh.ribbon(t -> wave(seal, tip, across, t, age, slack), 16, across, .099,
                    AMBER, CORE, opacity * .8F);
            for (int j = 0; j < 2; j++) {
                int strand = j;
                mesh.ribbon(t -> {
                    double orbit = t * 27 - age * 1.42 + strand * Math.PI;
                    double radius = .12 * Math.sin(t * Math.PI) * (.66 + .34 * Math.cos(t * 14 - age));
                    return wave(seal, tip, across, t, age, slack)
                            .add(across.scale(radius * Math.cos(orbit))).add(UP.scale(radius * Math.sin(orbit)));
                }, 15, billboard, .072, FLAME, AMBER, opacity * .77F);
            }
        }

        if (crack >= -.4F && flashPoint == null) { flashPoint = tip; }
        if (crack >= 0 && crack < 8 && flashPoint != null) { flash(mesh, flashPoint, forward, crack); }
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

    private static Vec3 wave(Vec3 start, Vec3 end, Vec3 side, double along, float age, double slack) {
        double wave = along * 8.5 - age * 1.16;
        double envelope = Math.sin(Math.PI * along) * slack * Math.min(1, start.distanceTo(end) * .95);
        return start.lerp(end, along).add(side.scale(envelope * Math.sin(wave)))
                .add(UP.scale(envelope * (.39 + .73 * Math.cos(wave + along * 2))));
    }

    private static void flash(ArcaneMesh mesh, Vec3 point, Vec3 facing, float time) {
        float alpha = 1 - time / 8;
        Vec3 side = facing.cross(UP);
        mesh.glowDisc(point, side, UP, .23 + time * .06, AMBER, alpha * alpha * .84F);
        for (int i = 0; i < 17; i++) {
            double turn = i * 2.39996, spread = .055 + (i % 5) * .015;
            Vec3 velocity = side.scale(Math.cos(turn) * spread).add(UP.scale(Math.sin(turn) * spread))
                    .add(facing.scale(.022 * (i % 6 - 1)));
            Vec3 head = spark(point, velocity, time + .55);
            Vec3 tail = spark(point, velocity, Math.max(0, time - 1.4));
            mesh.cross(tail, head, .042 * alpha, FLAME, alpha * .75F);
            mesh.cross(tail.lerp(head, .37), head, .025 * alpha, CORE, alpha);
        }
    }

    private static Vec3 spark(Vec3 origin, Vec3 velocity, double time) {
        return origin.add(velocity.scale(time)).add(0, -.005 * time * time, 0);
    }

    static void stunRing(ArcaneMesh glow, Entity entity, float partial, float remaining) {
        float age = MagmaLash.STUN_TICKS - remaining;
        float fade = Math.min(1, Math.min(remaining / 5, (age + 1) / 3));
        Vec3 center = entity.getPosition(partial).add(0, entity.getBbHeight() + .2 + .04 * Math.sin(age * .24), 0);
        var mesh = glow.twoSided();
        double radius = Mth.clamp(entity.getBbWidth() * .5, .28, .53);
        for (int i = 0; i < 6; i++) {
            double turn = age * .19 + i * Math.PI / 3;
            Vec3 head = ArcaneMesh.radial(center, EAST, SOUTH, radius, turn);
            mesh.cross(head.add(0, -.036, 0), head.add(0, .05, 0), .052, CORE, fade);
            for (int j = 0; j < 4; j++) {
                Vec3 a = ArcaneMesh.radial(center, EAST, SOUTH, radius, turn - j * .115);
                Vec3 b = ArcaneMesh.radial(center, EAST, SOUTH, radius, turn - (j + 1) * .115);
                mesh.line(a, b, UP, .032 - .005 * j, j == 0 ? AMBER : FLAME, fade * (1 - .19F * j));
            }
        }
    }
}
