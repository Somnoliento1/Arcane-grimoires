package com.arcanegrimoires.duel;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class HeraldChecks {
    private static final String ASSETS = "/assets/arcane_grimoires/", DATA = "/data/arcane_grimoires/";

    private HeraldChecks() {}

    public static void verify() throws IOException {
        var names = new HashSet<String>();
        for (var move : HeraldMoves.ALL) {
            check(names.add(move.name()) && move.ticks() > 0 && move.again() > 0 && move.near() < move.far() && move.from() >= 1 && move.from() <= 3, "sane move: " + move.name());
        }
        for (int phase = 1; phase <= 3; phase++) {
            int now = phase;
            check(HeraldMoves.ALL.stream().anyMatch(move -> move.from() == now), "each phase brings something new: " + phase);
            for (double distance = 0; distance <= 40; distance++) {
                double at = distance;
                check(HeraldMoves.ALL.stream().filter(move -> move.from() <= now && at >= move.near() && at <= move.far()).count() >= 3, "phase " + phase + " can answer at " + distance + " blocks");
            }
        }
        check(HeraldEntity.share(1) == 1 && HeraldEntity.share(0) == 1 && HeraldEntity.share(3) < HeraldEntity.share(2) && HeraldEntity.share(50) > 0, "each companion makes it tougher");
        check(HeraldEntity.seams(1) == 3 && HeraldEntity.seams(3) == 4 && HeraldEntity.seams(20) == 5, "cracks for each party");
        // Alone, running from crack to crack has to fit in the time there is, with room to dodge.
        double side = 2 * HeraldEntity.SEAM_DISTANCE * Math.sin(Math.PI / 3), run = .28;
        double needed = (HeraldEntity.SEAM_DISTANCE + 2 * side) / run + 3 * HeraldEntity.SEAM_HOLD;
        check(needed < HeraldEntity.TRIAL_TICKS * .8, "one player can close every crack: " + needed);

        var geometry = json(ASSETS + "geo/guardian/heraldo.geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        Set<String> bones = new HashSet<>();
        geometry.getAsJsonArray("bones").forEach(bone -> bones.add(bone.getAsJsonObject().get("name").getAsString()));
        check(bones.containsAll(Set.of("torso_d", "torso_i", "cabeza_d", "cabeza_i", "corazon")), "both halves and the heart");
        var clips = json(ASSETS + "animations/guardian/heraldo.animation.json").getAsJsonObject("animations");
        for (var act : Act.values()) {
            var clip = clips.getAsJsonObject("animation.guardian." + act.clip);
            check(clip != null && bones.containsAll(clip.getAsJsonObject("bones").keySet()), "clip of " + act);
        }
        String loot = json(DATA + "loot_table/entities/rupture_herald.json").toString();
        check(!loot.contains("arcane_grimoires:rift_heart") && loot.contains("arcane_grimoires:relic_heraldo") && !loot.contains("random_chance"), "it always leaves the glaive, and the heart has to be crafted");
        var relics = json(DATA + "tags/item/duel_relics.json").getAsJsonArray("values").toString();
        for (var guardian : Guardian.values()) { check(relics.contains("\"arcane_grimoires:" + guardian.relic() + "\""), "any relic opens the way: " + guardian.id); }
        for (String language : List.of("en_us", "es_ar", "es_es")) {
            var strings = json(ASSETS + "lang/" + language + ".json");
            for (String key : List.of("subtitle", "enter", "proclaim", "halves", "edge", "trial", "trial_last", "trial_help", "trial_won", "trial_lost", "outside", "defeat", "victory", "left")) {
                check(strings.has("herald.arcane_grimoires." + key), "line " + key + " in " + language);
            }
            for (String key : List.of("entity.arcane_grimoires.rupture_herald", "item.arcane_grimoires.rupture_horn", "item.arcane_grimoires.relic_heraldo", "message.arcane_grimoires.herald.peaceful",
                    "message.arcane_grimoires.herald.busy", "message.arcane_grimoires.herald.no_space", "message.arcane_grimoires.herald.not_now")) { check(strings.has(key), key + " in " + language); }
        }
    }

    private static JsonObject json(String path) throws IOException {
        var stream = HeraldChecks.class.getResourceAsStream(path);
        check(stream != null, path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) { return JsonParser.parseReader(reader).getAsJsonObject(); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) { throw new AssertionError(message); }
    }
}
