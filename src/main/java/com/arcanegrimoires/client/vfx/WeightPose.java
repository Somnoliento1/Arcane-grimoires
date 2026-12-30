package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Weight;
import com.arcanegrimoires.mixin.BabyProportions;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Brings the victims of Pulso de Peso to the ground. Every body falls in its own way, with an animation made in Blender
 * (assets/arcane_grimoires/weight): it gives in, holds the weight for as long as it lasts and gets up. Afterwards the
 * victim stays hunched while the extra weight lasts.
 */
public final class WeightPose {
    static final String FOLDER = "weight";
    /** The frame of every clip where the first blow bends the body without bringing it down. */
    private static final float HUNCH = 4, HUNCHED = .34F;

    /** Where in a clip someone is. */
    interface Moment {
        float frame(BlenderClip clip);
        /** From 0 to 1, how flat a body without a clip is. */
        float press();
    }

    /** Still under the weight, or getting up since some ticks ago. */
    record Beat(boolean rising, float age) implements Moment {
        @Override public float press() { return ease(rising ? 1 - age / 16 : age / 6); }
        @Override public float frame(BlenderClip clip) {
            int hold = clip.mark("aguanta"), rise = clip.mark("se levanta");
            return rising ? Math.min(rise + age, clip.mark("fin")) : age < hold ? age : hold + (age - hold) % (rise - hold);
        }
    }

    /** @param before the pose that was cut short, and how much of it is left in `rest`
     *  @param grip how far the game's own animation has given way
     *  @param slump 0 to 1 while the victim is heavy
     *  @param folder where the clips of every body are */
    record Sag(Moment now, Moment before, float rest, float grip, float slump, boolean mirrored, String folder) {
        void sample(BlenderClip clip, BlenderClip.Track track, float[] into) {
            track.sample(now.frame(clip), into);
            if (rest > 0) {
                float old = before.frame(clip);
                BlenderClip.nearest(into, track.at(BlenderClip.RX, old), track.at(BlenderClip.RY, old), track.at(BlenderClip.RZ, old));
                for (int i = 0; i < BlenderClip.CHANNELS; i++) { into[i] = Mth.lerp(rest, into[i], track.at(i, old)); }
            }
        }
    }

    static final class Burden {
        double changed, seen;
        boolean crushed;
        private float slump, ahead, grip;
        private Beat now = new Beat(false, 0), before = now;
    }

    /** How a body takes part. @param exact the clip was made with this very model
     *  @param size legs of this body compared to those of the clip. Without a clip the body is pressed flat. */
    record Fit(BlenderClip clip, boolean exact, float size) {}

    private record Saved(ModelPart part, float[] pose, float knee) {}

    /** Everyone who has been drawn with extra weight. */
    static final Map<Entity, Burden> BURDENS = new WeakHashMap<>();
    private static final List<Saved> SAVED = new ArrayList<>();
    private static final List<Skeleton> POSED = new ArrayList<>();
    private static final float[] TARGET = new float[BlenderClip.CHANNELS], HUNCHES = new float[BlenderClip.CHANNELS];
    /** The victim that is being drawn right now. */
    private static Sag current;
    private static Fit body;
    private static EntityModel<?> model;

    private WeightPose() {}

    /** Whether the server is holding this entity on its knees. */
    public static boolean crushed(LivingEntity entity) { return entity != null && Weight.load(entity) == Weight.Load.CRUSHED; }

    /** How far the eyes of a crushed player come down, in blocks. */
    public static float eyeDrop(Entity viewer, float partial) {
        float sunk = Math.max(ImbueView.sunk(viewer, partial), CollapseView.sunk(viewer, partial));
        if (sunk > 0) { return Math.min(sunk, viewer.getEyeHeight() - .35F); }
        var sag = viewer instanceof LivingEntity living ? sample(living, partial) : null;
        var clip = sag == null || !sag.folder.equals(FOLDER) || !upright(viewer) ? null : BlenderClip.of(FOLDER, "player");
        var head = clip == null ? null : clip.part("head");
        if (head == null) { return 0; }
        sag.sample(clip, head, TARGET);
        float low = Mth.lerp(sag.slump * HUNCHED, 0, head.at(BlenderClip.Y, HUNCH) - head.at(BlenderClip.Y, 0));
        float drop = Mth.lerp(sag.grip, low, TARGET[BlenderClip.Y] - head.at(BlenderClip.Y, 0)) / 16 * viewer.getBbHeight() / 1.8F;
        return Math.min(drop, viewer.getEyeHeight() - .35F);
    }

    /** From 0, when it moves on its own, to 1 while the weight holds it. */
    public static float grip(LivingEntity entity, float partial) {
        var sag = sample(entity, partial);
        return sag == null ? 0 : sag.grip;
    }

    /** The ground that Inversión de Gravedad throws around bends a body in the same way. */
    private static Weight.Load load(LivingEntity entity) {
        var load = Weight.load(entity);
        var strain = RiseView.strain(entity);
        return strain.compareTo(load) > 0 ? strain : load;
    }

    static Sag sample(LivingEntity entity, float partial) {
        var held = CollapseView.sag(entity, partial);
        if (held != null) { return held; }
        var fall = PlungeView.sag(entity, partial);
        if (fall != null) { return fall; }
        var daze = ImbueView.sag(entity, partial);
        if (daze != null) { return daze; }
        var load = load(entity);
        var burden = BURDENS.get(entity);
        // An entity's own clock stops with it, so Cronostasis also freezes the trembling.
        double now = entity.tickCount + partial;
        boolean crushed = load == Weight.Load.CRUSHED;
        if (burden == null || burden.changed > now + 2) {
            if (load == Weight.Load.NONE) { return null; }
            burden = new Burden();
            burden.seen = now;
            burden.changed = crushed ? now : now - 100;
            burden.now = new Beat(!crushed, 0);
            BURDENS.put(entity, burden);
            burden.crushed = crushed;
        }
        // Nobody falls exactly like the one beside.
        float pace = 1 + .09F * Mth.sin(entity.getId() * 2.4F);
        if (crushed != burden.crushed) {
            boolean low = burden.now.rising && burden.now.age < 9;
            burden.before = burden.now;
            burden.crushed = crushed;
            burden.changed = now;
            burden.ahead = crushed && low ? 24 : 0;         // down again without standing up first
        }
        float age = (float) Math.max(0, now - burden.changed);
        burden.now = new Beat(!crushed, age * pace + burden.ahead);
        float rest = burden.before == burden.now || burden.grip <= 0 ? 0 : 1 - ease(age / 4);
        float step = (float) Mth.clamp(now - burden.seen, 0, 8);
        burden.seen = now;
        burden.slump = Mth.clamp(burden.slump + (load == Weight.Load.NONE ? -step : step) / 10, 0, 1);
        // A blow makes the legs swing wildly, so the first ticks take them over quickly.
        burden.grip = crushed ? Math.min(1, burden.grip + step / 2) : Math.min(burden.grip, ease((23 - burden.now.age) / 7));
        if (load == Weight.Load.NONE && burden.grip <= 0 && burden.slump <= 0) {
            BURDENS.remove(entity);
            return null;
        }
        float life = Mth.clamp(1 - entity.deathTime / 8F, 0, 1);
        return new Sag(burden.now, burden.before, rest, burden.grip * life, burden.slump * life, (entity.getId() & 1) == 0, FOLDER);
    }

    static float ease(float t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    private static boolean upright(Entity entity) {
        return !(entity instanceof ArmorStand) && !entity.isSpectator() && !entity.hasPose(Pose.SLEEPING) && !entity.isPassenger()
                && !entity.isVisuallySwimming() && !(entity instanceof LivingEntity living && (living.isFallFlying() || living.isAutoSpinAttack()));
    }

    /** Poses a model that has just been animated. */
    public static void apply(LivingEntity entity, EntityModel<?> posed, PoseStack stack, float partial) {
        var sag = sample(entity, partial);
        if (sag == null) { return; }
        var skeleton = Skeleton.of(posed);
        if (entity.isPassenger()) {
            // Riders have no ground to kneel on, they only bow.
            var head = skeleton == null ? null : skeleton.find("head");
            if (head != null) {
                save(head);
                head.xRot += .4F * Math.max(sag.grip, sag.slump * .5F);
            }
            return;
        }
        if (!upright(entity)) { return; }
        var fit = skeleton == null ? null : fit(skeleton, sag.folder);
        if (fit == null || fit.clip == null) {
            // Bodies that no clip knows are pressed flat against the ground.
            float press = .3F * sag.grip * sag.now.press() + sag.slump * .05F;
            stack.translate(0, 1.501F, 0);
            stack.scale(1 + press * .45F, 1 - press, 1 + press * .45F);
            stack.translate(0, -1.501F, 0);
            return;
        }
        current = sag;
        body = fit;
        model = posed;
        pose(skeleton, fit);
    }

    /** Wool, saddles and other layers are models of their own that move again before they are drawn. */
    public static void dress(Skeleton skeleton) {
        if (current == null || skeleton == null || POSED.contains(skeleton) || skeleton.origin.getLayer().endsWith("_armor")) { return; }
        var fit = fit(skeleton, current.folder);
        if (fit.clip == body.clip) { pose(skeleton, fit); } else { POSED.add(skeleton); }
    }

    private static Fit fit(Skeleton skeleton, String folder) {
        var known = skeleton.fits.get(folder);
        if (known == null) { skeleton.fits.put(folder, known = measure(skeleton, folder)); }
        return known;
    }

    private static Fit measure(Skeleton skeleton, String folder) {
        var id = skeleton.origin.getModel();
        var name = BlenderClip.shared(folder, id.getPath());
        var clip = name == null || !id.getNamespace().equals("minecraft") ? null : BlenderClip.of(folder, name);
        if (clip != null) {
            boolean exact = BlenderClip.of(folder, id.getPath()) == clip || skeleton.parts.entrySet().stream().allMatch(entry -> {
                var track = clip.part(entry.getKey());
                var rest = entry.getValue().getInitialPose();
                return track == null || Math.abs(track.at(BlenderClip.Y, 0) - rest.y) + Math.abs(track.at(BlenderClip.Z, 0) - rest.z) < .1;
            });
            return new Fit(clip, exact, 1);
        }
        // Creatures of other mods with a known body.
        var parts = skeleton.parts;
        if (parts.containsKey("head") && parts.containsKey("body") && parts.containsKey("right_leg") && parts.containsKey("right_arm")) {
            return fit(folder, "zombie", parts.get("right_leg"), "right_leg");
        }
        if (parts.containsKey("head") && parts.containsKey("body") && parts.containsKey("right_hind_leg") && parts.containsKey("left_front_leg")
                && !parts.containsKey("right_middle_hind_leg")) {
            return fit(folder, "cow", parts.get("right_hind_leg"), "right_hind_leg");
        }
        return new Fit(null, false, 1);
    }

    private static Fit fit(String folder, String name, ModelPart leg, String path) {
        var clip = BlenderClip.of(folder, name);
        float mine = 24 - leg.getInitialPose().y, length = clip == null ? 0 : 24 - clip.part(path).at(BlenderClip.Y, 0);
        return new Fit(mine < 1 ? null : clip, false, clip == null ? 1 : mine / length);
    }

    private static void pose(Skeleton skeleton, Fit fit) {
        POSED.add(skeleton);
        var clip = fit.clip;
        boolean mirrored = current.mirrored && clip.symmetric();
        float hunch = current.slump * HUNCHED, grip = current.grip;
        for (var entry : skeleton.parts.entrySet()) {
            var part = entry.getValue();
            var name = entry.getKey().replace("_baby_leg", "_leg");         // foals have a second set of legs
            var track = clip.part(mirrored ? BlenderClip.opposite(name) : name);
            if (track == null) { continue; }
            save(part);
            float growth = headGrowth(entry.getKey());
            track.sample(HUNCH, HUNCHES);
            blend(part, track, HUNCHES, fit, hunch, mirrored, growth);
            current.sample(clip, track, TARGET);
            blend(part, track, TARGET, fit, grip, mirrored, growth);
        }
    }

    private static void blend(ModelPart part, BlenderClip.Track track, float[] to, Fit fit, float amount, boolean mirrored, float growth) {
        if (amount <= 0) { return; }
        int side = mirrored ? -1 : 1;
        var rest = part.getInitialPose();
        float x = to[BlenderClip.X] * side, y = to[BlenderClip.Y], z = to[BlenderClip.Z];
        if (!fit.exact || growth != 1) {
            // Only the way it moves, from where this body has the part.
            float size = fit.size * growth;
            x = rest.x + (x - track.at(BlenderClip.X, 0) * side) * size;
            y = rest.y + (y - track.at(BlenderClip.Y, 0)) * size;
            z = rest.z + (z - track.at(BlenderClip.Z, 0)) * size;
        }
        part.x = Mth.lerp(amount, part.x, x);
        part.y = Mth.lerp(amount, part.y, y);
        part.z = Mth.lerp(amount, part.z, z);
        if (amount < 1) { BlenderClip.nearest(to, part.xRot, part.yRot * side, part.zRot * side); }
        part.xRot = Mth.lerp(amount, part.xRot, to[BlenderClip.RX]);
        part.yRot = Mth.lerp(amount, part.yRot, to[BlenderClip.RY] * side);
        part.zRot = Mth.lerp(amount, part.zRot, to[BlenderClip.RZ] * side);
        part.xScale = Mth.lerp(amount, part.xScale, to[BlenderClip.SX]);
        part.yScale = Mth.lerp(amount, part.yScale, to[BlenderClip.SY]);
        part.zScale = Mth.lerp(amount, part.zScale, to[BlenderClip.SZ]);
        if (track.knee() > 0) {
            var limb = BentLimb.of(part);
            limb.arcane$bend(Mth.lerp(amount, limb.arcane$angle(), to[BlenderClip.BEND]), track.knee() * fit.size);
        }
    }

    /** The big heads of young animals are drawn in another scale than their bodies. */
    private static float headGrowth(String part) {
        if (!model.young || !(model instanceof AgeableListModel<?>) || !(model instanceof BabyProportions baby)) { return 1; }
        if (!part.startsWith("head") && !part.equals("hat") && !part.equals("beak") && !part.equals("red_thing") && !part.equals("ear")) { return 1; }
        return (baby.arcane$scaleHead() ? baby.arcane$babyHeadScale() / 1.5F : 1) / baby.arcane$babyBodyScale();
    }

    /** Moves what is fixed to a part of the body without being one: capes, or the mushrooms of a mooshroom. */
    public static void carry(PoseStack stack, String name) {
        var skeleton = current == null ? null : Skeleton.of(model);
        var part = skeleton == null ? null : skeleton.find(name);
        if (part == null) { return; }
        for (var saved : SAVED) {
            if (saved.part != part) { continue; }
            var now = new PoseStack();
            part.translateAndRotate(now);
            var before = saved.pose;
            var old = new Matrix4f().translation(before[0] / 16, before[1] / 16, before[2] / 16).rotateZYX(before[5], before[4], before[3]);
            stack.mulPose(now.last().pose().mul(old.invert()));
            return;
        }
    }

    /** What a hand holds follows the bent elbow. */
    public static void grasp(PoseStack stack, EntityModel<?> holder, HumanoidArm side) {
        var skeleton = Skeleton.of(holder);
        var arm = skeleton == null ? null : skeleton.find(side == HumanoidArm.RIGHT ? "right_arm" : "left_arm");
        if (arm != null) { BentLimb.of(arm).arcane$fold(stack); }
    }

    public static void restore() {
        // Backwards, in case a part was touched twice.
        for (int i = SAVED.size() - 1; i >= 0; i--) {
            var saved = SAVED.get(i);
            var part = saved.part;
            var pose = saved.pose;
            part.setPos(pose[0], pose[1], pose[2]);
            part.setRotation(pose[3], pose[4], pose[5]);
            part.xScale = pose[6];
            part.yScale = pose[7];
            part.zScale = pose[8];
            BentLimb.of(part).arcane$bend(pose[9], saved.knee);
        }
        SAVED.clear();
        POSED.clear();
        current = null;
        body = null;
        model = null;
    }

    private static void save(ModelPart part) {
        var limb = BentLimb.of(part);
        SAVED.add(new Saved(part, new float[]{part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.xScale, part.yScale, part.zScale,
                limb.arcane$angle()}, limb.arcane$knee()));
    }
}
