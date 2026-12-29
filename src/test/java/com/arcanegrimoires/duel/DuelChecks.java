package com.arcanegrimoires.duel;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.Progression;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

public final class DuelChecks {
    private static final String ASSETS = "/assets/arcane_grimoires/";

    private DuelChecks() {}

    public static void verify() throws IOException {
        var altars = new HashSet<>();
        for (var book : Grimoires.ALL) {
            var guardian = Guardian.of(book);
            check((guardian == null) == book.id.equals("phantom_steel"), "every grimoire but Saber's has a guardian: " + book.id);
            if (guardian != null) { check(guardian.grimoire() == book && altars.add(guardian.altar), "its own altar: " + book.id); }
        }
        check(altars.size() == Guardian.values().length && altars.add(net.minecraft.world.level.block.Blocks.SMITHING_TABLE), "no spare guardians, and Saber keeps her table");
        for (var guardian : Guardian.values()) {
            verifyMoves(guardian);
            verifyModel(guardian);
        }
        var swords = json("/data/minecraft/tags/item/swords.json").getAsJsonArray("values").toString();
        for (String language : List.of("en_us", "es_ar", "es_es")) {
            var strings = json(ASSETS + "lang/" + language + ".json");
            for (var guardian : Guardian.values()) {
                String name = "guardian.arcane_grimoires." + guardian.id, relic = "item.arcane_grimoires." + guardian.relic();
                for (String key : List.of(name, name + ".name", name + ".enter", name + ".trick", name + ".defeat", name + ".victory", relic, relic + ".use")) {
                    check(strings.has(key), key + " in " + language);
                }
                check(swords.contains("arcane_grimoires:" + guardian.relic() + "\""), "the relic counts as a sword: " + guardian.id);
            }
            for (String key : List.of("level", "busy", "no_space", "left", "won", "unknown", "summoned")) {
                check(strings.has("message.arcane_grimoires.duel." + key), "duel message " + key + " in " + language);
            }
        }

        var data = new Progression();
        data.duelsWon.addAll(List.of("ash_flame", "phantom_steel"));
        var saved = data.save();
        var restored = new Progression();
        restored.load(saved);
        check(restored.duelsWon.equals(Set.of("ash_flame", "phantom_steel")), "victories survive a reload");
        saved.remove("duels_won");
        restored.load(saved);
        check(restored.duelsWon.isEmpty(), "older saves have no victories");
    }

    private static void verifyMoves(Guardian guardian) {
        var moves = GuardianMoves.of(guardian);
        check(moves.stream().filter(move -> !move.late()).count() >= 3 && moves.stream().anyMatch(GuardianMoves.Move::late), "early moves and one kept for the end: " + guardian);
        for (double distance = 0; distance <= 20; distance += .5) {
            double at = distance;
            check(moves.stream().anyMatch(move -> !move.late() && at >= move.near() && at <= move.far()), guardian + " can answer at " + distance + " blocks");
        }
        for (var move : moves) { check(move.ticks() > 0 && move.again() > 0 && move.near() < move.far() && move.act().ticks > 0, "sane move of " + guardian); }
    }

    private static void verifyModel(Guardian guardian) throws IOException {
        var geometry = json(ASSETS + "geo/guardian/" + guardian.id + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        Set<String> bones = StreamSupport.stream(geometry.getAsJsonArray("bones").spliterator(), false).map(bone -> bone.getAsJsonObject().get("name").getAsString()).collect(Collectors.toSet());
        if (guardian == Guardian.MAGNA) { check(bones.containsAll(Set.of("luna1", "luna2", "luna3")), "Magna's moons"); }
        var clips = json(ASSETS + "animations/guardian/" + guardian.id + ".animation.json").getAsJsonObject("animations");
        for (String clip : List.of("idle", "walk", "glide", "aura")) { check(clips.has("animation.guardian." + clip), guardian + " needs " + clip); }
        for (var act : Act.values()) {
            if (act == Act.IDLE) { continue; }
            var clip = clips.getAsJsonObject("animation.guardian." + act.clip);
            check(clip != null && Math.abs(clip.get("animation_length").getAsDouble() * 20 - act.ticks) < .6, act + " lasts what its clip lasts: " + guardian);
        }
        for (Map.Entry<String, com.google.gson.JsonElement> clip : clips.entrySet()) {
            check(bones.containsAll(clip.getValue().getAsJsonObject().getAsJsonObject("bones").keySet()), clip.getKey() + " moves bones that exist: " + guardian);
        }
        for (String file : List.of("textures/entity/guardian/" + guardian.id + ".png", "textures/entity/guardian/" + guardian.id + "_glowmask.png", "textures/item/" + guardian.relic() + ".png")) {
            check(DuelChecks.class.getResource(ASSETS + file) != null, file);
        }
        for (var element : json(ASSETS + "models/item/" + guardian.relic() + ".json").getAsJsonArray("elements")) {
            for (String corner : List.of("from", "to")) {
                for (var value : element.getAsJsonObject().getAsJsonArray(corner)) { check(value.getAsDouble() >= -16 && value.getAsDouble() <= 32, "the relic fits an item model: " + guardian); }
            }
        }
    }

    private static JsonObject json(String path) throws IOException {
        var stream = DuelChecks.class.getResourceAsStream(path);
        check(stream != null, path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) { return JsonParser.parseReader(reader).getAsJsonObject(); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) { throw new AssertionError(message); }
    }
}
