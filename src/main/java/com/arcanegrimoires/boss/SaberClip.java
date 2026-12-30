package com.arcanegrimoires.boss;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the game needs to know of an animation of Saber: when each thing happens in it and how far it takes her. It is read
 * from the same file that is drawn, so that a blow lands when the sword passes, whatever is changed in Blender.
 */
public final class SaberClip {
    private static final Map<String, SaberClip> LOADED = new ConcurrentHashMap<>();
    private final Map<String, Integer> marks = new HashMap<>();
    /** Pixels to the front on every tick. */
    private final float[] ahead;

    private SaberClip(JsonObject json) {
        json.getAsJsonObject("marks").asMap().forEach((name, tick) -> marks.put(name, tick.getAsInt()));
        ahead = new float[ticks() + 1];
        var line = json.getAsJsonObject("parts").getAsJsonObject("avance");
        if (line == null) return;
        var keys = line.getAsJsonArray("z");
        for (int i = 0; i + 3 < keys.size(); i += 2) {
            int from = keys.get(i).getAsInt(), to = keys.get(i + 2).getAsInt();
            for (int tick = from; tick <= to; tick++)
                ahead[tick] = Mth.lerp((tick - from) / (float) (to - from), keys.get(i + 1).getAsFloat(), keys.get(i + 3).getAsFloat());
        }
    }

    public static SaberClip of(String name) { return LOADED.computeIfAbsent(name, SaberClip::read); }

    public int ticks() { return mark("fin"); }
    public int mark(String name) { return marks.get(name); }
    public Map<String, Integer> marks() { return marks; }

    /** Blocks that she has gone to the front since it started. */
    public double ahead(float tick) {
        float at = Mth.clamp(tick, 0, ahead.length - 1);
        int before = Math.min((int) at, ahead.length - 2);
        return Mth.lerp(at - before, ahead[before], ahead[before + 1]) / 16.0;
    }

    private static SaberClip read(String name) {
        String path = "/assets/arcane_grimoires/saber/" + name + ".json";
        try (var file = SaberClip.class.getResourceAsStream(path)) {
            if (file == null) throw new IllegalStateException("Missing animation " + path);
            return new SaberClip(JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (IOException broken) {
            throw new UncheckedIOException(broken);
        }
    }
}
