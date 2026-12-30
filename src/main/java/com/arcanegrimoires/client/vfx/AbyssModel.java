package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Quads modelled in Blender for Mareas Abisales, by part. Exported by blender/abismo.py. They are read in the background
 * with the other resources of the game: otherwise the first cast of each one would stutter.
 */
final class AbyssModel {
    /** The leviathan and the surf board. */
    static final String LEVIATHAN = "abyss/leviatan", BOARD = "abyss/tabla";
    /** The golden fruit of Jardín del Edén Perdido, from blender/cosecha.py. */
    static final String FRUIT = "eden/fruto";
    private static Map<String, Map<String, float[]>> loaded = Map.of();

    private AbyssModel() {}

    static Map<String, float[]> get(String name) { return loaded.get(name); }

    static void register() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleResourceReloadListener<Map<String, Map<String, float[]>>>() {
            @Override
            public ResourceLocation getFabricId() { return ArcaneGrimoires.id("abyss_models"); }

            @Override
            public CompletableFuture<Map<String, Map<String, float[]>>> load(ResourceManager resources, ProfilerFiller profiler, Executor executor) {
                return CompletableFuture.supplyAsync(() -> Map.of(LEVIATHAN, read(resources, LEVIATHAN), BOARD, read(resources, BOARD), FRUIT, read(resources, FRUIT)), executor);
            }

            @Override
            public CompletableFuture<Void> apply(Map<String, Map<String, float[]>> models, ResourceManager resources, ProfilerFiller profiler, Executor executor) {
                return CompletableFuture.runAsync(() -> loaded = models, executor);
            }
        });
    }

    private static Map<String, float[]> read(ResourceManager resources, String name) {
        try (var in = resources.openAsReader(ArcaneGrimoires.id(name + ".json"))) {
            var parts = new HashMap<String, float[]>();
            for (var part : JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                var numbers = part.getValue().getAsJsonArray();
                var values = new float[numbers.size()];
                for (int i = 0; i < values.length; i++) { values[i] = numbers.get(i).getAsFloat(); }
                parts.put(part.getKey(), values);
            }
            return parts;
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }
}
