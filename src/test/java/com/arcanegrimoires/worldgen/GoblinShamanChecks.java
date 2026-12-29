package com.arcanegrimoires.worldgen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

public final class GoblinShamanChecks {
    private static final String ASSETS = "/assets/arcane_grimoires/";

    private GoblinShamanChecks() {}

    public static void verify() throws IOException {
        var clips = json("animations/goblin_shaman.animation.json").getAsJsonObject("animations");
        for (String clip : json("animations/goblin.animation.json").getAsJsonObject("animations").keySet())
            check(clips.has(clip), "the shaman lacks the goblin's clip " + clip);
        lands(clips, "heal", GoblinShamanEntity.HEAL_TICKS, GoblinShamanEntity.HEAL_IMPACT);
        lands(clips, "empower", GoblinShamanEntity.EMPOWER_TICKS, GoblinShamanEntity.EMPOWER_IMPACT);

        var bones = new HashSet<String>();
        for (var bone : json("geo/goblin_shaman.geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones"))
            bones.add(bone.getAsJsonObject().get("name").getAsString());
        for (var clip : clips.entrySet()) for (String bone : clip.getValue().getAsJsonObject().getAsJsonObject("bones").keySet())
            check(bones.contains(bone), clip.getKey() + " moves the missing bone " + bone);

        try (var in = GoblinShamanChecks.class.getResourceAsStream("/data/arcane_grimoires/structure/goblin_camp/totem.nbt")) {
            var entities = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap()).getList("entities", Tag.TAG_COMPOUND);
            check(entities.size() == 1 && entities.getCompound(0).getCompound("nbt").getList("Tags", Tag.TAG_STRING).toString()
                    .contains(GoblinCampSpawns.TOTEM), "the totem brings one shaman");
        }
        System.out.println("Verificado el chamán goblin.");
    }

    private static void lands(JsonObject clips, String name, int ticks, int impact) {
        double length = clips.getAsJsonObject("animation.goblin." + name).get("animation_length").getAsDouble();
        check(Math.round(length * 20) == ticks && impact < ticks, name + " lasts as long as its clip");
    }

    private static JsonObject json(String path) throws IOException {
        try (var in = GoblinShamanChecks.class.getResourceAsStream(ASSETS + path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
