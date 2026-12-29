package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.ArrayList;
import java.util.List;

/**
 * The same kneeling pose as {@link WeightPose} for the mod's own GeckoLib creatures, which have real knees and elbows.
 * A rig names the bones that take part. It is applied over whatever clip is playing, from setCustomAnimations.
 *
 * <p>GeckoLib space is y up with the face towards -z, so leaning forward and folding a knee are negative X rotations.
 */
public final class WeightRig {
    private record Leg(String thigh, String shin, String foot) {}
    private record Arm(String upper, String fore, float length, boolean loose) {}
    private record Droop(String bone, float kneel, float collapse) {}

    private final String hips;
    private String torso, head;
    private float sink = WeightPose.KNEELING_HIPS, bow, deep, nod = .5F;
    private boolean legsHangFromTorso;
    private final List<Leg> legs = new ArrayList<>();
    private final List<String> stumps = new ArrayList<>();
    private final List<Arm> arms = new ArrayList<>();
    private final List<Droop> droops = new ArrayList<>();

    private WeightRig(String hips) { this.hips = hips; }

    /** @param hips the bone that carries the whole upper body, legs excluded or not */
    public static WeightRig of(String hips) { return new WeightRig(hips); }

    /** @param bow lean on one knee, in radians. @param deep lean with the hands on the ground */
    public WeightRig torso(String bone, float bow, float deep) { torso = bone; this.bow = bow; this.deep = deep; return this; }
    public WeightRig head(String bone, float nod) { head = bone; this.nod = nod; return this; }
    /** Height of the hips on the ground, as a share of the standing height. */
    public WeightRig hips(float share) { sink = share; return this; }
    /** Right leg first. The foot may be null. */
    public WeightRig leg(String thigh, String shin, String foot) { legs.add(new Leg(thigh, shin, foot)); return this; }
    /** A leg in one piece, under a robe that hides it: it only gets shorter. */
    public WeightRig stump(String leg) { stumps.add(leg); return this; }
    /** The legs are children of the torso and must not lean with it. */
    public WeightRig legsHangFromTorso() { legsHangFromTorso = true; return this; }
    /** Right arm first. @param length from elbow to fist. @param loose not a child of the torso */
    public WeightRig arm(String upper, String fore, float length, boolean loose) { arms.add(new Arm(upper, fore, length, loose)); return this; }
    /** Any other bone that gives in, forward if positive. */
    public WeightRig droop(String bone, float kneel, float collapse) { droops.add(new Droop(bone, kneel, collapse)); return this; }

    public <T extends LivingEntity & GeoAnimatable> void apply(T entity, GeoModel<T> model, float partial) {
        var sag = WeightPose.sample(entity, partial);
        if (sag == null || entity.isDeadOrDying() || entity.isPassenger()) { return; }
        float grip = sag.grip(), kneel = sag.kneel(), collapse = sag.collapse();

        float height = 0;
        for (var leg : legs) { height = Math.max(height, bone(model, leg.thigh).getPivotY()); }
        for (var stump : stumps) { height = Math.max(height, bone(model, stump).getPivotY()); }
        var base = bone(model, hips);
        float drop = height * (1 - sink) * kneel + sag.shiver() * height * .4F;
        if (height > 0) {
            turn(base, grip, 0, 0);
            base.setPosY(base.getPosY() - drop);
        }

        for (var stump : stumps) {
            var part = bone(model, stump);
            turn(part, grip, 0, 0);
            part.setScaleY(part.getScaleY() * (1 - drop / part.getPivotY()));
        }

        float lean = 0;
        GeoBone chest = torso == null ? null : bone(model, torso);
        if (chest != null) {
            lean = kneel * Mth.lerp(collapse, bow, deep) + sag.slump() * .16F * (1 - Mth.clamp(kneel, 0, 1)) - sag.struggle() * .12F;
            turn(chest, grip, -lean, sag.shiver());
        }
        if (head != null) {
            var skull = bone(model, head);
            turn(skull, grip, grip * lean - kneel * nod * (.5F + .5F * collapse) + .35F * sag.struggle() - sag.slump() * .1F, sag.shiver() * 1.6F);
        }
        for (var droop : droops) {
            var part = bone(model, droop.bone);
            part.setRotX(part.getRotX() - kneel * droop.kneel - collapse * droop.collapse + .1F * sag.struggle() - sag.shiver());
        }
        for (int i = 0; i < legs.size(); i++) { leg(model, legs.get(i), chest, sag, sag.left() == (i == 1), drop, lean); }
        for (int i = 0; i < arms.size(); i++) { arm(model, arms.get(i), chest, sag, i == 0 ? 1 : -1, drop, lean); }
        // Otherwise GeckoLib takes the pose for a clip and never lets go of it.
        for (var part : model.getAnimationProcessor().getRegisteredBones()) { part.resetStateChanges(); }
    }

    private <T extends LivingEntity & GeoAnimatable> void leg(GeoModel<T> model, Leg leg, GeoBone chest, WeightPose.Sag sag,
                                                              boolean kneeling, float drop, float lean) {
        var thigh = bone(model, leg.thigh);
        var shin = bone(model, leg.shin);
        var foot = leg.foot == null ? null : bone(model, leg.foot);
        float grip = sag.grip(), hipY = thigh.getPivotY(), hipZ = thigh.getPivotZ();
        // Some exports leave the knee's pivot at the origin.
        boolean lost = shin.getPivotY() == 0;
        float kneeY = lost ? hipY / 2 : shin.getPivotY(), kneeZ = lost ? hipZ : shin.getPivotZ();
        float soleY = foot == null ? 0 : foot.getPivotY(), soleZ = foot == null ? kneeZ : foot.getPivotZ();
        float first = Mth.sqrt(Mth.square(hipY - kneeY) + Mth.square(kneeZ - hipZ));
        float second = Mth.sqrt(Mth.square(kneeY - soleY) + Mth.square(soleZ - kneeZ)), length = first + second;
        float restThigh = (float) Mth.atan2(kneeZ - hipZ, hipY - kneeY), restShin = (float) Mth.atan2(soleZ - kneeZ, kneeY - soleY);

        float back = soleZ - hipZ + (kneeling ? .8F : -.42F) * length * sag.kneel();
        float up = soleY + (kneeling ? .12F * length * sag.kneel() : 0);
        var limb = WeightPose.Limb.reach(first, second, hipY - drop - up, back, 1);
        float upper = limb.upper() - restThigh, lower = limb.lower() - restShin;
        float carried = legsHangFromTorso && chest != null ? lean : 0;
        turn(thigh, grip, carried - upper * grip, 0);
        if (carried != 0) { pin(thigh, chest.getPivotY(), chest.getPivotZ(), carried); }
        turn(shin, grip, (upper - lower) * grip, 0);
        if (lost) { about(shin, kneeY, kneeZ, grip); }
        // The planted foot stays flat, the other one drags its toes.
        if (foot != null) { turn(foot, grip, (kneeling ? lower * .35F : lower) * grip, 0); }
    }

    private <T extends LivingEntity & GeoAnimatable> void arm(GeoModel<T> model, Arm arm, GeoBone chest, WeightPose.Sag sag,
                                                              int side, float drop, float lean) {
        var upper = bone(model, arm.upper);
        var fore = bone(model, arm.fore);
        float grip = Math.max(sag.grip(), sag.slump() * .5F), y = upper.getPivotY(), z = upper.getPivotZ();
        float first = Mth.sqrt(Mth.square(y - fore.getPivotY()) + Mth.square(fore.getPivotZ() - z)), length = first + arm.length;
        float shiftY = 0, shiftZ = 0;
        float rest = (float) Mth.atan2(fore.getPivotZ() - z, y - fore.getPivotY());
        if (chest != null) {
            float dy = y - chest.getPivotY(), dz = z - chest.getPivotZ(), sin = Mth.sin(lean), cos = Mth.cos(lean);
            float movedY = chest.getPivotY() + dy * cos + dz * sin, movedZ = chest.getPivotZ() - dy * sin + dz * cos;
            shiftY = movedY - y;
            shiftZ = movedZ - z;
        }
        float ground = y + shiftY - drop, hang = Math.min(ground, length * .96F), down = Mth.lerp(sag.collapse(), hang, Math.min(ground, length * .995F));
        var limb = WeightPose.Limb.reach(first, arm.length, down, -length * (.12F + .16F * sag.collapse()), -1);
        turn(upper, grip, (arm.loose ? 0 : grip * lean) - (limb.upper() - rest) * grip + sag.shiver() * side, -side * grip * (.06F + .1F * sag.collapse()));
        if (arm.loose) {
            upper.setPosY(upper.getPosY() + shiftY);
            upper.setPosZ(upper.getPosZ() + shiftZ);
        }
        turn(fore, grip, (limb.upper() - limb.lower()) * grip, 0);
    }

    /** Leaves the bone where it was although its parent leans around the given point. */
    private static void pin(GeoBone bone, float pivotY, float pivotZ, float lean) {
        float y = bone.getPivotY() - pivotY, z = bone.getPivotZ() - pivotZ, sin = Mth.sin(lean), cos = Mth.cos(lean);
        bone.setPosY(bone.getPosY() + y * cos - z * sin - y);
        bone.setPosZ(bone.getPosZ() + y * sin + z * cos - z);
    }

    /** Turns the bone around another point instead of its own pivot. */
    private static void about(GeoBone bone, float pivotY, float pivotZ, float grip) {
        float y = pivotY - bone.getPivotY(), z = pivotZ - bone.getPivotZ(), sin = Mth.sin(bone.getRotX()), cos = Mth.cos(bone.getRotX());
        bone.setPosY(bone.getPosY() + (y - (y * cos - z * sin)) * grip);
        bone.setPosZ(bone.getPosZ() + (z - (y * sin + z * cos)) * grip);
    }

    /** Lets go of the clip as far as the grip says, then adds a rotation. */
    private static void turn(GeoBone bone, float grip, float x, float z) {
        var rest = bone.getInitialSnapshot();
        bone.updatePosition(bone.getPosX() * (1 - grip), bone.getPosY() * (1 - grip), bone.getPosZ() * (1 - grip));
        bone.updateRotation(Mth.lerp(grip, bone.getRotX(), rest.getRotX()) + x, Mth.lerp(grip, bone.getRotY(), rest.getRotY()),
                Mth.lerp(grip, bone.getRotZ(), rest.getRotZ()) + z);
    }

    private static <T extends GeoAnimatable> GeoBone bone(GeoModel<T> model, String name) { return model.getBone(name).orElseThrow(); }
}
