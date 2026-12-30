package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.MushroomCowMushroomLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.lang.ref.WeakReference;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Makes the victims of Sobrecarga Neural convulse and those of Prisión de Burbuja drown, each with the clip that suits how
 * its body is built. It works on any vanilla-style model, also those of other mods, and on the GeckoLib creatures of this one.
 */
public final class ShockPose {
    /** From this health on nobody falls: the discharge only makes them stagger. */
    private static final float STRONG = 100;
    static final String SHOCK = "shock", DROWN = "drown";
    private static final Pattern HEAD = Pattern.compile("(center_|main_|real_)?head[23]?|cabeza");

    private record Label(String name, WeakReference<ModelPart> parent) {}

    private record Saved(ModelPart part, PartPose pose) {}

    private record Beat(String folder, float time, boolean mirrored, float weight) {
        ShockClip clip(ShockBody body) { return ShockClip.of(folder, body.build.clip); }
    }

    private record Joint(ModelPart part, String name, int parent) implements ShockBody.Joint {
        @Override public float side() { return part.getInitialPose().x; }

        @Override public void read(Quaternionf current, Quaternionf rest, Vector3f position) {
            var initial = part.getInitialPose();
            current.rotationZYX(part.zRot, part.yRot, part.xRot);
            rest.rotationZYX(initial.zRot, initial.yRot, initial.xRot);
            position.set(part.x, part.y, part.z);
        }

        @Override public void write(Quaternionf turn, Vector3f position) {
            turn.getEulerAnglesZYX(EULER);
            part.setPos(position.x, position.y, position.z);
            part.setRotation(EULER.x, EULER.y, EULER.z);
        }
    }

    /** GeckoLib measures up from the feet, and its x goes the other way: half a turn around z from a vanilla model. */
    private record GeoJoint(GeoBone bone, String name, int parent) implements ShockBody.Joint {
        @Override public float side() { return -bone.getPivotX(); }

        @Override public void read(Quaternionf current, Quaternionf rest, Vector3f position) {
            var initial = bone.getInitialSnapshot();
            flip(current.rotationZYX(bone.getRotZ(), bone.getRotY(), bone.getRotX()));
            flip(rest.rotationZYX(initial.getRotZ(), initial.getRotY(), initial.getRotX()));
            var up = bone.getParent();
            position.set(bone.getPosX() - bone.getPivotX() + (up == null ? 0 : up.getPivotX()),
                    (up == null ? 24 : up.getPivotY()) - bone.getPivotY() - bone.getPosY(),
                    bone.getPosZ() + bone.getPivotZ() - (up == null ? 0 : up.getPivotZ()));
        }

        @Override public void write(Quaternionf turn, Vector3f position) {
            flip(turn).getEulerAnglesZYX(EULER);
            var up = bone.getParent();
            bone.updateRotation(EULER.x, EULER.y, EULER.z);
            bone.updatePosition(position.x + bone.getPivotX() - (up == null ? 0 : up.getPivotX()),
                    (up == null ? 24 : up.getPivotY()) - bone.getPivotY() - position.y,
                    position.z - bone.getPivotZ() + (up == null ? 0 : up.getPivotZ()));
        }

        private static Quaternionf flip(Quaternionf turn) { return turn.set(-turn.x, -turn.y, turn.z, turn.w); }
    }

    private record Bent(GeoBone bone, float rx, float ry, float rz, float x, float y, float z) {
        void restore() {
            bone.updateRotation(rx, ry, rz);
            bone.updatePosition(x, y, z);
            bone.resetStateChanges();
        }
    }

    /** What the game calls every part, since models themselves do not know. */
    private static final Map<ModelPart, Label> LABELS = new WeakHashMap<>();
    private static final Map<EntityModel<?>, List<Joint>> PARTS = new WeakHashMap<>();
    private static final Map<EntityModel<?>, ShockBody> BODIES = new WeakHashMap<>();
    private static final Map<GeoBone, ShockBody> GEO_BODIES = new WeakHashMap<>();
    private static final Map<GeoModel<?>, List<Bent>> BENT = new WeakHashMap<>();
    private static final List<Saved> SAVED = new ArrayList<>();
    private static final Vector3f EULER = new Vector3f(), MOVE = new Vector3f(), SCALE = new Vector3f();
    private static final Quaternionf TURN = new Quaternionf();
    /** The model of the victim that is being drawn right now. */
    private static EntityModel<?> drawing;
    private static Beat beat;

    private ShockPose() {}

    /** Called with every model that the game bakes. */
    public static void label(ModelPart root) {
        for (var child : BentLimb.of(root).arcane$children().entrySet()) {
            LABELS.put(child.getValue(), new Label(child.getKey(), new WeakReference<>(root)));
            label(child.getValue());
        }
    }

    private static Beat beat(LivingEntity entity, float partial) {
        float age = CrimsonScene.convulsion(entity.getId(), partial);
        int ticks = CrimsonScene.convulsionTicks(entity.getId());
        boolean shocked = age >= 0 && age < ticks;
        if (!shocked && !ArcaneScene.drowning(entity) || entity.isDeadOrDying()) { return null; }
        // Whoever is crushed by Gravedad Soberana cannot even convulse: two poses at once would not come undone in order.
        if (WeightPose.sample(entity, partial) != null) { return null; }
        boolean mirrored = (entity.getId() & 1) == 1;
        if (!shocked) { return new Beat(DROWN, ArcaneScene.drowned(entity, partial), mirrored, ArcaneScene.drowns(entity, partial)); }
        // The last blow arrives to everyone at once, but until then nobody trembles exactly like the one beside.
        float drift = age < 40 ? 2.4F * Mth.sin(entity.getId() * 2.4F) * Mth.sin(age / 40 * Mth.PI) : 0;
        return new Beat(SHOCK, age + drift, mirrored, smooth(age / 2) * smooth((ticks - age) / 8));
    }

    static float smooth(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float force(LivingEntity entity, ShockBody body) {
        return entity.getMaxHealth() < STRONG || body.build.upright() ? 1 : .5F;
    }

    // ---------------------------------------------------------------- vanilla models

    /** After the game has posed the model. */
    public static void apply(LivingEntity entity, EntityModel<?> model, PoseStack stack, float partial) {
        beat = beat(entity, partial);
        if (beat == null) { return; }
        var parts = PARTS.computeIfAbsent(model, ShockPose::joints);
        var body = BODIES.computeIfAbsent(model, ignored -> new ShockBody(parts, entity.getMaxHealth() >= STRONG, model instanceof CreeperModel));
        var clip = beat.clip(body);
        float force = force(entity, body);
        boolean held = entity.isPassenger() || entity.hasPose(Pose.SLEEPING) || entity instanceof TamableAnimal pet && pet.isInSittingPose();
        drawing = model;
        if (held) { return; }
        for (var part : parts) { SAVED.add(new Saved(part.part, part.part.storePose())); }
        // Some bodies already reach below their feet, or fly.
        float floor = Math.max(ShockFloor.VANILLA, lowest(model, parts, new PoseStack()));
        body.pose(clip, beat.time, beat.mirrored, beat.weight, force, null, null);
        clip.move(beat.time, beat.mirrored, MOVE).mul(beat.weight * force * body.size() * (entity.isBaby() ? .5F : 1) / 16);
        clip.turn(beat.time, beat.mirrored, TURN);
        clip.scale(beat.time, SCALE);
        float grow = beat.weight * force;
        var tried = new PoseStack();
        move(tried, clip.pivot() / 16, grow);
        MOVE.y -= Math.max(0, lowest(model, parts, tried) - floor);
        move(stack, clip.pivot() / 16, grow);
        if (beat.folder.equals(DROWN)) {
            var pose = new PoseStack();
            pose.mulPose(stack.last().pose());
            ArcaneScene.victimBody(entity, partial, true, each -> corners(model, parts, pose, each));
            if (body.build == ShockBody.Build.BLOB) { whole(entity, each -> corners(model, parts, pose, each)); }
            else { tell(entity, parts, stack, partial); }
        }
    }

    /** Where the head of whoever drowns has ended up: the water has to close around it. */
    private static void tell(LivingEntity entity, List<Joint> parts, PoseStack stack, float partial) {
        if (entity.isBaby()) { return; }
        int head = -1;
        float bulk = 0;
        for (int i = 0; i < parts.size(); i++) {
            float size = HEAD.matcher(parts.get(i).name).matches() ? ShockFloor.bulk(parts.get(i).part) : 0;
            if (size > bulk) {
                head = i;
                bulk = size;
            }
        }
        if (head < 0) {
            faceless(entity, partial);
            return;
        }
        var pose = new PoseStack();
        pose.mulPose(stack.last().pose());
        var chain = new ArrayList<ModelPart>();
        for (int i = head; i >= 0; i = parts.get(i).parent) { chain.addFirst(parts.get(i).part); }
        for (var part : chain) { part.translateAndRotate(pose); }
        var box = ShockFloor.box(parts.get(head).part, pose);
        ArcaneScene.victimHead(entity, box[0], box[1].distance(box[0]), true);
    }

    /** Slimes and the like are only a head: all of it goes under. */
    private static void whole(LivingEntity entity, Consumer<Consumer<Vector3f>> body) {
        var low = new Vector3f(Float.POSITIVE_INFINITY);
        var high = new Vector3f(Float.NEGATIVE_INFINITY);
        body.accept(corner -> {
            low.min(corner);
            high.max(corner);
        });
        ArcaneScene.victimHead(entity, low.add(high, new Vector3f()).mul(.5F), high.distance(low) * .5F, true);
    }

    /** Nobody has said which part of this one is the head. */
    private static void faceless(LivingEntity entity, float partial) {
        var middle = entity.getPosition(partial).add(0, entity.getBbHeight() / 2, 0);
        ArcaneScene.victimHead(entity, middle.toVector3f(), Math.max(entity.getBbWidth(), entity.getBbHeight()) * .66F, false);
    }

    private static void move(PoseStack stack, float height, float grow) {
        stack.translate(MOVE.x, MOVE.y + height, MOVE.z);
        stack.mulPose(new Quaternionf().slerp(TURN, grow));
        stack.scale(Mth.lerp(grow, 1, SCALE.x), Mth.lerp(grow, 1, SCALE.y), Mth.lerp(grow, 1, SCALE.z));
        stack.translate(0, -height, 0);
    }

    private static float lowest(EntityModel<?> model, List<Joint> parts, PoseStack stack) {
        float[] low = {Float.NEGATIVE_INFINITY};
        corners(model, parts, stack, corner -> low[0] = Math.max(low[0], corner.y));
        return low[0];
    }

    private static void corners(EntityModel<?> model, List<Joint> parts, PoseStack stack, Consumer<Vector3f> each) {
        if (model.young && model instanceof AgeableListModel<?>) {
            // The game draws these at half their size, except for the head.
            stack.scale(.5F, .5F, .5F);
            stack.translate(0, ShockFloor.VANILLA, 0);
        }
        for (var part : parts) { if (part.parent < 0) { ShockFloor.corners(part.part, stack, each); } }
    }

    /** Wool, clothes and other copies of the body, which the game has posed again on their own. */
    public static void follow(EntityModel<?> model) {
        if (drawing == null || model == drawing) { return; }
        var parts = PARTS.computeIfAbsent(model, ShockPose::joints);
        for (var part : parts) {
            for (var own : PARTS.get(drawing)) {
                if (own.name.equals(part.name)) {
                    SAVED.add(new Saved(part.part, part.part.storePose()));
                    part.part.loadPose(own.part.storePose());
                    break;
                }
            }
        }
    }

    /** Whatever is drawn beside the trunk instead of hanging from one of its parts. */
    public static void carry(RenderLayer<?, ?> layer, LivingEntity entity, PoseStack stack) {
        if (drawing == null || beat == null || !(layer instanceof CapeLayer || layer instanceof ElytraLayer || layer instanceof MushroomCowMushroomLayer
                || layer instanceof CrossedArmsItemLayer)) { return; }
        var body = BODIES.get(drawing);
        if (body == null || SAVED.isEmpty()) { return; }
        var centre = body.trunk(beat.clip(body), beat.time, beat.mirrored, force(entity, body), TURN);
        stack.translate(centre.x / 16, centre.y / 16, centre.z / 16);
        stack.mulPose(new Quaternionf().slerp(TURN, beat.weight));
        stack.translate(-centre.x / 16, -centre.y / 16, -centre.z / 16);
    }

    /** Models are shared by every mob of the same kind, and not all of their parts are set again for the next one. */
    public static void restore() {
        drawing = null;
        for (int i = SAVED.size() - 1; i >= 0; i--) { SAVED.get(i).part.loadPose(SAVED.get(i).pose); }
        SAVED.clear();
    }

    private static List<Joint> joints(EntityModel<?> model) {
        Set<ModelPart> roots = new LinkedHashSet<>();
        for (Class<?> type = model.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || !field.getType().equals(ModelPart.class) && !field.getType().equals(ModelPart[].class)) { continue; }
                try {
                    field.setAccessible(true);
                    var value = field.get(model);
                    if (value instanceof ModelPart part) { roots.add(root(part)); }
                    if (value instanceof ModelPart[] several) { for (var part : several) { if (part != null) { roots.add(root(part)); } } }
                } catch (ReflectiveOperationException | RuntimeException closed) {
                    continue;
                }
            }
        }
        var joints = new ArrayList<Joint>();
        for (var root : roots.stream().sorted(Comparator.comparing(part -> LABELS.containsKey(part) ? LABELS.get(part).name : "")).toList()) {
            // Models that only keep the parts below the root let the root itself be forgotten.
            var label = LABELS.get(root);
            if (label != null) { joints.add(new Joint(root, label.name, -1)); }
            collect(root, label == null ? -1 : joints.size() - 1, joints);
        }
        return joints;
    }

    private static ModelPart root(ModelPart part) {
        for (var label = LABELS.get(part); label != null && label.parent.get() != null; label = LABELS.get(part)) { part = label.parent.get(); }
        return part;
    }

    private static void collect(ModelPart part, int parent, List<Joint> into) {
        BentLimb.of(part).arcane$children().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(child -> {
            into.add(new Joint(child.getValue(), child.getKey(), parent));
            collect(child.getValue(), into.size() - 1, into);
        });
    }

    // ---------------------------------------------------------------- GeckoLib models

    /** Before GeckoLib poses the bones: whatever they were given for the last creature must not reach the next one. */
    public static void release(GeoModel<?> model) {
        var before = BENT.isEmpty() ? null : BENT.remove(model);
        if (before != null) { before.forEach(Bent::restore); }
    }

    /** After GeckoLib has posed them. */
    public static void apply(LivingEntity entity, GeoModel<?> model, float partial) {
        var now = beat(entity, partial);
        var bones = model.getAnimationProcessor().getRegisteredBones();
        if (now == null || bones.isEmpty()) { return; }
        var root = bones.iterator().next();
        while (root.getParent() != null) { root = root.getParent(); }
        var body = GEO_BODIES.computeIfAbsent(root, ignored -> new ShockBody(geoJoints(bones), entity.getMaxHealth() >= STRONG, false));
        var clip = now.clip(body);
        float force = force(entity, body);
        BENT.put(model, bones.stream().map(bone -> new Bent(bone, bone.getRotX(), bone.getRotY(), bone.getRotZ(), bone.getPosX(), bone.getPosY(), bone.getPosZ())).toList());
        var roots = roots(bones);
        float floor = Math.min(0, lowest(roots));
        clip.move(now.time, now.mirrored, MOVE).mul(force * body.size()).add(0, clip.pivot(), 0);
        body.pose(clip, now.time, now.mirrored, now.weight, force, clip.turn(now.time, now.mirrored, TURN), MOVE);
        float lift = Math.max(0, floor - lowest(roots)) * 16;
        for (var bone : roots) { bone.setPosY(bone.getPosY() + lift); }
        for (var bone : bones) { bone.resetStateChanges(); }
        if (now.folder.equals(DROWN)) {
            tell(entity, bones, partial);
            var feet = new PoseStack();
            feet.translate(entity.getX(), entity.getY(), entity.getZ());
            feet.scale(entity.getScale(), entity.getScale(), entity.getScale());
            ArcaneScene.victimBody(entity, 1, false, each -> { for (var bone : roots) { ShockFloor.corners(bone, feet, each); } });
        }
    }

    private static void tell(LivingEntity entity, Iterable<GeoBone> bones, float partial) {
        GeoBone head = null;
        int bulk = 0;
        for (var bone : bones) {
            if (HEAD.matcher(bone.getName().toLowerCase(java.util.Locale.ROOT)).matches() && bone.getCubes().size() > bulk) {
                head = bone;
                bulk = bone.getCubes().size();
            }
        }
        if (head == null) {
            faceless(entity, partial);
            return;
        }
        var box = ShockFloor.box(head);
        float yaw = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        var at = box[0].rotateY((180 - yaw) * Mth.DEG_TO_RAD, new Vector3f()).mul(entity.getScale()).add(entity.getPosition(partial).toVector3f());
        ArcaneScene.victimHead(entity, at, box[1].distance(box[0]) * entity.getScale(), false);
    }

    private static float lowest(Set<GeoBone> roots) {
        float low = Float.POSITIVE_INFINITY;
        for (var root : roots) { low = ShockFloor.lowest(root, new PoseStack(), low); }
        return low;
    }

    private static Set<GeoBone> roots(Iterable<GeoBone> bones) {
        var roots = new LinkedHashSet<GeoBone>();
        for (var bone : bones) {
            var root = bone;
            while (root.getParent() != null) { root = root.getParent(); }
            roots.add(root);
        }
        return roots;
    }

    private static List<GeoJoint> geoJoints(Iterable<GeoBone> bones) {
        var joints = new ArrayList<GeoJoint>();
        for (var root : roots(bones)) { collect(root, -1, joints); }
        return joints;
    }

    private static void collect(GeoBone bone, int parent, List<GeoJoint> into) {
        into.add(new GeoJoint(bone, bone.getName(), parent));
        int index = into.size() - 1;
        for (var child : bone.getChildBones()) { collect(child, index, into); }
    }
}
