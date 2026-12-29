package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Weight;
import com.arcanegrimoires.mixin.QuadrupedParts;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Brings the victims of Pulso de Peso to their knees. They drop on one knee, push back for a moment, and then the
 * arms give in and they hold the ground with both hands. Afterwards they get up slowly and stay hunched while the
 * extra weight lasts. The pose is solved from the proportions of each model, so it also fits modded humanoids.
 */
public final class WeightPose {
    /** Height of the hips while kneeling, as a share of the leg. */
    static final float KNEELING_HIPS = .56F;

    /** @param kneel 0 standing, 1 on one knee
     *  @param collapse 0 torso held up, 1 hands on the ground
     *  @param slump 0 to 1 while the victim is heavy
     *  @param left whether the left knee is the one on the ground
     *  @param grip how far the resting animation has given way to this pose */
    record Sag(float kneel, float collapse, float slump, float shiver, float struggle, boolean left, float grip) {}

    /** Two bones that end at a given point. Angles are from straight down, positive backwards. */
    record Limb(float upper, float lower) {
        float bend() { return lower - upper; }

        /** @param fold 1 when the joint points forward, like a knee, -1 when it points back, like an elbow */
        static Limb reach(float first, float second, float down, float back, int fold) {
            float distance = Mth.clamp(Mth.sqrt(down * down + back * back), Math.abs(first - second) + .01F, first + second - .001F);
            double aim = Mth.atan2(back, down);
            double open = Math.acos(Mth.clamp((first * first + distance * distance - second * second) / (2 * first * distance), -1, 1));
            double upper = aim - fold * open;
            double y = Math.cos(aim) * distance - Math.cos(upper) * first, z = Math.sin(aim) * distance - Math.sin(upper) * first;
            return new Limb((float) upper, (float) Mth.atan2(z, y));
        }
    }

    static final class Burden {
        double changed, seen;
        boolean crushed;
        float slump, kneelFrom, collapseFrom, kneel, collapse;
    }

    private record Saved(ModelPart part, PartPose pose, float angle, float knee) {}

    /** Everyone who has been drawn with extra weight. */
    static final Map<Entity, Burden> BURDENS = new WeakHashMap<>();
    private static final List<Saved> SAVED = new ArrayList<>();

    private WeightPose() {}

    /** Whether the server is holding this entity on its knees. */
    public static boolean crushed(LivingEntity entity) { return entity != null && Weight.load(entity) == Weight.Load.CRUSHED; }

    /** How far the eyes of a crushed player come down, in blocks. */
    public static float eyeDrop(Entity viewer, float partial) {
        var sag = viewer instanceof LivingEntity living ? sample(living, partial) : null;
        return sag == null ? 0 : (.34F * sag.kneel + .34F * sag.collapse + sag.shiver * .3F) * viewer.getBbHeight() / 1.8F;
    }

    static Sag sample(LivingEntity entity, float partial) {
        var load = Weight.load(entity);
        var burden = BURDENS.get(entity);
        // An entity's own clock stops with it, so Cronostasis also freezes the trembling.
        double now = entity.tickCount + partial;
        if (burden == null || burden.changed > now + 2) {
            if (load == Weight.Load.NONE) { return null; }
            burden = new Burden();
            burden.changed = burden.seen = now;
            BURDENS.put(entity, burden);
            burden.crushed = load == Weight.Load.CRUSHED;
        }
        boolean crushed = load == Weight.Load.CRUSHED;
        if (crushed != burden.crushed) {
            burden.crushed = crushed;
            burden.changed = now;
            burden.kneelFrom = burden.kneel;
            burden.collapseFrom = burden.collapse;
        }
        float age = (float) Math.max(0, now - burden.changed);
        if (crushed) {
            float push = age > Weight.COLLAPSE ? 0 : Mth.sin(Mth.PI * Mth.clamp((age - 6) / (Weight.COLLAPSE - 6), 0, 1));
            burden.kneel = Mth.lerp(drop(age / 5), burden.kneelFrom, 1) - .17F * push * (1 - burden.collapseFrom);
            burden.collapse = Mth.lerp(drop((age - Weight.COLLAPSE) / 5), burden.collapseFrom, 1);
        } else {
            burden.kneel = burden.kneelFrom * (1 - ease((age - 4) / 14));
            burden.collapse = burden.collapseFrom * (1 - ease(age / 10));
        }
        float step = (float) Mth.clamp(now - burden.seen, 0, 8) / 8;
        burden.seen = now;
        burden.slump = Mth.clamp(burden.slump + (load == Weight.Load.NONE ? -step : step), 0, 1);
        if (load == Weight.Load.NONE && burden.kneel <= 0 && burden.slump <= 0) {
            BURDENS.remove(entity);
            return null;
        }
        double beat = now + entity.getId() * 1.7;
        float shiver = (float) (Math.sin(beat * 2.7) + .6 * Math.sin(beat * 4.3)) * burden.kneel * (.012F + .016F * burden.collapse);
        float struggle = (float) Math.pow(Math.max(0, Math.sin(beat * .3)), 3) * burden.kneel * burden.collapse;
        // A blow makes the legs swing wildly, so the first ticks take them over quickly.
        float grip = Mth.clamp(Math.max(burden.kneel * 3, crushed ? age / 1.5F : 0), 0, 1);
        return new Sag(burden.kneel, burden.collapse, burden.slump, shiver, struggle, (entity.getId() & 1) == 0, grip);
    }

    private static float drop(float t) { t = Mth.clamp(t, 0, 1); return t * t * (2.6F - 1.6F * t); }
    private static float ease(float t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    /** Poses a model that has just been animated. Without a stack, only its parts can move. */
    public static void apply(LivingEntity entity, EntityModel<?> model, PoseStack stack, float partial) {
        var sag = sample(entity, partial);
        if (sag == null || entity instanceof ArmorStand || entity.isSpectator() || entity.hasPose(Pose.SLEEPING)
                || entity.isFallFlying() || entity.isVisuallySwimming() || entity.isAutoSpinAttack()) { return; }
        // Riders have no ground to kneel on, they only bow.
        if (entity.isPassenger()) { sag = new Sag(0, 0, Math.max(sag.slump, sag.kneel * 2.4F), sag.shiver, 0, sag.left, 0); }

        if (model instanceof HumanoidModel<?> body) {
            biped(sag, body.head, body.body, null, body.rightArm, body.leftArm, body.rightLeg, body.leftLeg, model.young ? 2 / 3F : 1);
            save(body.hat);
            body.hat.copyFrom(body.head);
            if (body instanceof PlayerModel<?> player) {
                cover(player.leftPants, player.leftLeg);
                cover(player.rightPants, player.rightLeg);
                cover(player.leftSleeve, player.leftArm);
                cover(player.rightSleeve, player.rightArm);
                cover(player.jacket, player.body);
            }
        } else if (model instanceof QuadrupedModel<?> && model instanceof QuadrupedParts parts) {
            quadruped(sag, new ModelPart[]{parts.arcane$head(), parts.arcane$body()}, parts.arcane$rightHindLeg(), parts.arcane$leftHindLeg(),
                    parts.arcane$rightFrontLeg(), parts.arcane$leftFrontLeg(), model.young ? .5F : 1, 0);
        } else if (model instanceof HierarchicalModel<?> tree && has(tree.root(), "head", "body", "right_leg", "left_leg")
                && (has(tree.root(), "arms") || has(tree.root(), "right_arm", "left_arm"))) {
            var root = tree.root();
            biped(sag, root.getChild("head"), root.getChild("body"), child(root, "arms"), child(root, "right_arm"),
                    child(root, "left_arm"), root.getChild("right_leg"), root.getChild("left_leg"), 1);
        } else if (model instanceof HierarchicalModel<?> tree && !has(tree.root(), "right_middle_hind_leg")
                && has(tree.root(), "body", "right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg")) {
            var root = tree.root();
            var upper = new ArrayList<ModelPart>();
            for (var name : new String[]{"head", "neck", "body", "tail"}) { if (root.hasChild(name)) upper.add(root.getChild(name)); }
            quadruped(sag, upper.toArray(ModelPart[]::new), root.getChild("right_hind_leg"), root.getChild("left_hind_leg"),
                    root.getChild("right_front_leg"), root.getChild("left_front_leg"), 1, .22F);
        } else if (stack != null) {
            // Slimes, spiders, horses and anything without known legs: pressed flat against the ground.
            float press = Mth.clamp(sag.kneel * (.24F + .12F * sag.collapse) + sag.slump * .05F + sag.shiver * .8F, 0, .5F);
            stack.translate(0, 1.501F, 0);
            stack.scale(1 + press * .45F, 1 - press, 1 + press * .45F);
            stack.translate(0, -1.501F, 0);
        }
    }

    public static void restore() {
        // Backwards, in case a part was touched twice.
        for (int i = SAVED.size() - 1; i >= 0; i--) {
            var saved = SAVED.get(i);
            var part = saved.part;
            var pose = saved.pose;
            part.setPos(pose.x, pose.y, pose.z);
            part.setRotation(pose.xRot, pose.yRot, pose.zRot);
            BentLimb.of(part).arcane$bend(saved.angle, saved.knee);
        }
        SAVED.clear();
    }

    private static void save(ModelPart part) {
        var limb = BentLimb.of(part);
        SAVED.add(new Saved(part, part.storePose(), limb.arcane$angle(), limb.arcane$knee()));
    }

    private static void cover(ModelPart cloth, ModelPart limb) {
        save(cloth);
        cloth.copyFrom(limb);
    }

    private static ModelPart child(ModelPart root, String name) { return root.hasChild(name) ? root.getChild(name) : null; }
    private static boolean has(ModelPart root, String... names) {
        for (var name : names) { if (!root.hasChild(name)) return false; }
        return true;
    }

    private static void biped(Sag sag, ModelPart head, ModelPart body, ModelPart folded, ModelPart rightArm, ModelPart leftArm,
                              ModelPart rightLeg, ModelPart leftLeg, float headScale) {
        float grip = sag.grip(), hipY = settle(rightLeg, grip), hipZ = rightLeg.z, leg = 24 - hipY;
        settle(leftLeg, grip);
        if (leg < 2) { return; }
        float hips = leg * Mth.lerp(sag.kneel, 1, KNEELING_HIPS), sink = leg - hips + sag.shiver * 5;

        boolean robed = folded != null && folded.visible;
        float arm = rightArm == null ? 0 : BentLimb.of(rightArm).arcane$length();
        // Lean until the hands can hold the ground.
        float deep = .85F;
        if (!robed && rightArm != null) {
            float shoulder = Math.max(1, hipY - rightArm.getInitialPose().y);
            deep = (float) Math.acos(Mth.clamp((arm * .985F - hips) / shoulder, .3F, .8F));
        }
        float lean = sag.kneel * Mth.lerp(sag.collapse, .5F, deep) + sag.slump * .2F * (1 - Mth.clamp(sag.kneel, 0, 1)) - sag.struggle * .15F;

        settle(body, grip);
        carry(body, hipY, hipZ, lean, sink, 1);
        body.xRot = body.xRot * (1 - grip) + lean;
        body.zRot += sag.shiver;

        settle(head, grip);
        carry(head, hipY, hipZ, lean, sink, headScale);
        head.xRot = Mth.lerp(grip, head.xRot + sag.slump * .3F, .28F + .5F * sag.collapse - .4F * sag.struggle);
        head.yRot *= 1 - .8F * grip;
        head.zRot += sag.shiver * 1.6F;

        if (folded != null) {
            settle(folded, grip);
            carry(folded, hipY, hipZ, lean, sink, 1);
            folded.xRot += lean;
        }
        if (rightArm != null) { arm(sag, rightArm, 1, arm, hipY, hipZ, lean, sink); }
        if (leftArm != null) { arm(sag, leftArm, -1, arm, hipY, hipZ, lean, sink); }

        leg(sag, sag.left ? leftLeg : rightLeg, leg, hips, sink, .8F * sag.kneel * leg, .15F * sag.kneel * leg);
        leg(sag, sag.left ? rightLeg : leftLeg, leg, hips, sink, -.42F * sag.kneel * leg, 0);
    }

    private static void arm(Sag sag, ModelPart arm, int side, float length, float hipY, float hipZ, float lean, float sink) {
        float grip = sag.grip(), hang = Math.max(grip, sag.slump * .55F);
        settle(arm, grip);
        carry(arm, hipY, hipZ, lean, sink, 1);
        float height = 24 - arm.y;
        // Long arms reach forward instead of going through the floor.
        float tilt = height < length ? (float) Math.acos(Mth.clamp(height / length, 0, 1)) : 0;
        arm.xRot = Mth.lerp(hang, arm.xRot, -Math.max(tilt, .22F * sag.kneel * (1 - sag.collapse))) + sag.shiver * side;
        arm.yRot = Mth.lerp(hang, arm.yRot, 0);
        arm.zRot = Mth.lerp(hang, arm.zRot, side * (.06F + .1F * sag.collapse)) + sag.shiver;
    }

    private static void leg(Sag sag, ModelPart leg, float length, float hips, float sink, float back, float up) {
        var limb = Limb.reach(length / 2, length / 2, hips - up, back, 1);
        float grip = sag.grip();
        leg.y += sink;
        leg.xRot = Mth.lerp(grip, leg.xRot, limb.upper);
        leg.yRot *= 1 - grip;
        leg.zRot *= 1 - grip;
        if (grip > 0) { BentLimb.of(leg).arcane$bend(limb.bend() * grip, length / 2); }
    }

    private static void quadruped(Sag sag, ModelPart[] upper, ModelPart rightHind, ModelPart leftHind, ModelPart rightFront,
                                  ModelPart leftFront, float headScale, float bow) {
        float grip = sag.grip(), hindY = settle(rightHind, grip), hindZ = rightHind.z, frontY = settle(rightFront, grip);
        settle(leftHind, grip);
        settle(leftFront, grip);
        float hind = 24 - hindY, front = 24 - frontY, span = hindZ - rightFront.z;
        if (hind < 2 || front < 2 || span < 1) { return; }
        float hindHips = hind * Mth.lerp(sag.kneel, 1, .9F - .28F * sag.collapse), frontHips = front * Mth.lerp(sag.kneel, 1, .5F);
        float hindSink = hind - hindHips + sag.shiver * 4, frontSink = front - frontHips + sag.shiver * 4;
        float tilt = (float) Mth.atan2(frontSink - hindSink, span);
        for (int i = 0; i < upper.length; i++) {
            var part = upper[i];
            boolean isHead = i == 0;
            settle(part, 0);
            carry(part, hindY, hindZ, tilt, hindSink, isHead ? headScale : 1);
            part.xRot += tilt + bow * sag.kneel * (isHead ? 1.6F : 1);
            if (isHead) {
                part.xRot += sag.slump * .2F + sag.kneel * (.12F + .2F * sag.collapse) - sag.struggle * .35F;
                part.yRot *= 1 - .8F * grip;
            }
            part.zRot += sag.shiver;
        }
        for (var part : new ModelPart[]{rightHind, leftHind}) { leg(sag, part, hind, hindHips, hindSink, -.12F * hind * sag.kneel, 0); }
        for (var part : new ModelPart[]{rightFront, leftFront}) {
            leg(sag, part, front, frontHips, frontSink, .74F * front * sag.kneel, .13F * front * sag.kneel);
        }
    }

    /** Remembers the part and brings its pivot back to where the model was built, away from crouching and the like. */
    private static float settle(ModelPart part, float amount) {
        save(part);
        var rest = part.getInitialPose();
        part.setPos(Mth.lerp(amount, part.x, rest.x), Mth.lerp(amount, part.y, rest.y), Mth.lerp(amount, part.z, rest.z));
        return part.y;
    }

    /** Moves a pivot as if it were fixed to a torso that leans forward from the hips and sinks with them. */
    private static void carry(ModelPart part, float hipY, float hipZ, float lean, float sink, float scale) {
        float y = part.y - hipY, z = part.z - hipZ, sin = Mth.sin(lean), cos = Mth.cos(lean);
        part.y += (hipY + y * cos - z * sin + sink - part.y) * scale;
        part.z += (hipZ + y * sin + z * cos - part.z) * scale;
    }
}
