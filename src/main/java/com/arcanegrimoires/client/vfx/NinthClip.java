package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.secret.Secret;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The skeleton of a ninth technique, animated in Blender (see blender/novena.py): where each bone is on every tick. In
 * blocks, with x to the right of the technique, y ahead and z up. A bone moves with its parent and grows with it.
 */
public final class NinthClip {
    private static final Map<Secret, Optional<NinthClip>> LOADED = new HashMap<>();
    /** Place, turn (w first, as Blender writes it) and size. */
    private static final int PLACE = 0, TURN = 3, SIZE = 7, CHANNELS = 10;

    private final int ticks;
    private final Map<String, Integer> marks = new HashMap<>(), names = new HashMap<>();
    private final int[] parents;
    /** By bone and then by tick, or only one when it never moves. */
    private final float[][][] rows;

    public NinthClip(JsonObject json) {
        ticks = json.get("ticks").getAsInt();
        json.getAsJsonObject("marks").asMap().forEach((name, tick) -> marks.put(name, tick.getAsInt()));
        var bones = json.getAsJsonObject("bones");
        parents = new int[bones.size()];
        rows = new float[bones.size()][][];
        int i = 0;
        for (var entry : bones.entrySet()) {
            var bone = entry.getValue().getAsJsonObject();
            // Whoever reads a bone has already read its parent: they are written in that order.
            parents[i] = bone.has("parent") ? names.get(bone.get("parent").getAsString()) : -1;
            names.put(entry.getKey(), i);
            float[][] place = track(bone.get("p"), 0, 0, 0), turn = track(bone.get("q"), 1, 0, 0, 0), size = track(bone.get("s"), 1, 1, 1);
            rows[i] = new float[Math.max(place.length, Math.max(turn.length, size.length))][CHANNELS];
            for (int tick = 0; tick < rows[i].length; tick++) {
                System.arraycopy(place[Math.min(tick, place.length - 1)], 0, rows[i][tick], PLACE, 3);
                System.arraycopy(turn[Math.min(tick, turn.length - 1)], 0, rows[i][tick], TURN, 4);
                System.arraycopy(size[Math.min(tick, size.length - 1)], 0, rows[i][tick], SIZE, 3);
            }
            i++;
        }
    }

    /** What it is worth all the time, or [tick, values...] with straight lines in between. */
    private float[][] track(JsonElement json, float... still) {
        if (json == null) { return new float[][]{still}; }
        JsonArray keys = json.getAsJsonArray();
        if (!keys.get(0).isJsonArray()) { return new float[][]{values(keys, 0)}; }
        var out = new float[ticks + 1][];
        for (int i = 0; i + 1 < keys.size(); i++) {
            JsonArray a = keys.get(i).getAsJsonArray(), b = keys.get(i + 1).getAsJsonArray();
            int from = a.get(0).getAsInt(), to = b.get(0).getAsInt();
            float[] start = values(a, 1), end = values(b, 1);
            for (int tick = from; tick <= to; tick++) { out[tick] = mix(start, end, (tick - from) / (float) (to - from)); }
        }
        return out;
    }

    private static float[] values(JsonArray json, int skip) {
        var out = new float[json.size() - skip];
        for (int i = 0; i < out.length; i++) { out[i] = json.get(i + skip).getAsFloat(); }
        return out;
    }

    private static float[] mix(float[] a, float[] b, float t) {
        var out = new float[a.length];
        for (int i = 0; i < out.length; i++) { out[i] = Mth.lerp(t, a[i], b[i]); }
        return out;
    }

    public int ticks() { return ticks; }
    public Integer mark(String name) { return marks.get(name); }
    public boolean has(String bone) { return names.containsKey(bone); }

    /** @return null when it is not there, for instance because a resource pack broke it */
    static NinthClip of(Secret secret) {
        return LOADED.computeIfAbsent(secret, key -> BlenderClip.read("ninth/" + key.book).map(NinthClip::new)).orElse(null);
    }

    static void forget() { LOADED.clear(); }

    /** One bone in the world, with its own axes. Blender's numbers can also be read as they are: see {@link #place} and {@link #angle}. */
    record Bone(Vec3 origin, Vec3 x, Vec3 y, Vec3 z, Vec3 size, Vec3 place, double angle) {
        Vec3 at(double a, double b, double c) { return origin.add(x.scale(a * size.x)).add(y.scale(b * size.y)).add(z.scale(c * size.z)); }
    }

    /** The whole skeleton at one moment. */
    final class Stand {
        private final float[][] now = new float[parents.length][];
        private final Vector3f[] places = new Vector3f[parents.length], sizes = new Vector3f[parents.length];
        private final Quaternionf[] turns = new Quaternionf[parents.length];

        private Stand(float age) {
            for (int i = 0; i < parents.length; i++) {
                var mine = rows[i];
                float frame = Mth.clamp(age, 0, mine.length - 1);
                int tick = Math.min((int) frame, Math.max(0, mine.length - 2));
                float[] row = now[i] = mine.length == 1 ? mine[0] : mix(mine[tick], mine[tick + 1], frame - tick);
                places[i] = new Vector3f(row[PLACE], row[PLACE + 1], row[PLACE + 2]);
                turns[i] = new Quaternionf(row[TURN + 1], row[TURN + 2], row[TURN + 3], row[TURN]).normalize();
                sizes[i] = new Vector3f(row[SIZE], row[SIZE + 1], row[SIZE + 2]);
                int above = parents[i];
                if (above < 0) { continue; }
                turns[above].transform(places[i].mul(sizes[above])).add(places[above]);
                turns[i].premul(turns[above]);
                sizes[i].mul(sizes[above]);
            }
        }

        /** @param origin and the three axes: where the technique is in the world */
        Bone bone(String name, Vec3 origin, Vec3 right, Vec3 ahead, Vec3 up) {
            int i = names.get(name);
            java.util.function.Function<Vector3f, Vec3> out = v -> right.scale(v.x).add(ahead.scale(v.y)).add(up.scale(v.z));
            float[] row = now[i];
            return new Bone(origin.add(out.apply(places[i])), out.apply(turns[i].transform(new Vector3f(1, 0, 0))), out.apply(turns[i].transform(new Vector3f(0, 1, 0))),
                    out.apply(turns[i].transform(new Vector3f(0, 0, 1))), new Vec3(sizes[i]), new Vec3(row[PLACE], row[PLACE + 1], row[PLACE + 2]), 2 * Math.atan2(row[TURN + 3], row[TURN]));
        }
    }

    Stand at(double age) { return new Stand((float) age); }
}
