package com.arcanegrimoires;

import com.arcanegrimoires.book.Grimoires;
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
        var gson = KeyFramesAdapter.GEO_GSON;
        var factory = new BakedModelFactory.Builtin();
        for (var book : Grimoires.ALL) {
            var raw = gson.fromJson(json("geo/spirits/"+book.id+".geo.json"), Model.class);
            var model = factory.constructGeoModel(GeometryTree.fromModel(raw));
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
