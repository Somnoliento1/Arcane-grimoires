package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * An animation made in Blender (see the blender folder of the repository): how each part of a model sits inside its
 * parent on every tick. Positions are in pixels and angles in radians, both absolute.
 */
public final class BlenderClip {
    static final int X = 0, Y = 1, Z = 2, RX = 3, RY = 4, RZ = 5, SX = 6, SY = 7, SZ = 8, BEND = 9, CHANNELS = 10;
    private static final String[] NAMES = {"x", "y", "z", "rx", "ry", "rz", "sx", "sy", "sz", "bend"};
    private static final Map<String, Optional<BlenderClip>> LOADED = new HashMap<>();
    private static final Map<String, Map<String, String>> INDEXES = new HashMap<>();

    /** @param knee distance from the pivot to the joint of a limb in one piece
     *  @param pivot height of the bone, only in GeckoLib models */
    record Track(float[][] values, float knee, float pivot) {
        float at(int channel, float frame) {
            var line = values[channel];
            if (line.length == 1) { return line[0]; }
            frame = Mth.clamp(frame, 0, line.length - 1);
            int tick = Math.min((int) frame, line.length - 2);
            return Mth.lerp(frame - tick, line[tick], line[tick + 1]);
        }

        void sample(float frame, float[] into) { for (int i = 0; i < CHANNELS; i++) { into[i] = at(i, frame); } }
    }

    private final Map<String, Integer> marks = new HashMap<>();
    private final Map<String, Track> parts = new LinkedHashMap<>();
    private final boolean symmetric;

    BlenderClip(JsonObject json) {
        json.getAsJsonObject("marks").asMap().forEach((name, frame) -> marks.put(name, frame.getAsInt()));
        int frames = mark("fin") + 1;
        json.getAsJsonObject("parts").asMap().forEach((name, entry) -> parts.put(name, track(entry.getAsJsonObject(), frames)));
        symmetric = parts.entrySet().stream().allMatch(entry -> {
            var mine = entry.getValue();
            var other = parts.get(opposite(entry.getKey()));
            return other != null && Math.abs(mine.at(X, 0) + other.at(X, 0)) < .1 && Math.abs(mine.at(Y, 0) - other.at(Y, 0)) < .1
                    && Math.abs(mine.at(Z, 0) - other.at(Z, 0)) < .1 && Math.abs(mine.at(RX, 0) - other.at(RX, 0)) < .05
                    && Math.abs(mine.at(RY, 0) + other.at(RY, 0)) < .05 && Math.abs(mine.at(RZ, 0) + other.at(RZ, 0)) < .05;
        });
    }

    private static Track track(JsonObject json, int frames) {
        var values = new float[CHANNELS][];
        for (int i = 0; i < CHANNELS; i++) {
            float unit = i >= RX && i <= RZ || i == BEND ? Mth.DEG_TO_RAD : 1;
            values[i] = line(json.get(NAMES[i]), i >= SX && i <= SZ ? 1 : 0, frames, unit);
        }
        return new Track(values, json.has("knee") ? json.get("knee").getAsFloat() : 0, json.has("pivot") ? json.get("pivot").getAsFloat() : 0);
    }

    /** A number that never changes, or frame, value, frame, value... with straight lines in between. */
    private static float[] line(JsonElement json, float still, int frames, float unit) {
        if (json == null) { return new float[]{still}; }
        if (!json.isJsonArray()) { return new float[]{json.getAsFloat() * unit}; }
        var keys = json.getAsJsonArray();
        var out = new float[frames];
        for (int i = 0; i + 3 < keys.size(); i += 2) {
            int from = keys.get(i).getAsInt(), to = keys.get(i + 2).getAsInt();
            float a = keys.get(i + 1).getAsFloat() * unit, b = keys.get(i + 3).getAsFloat() * unit;
            for (int f = from; f <= to; f++) { out[f] = Mth.lerp((f - from) / (float) (to - from), a, b); }
        }
        return out;
    }

    int mark(String name) { return marks.get(name); }
    boolean has(String mark) { return marks.containsKey(mark); }
    Track part(String name) { return parts.get(name); }
    Map<String, Track> parts() { return parts; }
    /** Whether the left side can take the movement of the right one, so that not everyone falls on the same knee. */
    boolean symmetric() { return symmetric; }

    /** The same rotation can be written with other angles. Leaves in `pose` the ones closest to these, to go from one to the other the short way. */
    static void nearest(float[] pose, float x, float y, float z) {
        float bestX = 0, bestY = 0, bestZ = 0, least = Float.MAX_VALUE;
        for (int turned = 0; turned < 2; turned++) {
            float nearX = near(pose[RX] + turned * Mth.PI, x), nearY = near(turned * Mth.PI + (1 - 2 * turned) * pose[RY], y), nearZ = near(pose[RZ] + turned * Mth.PI, z);
            float way = Math.abs(nearX - x) + Math.abs(nearY - y) + Math.abs(nearZ - z);
            if (way < least - .001F) { least = way; bestX = nearX; bestY = nearY; bestZ = nearZ; }
        }
        pose[RX] = bestX;
        pose[RY] = bestY;
        pose[RZ] = bestZ;
    }

    private static float near(float angle, float to) { return angle - Mth.TWO_PI * Math.round((angle - to) / Mth.TWO_PI); }

    static String opposite(String part) {
        return part.contains("right") ? part.replace("right", "left") : part.replace("left", "right");
    }

    /** @return null when there is no such animation */
    static BlenderClip of(String folder, String name) {
        return LOADED.computeIfAbsent(folder + "/" + name, path -> read(path).map(BlenderClip::new)).orElse(null);
    }

    /** The clip that a model of the game shares with others, by the name of the model. */
    static String shared(String folder, String model) {
        return INDEXES.computeIfAbsent(folder, key -> {
            var names = new HashMap<String, String>();
            read(key + "/index").ifPresent(json -> json.asMap().forEach((name, clip) -> names.put(name, clip.getAsString())));
            return names;
        }).get(model);
    }

    static Optional<JsonObject> read(String path) {
        var id = ArcaneGrimoires.id(path + ".json");
        return Minecraft.getInstance().getResourceManager().getResource(id).map(file -> {
            try (var reader = file.openAsReader()) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            } catch (IOException | RuntimeException broken) {
                LoggerFactory.getLogger(BlenderClip.class).error("Could not read the animation {}", id, broken);
                return null;
            }
        });
    }

    /** With F3+T a new export from Blender is seen at once. */
    public static void forget() {
        LOADED.clear();
        INDEXES.clear();
        ForceView.forget();
        NinthClip.forget();
    }
}
