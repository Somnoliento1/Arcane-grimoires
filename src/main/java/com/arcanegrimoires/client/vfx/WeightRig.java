package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * The same as {@link WeightPose} for the mod's own GeckoLib creatures. It is applied over whatever clip is playing,
 * from setCustomAnimations.
 */
public final class WeightRig {
    private static final float[] POSE = new float[BlenderClip.CHANNELS];

    private WeightRig() {}

    /** @param name the animation made in Blender with this model */
    public static <T extends LivingEntity & GeoAnimatable> void apply(String name, T entity, GeoModel<T> model, float partial) {
        var sag = WeightPose.sample(entity, partial);
        var clip = sag == null || entity.isDeadOrDying() || entity.isPassenger() ? null : BlenderClip.of(WeightPose.FOLDER, name);
        if (clip == null) { return; }
        float mine = 0, theirs = 0;
        for (var entry : clip.parts().entrySet()) {
            var bone = model.getBone(entry.getKey()).orElse(null);
            if (bone != null) {
                mine += Math.abs(bone.getPivotY());
                theirs += Math.abs(entry.getValue().pivot());
            }
        }
        // Young creatures have the same bones in a smaller body.
        float size = theirs == 0 ? 1 : mine / theirs, hunch = sag.slump() * .34F;
        for (var entry : clip.parts().entrySet()) {
            var bone = model.getBone(entry.getKey()).orElse(null);
            if (bone == null) { continue; }
            var track = entry.getValue();
            track.sample(4, POSE);
            blend(bone, hunch, size);
            sag.sample(clip, track, POSE);
            blend(bone, sag.grip(), size);
        }
        // Otherwise GeckoLib takes the pose for a clip and never lets go of it.
        for (var bone : model.getAnimationProcessor().getRegisteredBones()) { bone.resetStateChanges(); }
    }

    private static void blend(GeoBone bone, float amount, float size) {
        if (amount <= 0) { return; }
        bone.updatePosition(Mth.lerp(amount, bone.getPosX(), POSE[BlenderClip.X] * size), Mth.lerp(amount, bone.getPosY(), POSE[BlenderClip.Y] * size),
                Mth.lerp(amount, bone.getPosZ(), POSE[BlenderClip.Z] * size));
        BlenderClip.nearest(POSE, bone.getRotX(), bone.getRotY(), bone.getRotZ());
        bone.updateRotation(Mth.lerp(amount, bone.getRotX(), POSE[BlenderClip.RX]), Mth.lerp(amount, bone.getRotY(), POSE[BlenderClip.RY]),
                Mth.lerp(amount, bone.getRotZ(), POSE[BlenderClip.RZ]));
        bone.updateScale(Mth.lerp(amount, bone.getScaleX(), POSE[BlenderClip.SX]), Mth.lerp(amount, bone.getScaleY(), POSE[BlenderClip.SY]),
                Mth.lerp(amount, bone.getScaleZ(), POSE[BlenderClip.SZ]));
    }
}
