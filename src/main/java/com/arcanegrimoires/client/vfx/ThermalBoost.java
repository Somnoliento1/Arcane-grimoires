package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.PlayerFootLayer.Boot;
import com.arcanegrimoires.magic.FireSpells;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

final class ThermalBoost {
    static final int DURATION = 49;
    private static final int EXHAUST_TICKS = 36, TRAIL_TICKS = 9;
    private static final double TURN = Math.PI * 2;
    private static final int EMBER = 0xFF5415, GOLD = 0xFFB132, WHITE = 0xFFF4C3;
    private static final Vec3 EAST = new Vec3(1, 0, 0), UP = new Vec3(0, 1, 0), NORTH = new Vec3(0, 0, -1);

    private record Feet(Boot left, Boot right) {}
    private record TrailPoint(double time, Feet feet, float power) {}

    private final Vec3 ground, initialDirection, castForward, trailSide;
    private final Deque<TrailPoint> trail = new ArrayDeque<>();
    private Vec3 previousDirection, direction;
    private float previousPower = 1, power = 1;
    private int slowTicks;
    private boolean spent;
    private Feet animatedFeet;
    private int modelFrame = -1;

    ThermalBoost(ArcaneVisuals.SpellCue cue) {
        ground = cue.target().add(0, .035, 0);
        direction = initialDirection = FireSpells.boostVelocity(cue.facing()).normalize();
        previousDirection = direction;
        castForward = new Vec3(cue.facing().x, 0, cue.facing().z).normalize();
        trailSide = castForward.lengthSqr() > .5 ? UP.cross(castForward) : EAST;
    }

    void capture(PoseStack stack, ModelPart left, ModelPart right, Vec3 eye, Vec3 playerPosition, int frame) {
        Vec3 translation = eye.subtract(playerPosition);
        animatedFeet = new Feet(PlayerFootLayer.sole(stack, left, translation), PlayerFootLayer.sole(stack, right, translation));
        modelFrame = frame;
    }

    void tick(AbstractClientPlayer player, double age, int frame) {
        previousPower = power;
        previousDirection = direction;
        while (!trail.isEmpty() && age - trail.getFirst().time > TRAIL_TICKS) { trail.removeFirst(); }
        if (player == null || !player.isAlive() || player.isSpectator()) {
            spent = true;
            power = 0;
            return;
        }
        Vec3 before = player.getPosition(0);
        Vec3 motion = player.position().subtract(before);
        if (motion.lengthSqr() > 16) {
            trail.clear();
            spent = true;
            power = 0;
            return;
        }
        double drive = motion.dot(initialDirection);
        slowTicks = drive < .12 ? slowTicks + 1 : 0;
        spent |= age > EXHAUST_TICKS || age > 3 && (player.onGround() || slowTicks >= 3);
        if (!spent && drive > .08) { direction = direction.lerp(motion.normalize(), .35).normalize(); }
        float throttle = spent ? 0 : (float) Mth.clamp(.45 + drive * .67, .48, 1);
        power = spent ? Math.max(0, power - .36F) : age < 3 ? 1 : Mth.lerp(.35F, power, throttle);
        if (power > .025F) { trail.addLast(new TrailPoint(age, feet(player, before, frame), power)); }
    }

    float power(float partial) { return Mth.lerp(partial, previousPower, power); }
    Vec3 direction(float partial) { return previousDirection.lerp(direction, partial).normalize(); }

    private Feet feet(AbstractClientPlayer player, Vec3 position, int frame) {
        if (modelFrame == frame && animatedFeet != null) {
            return new Feet(animatedFeet.left.at(position), animatedFeet.right.at(position));
        }
        Vec3 forward = forward(player.getYRot());
        Vec3 side = UP.cross(forward);
        Vec3 middle = position.subtract(forward.scale(.22)).add(0, .11, 0);
        Vec3 down = UP.scale(-1).subtract(forward.scale(.42)).normalize();
        return new Feet(new Boot(middle.add(side.scale(.14)), down), new Boot(middle.subtract(side.scale(.14)), down));
    }

    private Vec3 forward(float fallbackYaw) {
        Vec3 flat = direction.multiply(1, 0, 1).normalize();
        if (flat.lengthSqr() > .5) { return flat; }
        return castForward.lengthSqr() > .5 ? castForward : Vec3.directionFromRotation(0, fallbackYaw);
    }

    void render(ArcaneMesh mesh, ArcaneMesh smoke, AbstractClientPlayer player, float age, float partial, Vec3 camera, int frame) {
        if (age < 17) { launch(mesh.twoSided(), smoke, age, camera); }
        TrailPoint previous = null;
        for (TrailPoint next : trail) {
            if (previous != null) { ribbons(mesh, previous, next, age, camera); }
            previous = next;
        }
        float thrust = power(partial) * ProceduralPlayerPose.outCubic((age + .24F) / 1.4F);
        if (player == null || thrust <= .02F) { return; }
        Feet feet = feet(player, player.getPosition(partial), frame);
        Vec3 exhaust = direction(partial).scale(-.80);
        Vec3 spread = feet.left.point().subtract(feet.right.point()).normalize().scale(.19);
        jet(mesh, feet.left, exhaust.add(spread), age, thrust, camera);
        jet(mesh, feet.right, exhaust.subtract(spread), age + .9, thrust, camera);
        if (previous != null) { ribbons(mesh, previous, new TrailPoint(age, feet, thrust), age, camera); }
    }

    private void launch(ArcaneMesh mesh, ArcaneMesh smoke, float age, Vec3 camera) {
        double spread = ProceduralPlayerPose.outCubic(age / 12);
        float seal = 1 - ProceduralPlayerPose.inOutSine((age - 4) / 9);
        RunicSeal.incendiary(mesh, ground, EAST, NORTH, .79 + .68 * spread, age * 2.7, seal * .82F);
        float shock = 1 - ProceduralPlayerPose.outCubic(age / 13);
        mesh.ring(ground.add(0, .04, 0), EAST, NORTH, .49 + 2.8 * spread, age * .04, 48, .075, GOLD, shock);
        mesh.ring(ground.add(0, .065, 0), EAST, NORTH, .38 + 2.55 * spread, -age * .06, 40, .14, EMBER, shock * .65F);
        float smokeFade = (1 - ProceduralPlayerPose.inOutSine((age - 3) / 14)) * .49F;
        for (int spark = 0; spark < 12; spark++) {
            double angle = spark * TURN / 12;
            double ripple = Math.sin(spark * 2.39);
            double radius = .52 + (2.32 + ripple * .37) * spread;
            Vec3 from = ArcaneMesh.radial(ground, EAST, NORTH, radius * .84, angle - .07);
            Vec3 tip = ArcaneMesh.radial(ground, EAST, NORTH, radius, angle).add(0, (.24 + .11 * ripple) * (1 - spread), 0);
            Vec3 flank = ArcaneMesh.radial(ground, EAST, NORTH, radius * .88, angle + .085);
            mesh.quad(from, tip, flank, from, EMBER, shock * .9F);
            mesh.line(from.lerp(flank, .5), tip, UP, .047, WHITE, shock * .75F);

            Vec3 puff = ArcaneMesh.radial(ground, EAST, NORTH, radius * .86, angle + .14)
                    .add(0, .13 + spread * (.38 + .16 * ripple), 0);
            Vec3 face = camera.subtract(puff).normalize();
            Vec3 u = perpendicular(face), v = face.cross(u);
            smoke.glowDisc(puff, u, v, .18 + .33 * spread, 0xB05C31, smokeFade);
            mesh.glowDisc(puff, u, v, .08 + .20 * spread, 0xFF8527, smokeFade * .49F);
        }
    }

    private static void jet(ArcaneMesh mesh, Boot boot, Vec3 exhaust, double age, float power, Vec3 camera) {
        Vec3 axis = exhaust.add(boot.down().scale(.47)).normalize();
        Vec3 u = perpendicular(axis), v = axis.cross(u);
        double pulse = 1 + .09 * Math.sin(age * 2.11) + .055 * Math.sin(age * 3.72);
        double length = (1.05 + 1.22 * power) * pulse;
        cone(mesh, boot.point(), axis, u, v, length, .192, age, EMBER, power * .44F, camera);
        cone(mesh, boot.point(), axis, u, v, length * .84, .124, age + .55, GOLD, power * .72F, camera);
        cone(mesh, boot.point(), axis, u, v, length * .59, .075, age + 1, WHITE, power * .94F, camera);
    }

    private static void cone(ArcaneMesh mesh, Vec3 root, Vec3 axis, Vec3 u, Vec3 v, double length, double width,
                             double age, int color, float alpha, Vec3 camera) {
        int rings = 5, sides = 9;
        Vec3 previous = root;
        double priorWidth = width * .57;
        for (int ring = 1; ring <= rings; ring++) {
            double t = ring / (double) rings;
            Vec3 center = root.add(axis.scale(length * t)).add(u.scale(.10 * t * t * Math.sin(age * 1.4 - t * 5.4)));
            double radius = width * Math.pow(1 - t, .72) * (1 + .55 * Math.sin(Math.PI * t));
            float opacity = alpha * (float) (1 - .67 * t) * cameraFade(previous.lerp(center, .5), camera);
            if (opacity > .008F) {
                for (int section = 0; section < sides; section++) {
                    double a = TURN * section / sides + age * .17, b = a + TURN / sides;
                    mesh.quad(ArcaneMesh.radial(previous, u, v, priorWidth, a), ArcaneMesh.radial(previous, u, v, priorWidth, b),
                            ArcaneMesh.radial(center, u, v, radius, b), ArcaneMesh.radial(center, u, v, radius, a), color, opacity);
                }
            }
            previous = center;
            priorWidth = radius;
        }
    }

    private void ribbons(ArcaneMesh mesh, TrailPoint from, TrailPoint to, double age, Vec3 camera) {
        if (age - to.time > TRAIL_TICKS || to.time <= from.time) { return; }
        ribbon(mesh, from, to, from.feet.left.point(), to.feet.left.point(), age, camera, 0);
        ribbon(mesh, from, to, from.feet.right.point(), to.feet.right.point(), age, camera, Math.PI);
    }

    private void ribbon(ArcaneMesh mesh, TrailPoint from, TrailPoint to, Vec3 start, Vec3 end,
                        double age, Vec3 camera, double turn) {
        Vec3 delta = end.subtract(start);
        if (delta.lengthSqr() < .002 || delta.lengthSqr() > 16) { return; }
        Vec3 axis = delta.normalize();
        Vec3 u = trailSide.subtract(axis.scale(trailSide.dot(axis))).normalize();
        if (u.lengthSqr() < .5) { u = perpendicular(axis); }
        Vec3 v = axis.cross(u);
        Vec3 last = ArcaneMesh.radial(start, u, v, .095, from.time * 2.5 + turn);
        for (int step = 1; step <= 7; step++) {
            double t = step / 7.0, time = Mth.lerp(t, from.time, to.time);
            double fade = Mth.clamp(1 - (age - time) / TRAIL_TICKS, 0, 1);
            Vec3 next = ArcaneMesh.radial(start.lerp(end, t), u, v, .095, time * 2.5 + turn);
            float opacity = (float) (fade * Mth.lerp(t, from.power, to.power)) * cameraFade(last.lerp(next, .5), camera);
            if (opacity > .008F) {
                Vec3 face = camera.subtract(next).normalize();
                mesh.line(last, next, face, .16, EMBER, opacity * .36F);
                mesh.line(last, next, face, .055, GOLD, opacity * .90F);
                mesh.line(last, next, face, .020, WHITE, opacity * .87F);
            }
            last = next;
        }
    }

    private static float cameraFade(Vec3 point, Vec3 camera) {
        return ProceduralPlayerPose.inOutSine((float) ((point.distanceTo(camera) - .52) / 1.2));
    }

    private static Vec3 perpendicular(Vec3 axis) { return axis.cross(Math.abs(axis.y) > .91 ? EAST : UP).normalize(); }
}
