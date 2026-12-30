package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * What a body does while something else is in charge of it, made in Blender with one sample per tick: the convulsions of
 * blender/shock.py or how someone drowns, from blender/drown.py. Turns are in the space of a vanilla model: pixels, with y
 * going down and the body facing -z.
 *
 * @param ticks how long it lasts
 * @param pivot height around which the whole body turns and stretches
 */
record ShockClip(int ticks, float pivot, float[][] turn, float[][] move, float[][] scale, Map<String, float[][]> bones) {
    private static final Map<String, ShockClip> LOADED = new HashMap<>();

    static ShockClip of(String folder, String name) { return LOADED.computeIfAbsent(folder + "/" + name, ShockClip::load); }

    private static ShockClip load(String name) {
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(ArcaneGrimoires.id(name + ".json"))) {
            return read(GsonHelper.parse(reader));
        } catch (IOException failure) {
            throw new IllegalStateException("Missing clip " + name, failure);
        }
    }

    static ShockClip read(JsonObject json) {
        var whole = json.getAsJsonObject("whole");
        var bones = new HashMap<String, float[][]>();
        for (var bone : json.getAsJsonObject("bones").entrySet()) { bones.put(bone.getKey(), track(bone.getValue().getAsJsonArray())); }
        return new ShockClip(json.get("ticks").getAsInt(), json.get("pivot").getAsFloat(), track(whole.getAsJsonArray("q")),
                track(whole.getAsJsonArray("p")), track(whole.getAsJsonArray("s")), Map.copyOf(bones));
    }

    private static float[][] track(JsonArray samples) {
        var track = new float[samples.size()][];
        for (int i = 0; i < track.length; i++) {
            var sample = samples.get(i).getAsJsonArray();
            track[i] = new float[sample.size()];
            for (int j = 0; j < track[i].length; j++) { track[i][j] = sample.get(j).getAsFloat(); }
        }
        return track;
    }

    /** How a bone is turned. The other side of the body does the same as in a mirror. */
    Quaternionf bone(String name, float time, boolean mirrored, Quaternionf into) {
        var track = bones.get(mirrored ? other(name) : name);
        return track == null ? into.identity() : turn(track, time, mirrored, into);
    }

    Quaternionf turn(float time, boolean mirrored, Quaternionf into) { return turn(turn, time, mirrored, into); }

    private static Quaternionf turn(float[][] track, float time, boolean mirrored, Quaternionf into) {
        int now = index(track, time);
        float[] a = track[now], b = track[Math.min(now + 1, track.length - 1)];
        float part = Mth.clamp(time - now, 0, 1), side = mirrored ? -1 : 1;
        // Neighbouring samples are close enough to go straight from one to the next.
        return into.set(Mth.lerp(part, a[0], b[0]), side * Mth.lerp(part, a[1], b[1]), side * Mth.lerp(part, a[2], b[2]),
                Mth.lerp(part, a[3], b[3])).normalize();
    }

    Vector3f move(float time, boolean mirrored, Vector3f into) {
        vector(move, time, into);
        return mirrored ? into.set(-into.x, into.y, into.z) : into;
    }

    Vector3f scale(float time, Vector3f into) { return vector(scale, time, into); }

    private static Vector3f vector(float[][] track, float time, Vector3f into) {
        int now = index(track, time);
        float[] a = track[now], b = track[Math.min(now + 1, track.length - 1)];
        float part = Mth.clamp(time - now, 0, 1);
        return into.set(Mth.lerp(part, a[0], b[0]), Mth.lerp(part, a[1], b[1]), Mth.lerp(part, a[2], b[2]));
    }

    private static int index(float[][] track, float time) { return Mth.clamp((int) time, 0, track.length - 1); }

    /** arm_r and arm_l, fr and fl, hr and hl. */
    static String other(String name) {
        char last = name.charAt(name.length() - 1);
        boolean sided = name.indexOf('_') > 0 || name.length() == 2;
        return !sided || last != 'r' && last != 'l' ? name : name.substring(0, name.length() - 1) + (last == 'r' ? 'l' : 'r');
    }
}
