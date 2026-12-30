package com.arcanegrimoires.magic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** The clips of the corrupted mages last what their spells expect, and their models have the bones the code asks for. */
public final class MageChecks {
    private MageChecks() {}

    public static void verify() {
        Map.of("tide_mage", CorruptedMageEntity.TECHNIQUES, "ash_mage", AshMageEntity.TECHNIQUES, "stone_mage", StoneMageEntity.TECHNIQUES, "thunder_mage", ThunderMageEntity.TECHNIQUES,
                "gale_mage", GaleMageEntity.TECHNIQUES, "thorn_mage", ThornMageEntity.TECHNIQUES, "frost_mage", FrostMageEntity.TECHNIQUES, "shadow_mage", ShadowMageEntity.TECHNIQUES, "steel_mage", SteelMageEntity.TECHNIQUES).forEach((name, techniques) -> {
            var clips = read("animations/" + name + ".animation.json").getAsJsonObject("animations");
            for (var clip : List.of("idle", "walk", "abrir_grimorio", "grimorio_abierto", "cerrar_grimorio")) { require(clips.has(clip), name + " has " + clip); }
            for (var technique : techniques) {
                require(clips.has(technique.clip()), name + " has " + technique.clip());
                double ticks = clips.getAsJsonObject(technique.clip()).get("animation_length").getAsDouble() * 20;
                require(Math.abs(ticks - technique.ticks()) < .01, name + " " + technique.clip() + " lasts " + ticks);
            }
            var bones = read("geo/" + name + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones").toString();
            for (var bone : List.of("llama", "mano", "grimoire2", "cover-front", "cover-back")) { require(bones.contains("\"name\":\"" + bone + "\""), name + " has the bone " + bone); }
        });
    }

    private static JsonObject read(String path) {
        try (var in = MageChecks.class.getResourceAsStream("/assets/arcane_grimoires/" + path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static void require(boolean condition, String message) { if (!condition) { throw new AssertionError(message); } }
}
