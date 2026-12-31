package com.arcanegrimoires.advancement;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.charm.Charm;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.page.ForbiddenPage;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public final class AdvancementChecks {
    /** The road through the bosses, in order. */
    private static final List<String> ROAD = List.of("root", "goblin_shaman", "champion", "colossus", "yeti", "level_100", "duel", "rupture_horn", "herald");

    private AdvancementChecks() {}

    public static void verify() throws IOException {
        verifyConditions();
        verifyTree();
        Path data = Path.of("src/main/resources/data/arcane_grimoires");
        for (String name : List.of("essence_extractor", "essence_cookie", "runic_bun", "essence_nectar", "astral_tart", "primordial_ambrosia")) {
            var unlock = json(data.resolve("advancement/recipes/misc/" + name + ".json"));
            var recipe = json(data.resolve("recipe/" + name + ".json"));
            String id = ArcaneGrimoires.ID + ":" + name;
            check(unlock.get("parent").getAsString().equals("minecraft:recipes/root"), name);
            check(unlock.getAsJsonObject("rewards").getAsJsonArray("recipes").get(0).getAsString().equals(id), name);
            check(recipe.getAsJsonObject("result").get("id").getAsString().equals(id), name);
        }
    }

    private static void verifyConditions() {
        var data = new Progression();
        check(!bearer("{}").met(data), "nothing before the ritual");
        data.choose(new Grimoires.Selection(Grimoires.get("stellar_void"), null));
        check(!bearer("{}").met(data), "nothing during the ritual");
        data.binding = false;
        check(bearer("{}").met(data) && !bearer("{\"level\":10}").met(data) && !bearer("{\"dual\":true}").met(data)
                && !bearer("{\"duels\":1}").met(data) && !bearer("{\"charms\":1}").met(data) && !bearer("{\"reality_rift\":true}").met(data), "a new bearer only has a grimoire");
        data.level = 10;
        data.realityRift = true;
        data.wear(Charm.SPRING.bit() | Charm.AEGIS.bit());
        check(bearer("{\"level\":10}").met(data) && !bearer("{\"level\":50}").met(data) && bearer("{\"reality_rift\":true}").met(data)
                && bearer("{\"charms\":2}").met(data) && !bearer("{\"charms\":3}").met(data), "level, technique and charms");
        ForbiddenPage page = ForbiddenPage.values()[0];
        check(!bearer("{\"pages_opened\":1}").met(data), "no page yet");
        data.pages.open(page);
        check(bearer("{\"pages_opened\":1}").met(data) && !bearer("{\"pages_mastered\":1}").met(data), "an open page is not mastered");
        data.pages.advance(page, page.feats);
        check(bearer("{\"pages_mastered\":1}").met(data), "a mastered page");
        data.pages.toggle(page);
        check(bearer("{\"pages_mastered\":1}").met(data), "still mastered in its original form");
        for (var book : Grimoires.ALL) {
            check(!bearer("{\"duels\":12}").met(data), "every duel is needed");
            data.duelsWon.add(book.id);
        }
        var restored = new Progression();
        restored.load(data.save());
        check(bearer("{\"duels\":12}").met(restored), "duels won before the advancements still count");
    }

    private static void verifyTree() throws IOException {
        Map<String, JsonObject> tree = new HashMap<>();
        var icons = new HashSet<String>();
        var deeds = EnumSet.noneOf(Deed.class);
        var folder = Path.of("src/main/resources/data/arcane_grimoires/advancement");
        try (var files = Files.list(folder)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) { tree.put(file.getFileName().toString().replace(".json", ""), json(file)); }
        }
        for (var entry : tree.entrySet()) {
            String name = entry.getKey();
            for (var criterion : entry.getValue().getAsJsonObject("criteria").entrySet()) {
                var body = criterion.getValue().getAsJsonObject();
                var conditions = body.has("conditions") ? body.getAsJsonObject("conditions") : new JsonObject();
                switch (body.get("trigger").getAsString()) {
                    case ArcaneGrimoires.ID + ":deed" -> deeds.add(DeedTrigger.Condition.CODEC.parse(JsonOps.INSTANCE, conditions).getOrThrow().deed());
                    case ArcaneGrimoires.ID + ":bearer" -> {
                        // A misspelt field would be ignored and hand the advancement to everybody.
                        var read = BearerTrigger.Condition.CODEC.encodeStart(JsonOps.INSTANCE, bearer(conditions.toString())).getOrThrow().getAsJsonObject();
                        check(read.equals(conditions), "conditions of " + name);
                    }
                    default -> {}
                }
            }
            String at = name;
            for (int steps = 0; !at.equals("root"); steps++) {
                check(steps < tree.size() && tree.containsKey(at), "the branch of " + name + " reaches the root");
                at = parent(tree.get(at));
            }
            check(icons.add(entry.getValue().getAsJsonObject("display").getAsJsonObject("icon").get("id").getAsString()), "its own icon: " + name);
        }
        check(deeds.equals(EnumSet.allOf(Deed.class)), "every deed is used: " + deeds);
        for (int i = 1; i < ROAD.size(); i++) { check(parent(tree.get(ROAD.get(i))).equals(ROAD.get(i - 1)), ROAD.get(i) + " follows " + ROAD.get(i - 1)); }
        for (String language : List.of("en_us", "es_ar", "es_es")) {
            var strings = json(Path.of("src/main/resources/assets/arcane_grimoires/lang/" + language + ".json"));
            for (var entry : tree.entrySet()) {
                for (String text : List.of("title", "description")) {
                    String key = entry.getValue().getAsJsonObject("display").getAsJsonObject(text).get("translate").getAsString();
                    check(key.equals("advancements.arcane_grimoires." + entry.getKey() + "." + text) && strings.has(key), key + " in " + language);
                }
            }
        }
        System.out.println("Verificados " + tree.size() + " logros.");
    }

    private static BearerTrigger.Condition bearer(String conditions) {
        return BearerTrigger.Condition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(conditions)).getOrThrow();
    }

    private static String parent(JsonObject advancement) { return advancement.get("parent").getAsString().replace(ArcaneGrimoires.ID + ":", ""); }

    private static JsonObject json(Path path) throws IOException { return JsonParser.parseString(Files.readString(path)).getAsJsonObject(); }

    private static void check(boolean condition, String message) {
        if (!condition) { throw new AssertionError(message); }
    }
}
