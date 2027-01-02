package com.arcanegrimoires.duel;

import com.arcanegrimoires.book.Grimoires;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.util.RandomSource;

public final class ScribeChecks {
    private static final String ASSETS = "/assets/arcane_grimoires/";

    private ScribeChecks() {}

    public static void verify() throws IOException {
        var names = new HashSet<String>();
        var books = new HashSet<String>();
        var random = RandomSource.create(12);
        for (int number = 1; number <= ScribeMoves.PHASES.size(); number++) {
            var phase = ScribeMoves.PHASES.get(number - 1);
            check(phase.books().size() == 3, "three grimoires in phase " + number);
            phase.books().forEach(book -> check(books.add(book) && Grimoires.get(book) != null, "a grimoire that exists and comes back in no other phase: " + book));
            for (var move : phase.moves()) { check(names.add(move.name()) && move.near() < move.far() && move.pose().like == Act.CAST, "sane move: " + move.name()); }
            for (int book = 0; book < 3; book++) {
                for (double distance = 0; distance <= 40; distance += .5) {
                    int from = book;
                    double at = distance;
                    check(phase.moves().stream().anyMatch(move -> move.book() == from && at >= move.near() && at <= move.far()), "book " + book + " of phase " + number + " can answer at " + distance + " blocks");
                }
            }
            for (int last = -1, draw = 0; draw < 60; draw++) {
                var round = phase.round(random, last);
                check(round.size() == 3 && Set.copyOf(round).equals(Set.of(0, 1, 2)) && round.getFirst() != last, "every grimoire once in each round, never twice in a row");
                last = round.getLast();
            }
            var price = phase.price();
            check((price == null) == (number >= 3), "nothing stops her from the epic grimoires on: phase " + number);
            check(price == null || price.pose().like == Act.STAGGER && price.rises() > 9 && price.rises() < price.pose().ticks && price.exposed() > 1, "she pays in phase " + number);
            if (number == 2) {
                var before = ScribeMoves.PHASES.getFirst().price();
                check( price.exposed() == 1.25F && price.rises() < before.rises() && price.pose().ticks < before.pose().ticks, "in the second phase she falls for less time and takes a quarter more");
            }
            for (String end : List.of("", "_glowmask")) { check(ScribeChecks.class.getResource(ASSETS + "textures/entity/corrupted_scribe_" + number + end + ".png") != null, "texture of phase " + number + end); }
        }

        // Phantom Steel has no guardian, and the client has to tell it from the Herald.
        check(Guardian.of(Grimoires.get(DuelMagic.STEEL)) == null && DuelCue.STEEL > DuelCue.RUPTURE && DuelCue.STEEL < 256, "steel has colours of its own");
        for (String plant : List.of("briar", "briar_thorn")) {
            var parts = new HashSet<String>();
            json("geo/" + plant + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones").forEach(bone -> parts.add(bone.getAsJsonObject().get("name").getAsString()));
            var moves = json("animations/" + plant + ".animation.json").getAsJsonObject("animations");
            for (String clip : plant.equals("briar") ? List.of("burst", "beat", "wither") : List.of("sprout", "fly")) {
                check(moves.has(clip) && parts.containsAll(moves.getAsJsonObject(clip).getAsJsonObject("bones").keySet()), clip + " of " + plant);
            }
        }

        for (String name : ScribeMoves.names()) { check(ScribeMoves.phaseOf(name) > 0 || name.startsWith(ScribeMoves.SKIP), "the test command finds " + name); }

        var bones = new HashSet<String>();
        json("geo/corrupted_scribe.geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones").forEach(bone -> bones.add(bone.getAsJsonObject().get("name").getAsString()));
        var clips = json("animations/corrupted_scribe.animation.json").getAsJsonObject("animations");
        check(clips.has("glide"), "she can move");
        for (var pose : ScribeMoves.Pose.values()) {
            var clip = clips.getAsJsonObject(pose.clip);
            check(clip != null && bones.containsAll(clip.getAsJsonObject("bones").keySet()), "clip of " + pose);
            check(pose.ticks == 0 || Math.abs(clip.get("animation_length").getAsDouble() * 20 - pose.ticks) < .01, "the clip lasts as long as the pose: " + pose);
            check(!pose.holds || clips.has(pose.clip + "_hold"), "it goes on after " + pose);
        }

        check(ScribeTrial.NAMES.size() == ScribeMoves.PHASES.size() && ScribeTrial.NAMES.stream().distinct().count() == ScribeTrial.NAMES.size(), "one trial for each phase");

        check(ScribeTrial.TWELVE.size() == 12 && Set.copyOf(ScribeTrial.TWELVE).size() == 12, "a grimoire for each hour");
        for (int draw = 0; draw < 200; draw++) {
            var hours = ScribeTrial.hours(random);
            check(hours.size() == 12 && Set.copyOf(hours).size() == 12, "the hand points to every hour once");
            for (int i = 1; i < 12; i++) {
                int gap = Math.floorMod(hours.get(i) - hours.get(i - 1), 12);
                double way = 2 * ScribeTrial.HOUR_AWAY * Math.sin(Math.PI * Math.min(gap, 12 - gap) / 12) - ScribeTrial.HOUR_WIDE;
                check(way / .28 + 7 < ScribeTrial.interval(i), "whoever runs gets to hour " + i + " in time");
            }
        }
        // Behind a rock one is safe from the star, and beside it or in front of it one is not.
        var middle = new net.minecraft.world.phys.Vec3(3, 0, 5);
        var rock = DuelMagic.shelter(middle, .7, 6, 3, 1);
        var way = rock.subtract(middle).normalize();
        check(DuelMagic.sheltered(middle, .7, 6, 3, 1.5, rock.add(way.scale(2))) && !DuelMagic.sheltered(middle, .7, 6, 3, 1.5, rock.subtract(way.scale(2))) && !DuelMagic.sheltered(middle, .7, 6, 3, 1.5, rock.add(way.scale(2)).add(-way.z * 2, 0, way.x * 2)), "the shadow of a rock");

        for (String language : List.of("en_us", "es_ar", "es_es")) {
            var strings = json("lang/" + language + ".json");
            for (String key : List.of("subtitle", "enter", "falter", "falter_help", "defeat", "peaceful", "no_space", "not_now", "strike_out", "images_wrong", "midnight_count", "gloat_1", "gloat_2", "gloat_3", "gloat_4")) { check(strings.has("scribe.arcane_grimoires." + key), "line " + key + " in " + language); }
            for (int phase = 2; phase <= ScribeMoves.PHASES.size(); phase++) { check(strings.has("scribe.arcane_grimoires.phase_" + phase), "line of phase " + phase + " in " + language); }
            for (String trial : List.of("loose", "sign", "images", "midnight")) { for (String end : List.of("", "_help", "_won", "_lost")) { check(strings.has("scribe.arcane_grimoires." + trial + end), "line of the trial " + trial + end + " in " + language); } }
            check(strings.has("entity.arcane_grimoires.scribe_echo") && strings.has("entity.arcane_grimoires.corrupted_scribe") && strings.has("item.arcane_grimoires.corrupted_scribe_spawn_egg"), "her name in " + language);
        }
    }

    private static JsonObject json(String path) throws IOException {
        var stream = ScribeChecks.class.getResourceAsStream(ASSETS + path);
        check(stream != null, path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) { return JsonParser.parseReader(reader).getAsJsonObject(); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) { throw new AssertionError(message); }
    }
}
