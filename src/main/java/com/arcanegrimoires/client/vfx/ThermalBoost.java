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

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** Two boot thrusters: the ground blooms on takeoff and the flight leaves a cooling wake. */
final class ThermalBoost {
    static final int DURATION = 49;
    private static final int EXHAUST_TICKS = 36, TRAIL_TICKS = 15, LAUNCH_TICKS = 22;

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

    void render(AshFire ash, AbstractClientPlayer player, float age, float partial, int frame) {
        if (age < LAUNCH_TICKS) { launch(ash, age); }
        float thrust = power(partial) * ProceduralPlayerPose.outCubic((age + .24F) / 1.4F);
        Feet feet = player == null ? null : feet(player, player.getPosition(partial), frame);
        TrailPoint current = feet == null || thrust <= .02F ? null : new TrailPoint(age, feet, thrust);
        wake(ash, current, age, true);
        wake(ash, current, age, false);
        if (current == null) { return; }
        Vec3 exhaust = direction(partial).scale(-.80);
        Vec3 spread = feet.left.point().subtract(feet.right.point()).normalize().scale(.17);
        jet(ash, feet.left, exhaust.add(spread), age, thrust, 1);
        jet(ash, feet.right, exhaust.subtract(spread), age + .9, thrust, 2);
    }

    /** The ground bursts open: a flower of fire, a pressure front, slag and a skirt of ash. */
    private void launch(AshFire ash, float age) {
        double spread = ease(age / 11), fade = 1 - smooth((age - 2) / 9), rest = 1 - age / LAUNCH_TICKS;
        ash.scorch(ground, EAST, SOUTH, 1.1 + .7 * spread, 3, .80 * smooth(rest * 3));
        ash.cracks(ground.add(0, .012, 0), EAST, SOUTH, .15, .4 + 2.1 * spread, 9, 11, .10, .95 * rest, smooth(rest * 2.4));
        for (int i = 0; i < 16; i++) {
            double angle = i * TURN / 16 + signed(i) * .2, reach = .5 + (2.0 + .8 * noise(i + 4)) * spread;
            Vec3 at = ArcaneMesh.radial(ground, EAST, SOUTH, reach, angle).add(0, .18 + age * .028 * (1 + noise(i)), 0);
            ash.puff(at, .26 + .42 * spread, i, .75 - age * .10, .62 * rest);
        }
        ash.shock(ground.add(0, .05, 0), EAST, SOUTH, .4 + 3.3 * spread, .95, .66, fade);
        ash.crown(ground, EAST, SOUTH, UP, .30 + 1.35 * spread, 13, 1.55 * fade + .1, .46 * fade + .04, .35 + 1.1 * spread,
                age * 1.3, .96, fade);
        double column = 1 - smooth(age / 7);
        for (int i = 0; i < 4; i++) {
            ash.tongue(ground, initialDirection.add(ArcaneMesh.radial(Vec3.ZERO, EAST, SOUTH, .22, i * TURN / 4)),
                    (1.5 + 1.7 * spread) * (.4 + .6 * column), .62 * column, i + 20, age * 1.5, 1, column);
        }
        ash.glow(ground.add(0, .35, 0), 1.5 * column + .2, .92, column);
        for (int i = 0; i < 12; i++) {
            Vec3 speed = ArcaneMesh.radial(new Vec3(0, .17 + .13 * noise(i + 3), 0), EAST, SOUTH, .08 + .10 * noise(i), i * GOLDEN);
            Vec3 at = fall(ground, speed, age, .014);
            if (at.y < ground.y) { continue; }
            if (i % 2 == 0) { ash.slag(at, .19 * smooth(rest * 2), i, age * .34, .85 * rest); }
            else { ash.ember(at, .04 * rest, .85, rest); }
        }
    }

    /** Exhaust with a white throat, shock diamonds and licks that curl around it. */
    private static void jet(AshFire ash, Boot boot, Vec3 exhaust, double age, float power, int seed) {
        Vec3 axis = exhaust.add(boot.down().scale(.47)).normalize();
        Vec3 u = perpendicular(axis), v = axis.cross(u);
        double pulse = 1 + .08 * Math.sin(age * 2.11) + .05 * Math.sin(age * 3.72);
        double length = (1.0 + 1.5 * power) * pulse, clear = ash.near(boot.point().add(axis.scale(length * .3)));
        if (clear < .02) { return; }
        ash.strip(t -> boot.point().add(axis.scale(length * t)).add(u.scale(.12 * t * t * Math.sin(age * 1.4 - t * 5.4))), 9,
                t -> .40 * Math.pow(1 - t, .6) * (.62 + .9 * t), t -> 1 - .72 * t, t -> power * clear * (1 - t * t));
        for (int lick = 0; lick < 3; lick++) {
            double turn = age * .8 + lick * TURN / 3;
            ash.strip(t -> ArcaneMesh.radial(boot.point().add(axis.scale(length * (.12 + 1.02 * t))), u, v, .05 + .16 * t, turn + t * 4), 7,
                    t -> .15 * Math.sin(Math.PI * Math.min(.96, t + .1)), t -> .72 - .44 * t, t -> power * clear * (1 - t) * .9);
        }
        for (int diamond = 0; diamond < 3; diamond++) {
            ash.glow(boot.point().add(axis.scale(length * (.13 + .19 * diamond))), (.21 - .045 * diamond) * pulse, 1,
                    power * clear * (.92 - .22 * diamond));
        }
        for (int i = 0; i < 5; i++) {
            double life = Mth.frac(age * .16 + i * .618);
            Vec3 at = ArcaneMesh.radial(boot.point().add(axis.scale(length * (.4 + 1.3 * life))), u, v, .08 + .30 * life, i * GOLDEN + seed);
            ash.ember(at, .034 * (1 - life), .85 - .4 * life, power * clear * (1 - life));
        }
    }

    /** Fire that cools behind each boot, first into dark smoke and then into falling flakes. */
    private void wake(AshFire ash, TrailPoint current, double age, boolean leftFoot) {
        int size = trail.size() + (current == null ? 0 : 1);
        if (size < 2) { return; }
        Vec3[] points = new Vec3[size];
        double[] times = new double[size], force = new double[size];
        int at = 0;
        for (TrailPoint point : trail) {
            points[at] = (leftFoot ? point.feet.left : point.feet.right).point();
            times[at] = point.time;
            force[at++] = point.power;
        }
        if (current != null) {
            points[at] = (leftFoot ? current.feet.left : current.feet.right).point();
            times[at] = age;
            force[at] = current.power;
        }
        Vec3 across = trailSide;
        for (int i = 0; i < size - 1; i++) {
            double old = age - times[i], life = old / TRAIL_TICKS;
            if (life >= 1 || life < 0) { continue; }
            int id = (int) (times[i] * 2) + (leftFoot ? 0 : 500);
            Vec3 loose = points[i].add(across.scale(signed(id) * .025 * old)).add(0, .012 * old, 0);
            double clear = ash.near(loose) * force[i];
            if (old > 2) { ash.puff(loose, .10 + .032 * old, id, .55 - old * .09, .50 * (1 - life) * clear); }
            Vec3 crumb = fall(points[i], across.scale(signed(id + 1) * .05), old, .004);
            ash.flake(crumb, .055 * (1 - life) * clear, id, age * 2, .9 - life * 1.6);
        }
        int joints = size - 1;
        ash.strip(t -> {
            double place = t * joints;
            int i = Math.min(joints - 1, (int) place);
            return points[i].lerp(points[i + 1], place - i);
        }, joints * 2, t -> {
            double old = age - sample(times, t);
            return .13 + .026 * old;
        }, t -> .86 - (age - sample(times, t)) * .085, t -> {
            double old = age - sample(times, t);
            int i = Math.min(joints, (int) Math.round(t * joints));
            return Mth.clamp(1 - old / 8.5, 0, 1) * sample(force, t) * ash.near(points[i]);
        });
    }

    private static double sample(double[] values, double t) {
        double place = t * (values.length - 1);
        int i = Math.min(values.length - 2, (int) place);
        return Mth.lerp(place - i, values[i], values[i + 1]);
    }
}
