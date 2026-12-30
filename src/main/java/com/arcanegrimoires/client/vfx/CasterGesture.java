package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/** What a caster does with the whole body because of a technique, animated in Blender. Walking goes on underneath. */
public final class CasterGesture {
    private static final Map<Integer, Play> PLAYING = new HashMap<>();
    private static final float BLEND = 2.5F;

    /** Ages are in ticks since it started. */
    interface Motion {
        BlenderClip clip();
        float frame(float age);
        /** From 0 to 1, how much of the body it takes. */
        float weight(float age);
        boolean done(float age);
        /** For the left hand instead of the right one. */
        default boolean mirrored() { return false; }
        /** Whether the legs take part no matter what. */
        default boolean whole() { return false; }
        /** From 0 to 1, how willing it is to let go when the caster is busy with something else. */
        default float patience(float age) { return 0; }
    }

    /** One stretch of a clip, from the mark with its name to the one that ends in "fin". */
    record Strip(BlenderClip clip, String name, boolean mirrored) implements Motion {
        private int length() { return clip.mark(name + " fin") - clip.mark(name); }
        @Override public float frame(float age) { return clip.mark(name) + Mth.clamp(age, 0, length()); }
        @Override public float weight(float age) { return ProceduralPlayerPose.inOutSine(age / BLEND) * (1 - ProceduralPlayerPose.inOutSine((age - length() + 4) / 4)); }
        @Override public boolean done(float age) { return age > length(); }
    }

    /** @param before what it was doing, to go from one to the other */
    private record Play(Motion motion, int start, Play before) {
        float[] at(String part, float now) {
            var out = new float[BlenderClip.CHANNELS];
            motion.clip().part(motion.mirrored() ? BlenderClip.opposite(part) : part).sample(motion.frame(now - start), out);
            if (motion.mirrored()) { for (int i : new int[]{BlenderClip.X, BlenderClip.RY, BlenderClip.RZ}) { out[i] = -out[i]; } }
            return out;
        }
    }

    private CasterGesture() {}

    static void play(Player player, Motion motion, int tick) {
        var before = PLAYING.get(player.getId());
        PLAYING.put(player.getId(), new Play(motion, tick, before == null || before.motion.done(tick - before.start) ? null : new Play(before.motion, before.start, null)));
    }

    static void tick(int tick) { PLAYING.values().removeIf(play -> play.motion.done(tick - play.start)); }
    static void clear() { PLAYING.clear(); }

    private static Play of(Player player) {
        return player.isSpectator() || player.isSleeping() || player.isPassenger() || player.isFallFlying() || player.isSwimming() ? null : PLAYING.get(player.getId());
    }

    /** How busy the caster's upper body is with it. */
    static float busy(Player player, float partial) {
        var play = of(player);
        return play == null ? 0 : weight(play, player, partial);
    }

    private static float weight(Play play, Player player, float partial) {
        float now = ArcaneScene.now() + partial, weight = own(play, player, now, partial);
        return play.before == null ? weight : Math.max(weight, own(play.before, player, now, partial) * (1 - ProceduralPlayerPose.inOutSine((now - play.start) / BLEND)));
    }

    private static float own(Play play, Player player, float now, float partial) {
        float weight = Mth.clamp(play.motion.weight(now - play.start), 0, 1), patience = play.motion.patience(now - play.start);
        return patience <= 0 ? weight : weight * Mth.lerp(patience, 1, free(player, play.start, partial));
    }

    private static float free(Player player, int start, float partial) {
        if (player.isUsingItem()) { return 0; }
        float swing = player.getAttackAnim(partial), free = 1 - ProceduralPlayerPose.inOutSine(2 * (1 - Math.abs(2 * swing - 1)));
        var avatar = ArcaneScene.avatar(player);
        var cast = avatar == null ? null : avatar.cast;
        return cast == null || cast.start <= start + 2 ? free : Math.min(free, 1 - Mth.clamp(ProceduralPlayerPose.bookGesture(cast, partial), 0, 1));
    }

    private static float[] sample(Play play, String part, float now) {
        var out = play.at(part, now);
        if (play.before == null) { return out; }
        float mix = ProceduralPlayerPose.inOutSine((now - play.start) / BLEND);
        if (mix < 1) {
            var old = play.before.at(part, now);
            BlenderClip.nearest(old, out[BlenderClip.RX], out[BlenderClip.RY], out[BlenderClip.RZ]);
            for (int i = 0; i < out.length; i++) { out[i] = Mth.lerp(mix, old[i], out[i]); }
        }
        return out;
    }

    /** The legs only take part when they have nothing better to do. */
    private static float planted(Play play, Player player, float partial) {
        return play.motion.whole() ? 1 : player.onGround() && !player.isCrouching() ? 1 - Mth.clamp(player.walkAnimation.speed(partial) * 2.4F, 0, 1) : 0;
    }

    static void root(Player player, PoseStack stack, float partial) {
        var play = of(player);
        if (play == null) { return; }
        var hips = sample(play, "hips", ArcaneScene.now() + partial);
        stack.translate(0, hips[BlenderClip.Y] / 16 * weight(play, player, partial) * planted(play, player, partial), 0);
    }

    public static void pose(HumanoidModel<?> model, Player player, float partial) {
        var play = of(player);
        if (play == null) { return; }
        var clip = play.motion.clip();
        float now = ArcaneScene.now() + partial, weight = weight(play, player, partial), legs = weight * planted(play, player, partial);
        // The hips move back and forth too, but the model turns around the feet, so the torso takes it.
        LiftView.limb(model.rightLeg, sample(play, "right_leg", now), clip.part("right_leg"), legs);
        LiftView.limb(model.leftLeg, sample(play, "left_leg", now), clip.part("left_leg"), legs);
        LiftView.limb(model.body, sample(play, "body", now), clip.part("body"), weight);
        if (!GrimoireCarryLayer.hasShield(player, true)) { LiftView.limb(model.rightArm, sample(play, "right_arm", now), clip.part("right_arm"), weight); }
        if (!GrimoireCarryLayer.hasShield(player, false)) { LiftView.limb(model.leftArm, sample(play, "left_arm", now), clip.part("left_arm"), weight); }
        var head = sample(play, "head", now);
        var rest = model.head.getInitialPose();
        model.head.x += (head[BlenderClip.X] - rest.x) * weight;
        model.head.y += (head[BlenderClip.Y] - rest.y) * weight;
        model.head.z += (head[BlenderClip.Z] - rest.z) * weight;
        model.head.xRot += head[BlenderClip.RX] * weight * .6F;
        model.head.yRot += head[BlenderClip.RY] * weight * .6F;
        model.head.zRot += head[BlenderClip.RZ] * weight * .6F;
    }
}
