package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.model.ThornBeastArmorModel;
import com.arcanegrimoires.magic.ThornBeast;
import com.arcanegrimoires.magic.ThornBeast.Strike;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

final class ThornBeastView {
    private static final int DURATION = 16;
    private static final float WINDUP = 3.6F;
    private static final float RECOVER = 8.6F;
    private static final float SPIN_END = 10.4F;
    private final ArcaneVisuals.ThornLash cue;
    private final int start;
    private final TipTrail worldTrail = new TipTrail();
    private final TipTrail handTrail = new TipTrail();
    private Vec3 spinCenter;

    ThornBeastView(ArcaneVisuals.ThornLash cue, int start) {
        this.cue = cue;
        this.start = start;
    }

    boolean expired(int tick) {
        return tick - start >= DURATION;
    }

    record Leap(int start, int landing) {
        boolean expired(int tick) {
            return landing >= 0 ? tick - landing >= 11 : tick - start > ThornBeast.DURATION + 200;
        }

        float raised(float time) {
            float lift = smooth(time, start, start + 5);
            return landing < 0 ? lift : lift * (1 - smooth(time, landing, landing + 2.5F));
        }

        float contact(float time) {
            return landing < 0 ? 0 : smooth(time, landing, landing + 2.5F)
                    * (1 - smooth(time, landing + 4, landing + 11));
        }
    }

    record Gait(boolean grounded, float phase, float weight) {}

    static Gait gait(AbstractClientPlayer player, float partial) {
        boolean ground = !player.isPassenger() && !player.isVisuallySwimming() && !player.isFallFlying()
                && !player.isSleeping() && (player.onGround() || player.walkAnimation.speed(partial) > .02F);
        float phase = player.walkAnimation.position(partial) * .56F;
        float weight = ground ? Mth.clamp(player.walkAnimation.speed(partial) * 1.45F, 0, 1) : 0;
        return new Gait(ground, phase, weight);
    }

    void pose(ThornBeastArmorModel<?> model, float tick, float bodyYaw) {
        float age = tick - start;
        float side = activeSide();
        float weight = envelope(age);
        float snap = swing(age);
        ModelPart torso = model.torso();
        if (plantedLegs()) model.braceLegs(weight);
        float drive = side * weight * (1 - 2 * snap);
        torso.yRot += (plantedLegs() ? .22F : .32F) * drive;
        torso.zRot += .18F * drive;
        model.alignShoulders();
        ModelPart leading = model.arm(side);
        ModelPart trailing = model.arm(-side);
        poseArm(leading, side, age, bodyYaw, false);
        flexStrike(model, side, age);
        trailing.xRot += weight * (-.43F + .99F * snap);
        trailing.zRot += side * .35F * weight;
        trailing.yRot -= .36F * drive;
    }

    private void flexStrike(ThornBeastArmorModel<?> model, float side, float age) {
        float weight = envelope(age);
        float unfold = smooth(age, WINDUP, ThornBeast.IMPACT);
        float recoil = smooth(age, ThornBeast.IMPACT, 11);
        model.bendElbow(side, -.91F + .86F * unfold - .47F * recoil, weight);
        model.bendElbow(-side, -.24F - .44F * unfold, weight);
    }

    boolean plantedLegs() {
        return cue.strike() == Strike.SPIN;
    }

    float suitYaw(float tick) {
        float age = tick - start;
        if (plantedLegs()) {
            if (age < WINDUP) return -45 * smooth(age, 0, WINDUP);
            if (age < SPIN_END) return Mth.lerp(swing(age), -45, 315);
            return Mth.lerp(smooth(age, SPIN_END, DURATION), 315, 360);
        }
        float forward = cue.strike() == Strike.THRUST
                ? Mth.lerp(swing(age), -20, 25) : Mth.lerp(swing(age), 35, -45);
        return envelope(age) * forward;
    }

    void turnSuit(PoseStack stack, float tick) {
        stack.mulPose(Axis.YP.rotationDegrees(suitYaw(tick)));
    }

    ArcaneScene.ThornCamera cameraMotion(float tick) {
        float age = tick - start;
        boolean spin = plantedLegs();
        float drive = (2 * swing(age) - 1) * envelope(age) * -activeSide();
        return new ArcaneScene.ThornCamera(drive * (spin ? 15 : 8), spin ? Mth.wrapDegrees(suitYaw(tick)) : 0);
    }

    void poseFirstPerson(ThornBeastArmorModel<?> armor, float tick, float viewYaw) {
        for (int side = -1; side <= 1; side += 2) {
            ModelPart arm = armor.arm(side);
            arm.resetPose();
            arm.x = side * 6.3F;
            arm.xRot = -.38F;
            if (side == activeSide()) poseArm(arm, side, tick - start, viewYaw, true);
        }
        flexStrike(armor, activeSide(), tick - start);
    }

    void poseWhips(ThornBeastArmorModel<?> armor, float tick, float clock, float yaw, float drag, boolean firstPerson) {
        float age = tick - start;
        float extend = smooth(age, WINDUP, ThornBeast.IMPACT) * release(age);
        float lift = smooth(age, .9F, 4.6F) * (1 - smooth(age, 4.6F, 8));
        float pitch = switch (cue.strike()) {
            case THRUST -> .06F + .54F * lift - .16F * swing(age);
            case SWEEP -> .05F + .24F * lift - .16F * swing(age);
            case SPIN -> .20F + 1.27F * lift - .30F * swing(age);
        };
        float direction = switch (cue.strike()) {
            case THRUST -> Mth.lerp(swing(age), .28F, -.025F);
            case SWEEP -> Mth.lerp(swing(age), firstPerson ? .95F : .76F, firstPerson ? -.65F : -.68F);
            case SPIN -> Mth.lerp(swing(age), firstPerson ? -.80F : -.50F, firstPerson ? .91F : .26F);
        };
        float side = activeSide();
        armor.animateWhip(-side, clock, drag, null, firstPerson);
        armor.animateWhip(side, clock, drag, new ThornBeastArmorModel.WhipSwing(age, envelope(age), extend,
                weaponHeading(yaw, age, firstPerson) + direction, pitch, cue.strike()), firstPerson);
    }

    float activeSide() {
        return cue.strike() == Strike.SWEEP ? 1 : -1;
    }

    void sampleTip(Vec3 tip, float time, boolean firstPerson) {
        float age = time - start;
        if (age < WINDUP - .5F || age > (plantedLegs() ? 13.5F : 12.2F)
                || (firstPerson && tip.z >= -.12)) return;
        (firstPerson ? handTrail : worldTrail).add(tip, time, plantedLegs() && !firstPerson ? 14 : 6);
    }

    void renderTrail(ArcaneMesh mesh, Vec3 eye, float time, boolean firstPerson) {
        (firstPerson ? handTrail : worldTrail).render(mesh, eye, time, firstPerson ? .17 : .34, plantedLegs());
    }

    void renderSpin(ArcaneMesh mesh, Vec3 feet, float time) {
        float age = time - start;
        if (cue.strike() != Strike.SPIN || age < ThornBeast.IMPACT - .25F || age >= 15) return;
        if (spinCenter == null) spinCenter = feet.add(0, 1.18, 0);
        float surge = smooth(age, 6.75F, 11);
        float fade = smooth(age, 6.75F, 8.1F) * (1 - smooth(age, 10, 15));
        double radius = Mth.lerp(surge, 1.2, ThornBeast.REACH);
        Vec3 east = new Vec3(1, 0, 0), south = new Vec3(0, 0, 1);
        mesh.ring(spinCenter, east, south, radius, .04F * age, 56, .20, 0x20C880, .64F * fade);
        mesh.ring(spinCenter.add(0, .04, 0), east, south, radius, .04F * age, 56, .052, 0x8FFFC5, .73F * fade);
    }

    private void poseArm(ModelPart arm, float side, float age, float yaw, boolean firstPerson) {
        float weight = envelope(age);
        float swing = swing(age);
        float lift = smooth(age, 1.3F, 4.7F) * (1 - smooth(age, 4.7F, ThornBeast.IMPACT + 1));
        float reach = switch (cue.strike()) {
            case THRUST -> Mth.lerp(swing, -.50F, -1.32F) - .29F * lift;
            case SWEEP -> Mth.lerp(swing, .48F, -1.24F);
            case SPIN -> Mth.lerp(swing, -.75F, -1.10F) - 1.50F * lift;
        };
        float armYaw = switch (cue.strike()) {
            case THRUST -> .19F - .34F * swing;
            case SWEEP -> .89F - 1.64F * swing;
            case SPIN -> 1.15F - 2.11F * swing;
        };
        float armRoll = switch (cue.strike()) {
            case THRUST -> -.18F + .24F * swing;
            case SWEEP -> -.64F + .83F * swing;
            case SPIN -> -.52F + .81F * swing;
        };
        arm.xRot = Mth.lerp(weight, arm.xRot, reach);
        arm.yRot = Mth.lerp(weight, arm.yRot, weaponHeading(yaw, age, firstPerson) + side * armYaw);
        arm.zRot = Mth.lerp(weight, arm.zRot, side * armRoll);
    }

    private float weaponHeading(float yaw, float age, boolean firstPerson) {
        float aim = (float) Math.toDegrees(Math.atan2(-cue.forward().x, cue.forward().z));
        float shoulderCorrection = !firstPerson && cue.strike() == Strike.THRUST ? suitYaw(start + age) : 0;
        return Mth.wrapDegrees(aim - yaw - shoulderCorrection) * Mth.DEG_TO_RAD;
    }

    private float swing(float age) {
        return smooth(age, WINDUP, plantedLegs() ? SPIN_END : 8.2F);
    }

    private float envelope(float age) {
        return smooth(age, 0, WINDUP) * release(age);
    }

    private float release(float age) {
        return 1 - smooth(age, plantedLegs() ? SPIN_END : RECOVER, DURATION);
    }

    private static float smooth(float age, float from, float to) {
        float t = Mth.clamp((age - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static final class TipTrail {
        private static final float LIFE = 4.2F;
        private final Deque<Sample> points = new ArrayDeque<>();

        private record Sample(Vec3 tip, float time) {}

        void add(Vec3 tip, float time, double maxTravel) {
            if (!points.isEmpty()) {
                var last = points.getLast();
                if (time - last.time() < .18F) return;
                if (time - last.time() > 1.5F || tip.distanceToSqr(last.tip()) > maxTravel * maxTravel) points.clear();
            }
            points.addLast(new Sample(tip, time));
            trim(time);
        }

        void render(ArcaneMesh mesh, Vec3 eye, float time, double width, boolean curved) {
            trim(time);
            if (points.size() < 2) return;
            var samples = points.toArray(Sample[]::new);
            for (int i = 1; i < samples.length; i++) {
                Sample before = samples[i - 1], after = samples[i];
                if (!curved) {
                    ribbon(mesh, eye, before.tip(), after.tip(), 1 - (time - after.time()) / LIFE, width);
                    continue;
                }
                // Interpolate between observed mesh tips to keep the ribbon curved even during a fast turn.
                Vec3 origin = before.tip();
                Vec3 prior = samples[Math.max(0, i - 2)].tip().subtract(origin);
                Vec3 end = after.tip().subtract(origin);
                Vec3 next = samples[Math.min(samples.length - 1, i + 1)].tip().subtract(origin);
                Vec3 previous = origin;
                for (int step = 1; step <= 4; step++) {
                    float fraction = step * .25F;
                    Vec3 point = step == 4 ? after.tip() : origin.add(
                            Mth.catmullrom(fraction, (float) prior.x, 0, (float) end.x, (float) next.x),
                            Mth.catmullrom(fraction, (float) prior.y, 0, (float) end.y, (float) next.y),
                            Mth.catmullrom(fraction, (float) prior.z, 0, (float) end.z, (float) next.z));
                    float fade = 1 - (time - Mth.lerp(fraction, before.time(), after.time())) / LIFE;
                    ribbon(mesh, eye, previous, point, fade, width);
                    previous = point;
                }
            }
        }

        private static void ribbon(ArcaneMesh mesh, Vec3 eye, Vec3 before, Vec3 after, float fade, double width) {
            Vec3 tangent = after.subtract(before);
            Vec3 facing = eye.subtract(after);
            Vec3 cross = tangent.cross(facing).normalize();
            if (cross.lengthSqr() <= .01 || tangent.lengthSqr() <= .0004) return;
            var edge = cross.scale(width * (.28F + .72F * fade));
            mesh.gradient(before.subtract(edge), after.subtract(edge), after, before, 0x047854, 0, 0x38F3A2, .65F * fade);
            mesh.line(before, after, facing, width * .17, 0xAEFFCF, .74F * fade);
        }

        private void trim(float time) {
            while (!points.isEmpty() && (points.size() > 26 || time - points.getFirst().time() >= LIFE)) points.removeFirst();
        }
    }
}
