package com.arcanegrimoires.client.vfx;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;

import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * The parts of a baked model by name, "body/tail" for a tail that hangs from the body. Vanilla models only keep the
 * parts they move themselves, so every part remembers the skeleton it was baked with (see EntityModelSetMixin).
 */
public final class Skeleton {
    private static final Map<EntityModel<?>, Optional<Skeleton>> KNOWN = new WeakHashMap<>();
    public final ModelLayerLocation origin;
    public final Map<String, ModelPart> parts = new LinkedHashMap<>();
    /** What {@link WeightPose} found out about this body, for each folder of animations. */
    final Map<String, WeightPose.Fit> fits = new HashMap<>();

    private Skeleton(ModelLayerLocation origin) { this.origin = origin; }

    /** The first part with this name, wherever it hangs from. */
    public ModelPart find(String name) {
        for (var entry : parts.entrySet()) {
            var path = entry.getKey();
            if (path.endsWith(name) && (path.length() == name.length() || path.charAt(path.length() - name.length() - 1) == '/')) { return entry.getValue(); }
        }
        return null;
    }

    public static void grow(ModelLayerLocation origin, ModelPart root) {
        var skeleton = new Skeleton(origin);
        skeleton.add("", root);
    }

    private void add(String path, ModelPart part) {
        var limb = BentLimb.of(part);
        limb.arcane$skeleton(this);
        if (!path.isEmpty()) { parts.put(path, part); }
        limb.arcane$children().forEach((name, child) -> add(path.isEmpty() ? name : path + "/" + name, child));
    }

    /** @return null for models that were not baked by the game, such as those of other animation libraries */
    public static Skeleton of(EntityModel<?> model) {
        return KNOWN.computeIfAbsent(model, Skeleton::search).orElse(null);
    }

    private static Optional<Skeleton> search(EntityModel<?> model) {
        for (Class<?> type = model.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType() != ModelPart.class && field.getType() != ModelPart[].class) { continue; }
                try {
                    field.setAccessible(true);
                    var value = field.get(model);
                    var part = value instanceof ModelPart[] several ? several.length == 0 ? null : several[0] : (ModelPart) value;
                    var skeleton = part == null ? null : BentLimb.of(part).arcane$skeleton();
                    if (skeleton != null) { return Optional.of(skeleton); }
                } catch (ReflectiveOperationException | RuntimeException locked) { /* the next field may be open */ }
            }
        }
        return Optional.empty();
    }
}
