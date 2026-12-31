package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One grimoire as scripts/grimoire_assets.py writes it to grimoire/*.json: a tree of parts made of boxes, each with
 * its own movements. All lengths are in pixels of the model. As in every entity model, up is -Y; the closed book
 * stands in the YZ plane, with the front cover towards +X and the spine towards -Z.
 */
public final class GrimoireShape {
    /** How far each cover swings, in radians. */
    private static final float SWING = 1.22F;
    /** Texels in a pixel of the model over the size of the texture. */
    private static final float UNIT = 1 / 128F;
    private static final Map<String, GrimoireShape> CACHE = new HashMap<>();

    /** What the file holds. */
    private static final class Source {
        Map<String, int[]> swatches;
        String glow;
        PartSource[] parts;
        float[][] layers;
        String window;
    }

    private static final class PartSource {
        String name, parent;
        float[] pivot, turn;
        Object[][] moves;
        /** x, y, z, width, height, depth, swatch, seed. */
        float[][] boxes;
        /** x, y, z, width, height, depth, u, v: unwrapped as the boxes of Minecraft. */
        float[][] wraps;
        /** x, y, z, height, depth: a hole in a cover through which something far away is seen. */
        float[][] windows;
    }

    /** How the book is at this moment. */
    record Mood(float opening, float page, float awake, float energy, float age) {}

    private record Move(String kind, String axis, float[] v) {}

    private static final class Part {
        final float[] pivot, turn;
        final List<Move> moves = new ArrayList<>();
        final List<Part> children = new ArrayList<>();
        final float[][] boxes, wraps, windows;

        Part(PartSource from) {
            pivot = from.pivot == null ? new float[3] : from.pivot;
            turn = from.turn;
            boxes = from.boxes == null ? new float[0][] : from.boxes;
            wraps = from.wraps == null ? new float[0][] : from.wraps;
            windows = from.windows == null ? new float[0][] : from.windows;
            if (from.moves != null) for (var move : from.moves) {
                var numbers = new float[move.length - 2];
                for (int i = 0; i < numbers.length; i++) numbers[i] = ((Number) move[i + 2]).floatValue();
                moves.add(new Move((String) move[0], (String) move[1], numbers));
            }
        }
    }

    private enum Pass { SOLID, WINDOW, LAYER, GLOW }

    private final List<Part> roots = new ArrayList<>();
    private final int[][] swatches;
    private final boolean[] shines;
    private final float[][] layers;
    private final boolean windows;
    private final ResourceLocation texture, glow, windowBase, windowStars;

    private GrimoireShape(String id, Source source) {
        texture = ArcaneGrimoires.id("textures/entity/grimoire/" + id + ".png");
        glow = ArcaneGrimoires.id("textures/entity/grimoire/" + id + "_glow.png");
        windows = source.window != null;
        windowBase = ArcaneGrimoires.id("textures/entity/grimoire/window_" + source.window + ".png");
        windowStars = ArcaneGrimoires.id("textures/entity/grimoire/window_" + source.window + "_far.png");
        layers = source.layers == null ? new float[0][] : source.layers;
        swatches = new int[source.swatches.size()][];
        shines = new boolean[swatches.length];
        for (int i = 0; i < swatches.length; i++) {
            String letter = String.valueOf((char) ('A' + i));
            swatches[i] = source.swatches.get(letter);
            shines[i] = source.glow.contains(letter);
        }
        var named = new HashMap<String, Part>();
        for (var from : source.parts) {
            var part = new Part(from);
            named.put(from.name, part);
            if (from.parent == null) roots.add(part);
            else named.get(from.parent).children.add(part);
        }
    }

    static GrimoireShape of(String id) { return CACHE.computeIfAbsent(id, GrimoireShape::read); }

    /** After a change of resource packs. */
    static void forget() { CACHE.clear(); }

    static ResourceLocation path(String id) { return ArcaneGrimoires.id("grimoire/" + id + ".json"); }

    private static GrimoireShape read(String id) {
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(path(id))) {
            return new GrimoireShape(id, new Gson().fromJson(reader, Source.class));
        } catch (IOException error) {
            throw new UncheckedIOException("Grimoire shape " + id, error);
        }
    }

    ResourceLocation texture() { return texture; }

    /** flat is for screens, where everything is looked at along the same direction. */
    void render(PoseStack stack, MultiBufferSource buffers, Mood mood, float alpha, int light, boolean flat) {
        if (alpha < .01F) return;
        int opacity = Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24;
        // Each pass finishes before the next one asks for its buffer: they may share a single builder.
        var painter = new Painter(mood, flat);
        painter.run(stack, buffers.getBuffer(RenderType.entityTranslucent(texture)), Pass.SOLID, opacity | 0xFFFFFF, light, null);
        float power = alpha * Mth.lerp(mood.awake, .22F, 1) * (.82F + .18F * Mth.sin(mood.age * .11F));
        if (windows) {
            painter.run(stack, buffers.getBuffer(RenderType.entityTranslucent(windowBase)), Pass.WINDOW,
                    opacity | grey(Mth.lerp(mood.awake, .45F, 1)), LightTexture.FULL_BRIGHT, null);
            var far = buffers.getBuffer(RenderType.eyes(windowStars));
            for (var layer : layers) painter.run(stack, far, Pass.LAYER, 0xFF000000 | grey(power * layer[3]), LightTexture.FULL_BRIGHT, layer);
        }
        // This light is added to the picture, so its color, and not its opacity, is what fades.
        painter.run(stack, buffers.getBuffer(RenderType.eyes(glow)), Pass.GLOW,
                0xFF000000 | grey(power * (.62F + .38F * mood.energy)), LightTexture.FULL_BRIGHT, null);
    }

    private static int grey(float value) {
        int v = Math.round(255 * Mth.clamp(value, 0, 1));
        return v << 16 | v << 8 | v;
    }

    private static float noise(float x) { return Mth.frac(Mth.sin(x * 12.9898F) * 43758.547F); }

    private final class Painter {
        private final Mood mood;
        private final boolean flat;
        private VertexConsumer out;
        private Pass pass;
        private int color, light;
        private float[] layer;

        Painter(Mood mood, boolean flat) {
            this.mood = mood;
            this.flat = flat;
        }

        void run(PoseStack stack, VertexConsumer out, Pass pass, int color, int light, float[] layer) {
            this.out = out;
            this.pass = pass;
            this.color = color;
            this.light = light;
            this.layer = layer;
            for (var part : roots) draw(stack, part);
        }

        private void draw(PoseStack stack, Part part) {
            stack.pushPose();
            stack.translate(part.pivot[0] / 16, part.pivot[1] / 16, part.pivot[2] / 16);
            if (part.turn != null) {
                stack.mulPose(Axis.YP.rotation(part.turn[1]));
                stack.mulPose(Axis.XP.rotation(part.turn[0]));
                stack.mulPose(Axis.ZP.rotation(part.turn[2]));
            }
            boolean seen = true;
            for (var move : part.moves) seen &= move(stack, move);
            if (seen) {
                switch (pass) {
                    case SOLID -> {
                        for (var wrap : part.wraps) wrap(stack.last(), wrap);
                        for (var box : part.boxes) box(stack.last(), box, shines[(int) box[6]] && mood.awake > .3F ? LightTexture.FULL_BRIGHT : light);
                    }
                    case GLOW -> {
                        for (var wrap : part.wraps) wrap(stack.last(), wrap);
                        for (var box : part.boxes) if (shines[(int) box[6]]) box(stack.last(), box, light);
                    }
                    default -> { if (part.windows.length > 0) window(stack.last(), part.windows); }
                }
                for (var child : part.children) draw(stack, child);
            }
            stack.popPose();
        }

        /** False hides the part and all that hangs from it. */
        private boolean move(PoseStack stack, Move move) {
            var v = move.v;
            float age = mood.age;
            switch (move.kind) {
                case "swing" -> turn(stack, "y", v[0] * SWING * mood.opening);
                case "page" -> turn(stack, "y", (SWING - .06F) * mood.opening * Mth.clamp(mood.page, -1, 1));
                case "open" -> turn(stack, move.axis, v[0] * mood.opening);
                case "wake" -> turn(stack, move.axis, v[0] * mood.awake + v[1] * mood.energy);
                case "spin" -> turn(stack, move.axis, age * v[0] + mood.energy * v[1]);
                case "sway" -> turn(stack, move.axis, v[0] * Mth.sin(age * v[1] + v[2]));
                case "bob" -> shift(stack, move.axis, v[0] * Mth.sin(age * v[1] + v[2]) + v[3] * mood.energy);
                case "halo" -> {
                    // Follows the front cover, so it surrounds the closed book and also the open pages.
                    stack.translate(0, 0, Mth.lerp(mood.opening, .6F, -1.4F) / 16);
                    stack.mulPose(Axis.YP.rotation(Mth.HALF_PI * mood.opening));
                }
                case "orbit" -> {
                    stack.mulPose(Axis.XP.rotation(v[2] + age * v[3] + mood.energy * .8F));
                    stack.translate(0, -Mth.lerp(mood.opening, v[0], v[1]) / 16, 0);
                }
                case "rise" -> {
                    float t = Mth.frac(age / v[1] + v[2]), size = Mth.sin(Mth.PI * t);
                    if (size < .04F) return false;
                    stack.translate(0, -v[0] * t / 16, 0);
                    stack.scale(size, size, size);
                }
                case "flame" -> {
                    float tall = (.72F + .2F * Mth.sin(age * v[0] + v[1]) + .14F * Mth.sin(age * v[0] * 1.7F + v[1] * 2.3F)) * (.45F + .55F * mood.awake + .35F * mood.energy);
                    stack.scale(1, tall, 1);
                }
                case "grow" -> {
                    float size = Mth.clamp(mood.opening * 1.6F - .6F, 0, 1) * (1 + v[0] * mood.energy);
                    if (size < .02F) return false;
                    stack.scale(size, size, size);
                }
                case "pulse" -> {
                    float size = 1 + v[0] * Mth.sin(age * v[1] + v[2]) + v[3] * mood.energy;
                    stack.scale(size, size, size);
                }
                case "flicker" -> { return noise((float) Math.floor(age / v[0]) + v[1]) < v[2] * mood.awake + .35F * mood.energy; }
                default -> throw new IllegalStateException("Unknown movement: " + move.kind);
            }
            return true;
        }

        private static void turn(PoseStack stack, String axis, float angle) {
            stack.mulPose((switch (axis) { case "x" -> Axis.XP; case "y" -> Axis.YP; default -> Axis.ZP; }).rotation(angle));
        }

        private static void shift(PoseStack stack, String axis, float by) {
            by /= 16;
            stack.translate(axis.equals("x") ? by : 0, axis.equals("y") ? by : 0, axis.equals("z") ? by : 0);
        }

        private void box(PoseStack.Pose pose, float[] b, int light) {
            var swatch = swatches[(int) b[6]];
            float u = swatch[0] + Math.floorMod((int) b[7] * 7, 16) / 2F, v = swatch[1] + Math.floorMod((int) b[7] * 5, 14) / 2F;
            faces(pose, b, light, new float[][]{{u, v, b[5], b[4]}, {u, v, b[5], b[4]}, {u, v, b[3], b[4]}, {u, v, b[3], b[4]}, {u, v, b[3], b[5]}, {u, v, b[3], b[5]}});
        }

        private void wrap(PoseStack.Pose pose, float[] b) {
            float w = b[3], h = b[4], d = b[5], u = b[6], v = b[7];
            faces(pose, b, light, new float[][]{{u + d + w, v + d, d, h}, {u, v + d, d, h}, {u + d, v + d, w, h}, {u + d + w + d, v + d, w, h}, {u + d, v, w, d}, {u + d + w, v, w, d}});
        }

        /** The rectangles, as u, v, width and height, go in this order: +X, -X, +Z, -Z, -Y, +Y. On the covers u grows from the spine. */
        private void faces(PoseStack.Pose pose, float[] b, int light, float[][] uv) {
            float x = b[0] / 16, y = b[1] / 16, z = b[2] / 16, X = x + b[3] / 16, Y = y + b[4] / 16, Z = z + b[5] / 16;
            face(pose, light, uv[0], 1, 0, 0, X, y, z, X, y, Z, X, Y, Z, X, Y, z);
            face(pose, light, uv[1], -1, 0, 0, x, y, z, x, y, Z, x, Y, Z, x, Y, z);
            face(pose, light, uv[2], 0, 0, 1, x, y, Z, X, y, Z, X, Y, Z, x, Y, Z);
            face(pose, light, uv[3], 0, 0, -1, x, y, z, X, y, z, X, Y, z, x, Y, z);
            face(pose, light, uv[4], 0, -1, 0, x, y, z, X, y, z, X, y, Z, x, y, Z);
            face(pose, light, uv[5], 0, 1, 0, x, Y, z, X, Y, z, X, Y, Z, x, Y, Z);
        }

        /** Corners in the order (0,0), (1,0), (1,1), (0,1) of the texture. */
        private void face(PoseStack.Pose pose, int light, float[] r, float nx, float ny, float nz, float... p) {
            float u = r[0] * UNIT, v = r[1] * UNIT, U = (r[0] + r[2]) * UNIT, V = (r[1] + r[3]) * UNIT;
            // The light passes hide the back of a face, so every face turns its front outwards.
            float ax = p[3] - p[0], ay = p[4] - p[1], az = p[5] - p[2], bx = p[9] - p[0], by = p[10] - p[1], bz = p[11] - p[2];
            boolean outwards = (ay * bz - az * by) * nx + (az * bx - ax * bz) * ny + (ax * by - ay * bx) * nz > 0;
            for (int i = 0; i < 4; i++) {
                int corner = outwards ? i : 3 - i;
                out.addVertex(pose, p[corner * 3], p[corner * 3 + 1], p[corner * 3 + 2]).setColor(color)
                        .setUv(corner == 1 || corner == 2 ? U : u, corner > 1 ? V : v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
            }
        }

        /** Each layer lies some pixels behind the cover, and is placed from the eye, so it moves as real depth does. */
        private void window(PoseStack.Pose pose, float[][] holes) {
            var eye = new Matrix4f(pose.pose()).invert().transformPosition(new Vector3f(0, 0, flat ? 4000 : 0)).mul(16);
            float depth = pass == Pass.WINDOW ? 20 : layer[0], scale = pass == Pass.WINDOW ? 26 : layer[1];
            float drift = pass == Pass.WINDOW ? mood.age * .0006F : mood.age * layer[2];
            for (var h : holes) {
                float side = Math.signum(h[0]);
                if ((eye.x - h[0]) * side <= .01F) continue;
                float behind = depth / Math.abs(h[0] - eye.x);
                float[][] corners = {{h[1], h[2]}, {h[1], h[2] + h[4]}, {h[1] + h[3], h[2] + h[4]}, {h[1] + h[3], h[2]}};
                for (int i = 0; i < 4; i++) {
                    var c = corners[side > 0 ? 3 - i : i];
                    float v = c[0] + (c[0] - eye.y) * behind, u = c[1] + (c[1] - eye.z) * behind;
                    out.addVertex(pose, h[0] / 16, c[0] / 16, c[1] / 16).setColor(color).setUv(u / scale + drift, v / scale + drift * .6F)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, side, 0, 0);
                }
            }
        }
    }
}
