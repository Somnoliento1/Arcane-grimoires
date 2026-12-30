package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.Imbue;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.slf4j.LoggerFactory;

/**
 * Gravity that cannot be seen, only what it does to what is behind it: the gauntlet of Puño Soberano, the two halves of
 * Colapso Gravitacional Supremo that close around the enemies, and the waves of their blows. The gauntlet and the half were modelled
 * in Blender (planet/guantelete.json, collapse/valva.json). Everything here waits until the rest of the world, or the
 * hand, has been drawn, because it bends a copy of that picture. With a shader pack there is no such picture, and only the edges
 * of the gauntlet are drawn.
 */
public final class ForceView {
    /** One piece of the gauntlet. For every corner of its triangles: place in pixels of the arm, normal, and whether it is on an edge. */
    record Piece(String name, float from, float[] corners) {
        static final int SIZE = 7;
    }
    /** @param age since the gauntlet began to close @param gone from 0 to 1, how much of it has left @param burst whether it leaves in the blow */
    private record Held(Matrix4f pose, Matrix3f normal, float side, float slim, float age, float gone, boolean burst) {}
    /** One of the halves. @param pose from the file to the world @param size blocks that its radius measures @param tense from 0 to 1, how much it is pressing */
    private record Half(Matrix4f pose, Matrix3f normal, float size, float age, float gone, float tense) {}
    private record Lens(Vec3 at, float radius, float strength) {}
    private record Wave(Vec3 at, float radius, float life, float strength, int start) {}
    private enum Stage { NONE, WORLD, HAND }

    private static final int VIOLET = 0xAE78ED, PALE = 0xE6D2FF;
    /** The middle of the fist, in blocks down the arm, and how far around it things bend. */
    static final float FIST = 9.6F / 16, AROUND = .7F;
    /** Ticks that a piece takes to close. */
    private static final float CLOSE = 2.6F;
    private static final List<Held> HELD = new ArrayList<>();
    private static final List<Half> HALVES = new ArrayList<>();
    private static final List<Lens> LENSES = new ArrayList<>();
    private static final List<Wave> WAVES = new ArrayList<>();
    private static List<Piece> pieces, plates;
    private static ShaderInstance glass, lens;
    private static RenderTarget seen;
    private static Stage stage = Stage.NONE;
    private static BooleanSupplier pack;

    private ForceView() {}

    static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(ArcaneGrimoires.id("force_glass"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, shader -> glass = shader);
            context.register(ArcaneGrimoires.id("force_lens"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, shader -> lens = shader);
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(context -> {
            forgetFrame();
            stage = bends() ? Stage.WORLD : Stage.NONE;
        });
        WorldRenderEvents.LAST.register(context -> {
            var eye = context.camera().getPosition();
            float now = ArcaneScene.now() + context.tickCounter().getGameTimeDeltaPartialTick(true);
            WAVES.removeIf(wave -> now - wave.start > wave.life || wave.start - now > 40);
            if (stage == Stage.WORLD && (!HELD.isEmpty() || !HALVES.isEmpty() || !LENSES.isEmpty() || !WAVES.isEmpty())) {
                // With fabulous graphics everything has been put together in a picture without depth, which is still where the water was drawn.
                var water = context.worldRenderer().getTranslucentTarget();
                if (water != null) {
                    var main = Minecraft.getInstance().getMainRenderTarget();
                    main.copyDepthFrom(water);
                    main.bindWrite(false);
                }
                flush(WAVES.stream().filter(wave -> context.world().clip(new ClipContext(eye, wave.at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS).toList(), eye, now);
            }
            stage = Stage.NONE;
        });
    }

    /** Around the drawing of what the player has in its hands. */
    public static void hands(Runnable draw) {
        forgetFrame();
        stage = bends() ? Stage.HAND : Stage.NONE;
        try {
            draw.run();
            if (stage == Stage.HAND) { flush(List.of(), Vec3.ZERO, 0); }
        } finally { stage = Stage.NONE; }
    }

    /** Whether what is being drawn now is in the world, and not in a hand or in a menu. */
    static boolean inWorld() { return stage == Stage.WORLD && !ChronostasisGrade.capturing(); }

    private static void forgetFrame() {
        HELD.clear();
        HALVES.clear();
        LENSES.clear();
    }

    static void forget() { pieces = plates = null; }
    static void clear() { WAVES.clear(); }

    /** The air gives way from here outwards. @param radius in blocks @param life in ticks */
    static void wave(Vec3 at, float radius, float life, float strength) { WAVES.add(new Wave(at, radius, life, strength, ArcaneScene.now())); }

    /** Whether there is a picture to bend. */
    private static boolean bends() { return glass != null && lens != null && !shaderPack(); }

    private static boolean shaderPack() {
        if (pack == null) {
            pack = () -> false;
            if (FabricLoader.getInstance().isModLoaded("iris")) {
                try {
                    var type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    var iris = type.getMethod("getInstance").invoke(null);
                    var used = type.getMethod("isShaderPackInUse");
                    pack = () -> {
                        try { return (boolean) used.invoke(iris); }
                        catch (ReflectiveOperationException broken) { return true; }
                    };
                } catch (ReflectiveOperationException broken) { pack = () -> true; }
            }
        }
        return pack.getAsBoolean();
    }

    static List<Piece> pieces() {
        if (pieces == null) { pieces = load("planet/guantelete.json"); }
        return pieces;
    }

    /** One half of Colapso Gravitacional Supremo, the one on the -x side, with y backwards and z up, and a radius of 1. */
    static List<Piece> plates() {
        if (plates == null) { plates = load("collapse/valva.json"); }
        return plates;
    }

    private static List<Piece> load(String path) {
        return Minecraft.getInstance().getResourceManager().getResource(ArcaneGrimoires.id(path)).map(file -> {
            try (var reader = file.openAsReader()) { return read(reader); }
            catch (IOException | RuntimeException broken) {
                LoggerFactory.getLogger(ForceView.class).error("Could not read {}", path, broken);
                return List.<Piece>of();
            }
        }).orElse(List.of());
    }

    static List<Piece> read(Reader reader) {
        var list = new ArrayList<Piece>();
        for (var one : JsonParser.parseReader(reader).getAsJsonArray()) {
            var json = one.getAsJsonObject();
            JsonArray from = json.getAsJsonArray("v");
            var corners = new float[from.size()];
            for (int i = 0; i < corners.length; i++) { corners[i] = from.get(i).getAsFloat(); }
            list.add(new Piece(json.get("n").getAsString(), json.get("desde").getAsFloat(), corners));
        }
        return List.copyOf(list);
    }

    /**
     * The gauntlet, in the space of an arm: y down from the shoulder, in blocks.
     * @param age since it began to close @param gone from 0 to 1, how much of it has left
     */
    static void gauntlet(PoseStack stack, MultiBufferSource buffers, boolean right, boolean slim, float age, float gone, boolean burst) {
        if (ChronostasisGrade.capturing()) { return; }
        var last = stack.last();
        var held = new Held(new Matrix4f(last.pose()), new Matrix3f(last.normal()), right ? -1 : 1, slim ? .88F : 1, age, gone, burst);
        if (stage != Stage.NONE) { HELD.add(held); return; }
        // Nothing to bend: only what the edges give off.
        var out = buffers.getBuffer(RenderType.lightning());
        each(held, (corner, i, at, normal, there, flash) -> {
            var eye = new Vector3f(at).negate();
            float rim = eye.lengthSquared() < 1E-6F ? 0 : 1 - Math.abs(eye.normalize().dot(normal));
            float beat = Math.max(0, Mth.sin(corner[i + 1] / 16 * 9 - age * .28F));
            float alpha = there * Math.min(1, (.05F + .5F * rim * rim + corner[i + 6] * (.1F + .5F * beat)) * (1 + flash));
            int color = corner[i + 6] > .5F ? PALE : VIOLET;
            // The type draws quads, so the last corner of every triangle goes twice.
            for (int n = i / Piece.SIZE % 3 == 2 ? 2 : 1; n > 0; n--) { out.addVertex(at.x, at.y, at.z).setColor(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (alpha * 255)); }
        });
    }

    private interface Corner { void put(float[] corners, int i, Vector3f at, Vector3f normal, float there, float flash); }

    private static void each(Held held, Corner out) {
        var at = new Vector3f();
        var normal = new Vector3f();
        for (var piece : pieces()) {
            float closed = Mth.clamp((held.age - piece.from + CLOSE) / CLOSE, 0, 1);
            if (closed <= 0 || held.gone >= 1) { continue; }
            float open = (1 - closed) * (1 - closed) * .9F, leave = held.gone * (2 - held.gone);
            // With the blow it flies apart, and otherwise it just lets go.
            float size = 1 + open + leave * (held.burst ? .9F : .25F), there = closed * (1 - held.gone);
            float flash = held.age < piece.from ? closed : Math.max(0, 1 - (held.age - piece.from) / 4);
            var v = piece.corners;
            for (int i = 0; i < v.length; i += Piece.SIZE) {
                at.set(v[i] * held.side * held.slim * size / 16, (FIST * 16 + (v[i + 1] - FIST * 16) * (1 + (size - 1) * .5F)) / 16, v[i + 2] * size / 16).mulPosition(held.pose);
                normal.set(v[i + 3] * held.side, v[i + 4], v[i + 5]).mul(held.normal).normalize();
                out.put(v, i, at, normal, there, flash);
            }
        }
    }

    /**
     * One of the two halves of gravity.
     * @param aside to where its back is, `ahead` and `up` the other two sides of it, as long as it is in each direction
     * @param age since it began to appear @param gone from 0 to 1, how much of it has flown apart @param tense from 0 to 1
     */
    static void half(PoseStack stack, MultiBufferSource buffers, Vec3 middle, Vec3 aside, Vec3 ahead, Vec3 up, float age, float gone, float tense) {
        if (ChronostasisGrade.capturing() || gone >= 1) { return; }
        var last = stack.last();
        var turn = new Matrix3f(aside.scale(-1 / aside.length()).toVector3f(), ahead.scale(-1 / ahead.length()).toVector3f(), up.normalize().toVector3f());
        var pose = new Matrix4f(last.pose()).translate((float) middle.x, (float) middle.y, (float) middle.z).mul(new Matrix4f(turn)).scale((float) aside.length(), (float) ahead.length(), (float) up.length());
        var half = new Half(pose, new Matrix3f(last.normal()).mul(turn), (float) up.length(), age, gone, tense);
        if (stage != Stage.NONE) { HALVES.add(half); return; }
        var out = buffers.getBuffer(RenderType.lightning());
        each(half, (corner, i, at, normal, there, flash) -> {
            var eye = new Vector3f(at).negate();
            float rim = eye.lengthSquared() < 1E-6F ? 0 : 1 - Math.abs(eye.normalize().dot(normal));
            float alpha = there * Math.min(1, (.04F + .4F * rim * rim + corner[i + 6] * (.15F + .5F * tense)) * (1 + flash));
            int color = corner[i + 6] > .5F ? PALE : VIOLET;
            for (int n = i / Piece.SIZE % 3 == 2 ? 2 : 1; n > 0; n--) { out.addVertex(at.x, at.y, at.z).setColor(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (alpha * 255)); }
        });
    }

    /** What is always pulling towards a point, for this frame. */
    static void lens(Vec3 at, float radius, float strength) { if (stage == Stage.WORLD && !ChronostasisGrade.capturing()) { LENSES.add(new Lens(at, radius, strength)); } }

    private static void each(Half half, Corner out) {
        var at = new Vector3f();
        var normal = new Vector3f();
        for (var piece : plates()) {
            float closed = Mth.clamp((half.age - piece.from) / 4, 0, 1);
            if (closed <= 0) { continue; }
            // The plates arrive from behind, and in the end everyone goes its own way.
            float leave = half.gone * (2 - half.gone), open = (1 - closed) * (1 - closed), size = 1 + .35F * open + 1.1F * leave;
            float there = closed * (1 - half.gone), flash = Math.max(0, 1 - Math.abs(half.age - piece.from - 3) / 3) * .5F;
            var v = piece.corners;
            for (int i = 0; i < v.length; i += Piece.SIZE) {
                at.set(v[i] * size - .5F * open, v[i + 1] * size, v[i + 2] * size).mulPosition(half.pose);
                normal.set(v[i + 3], v[i + 4], v[i + 5]).mul(half.normal).normalize();
                out.put(v, i, at, normal, there, flash);
            }
        }
    }

    // --- Through a copy of what has been drawn ---

    private static void flush(List<Wave> waves, Vec3 eye, float now) {
        if (HELD.isEmpty() && HALVES.isEmpty() && LENSES.isEmpty() && waves.isEmpty()) { return; }
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        // The space around the hand first, and then the gauntlet through all of that.
        var out = begin(VertexFormat.Mode.QUADS);
        for (var held : HELD) {
            float there = Mth.clamp((held.age - 2) / 8, 0, 1) * (1 - held.gone);
            float tight = 1 + .06F * Mth.sin(held.age * .21F);
            disc(out, new Vector3f(0, FIST, 0).mulPosition(held.pose), AROUND * tight, there * .5F, 0);
        }
        for (var one : LENSES) { disc(out, one.at.subtract(eye).toVector3f(), one.radius, one.strength, 0); }
        draw(out, lens);
        if (!HELD.isEmpty() || !HALVES.isEmpty()) {
            RenderSystem.depthMask(true);
            var shell = begin(VertexFormat.Mode.TRIANGLES);
            for (var held : HELD) {
                each(held, (corner, i, at, normal, there, flash) -> {
                    shell.addVertex(at.x, at.y, at.z).setUv((corner[i] - corner[i + 2]) / 16, corner[i + 1] / 16)
                            .setColor(corner[i + 6], flash, 0, there).setNormal(normal.x, normal.y, normal.z);
                });
            }
            for (var half : HALVES) {
                each(half, (corner, i, at, normal, there, flash) -> {
                    float out_ = Mth.sqrt(corner[i + 1] * corner[i + 1] + corner[i + 2] * corner[i + 2]);
                    shell.addVertex(at.x, at.y, at.z).setUv((float) Mth.atan2(corner[i + 2], corner[i + 1]) * .4F, -out_ * 1.5F)
                            .setColor(corner[i + 6], Math.min(1, flash + .12F * half.tense), Math.min(1, half.size / 6), there).setNormal(normal.x, normal.y, normal.z);
                });
            }
            draw(shell, glass);
            RenderSystem.depthMask(false);
        }
        if (!waves.isEmpty()) {
            RenderSystem.disableDepthTest();
            var rings = begin(VertexFormat.Mode.QUADS);
            for (var wave : waves) {
                float t = Mth.clamp((now - wave.start) / wave.life, 0, 1), grown = 1 - .75F * (1 - t) * (1 - t) * (1 - t);
                disc(rings, wave.at.subtract(eye).toVector3f(), Math.max(.05F, wave.radius * grown), wave.strength * (1 - t) * (1 - t), 1);
            }
            draw(rings, lens);
            RenderSystem.enableDepthTest();
        }
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        forgetFrame();
    }

    private static BufferBuilder begin(VertexFormat.Mode mode) { return Tesselator.getInstance().begin(mode, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL); }

    private static void draw(BufferBuilder out, ShaderInstance shader) {
        var built = out.build();
        if (built == null) { return; }
        copy();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, seen.getColorTextureId());
        BufferUploader.drawWithShader(built);
    }

    /** A square that faces the camera. */
    private static void disc(BufferBuilder out, Vector3f middle, float radius, float strength, float wave) {
        var view = new Matrix3f(RenderSystem.getModelViewMatrix()).transpose();
        var right = new Vector3f(1, 0, 0).mul(view).mul(radius);
        var up = new Vector3f(0, 1, 0).mul(view).mul(radius);
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            out.addVertex(middle.x + right.x * c[0] + up.x * c[1], middle.y + right.y * c[0] + up.y * c[1], middle.z + right.z * c[0] + up.z * c[1]).setUv(c[0], c[1])
                    .setColor(0, 0, 0, Math.min(1, strength)).setNormal(wave, 0, 0);
        }
    }

    private static void copy() {
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (seen == null) {
            seen = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            seen.setFilterMode(GL11.GL_LINEAR);
        } else if (seen.width != main.width || seen.height != main.height) {
            seen.resize(main.width, main.height, Minecraft.ON_OSX);
            seen.setFilterMode(GL11.GL_LINEAR);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, seen.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, seen.width, seen.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(false);
    }

    // --- What falls towards the fist ---

    /** Specks of light that the fist pulls in, and a ring for every piece that closes. In the space of the arm. */
    static void pull(PoseStack stack, MultiBufferSource buffers, float age, float there) {
        if (there <= .01F || ChronostasisGrade.capturing()) { return; }
        var mesh = new ArcaneMesh(stack, buffers.getBuffer(RenderType.debugQuads()));
        var fist = new Vec3(0, FIST, 0);
        boolean closing = age < Imbue.TAKE + 1;
        int many = closing ? 16 : 7;
        // Next to the eyes everything is bigger.
        double near = stage == Stage.HAND ? .55 : 1;
        for (int i = 0; i < many; i++) {
            float span = (closing ? 6 : 13) + 4 * (float) noise(i + 3), run = age / span + (float) noise(i + 40);
            int turn = Mth.floor(run);
            float t = run - turn, far = (closing ? 1.5F : .8F) * (float) near;
            double angle = Math.TAU * noise(i * 31 + turn * 7), lean = 1.6 * noise(i * 17 + turn * 13) - .8;
            var out = new Vec3(Math.cos(angle) * Math.cos(lean), Math.sin(lean), Math.sin(angle) * Math.cos(lean));
            float alpha = there * Mth.sin(t * Mth.PI) * (closing ? .85F : .6F);
            mesh.cross(fist.add(fall(out, t, far)), fist.add(fall(out, Math.max(0, t - .13F), far)), (closing ? .016 : .011) * near, i % 3 == 0 ? VIOLET : PALE, alpha);
        }
        for (var entry : CLOSING.entrySet()) {
            float t = (age - entry.getKey() + 4.5F) / 4.5F;
            if (t <= 0 || t >= 1) { continue; }
            float in = t * t;
            mesh.ring(new Vec3(0, entry.getValue() / 16, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), (1.15 - .9 * in) * near + .27 * (1 - near) * in, age * .3, 28, (.02 + .03 * in) * near, t > .6F ? PALE : VIOLET, there * t * .85F);
        }
    }

    /** When each piece closes, in ticks, and where on the arm, in pixels. As in the Blender file. */
    static final Map<Float, Float> CLOSING = Map.of(7F, 9.6F, 9.5F, 6.6F, 12F, 4.6F);

    private static Vec3 fall(Vec3 out, float t, float far) {
        // Slow at first, and faster the closer it is, around the fist.
        double left = .17 + (far - .17) * (1 - t * t), turn = 1.5 * t * t;
        return new Vec3(out.x * Math.cos(turn) - out.z * Math.sin(turn), out.y, out.x * Math.sin(turn) + out.z * Math.cos(turn)).scale(left);
    }

    private static double noise(int n) {
        double wave = Math.sin(n * 12.9898) * 43758.5453;
        return wave - Math.floor(wave);
    }
}
