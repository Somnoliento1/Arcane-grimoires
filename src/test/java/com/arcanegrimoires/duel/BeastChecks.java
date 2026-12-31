package com.arcanegrimoires.duel;

import com.arcanegrimoires.dungeon.DungeonKind;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Every grimoire has its boss, and the rarer it is, the harder the fight. */
public final class BeastChecks {
    private static final String ASSETS = "/assets/arcane_grimoires/", DATA = "/data/arcane_grimoires/";

    private BeastChecks() {}

    public static void verify() throws IOException {
        // The Herald already keeps the Stellar Void, and Saber the Phantom Steel, which has no guardian.
        var styles = EnumSet.noneOf(Guardian.class);
        for (var beast : Beast.values()) { check(styles.add(beast.style), "one beast for each grimoire: " + beast); }
        styles.add(Guardian.ASTRAEL);
        check(styles.equals(EnumSet.allOf(Guardian.class)), "no grimoire without its boss");
        for (var one : Beast.values()) {
            check(one.tier.name().equals(one.style.grimoire().rarity.name()), one + " is as rare as its grimoire: " + one.style.grimoire().rarity);
        }
        for (int i = 1; i < Beast.Tier.values().length; i++) {
            Beast.Tier easy = Beast.Tier.values()[i - 1], hard = Beast.Tier.values()[i];
            check(hard.health > easy.health && hard.power > easy.power && hard.phases > easy.phases && hard.rest < easy.rest && hard.guard < easy.guard && hard.health <= 1024, hard + " is harder than " + easy);
        }
        var clipsOf = new HashSet<String>();
        for (var beast : Beast.values()) { verify(beast, clipsOf); }
        for (String language : List.of("en_us", "es_ar", "es_es")) {
            var strings = json(ASSETS + "lang/" + language + ".json");
            for (String key : List.of("outside", "rage", "exposed", "not_now")) { check(strings.has("beast.arcane_grimoires." + key), key + " in " + language); }
            for (var beast : Beast.values()) {
                for (String key : List.of("entity.arcane_grimoires." + beast.id, "beast.arcane_grimoires." + beast.id + ".subtitle", "item.arcane_grimoires.fang_" + beast.id, "item.arcane_grimoires.fang_" + beast.id + ".use",
                        "item.arcane_grimoires." + beast.id + "_helmet", "item.arcane_grimoires." + beast.id + "_spawn_egg", "tooltip.arcane_grimoires.set." + beast.id + ".bonus", "message.arcane_grimoires.dungeon." + beast.id,
                        "message.arcane_grimoires.dungeon." + beast.id + ".elite", "jei.arcane_grimoires.dungeon_" + beast.id)) { check(strings.has(key), key + " in " + language); }
            }
        }
        System.out.println("Verificadas " + Beast.values().length + " bestias: una por grimorio sin jefe, mas dificiles cuanto mas raro es.");
    }

    private static void verify(Beast beast, Set<String> seen) throws IOException {
        var moves = BeastMoves.of(beast);
        var names = new HashSet<String>();
        check(moves.size() == 4 + (beast.tier == Beast.Tier.COMMON ? 0 : beast.tier.ordinal() + 1), beast + " has as many moves as its rarity asks: " + moves.size());
        for (var move : moves) {
            check(names.add(move.name()) && move.ticks() > 0 && move.again() > 0 && move.near() < move.far() && move.from() >= 1 && move.from() <= beast.tier.phases, beast + " sane move: " + move.name());
        }
        check(moves.stream().anyMatch(move -> move.open() >= 40), beast + " leaves an opening");
        for (int phase = 1; phase <= beast.tier.phases; phase++) {
            int now = phase;
            check(moves.stream().anyMatch(move -> move.from() == now), beast + " brings something new: " + phase);
            for (double distance = 0; distance <= 40; distance++) {
                double at = distance;
                check(moves.stream().filter(move -> move.from() <= now && at >= move.near() && at <= move.far()).count() >= 2, beast + " phase " + phase + " can answer at " + distance + " blocks");
            }
        }
        check(beast.ends(beast.tier.phases) == 0 && beast.ends(1) < 1, beast + " phases");

        var geometry = json(ASSETS + "geo/beast/" + beast.id + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        Set<String> bones = new HashSet<>();
        geometry.getAsJsonArray("bones").forEach(bone -> bones.add(bone.getAsJsonObject().get("name").getAsString()));
        var clips = json(ASSETS + "animations/beast/" + beast.id + ".animation.json").getAsJsonObject("animations");
        for (String name : java.util.stream.Stream.concat(Arrays.stream(Act.values()).map(act -> act.clip), java.util.stream.Stream.of("walk", "aura")).toList()) {
            var clip = clips.getAsJsonObject("animation.guardian." + name);
            check(clip != null && bones.containsAll(clip.getAsJsonObject("bones").keySet()), beast + " clip of " + name);
        }
        check(seen.add(clips.toString()), beast + " moves in its own way");
        for (String path : List.of("textures/entity/beast/" + beast.id + ".png", "textures/entity/beast/" + beast.id + "_glowmask.png", "textures/item/fang_" + beast.id + ".png",
                "textures/models/armor/dungeon_" + beast.id + "_outer.png", "textures/block/boss_portal_" + beast.id + ".png")) { check(BeastChecks.class.getResource(ASSETS + path) != null, path); }

        var kind = DungeonKind.valueOf(beast.name());
        check(kind.beast == beast && kind.getSerializedName().equals(beast.id) && !kind.dormant(), beast + " has its dungeon");
        check(json(DATA + "worldgen/structure/" + beast.id + "_gate.json").get("kind").getAsString().equals(beast.id), beast + " has its entrance");
        check(json(DATA + "worldgen/structure_set/beast_gates.json").toString().contains("arcane_grimoires:" + beast.id + "_gate"), beast + " entrance appears");
        check(json(DATA + "worldgen/biome/dungeon_" + beast.id + ".json").has("effects") && json(DATA + "loot_table/chests/dungeon_" + beast.id + "_rich.json").has("pools")
                && json(DATA + "loot_table/entities/" + beast.id + ".json").has("pools"), beast + " data");
        var states = json(ASSETS + "blockstates/boss_portal.json").getAsJsonObject("variants");
        for (String axis : List.of("x", "z")) { for (boolean open : new boolean[]{true, false}) { check(states.has("axis=" + axis + ",kind=" + beast.id + ",open=" + open), beast + " portal"); } }
    }

    private static JsonObject json(String path) throws IOException {
        var stream = BeastChecks.class.getResourceAsStream(path);
        check(stream != null, path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) { return JsonParser.parseReader(reader).getAsJsonObject(); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) { throw new AssertionError(message); }
    }
}