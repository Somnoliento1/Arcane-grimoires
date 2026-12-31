package com.arcanegrimoires;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.magic.SpiritGestures;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;

final class BoundSpiritChecks {
    private static InputStream resource(String path) throws IOException {
        var stream = BoundSpiritChecks.class.getResourceAsStream("/assets/arcane_grimoires/" + path);
        if (stream == null) throw new IOException(path);
        return stream;
    }

    private static JsonObject json(String path) throws IOException {
        try (var reader = new InputStreamReader(resource(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    static void verify() throws IOException {
        try (var stream = resource("textures/entity/spirits_bubbles.png")) {
            var sheet = ImageIO.read(stream);
            if (sheet.getWidth()!=128 || sheet.getHeight()!=128) throw new AssertionError("bubble atlas");
            var unique = new java.util.HashSet<Integer>();
            for (int i=0; i<14; i++) {
                int[] tile = sheet.getRGB(i%4*32,i/4*32,32,32,null,0,32);
                if (tile[0]!=0 || tile[16*32+16]==0 || !unique.add(java.util.Arrays.hashCode(tile)))
                    throw new AssertionError("bubble "+i);
            }
        }
        if (SpiritGestures.STILL != 200 || SpiritGestures.PET != 22) throw new AssertionError("gesture timing");
        for (int sign : new int[]{-1,1}) {
            if (SpiritGestures.slipDirection(sign*32)!=0 || SpiritGestures.slipDirection(sign*32.01F)!=sign)
                throw new AssertionError("perch limit");
        }
        int taps = 0;
        for (int i=0; i<=SpiritGestures.PET; i++) {
            if (SpiritGestures.tap(i) == 1 && SpiritGestures.reach(i) == 1) taps++;
        }
        if (taps != 3) throw new AssertionError("pat count");
        var gson = KeyFramesAdapter.GEO_GSON;
        var factory = new BakedModelFactory.Builtin();
        for (var book : Grimoires.ALL) {
            var geo = json("geo/spirits/"+book.id+".geo.json");
            var raw = gson.fromJson(geo, Model.class);
            float sole = Float.POSITIVE_INFINITY;
            for (var entry : geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
                var cubes = entry.getAsJsonObject().getAsJsonArray("cubes");
                if (cubes != null) for (var cube : cubes)
                    sole = Math.min(sole,cube.getAsJsonObject().getAsJsonArray("origin").get(1).getAsFloat());
            }
            if (sole != SpiritGestures.sole(book.id)) throw new AssertionError("perch height "+book.id);
            var model = factory.constructGeoModel(GeometryTree.fromModel(raw));
            model.getBone("sleep_lids").orElseThrow();
            var clips = gson.fromJson(json("animations/spirits/"+book.id+".animation.json").get("animations"),
                    BakedAnimations.class).animations();
            if (!clips.keySet().equals(Set.of("idle","walk"))) throw new AssertionError(book.id);
            for (var clip : clips.values()) {
                // Thornwood moves as one unit. Verify every authored track survives GeckoLib loading.
                int expected = switch (book.id) {
                    case "thornwood" -> 1;
                    case "crimson_lightning", "stellar_void" -> 3;
                    case "abyssal_tides", "phantom_steel", "sovereign_gravity" -> 5;
                    default -> 4;
                };
                if (clip.boneAnimations().length != expected || java.util.Arrays.stream(clip.boneAnimations())
                        .noneMatch(track -> "root".equals(track.boneName()))) throw new AssertionError(book.id+" "+clip.name());
                for (var track : clip.boneAnimations()) model.getBone(track.boneName()).orElseThrow();
            }
            try (var stream = resource("textures/entity/spirits/"+book.id+".png")) {
                var image = ImageIO.read(stream);
                if (image.getWidth()!=64 || image.getHeight()!=64) throw new AssertionError(book.id);
            }
        }
        System.out.println("Bound spirits: all grimoire models, textures and idle/walk tracks verified.");
    }
}
