package com.arcanegrimoires.secret;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.vfx.NinthClip;
import com.arcanegrimoires.client.vfx.SpellPose;
import com.arcanegrimoires.data.Progression;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public final class SecretChecks {
    private SecretChecks() {}

    public static void verify() throws IOException {
        check(Secret.values().length == Grimoires.ALL.size(), "one ninth technique for each grimoire");
        var recipes = new HashSet<String>();
        for (var book : Grimoires.ALL) {
            var secret = Secret.of(book);
            check(secret != null && secret.grimoire() == book && Secret.at(secret.ordinal()) == secret, "the secret of " + book.id);
            for (int i = 0; i < secret.blows(); i++) {
                check(secret.blow(i) > (i == 0 ? 0 : secret.blow(i - 1)) && secret.blow(i) <= secret.ticks && secret.landing(secret.blow(i)) == i, "blows in order: " + book.id);
            }
            var recipe = json("/data/arcane_grimoires/recipe/" + secret.relic + ".json");
            check(recipe.getAsJsonObject("result").get("id").getAsString().equals(secret.relicId().toString()), "recipe of " + secret.relic);
            check(recipes.add(recipe.get("pattern").toString() + recipe.get("key")), "no two relics share their recipe: " + secret.relic);
            for (String item : List.of(secret.page(), secret.relic)) {
                json("/assets/arcane_grimoires/models/item/" + item + ".json");
            }
        }
        for (String language : List.of("en_us", "es_ar", "es_es")) {
            var strings = json("/assets/arcane_grimoires/lang/" + language + ".json");
            for (var secret : Secret.values()) {
                String key = "secret.arcane_grimoires." + secret.book;
                check(strings.has(key + ".boss") && (secret == Secret.STELLAR_VOID || strings.has(key))
                        && strings.has("item.arcane_grimoires." + secret.page()) && strings.has("item.arcane_grimoires." + secret.relic), "texts of " + key + " in " + language);
            }
        }

        // What Blender exported has to agree with the server: Stellar Void has its own cinematic.
        for (var secret : Secret.values()) {
            if (secret == Secret.STELLAR_VOID) { continue; }
            var clip = new NinthClip(json("/assets/arcane_grimoires/ninth/" + secret.book + ".json"));
            check(clip.ticks() == secret.ticks, "run blender/novena.py " + secret.book + " again: it lasts " + clip.ticks());
            for (int i = 0; i < secret.blows(); i++) {
                Integer mark = clip.mark("golpe " + i);
                check(mark != null && mark == secret.blow(i), "run blender/novena.py " + secret.book + " again: blow " + i + " at " + mark);
            }
            json("/assets/arcane_grimoires/player_animations/ninth_" + secret.book + ".json");
            check(SpellPose.ninth(secret) != null, "the caster of " + secret + " does nothing");
        }

        // The bird crosses from the caster to its target without jumps, which is also where it burns.
        Vec3 nest = new Vec3(3, 64, -2), target = new Vec3(20, 70, 24);
        for (int age = 0; age < Secret.ASH_FLAME.blow(0); age++) {
            check(Secret.bird(age, nest, target).distanceTo(Secret.bird(age + 1, nest, target)) < 5, "the bird does not jump at " + age);
        }
        check(Secret.bird(Secret.ASH_FLAME.blow(0), nest, target).distanceTo(target) < 1, "the bird lands on its target");

        var data = new Progression();
        for (var secret : Secret.values()) {
            check(!data.secrets.read(secret) && !data.knows(secret), "nothing is known at first");
            check(data.secrets.open(secret) && !data.secrets.open(secret) && !data.knows(secret), "a page only opens the recipe, once: " + secret);
        }
        data.secrets.learn(Secret.ASH_FLAME);
        data.secrets.recharge(Secret.ASH_FLAME, 2);
        var copy = new Progression();
        copy.load(data.save());
        check(copy.knows(Secret.ASH_FLAME) && !copy.knows(Secret.THORNWOOD) && copy.secrets.read(Secret.THORNWOOD) && copy.secrets.cooldown(Secret.ASH_FLAME) == 2, "pages and techniques survive a reload");
        check(!copy.secrets.tick() && copy.secrets.tick() && !copy.secrets.charging(), "the recharge ends once");
        copy.choose(new Grimoires.Selection(Grimoires.get("thornwood"), null));
        check(copy.knows(Secret.ASH_FLAME), "a new ritual does not forget them");
        var old = data.save();
        old.remove("secrets");
        copy.load(old);
        check(!copy.knows(Secret.ASH_FLAME) && !copy.secrets.read(Secret.ASH_FLAME), "older saves know nothing");
        System.out.println("Verificadas las 12 novenas técnicas.");
    }

    private static JsonObject json(String path) throws IOException {
        var stream = SecretChecks.class.getResourceAsStream(path);
        check(stream != null, "missing " + path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) { return JsonParser.parseReader(reader).getAsJsonObject(); }
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
