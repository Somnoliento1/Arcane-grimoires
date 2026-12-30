package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.SaberBossEntity;
import com.arcanegrimoires.boss.SaberBossEntity.Action;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Plays on Saber the animations made in Blender, and goes from each one to the next without a jump. The game says what she is
 * doing; how she walks comes from how she is seen to move, so her feet do not slide.
 */
public final class SaberRig {
    public static final String BLADE = "excalibur", PLATE = "avalon_";
    private static final String FOLDER = "saber";
    /** The sword hangs from these, from the body outwards. */
    private static final String[] ARM = {"root", "right-arm", "right-forearm", BLADE};
    private static final String[][] FEET = {{"root", "right-leg", "right-knee", "right-foot"}, {"root", "left-leg", "left-knee", "left-foot"}};
    /** Corners of a sole around its ankle: pixels to a side, down and to the front. */
    private static final float[][] SOLE = {{-1.1F, -1.5F, -2.6F}, {1.1F, -1.5F, -2.6F}, {-1.1F, -1.5F, 1.6F}, {1.1F, -1.5F, 1.6F}};
    private static final Map<SaberBossEntity, SaberRig> RIGS = new WeakHashMap<>();
    private static final float[] POSE = new float[BlenderClip.CHANNELS];
    private static final Vector3f EULER = new Vector3f();

    private enum Gait {
        STILL("guardia"), WALK("avanza"), SIDE("costado"), RUN("corre");
        final String clip;
        Gait(String clip) { this.clip = clip; }
    }

    /** What some bones showed last, to leave from there when the animation changes. */
    private static final class Blend {
        private final Map<String, float[]> shown = new HashMap<>(), from = new HashMap<>();
        private Object playing;
        private float since = -1000, length = 1;

        /** @param next anything that tells this animation from the one before */
        void play(Object next, float now, float ticks) {
            if (next.equals(playing)) return;
            from.clear();
            if (playing != null) shown.forEach((bone, pose) -> from.put(bone, pose.clone()));
            playing = next;
            since = now;
            length = ticks;
        }

        float weight(float now) {
            if (from.isEmpty()) return 1;
            float t = Mth.clamp((now - since) / length, 0, 1);
            if (t < 1) return t * t * (3 - 2 * t);
            from.clear();
            return 1;
        }

        /** Leaves the bone between where it was and where it is now. */
        void apply(GeoBone bone, float weight) {
            float[] was = weight >= 1 ? null : from.get(bone.getName());
            if (was != null) {
                bone.updatePosition(Mth.lerp(weight, was[0], bone.getPosX()), Mth.lerp(weight, was[1], bone.getPosY()), Mth.lerp(weight, was[2], bone.getPosZ()));
                new Quaternionf().rotationZYX(was[5], was[4], was[3])
                        .slerp(new Quaternionf().rotationZYX(bone.getRotZ(), bone.getRotY(), bone.getRotX()), weight).getEulerAnglesZYX(EULER);
                bone.updateRotation(EULER.x, EULER.y, EULER.z);
                bone.updateScale(Mth.lerp(weight, was[6], bone.getScaleX()), Mth.lerp(weight, was[7], bone.getScaleY()), Mth.lerp(weight, was[8], bone.getScaleZ()));
            }
            float[] pose = shown.computeIfAbsent(bone.getName(), name -> new float[9]);
            pose[0] = bone.getPosX(); pose[1] = bone.getPosY(); pose[2] = bone.getPosZ();
            pose[3] = bone.getRotX(); pose[4] = bone.getRotY(); pose[5] = bone.getRotZ();
            pose[6] = bone.getScaleX(); pose[7] = bone.getScaleY(); pose[8] = bone.getScaleZ();
        }
    }

    private final Blend body = new Blend(), plates = new Blend();
    private Gait gait = Gait.STILL;
    private int ticked = Integer.MIN_VALUE, settled;
    /** Steps taken, in turns of the animation, in the last tick and in this one. */
    private float strideBefore, stride;
    private boolean covered;
    private float uncovered = -100;

    private SaberRig() {}

    /** From setCustomAnimations, once GeckoLib has closed and opened her eyes. */
    public static void pose(SaberBossEntity saber, GeoModel<SaberBossEntity> model, float partial) {
        RIGS.computeIfAbsent(saber, key -> new SaberRig()).apply(saber, model, partial);
    }

    private void apply(SaberBossEntity saber, GeoModel<SaberBossEntity> model, float partial) {
        if (saber.tickCount != ticked) step(saber);
        float now = saber.tickCount + partial;
        Action action = saber.action();
        boolean free = action == Action.IDLE;
        BlenderClip clip;
        float frame;
        if (!free) {
            clip = clip(action.clip);
            frame = saber.clipTime(partial);
            body.play(saber.serial(), now, action == Action.DEFEAT || action == Action.ARRIVAL ? 2 : action == Action.RIPOSTE || action == Action.DODGE ? 2.5F : 4);
        } else if (!saber.isArmed()) {
            clip = clip("reposo");
            frame = loop(clip, now);
            body.play("reposo", now, 6);
        } else {
            clip = clip(gait.clip);
            frame = gait == Gait.STILL ? loop(clip, now) : Mth.positiveModulo(Mth.lerp(partial, strideBefore, stride), 1) * clip.mark("fin");
            body.play(gait, now, 5);
        }
        if (clip == null) return;
        float weight = body.weight(now);
        var bones = model.getAnimationProcessor().getRegisteredBones();
        for (GeoBone bone : bones) {
            if (bone.getName().startsWith(PLATE)) continue;
            put(bone, clip.part(bone.getName()), frame);
            if (free && bone.getName().equals("head")) look(bone, saber, partial);
            body.apply(bone, weight);
        }
        if (weight < 1) stand(model);
        shield(saber, model, now, partial);
        // Otherwise GeckoLib takes the pose for one of its own and never lets go of it.
        for (GeoBone bone : bones) bone.resetStateChanges();
    }

    private static BlenderClip clip(String name) { return BlenderClip.of(FOLDER, name); }
    private static float loop(BlenderClip clip, float now) { return clip == null ? 0 : now % clip.mark("fin"); }

    private static void put(GeoBone bone, BlenderClip.Track track, float frame) {
        if (track == null) return;
        track.sample(frame, POSE);
        bone.updatePosition(POSE[BlenderClip.X], POSE[BlenderClip.Y], POSE[BlenderClip.Z]);
        bone.updateRotation(POSE[BlenderClip.RX], POSE[BlenderClip.RY], POSE[BlenderClip.RZ]);
        bone.updateScale(POSE[BlenderClip.SX], POSE[BlenderClip.SY], POSE[BlenderClip.SZ]);
    }

    /** Her eyes stay on her rival, whatever her body does. */
    private static void look(GeoBone head, SaberBossEntity saber, float partial) {
        float yaw = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, saber.yHeadRotO, saber.yHeadRot) - Mth.rotLerp(partial, saber.yBodyRotO, saber.yBodyRot)), -55, 55);
        float pitch = Mth.clamp(Mth.lerp(partial, saber.xRotO, saber.getXRot()), -30, 30);
        new Quaternionf().rotationY(-yaw * Mth.DEG_TO_RAD).rotateX(-pitch * Mth.DEG_TO_RAD)
                .mul(new Quaternionf().rotationZYX(head.getRotZ(), head.getRotY(), head.getRotX())).getEulerAnglesZYX(EULER);
        head.updateRotation(EULER.x, EULER.y, EULER.z);
    }

    /** Once per tick: how she moves over the ground, from where she is to where she was. */
    private void step(SaberBossEntity saber) {
        boolean first = ticked == Integer.MIN_VALUE || saber.tickCount - ticked > 5;
        ticked = saber.tickCount;
        strideBefore = stride;
        float yaw = saber.yBodyRot * Mth.DEG_TO_RAD, turned = Mth.wrapDegrees(saber.yBodyRot - saber.yBodyRotO);
        double x = saber.getX() - saber.xo, z = saber.getZ() - saber.zo;
        double front = first ? 0 : z * Mth.cos(yaw) - x * Mth.sin(yaw), left = first ? 0 : x * Mth.cos(yaw) + z * Mth.sin(yaw);
        // Turning on the spot also takes steps.
        if (Math.abs(turned) > 2.5F) left -= turned * Mth.DEG_TO_RAD * .22;
        double speed = Math.hypot(front, left);
        Gait next = speed < .014 ? Gait.STILL : front > .15 ? Gait.RUN : Math.abs(front) >= Math.abs(left) ? Gait.WALK : Gait.SIDE;
        // One odd tick does not change how she walks.
        if (next == gait || saber.action() != Action.IDLE) settled = 0;
        else if (++settled >= (gait == Gait.STILL ? 1 : 3)) {
            gait = next;
            settled = 0;
        }
        if (gait == Gait.STILL) return;
        BlenderClip clip = clip(gait.clip);
        if (clip == null) return;
        double way = gait == Gait.SIDE ? left : front;
        stride += (float) (Math.copySign(Math.max(speed, .02), way) * 16 / clip.mark("zancada"));
    }

    /** While one pose becomes another, no foot goes under the ground. */
    private static void stand(GeoModel<SaberBossEntity> model) {
        float lowest = 0;
        for (String[] leg : FEET) {
            Matrix4f foot = at(model, leg);
            GeoBone bone = model.getBone(leg[3]).orElse(null);
            if (foot == null || bone == null) return;
            for (float[] corner : SOLE) {
                Vector3f sole = foot.transformPosition(new Vector3f(bone.getPivotX() + corner[0], bone.getPivotY() + corner[1], bone.getPivotZ() + corner[2]).div(16));
                lowest = Math.min(lowest, sole.y * 16);
            }
        }
        if (lowest > -.05F) return;
        float lift = -lowest;
        model.getBone("root").ifPresent(root -> root.updatePosition(root.getPosX(), root.getPosY() + lift, root.getPosZ()));
    }

    /** Avalon: hidden, unfolding, around her or falling apart. */
    private void shield(SaberBossEntity saber, GeoModel<SaberBossEntity> model, float now, float partial) {
        BlenderClip clip = null;
        float frame = 0;
        if (saber.action() == Action.AVALON) {
            clip = clip("vaina_abre");
            frame = saber.clipTime(partial);
            plates.play("abre", now, 1);
        } else if (saber.action() == Action.BREAK && saber.clipTime(partial) < clip("vaina_rompe").mark("fin")) {
            clip = clip("vaina_rompe");
            frame = saber.clipTime(partial);
            plates.play("rompe", now, 2);
        } else if (saber.isShielded()) {
            clip = clip("vaina");
            frame = loop(clip, now);
            plates.play("gira", now, 8);
        } else {
            // Its time is over and nobody has broken it: it closes again.
            if (covered) uncovered = now;
            BlenderClip opens = clip("vaina_abre");
            frame = opens.mark("fin") - (now - uncovered) * 2;
            if (frame > 0) {
                clip = opens;
                plates.play("cierra", now, 3);
            }
        }
        covered = saber.isShielded();
        float weight = plates.weight(now);
        for (GeoBone bone : model.getAnimationProcessor().getRegisteredBones()) {
            if (!bone.getName().startsWith(PLATE)) continue;
            if (clip != null) {
                put(bone, clip.part(bone.getName()), frame);
                plates.apply(bone, weight);
            }
            bone.setHidden(clip == null || bone.getScaleX() < .02F);
        }
    }

    /** Where the last of these bones is, in blocks from her feet and before turning her, with the pose that the model has now. */
    private static Matrix4f at(GeoModel<SaberBossEntity> model, String[] path) {
        Matrix4f at = new Matrix4f();
        for (String name : path) {
            GeoBone bone = model.getBone(name).orElse(null);
            if (bone == null) return null;
            hang(at, bone, bone.getPosX(), bone.getPosY(), bone.getPosZ(), bone.getRotX(), bone.getRotY(), bone.getRotZ());
        }
        return at;
    }

    private static void hang(Matrix4f at, GeoBone bone, float x, float y, float z, float rx, float ry, float rz) {
        float px = bone.getPivotX() / 16, py = bone.getPivotY() / 16, pz = bone.getPivotZ() / 16;
        at.translate(-x / 16 + px, y / 16 + py, z / 16 + pz).rotateZYX(rz, ry, rx).translate(-px, -py, -pz);
    }

    /** Where the sword is, from its guard to its tip, in blocks from her feet and before turning her. */
    record Blade(Vector3f heel, Vector3f tip) {
        /** In GeckoLib the x of a model goes to the other side. */
        static Blade of(Matrix4f hand) {
            return new Blade(hand.transformPosition(new Vector3f(5.3F, 14.06F, .28734F).div(16)), hand.transformPosition(new Vector3f(5.3F, 33.86F, .28734F).div(16)));
        }
    }

    /** The sword on one tick of an animation, whatever she is doing now: with it the trail of a cut is whole on any computer. */
    static Blade blade(GeoModel<SaberBossEntity> model, String name, float frame) {
        BlenderClip clip = clip(name);
        if (clip == null) return null;
        Matrix4f at = new Matrix4f();
        for (String part : ARM) {
            GeoBone bone = model.getBone(part).orElse(null);
            if (bone == null) return null;
            var track = clip.part(part);
            if (track == null) {
                var rest = bone.getInitialSnapshot();
                hang(at, bone, rest.getOffsetX(), rest.getOffsetY(), rest.getOffsetZ(), rest.getRotX(), rest.getRotY(), rest.getRotZ());
            } else {
                track.sample(frame, POSE);
                hang(at, bone, POSE[BlenderClip.X], POSE[BlenderClip.Y], POSE[BlenderClip.Z], POSE[BlenderClip.RX], POSE[BlenderClip.RY], POSE[BlenderClip.RZ]);
            }
        }
        return Blade.of(at);
    }

    /** The sword as the model shows it now. */
    static Blade blade(GeoModel<SaberBossEntity> model) {
        Matrix4f at = at(model, ARM);
        return at == null ? null : Blade.of(at);
    }

    /** The names of every animation that is asked for, for the checks. */
    static List<String> clips() {
        List<String> names = new ArrayList<>(List.of("reposo", "vaina_abre", "vaina", "vaina_rompe"));
        for (Gait gait : Gait.values()) names.add(gait.clip);
        for (Action action : Action.values()) if (!names.contains(action.clip)) names.add(action.clip);
        return names;
    }
}
