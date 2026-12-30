package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;
import java.util.function.ToDoubleFunction;

/**
 * Brush set shared by the techniques of Mareas Abisales: water with volume, a current that runs through it, foam in the
 * game's own pixels and the glow of the sea floor. A surface is any shape that a {@link Patch} describes. It is seen
 * through from the front and turns pale at its edges, like water does. Everything uses the game's own shaders, so it
 * also works with shader packs. The textures come from scripts/abyss_assets.py.
 */
final class AbyssWater {
    static final int ABYSS = 0x05203C, DEEP = 0x0A4576, TEAL = 0x1488B4, SHALLOW = 0x46CFE6, FOAM = 0xEAFDFF, THIN_FOAM = 0x86D8EA;
    /** The light of the creatures that live where the sun does not reach. */
    static final int LUMEN = 0x52FFDC, VIOLET = 0x9A7BFF;
    static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    static final double TURN = Math.PI * 2, GOLDEN = 2.39996323;
    /** Cells of the sprite atlas. */
    static final int BUBBLE = 0, DROP = 1, STAR = 2, BURST = 3, JELLY = 4, JELLY_SHUT = 5, VAPOUR = 6, RING = 7;
    private static final Vec3 SUN = new Vec3(.35, .86, .38).normalize();
    /** The highest opacity, of 255, that the shader of the game still throws away. */
    private static final int FAINT = 25;

    // The first pass only writes how far the water is, so that a solid body does not show its own insides.
    private static final RenderType DEPTH = RenderType.create("abyss_depth", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 65536, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.DEPTH_WRITE).createCompositeState(false));
    private static final RenderType SKIN = textured("abyss_skin", "abyss_current", false);
    private static final RenderType HIDE = textured("abyss_hide", "abyss_scales", false);
    private static final RenderType LACE = textured("abyss_lace", "abyss_lace", false);
    private static final RenderType PATCHES = textured("abyss_patches", "abyss_patches", false);
    private static final RenderType CAUSTICS = textured("abyss_caustics", "abyss_caustics", true);
    private static final RenderType SPRITES = textured("abyss_sprites", "abyss_sprites", false);
    private static final RenderType GLOWS = textured("abyss_glows", "abyss_sprites", true);
    private static final RenderType SEAL = textured("abyss_seal", "abyss_seal", false);
    private static final RenderType SEAL_LIGHT = textured("abyss_seal_light", "abyss_seal", true);
    private static final RenderType VAST_SEAL = textured("abyss_vast_seal", "abyss_vast_seal", false);
    private static final RenderType VAST_SEAL_LIGHT = textured("abyss_vast_seal_light", "abyss_vast_seal", true);
    private static MultiBufferSource.BufferSource buffers;

    private static RenderType textured(String name, String texture, boolean light) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 65536, false, false,
                RenderType.CompositeState.builder().setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(ArcaneGrimoires.id("textures/effect/" + texture + ".png"), false, false))
                        .setTransparencyState(light ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING).createCompositeState(false));
    }

    /** A point of a surface; both coordinates go from 0 to 1. */
    interface Patch { Vec3 at(double u, double v); }
    /** A value of a surface, such as its opacity. */
    interface Field { double at(double u, double v); }

    /**
     * How a surface looks.
     * @param deep colour where it is looked through, and {@code pale} the one of its edges
     * @param body opacity from the front, and {@code edge} the one of its edges
     * @param tileU how many times the texture is repeated, and {@code flowU} how much it runs per tick
     * @param light strength of the net of light that runs over it
     */
    record Look(int deep, int pale, double body, double edge, double tileU, double tileV, double flowU, double flowV, double light, boolean scaled) {
        Look tint(int from, int to) { return new Look(from, to, body, edge, tileU, tileV, flowU, flowV, light, scaled); }
        Look dense(double from, double to) { return new Look(deep, pale, from, to, tileU, tileV, flowU, flowV, light, scaled); }
        Look tile(double u, double v) { return new Look(deep, pale, body, edge, u, v, flowU, flowV, light, scaled); }
        Look flow(double u, double v) { return new Look(deep, pale, body, edge, tileU, tileV, u, v, light, scaled); }
        Look(int deep, int pale, double body, double edge, double tileU, double tileV, double flowU, double flowV, double light) {
            this(deep, pale, body, edge, tileU, tileV, flowU, flowV, light, false);
        }
        /** With the hide of the leviathan instead of the current. */
        Look scales() { return new Look(deep, pale, body, edge, tileU, tileV, flowU, flowV, light, true); }
        Look lit(double strength) { return new Look(deep, pale, body, edge, tileU, tileV, flowU, flowV, strength, scaled); }
    }

    static final Look WATER = new Look(DEEP, SHALLOW, .52, .92, 1, 1, 0, -.03, .5);

    final Vec3 eye;
    final double time;
    private final Matrix4f pose;
    private final VertexConsumer depth, skin, hide, lace, patches, caustics, sprites, glows, seal, sealLight, vastSeal, vastSealLight;
    private double day = 1;

    AbyssWater(PoseStack stack, Vec3 eye, double time) {
        if (buffers == null) {
            var fixed = new LinkedHashMap<RenderType, ByteBufferBuilder>();
            for (var type : new RenderType[]{DEPTH, SEAL, SEAL_LIGHT, VAST_SEAL, VAST_SEAL_LIGHT, SKIN, HIDE, CAUSTICS, PATCHES, LACE, SPRITES, GLOWS}) { fixed.put(type, new ByteBufferBuilder(65536)); }
            buffers = MultiBufferSource.immediateWithBuffers(fixed, new ByteBufferBuilder(256));
        }
        this.eye = eye;
        this.time = time;
        pose = new Matrix4f(stack.last().pose());
        depth = buffers.getBuffer(DEPTH);
        skin = buffers.getBuffer(SKIN);
        hide = buffers.getBuffer(HIDE);
        lace = buffers.getBuffer(LACE);
        patches = buffers.getBuffer(PATCHES);
        caustics = buffers.getBuffer(CAUSTICS);
        sprites = buffers.getBuffer(SPRITES);
        glows = buffers.getBuffer(GLOWS);
        seal = buffers.getBuffer(SEAL);
        sealLight = buffers.getBuffer(SEAL_LIGHT);
        vastSeal = buffers.getBuffer(VAST_SEAL);
        vastSealLight = buffers.getBuffer(VAST_SEAL_LIGHT);
    }

    /** For whatever is drawn on the pose of an entity or an arm: the viewer is worked out from the pose itself. */
    static AbyssWater local(PoseStack stack, double time) {
        var viewer = new Matrix4f(stack.last().pose()).invert().transformPosition(new Vector3f());
        return new AbyssWater(stack, new Vec3(viewer.x, viewer.y, viewer.z), time);
    }

    /** Whether this is seen through the eyes of that player, who has whatever leaves its hands on top of the camera. */
    static boolean through(int player) {
        var game = Minecraft.getInstance();
        return game.options.getCameraType().isFirstPerson() && game.getCameraEntity() != null && game.getCameraEntity().getId() == player;
    }

    /** Draws everything painted so far. */
    void finish() { buffers.endBatch(); }

    /** Takes the light of a place: water is not a lamp, although it never goes completely dark. */
    AbyssWater lightAt(Vec3 point) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) { return this; }
        var pos = BlockPos.containing(point);
        double sky = level.getBrightness(LightLayer.SKY, pos) / 15.0 * level.getSkyDarken(1);
        day = .42 + .58 * Math.max(sky, level.getBrightness(LightLayer.BLOCK, pos) / 15.0);
        return this;
    }

    // --- Small tools ---

    static double ease(double t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    static double out(double t) { t = 1 - Mth.clamp(t, 0, 1); return 1 - t * t * t; }
    static double in(double t) { t = Mth.clamp(t, 0, 1); return t * t; }
    /** From 0 up to 1 and back to 0. */
    static double hill(double t) { return t <= 0 || t >= 1 ? 0 : Math.sin(Math.PI * t); }
    static double noise(int seed) { double raw = Math.sin(seed * 127.1 + 31.7) * 43758.5453; return raw - Math.floor(raw); }
    static double signed(int seed) { return noise(seed) * 2 - 1; }
    static Vec3 side(Vec3 axis) { return axis.cross(Math.abs(axis.y) < .94 ? UP : EAST).normalize(); }
    static Vec3 around(Vec3 center, double radius, double angle) { return center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius); }

    private int shade(int color, double alpha) {
        int r = (int) ((color >> 16 & 255) * day), g = (int) ((color >> 8 & 255) * day), b = (int) ((color & 255) * day);
        return (int) (255 * Mth.clamp(alpha, 0, 1)) << 24 | r << 16 | g << 8 | b;
    }

    private static int light(int color, double alpha) { return (int) (255 * Mth.clamp(alpha, 0, 1)) << 24 | color; }

    /** The shader throws away what has less than a tenth of opacity, so a quad that never reaches it is not worth drawing. */
    private static boolean seen(int a, int b, int c, int d) { return (a >>> 24) > FAINT || (b >>> 24) > FAINT || (c >>> 24) > FAINT || (d >>> 24) > FAINT; }

    private void put(VertexConsumer out, Vec3 p, double u, double v, int argb) {
        out.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setUv((float) u, (float) v).setColor(argb);
    }

    // --- Surfaces ---

    void sheet(int columns, int rows, Patch patch, Look look, Field opacity) { sheet(columns, rows, patch, look, opacity, false); }

    /** @param solid whether it hides what it has behind of itself */
    void sheet(int columns, int rows, Patch patch, Look look, Field opacity, boolean solid) {
        var shown = new double[(columns + 1) * (rows + 1)];
        for (int j = 0; j <= rows; j++) { for (int i = 0; i <= columns; i++) { shown[j * (columns + 1) + i] = opacity.at(i / (double) columns, j / (double) rows); } }
        sheet(columns, rows, grid(columns, rows, patch), look, shown, solid);
    }

    /** With an opacity that depends on where each point is. */
    void sheet(int columns, int rows, Patch patch, Look look, ToDoubleFunction<Vec3> opacity, boolean solid) {
        var points = grid(columns, rows, patch);
        var shown = new double[points.length];
        for (int i = 0; i < points.length; i++) { shown[i] = opacity.applyAsDouble(points[i]); }
        sheet(columns, rows, points, look, shown, solid);
    }

    private static Vec3[] grid(int columns, int rows, Patch patch) {
        var points = new Vec3[(columns + 1) * (rows + 1)];
        for (int j = 0; j <= rows; j++) { for (int i = 0; i <= columns; i++) { points[j * (columns + 1) + i] = patch.at(i / (double) columns, j / (double) rows); } }
        return points;
    }

    private void sheet(int columns, int rows, Vec3[] points, Look look, double[] shown, boolean solid) {
        boolean closed = points[rows / 2 * (columns + 1)].distanceToSqr(points[rows / 2 * (columns + 1) + columns]) < 1e-6;
        int size = points.length;
        var colors = new int[size];
        var glints = new int[size];
        var facing = new double[size];
        for (int j = 0; j <= rows; j++) {
            for (int i = 0; i <= columns; i++) {
                int at = j * (columns + 1) + i;
                int left = i > 0 ? at - 1 : closed ? at + columns - 1 : at, right = i < columns ? at + 1 : closed ? at - columns + 1 : at;
                int low = j > 0 ? at - columns - 1 : at, high = j < rows ? at + columns + 1 : at;
                Vec3 l = points[left], r = points[right], d = points[low], h = points[high];
                double ax = r.x - l.x, ay = r.y - l.y, az = r.z - l.z, bx = h.x - d.x, by = h.y - d.y, bz = h.z - d.z;
                facing[at] = tone(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx, points[at], look, shown[at], colors, glints, at);
            }
        }
        // What is behind goes first, so that the front is painted over it.
        for (int turn = solid ? 1 : 0; turn < 2; turn++) {
            for (int j = 0; j < rows; j++) {
                for (int i = 0; i < columns; i++) {
                    int a = j * (columns + 1) + i, b = a + 1, c = b + columns + 1, d = c - 1;
                    if (shown[a] + shown[b] + shown[c] + shown[d] < .01 || !solid && (facing[a] + facing[b] + facing[c] + facing[d] > 0) != (turn == 1)) { continue; }
                    if (solid && shown[a] + shown[b] + shown[c] + shown[d] > 1.2) {
                        for (int k : new int[]{a, b, c, d}) { depth.addVertex(pose, (float) points[k].x, (float) points[k].y, (float) points[k].z).setColor(-1); }
                    }
                    if (seen(colors[a], colors[b], colors[c], colors[d])) { quad(look.scaled ? hide : skin, points, colors, a, b, c, d, i, j, columns, rows, look, 1); }
                    if (look.light > 0 && seen(glints[a], glints[b], glints[c], glints[d])) { quad(caustics, points, glints, a, b, c, d, i, j, columns, rows, look, -.62); }
                }
            }
        }
    }

    private void quad(VertexConsumer to, Vec3[] points, int[] colors, int a, int b, int c, int d, int i, int j, int columns, int rows, Look look, double pace) {
        double u0 = i * look.tileU / columns + look.flowU * time * pace, u1 = u0 + look.tileU / columns;
        double v0 = j * look.tileV / rows + look.flowV * time * Math.abs(pace), v1 = v0 + look.tileV / rows;
        put(to, points[a], u0, v0, colors[a]);
        put(to, points[b], u1, v0, colors[b]);
        put(to, points[c], u1, v1, colors[c]);
        put(to, points[d], u0, v1, colors[d]);
    }

    /** Foam over a surface: dense where v is 0 and torn where it is 1. */
    void lace(int columns, Patch patch, double tile, double flow, double alpha) {
        band(lace, columns, 1, patch, tile, flow, 1, 0, (u, v) -> alpha);
    }

    void lace(int columns, Patch patch, double tile, double flow, Field alpha) { band(lace, columns, 2, patch, tile, flow, 1, 0, alpha); }

    /** A thread of foam along a path, torn at both sides. {@code width} and {@code alpha} go along it. */
    void thread(DoubleFunction<Vec3> path, int steps, DoubleUnaryOperator width, double tile, double flow, DoubleUnaryOperator alpha) {
        var spine = new Vec3[steps + 1];
        var across = new Vec3[steps + 1];
        for (int i = 0; i <= steps; i++) {
            double u = i / (double) steps;
            Vec3 along = path.apply(Math.min(1, u + .01)).subtract(path.apply(Math.max(0, u - .01)));
            spine[i] = path.apply(u);
            Vec3 out = along.cross(eye.subtract(spine[i]));
            across[i] = out.lengthSqr() < 1e-10 ? Vec3.ZERO : out.scale(width.applyAsDouble(u) / out.length());
        }
        for (int side = -1; side < 2; side += 2) {
            int turn = side;
            band(lace, steps, 1, (u, v) -> {
                int i = (int) Math.round(u * steps);
                return v == 0 ? spine[i] : spine[i].add(across[i].scale(turn * v));
            }, tile, flow, 1, 0, (u, v) -> alpha.applyAsDouble(u));
        }
    }

    /** Where a model is and which way it looks: x is its left, y its top and z its front. */
    record Frame(Vec3 at, Vec3 x, Vec3 y, Vec3 z, double size) {
        static Frame of(Vec3 at, Vec3 forward, Vec3 up, double size) {
            Vec3 z = forward.normalize(), x = up.cross(z);
            x = x.lengthSqr() < 1e-6 ? side(z) : x.normalize();
            return new Frame(at, x, z.cross(x), z, size);
        }
        Vec3 way(double a, double b, double c) { return new Vec3(x.x * a + y.x * b + z.x * c, x.y * a + y.y * b + z.y * c, x.z * a + y.z * b + z.z * c); }
        Vec3 point(double a, double b, double c) { return at.add(way(a * size, b * size, c * size)); }
        /** Turned around its left side by an axis at (0, b, c); a positive angle looks up. */
        Frame nod(double b, double c, double angle) {
            double cos = Math.cos(angle), sin = Math.sin(angle);
            Vec3 newZ = way(0, sin, cos), newY = way(0, cos, -sin), pivot = point(0, b, c);
            return new Frame(pivot.subtract(newY.scale(b * size)).subtract(newZ.scale(c * size)), x, newY, newZ, size);
        }
        Frame roll(double angle) {
            double cos = Math.cos(angle), sin = Math.sin(angle);
            return new Frame(at, way(cos, sin, 0), way(-sin, cos, 0), z, size);
        }
    }

    /** Draws a part of an {@link AbyssModel}. Where {@code shown} is 0 there is nothing. */
    void model(float[] part, Frame frame, Look look, boolean mapped, ToDoubleFunction<Vec3> shown, boolean solid) {
        var points = new Vec3[4];
        var colors = new int[4];
        var glints = new int[4];
        var us = new double[4];
        var vs = new double[4];
        for (int quad = 0; quad < part.length; quad += 32) {
            double sum = 0, nx = Math.abs(part[quad + 3]), ny = Math.abs(part[quad + 4]), nz = Math.abs(part[quad + 5]);
            for (int k = 0; k < 4; k++) {
                int i = quad + k * 8;
                points[k] = frame.point(part[i], part[i + 1], part[i + 2]);
                double alpha = shown.applyAsDouble(points[k]);
                sum += alpha;
                Vec3 normal = frame.way(part[i + 3], part[i + 4], part[i + 5]);
                tone(normal.x, normal.y, normal.z, points[k], look, alpha, colors, glints, k);
                us[k] = mapped ? part[i + 6] : nx > ny && nx > nz ? part[i + 2] : part[i];
                vs[k] = mapped ? part[i + 7] : ny > nx && ny > nz ? part[i + 2] : part[i + 1];
            }
            if (sum < .01) { continue; }
            if (solid && sum > 1.6) { for (Vec3 p : points) { depth.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(-1); } }
            for (int k = 0; k < 4 && seen(colors[0], colors[1], colors[2], colors[3]); k++) { put(look.scaled ? hide : skin, points[k], us[k] * look.tileU + look.flowU * time, vs[k] * look.tileV + look.flowV * time, colors[k]); }
            if (look.light > 0 && seen(glints[0], glints[1], glints[2], glints[3])) {
                for (int k = 0; k < 4; k++) { put(caustics, points[k], us[k] * look.tileU - look.flowU * time * .62, vs[k] * look.tileV + look.flowV * time * .62, glints[k]); }
            }
        }
    }

    /**
     * Colour of a point of the water by where it is seen from. Returns how much it faces the viewer. It runs for every
     * point of every frame, so it makes no objects. The normal comes in any length; without one it faces the viewer.
     */
    private double tone(double nx, double ny, double nz, Vec3 point, Look look, double shown, int[] colors, int[] glints, int at) {
        double vx = eye.x - point.x, vy = eye.y - point.y, vz = eye.z - point.z, far = Math.max(1e-6, Math.sqrt(vx * vx + vy * vy + vz * vz));
        vx /= far;
        vy /= far;
        vz /= far;
        double size = Math.sqrt(nx * nx + ny * ny + nz * nz), toward = size < 1e-6 ? 1 : (nx * vx + ny * vy + nz * vz) / size;
        double turn = toward < 0 ? -1 / size : 1 / size, edge = 1 - Math.min(1, Math.abs(toward)), half = Math.sqrt(edge);
        // To the power of 1.75.
        double rim = edge * half * Math.sqrt(half);
        nx = size < 1e-6 ? vx : nx * turn;
        ny = size < 1e-6 ? vy : ny * turn;
        nz = size < 1e-6 ? vz : nz * turn;
        double hx = SUN.x + vx, hy = SUN.y + vy, hz = SUN.z + vz;
        double shine = Math.max(0, (nx * hx + ny * hy + nz * hz) / Math.max(1e-6, Math.sqrt(hx * hx + hy * hy + hz * hz)));
        // To the power of 26.
        double two = shine * shine, eight = two * two * two * two;
        shine = eight * eight * eight * two;
        int color = VolumeMesh.blend(look.deep, look.pale, Mth.clamp(rim * .95 + .22 * (ny * .5 + .5), 0, 1));
        color = VolumeMesh.blend(color, FOAM, Mth.clamp(shine * .8 + Math.max(0, rim - .72) * 1.3, 0, 1));
        colors[at] = shade(color, shown * Mth.clamp(Mth.lerp(rim, look.body, look.edge) + shine * .4, 0, 1));
        glints[at] = light(VolumeMesh.blend(look.pale, LUMEN, .25), shown * look.light * day * (.25 + .45 * (1 - rim)));
        return toward;
    }

    /** Flecks that float over a surface. */
    void flecks(int columns, int rows, Patch patch, double tileU, double tileV, double flowU, double flowV, Field alpha) {
        var points = grid(columns, rows, patch);
        var colors = new int[points.length];
        for (int j = 0; j <= rows; j++) { for (int i = 0; i <= columns; i++) { colors[j * (columns + 1) + i] = shade(FOAM, alpha.at(i / (double) columns, j / (double) rows)); } }
        strips(patches, columns, rows, points, colors, tileU, flowU * time, flowV * time, tileV + flowV * time);
    }

    /** White where it is thick; where it tears it lets the water through. */
    private void band(VertexConsumer to, int columns, int rows, Patch patch, double tile, double flow, double from, double end, Field alpha) {
        var points = grid(columns, rows, patch);
        var colors = new int[points.length];
        for (int j = 0; j <= rows; j++) {
            for (int i = 0; i <= columns; i++) {
                int at = j * (columns + 1) + i;
                double v = j / (double) rows;
                // Foam against the camera would be a white patch over the whole view.
                double dense = alpha.at(i / (double) columns, v) * ease((points[at].distanceTo(eye) - .25) / .55);
                colors[at] = shade(VolumeMesh.blend(THIN_FOAM, FOAM, Mth.clamp((1 - v * .85) * (.35 + dense), 0, 1)), dense);
            }
        }
        strips(to, columns, rows, points, colors, tile, flow * time, from, end);
    }

    private void strips(VertexConsumer to, int columns, int rows, Vec3[] points, int[] colors, double tile, double run, double from, double end) {
        for (int j = 0; j < rows; j++) {
            double v0 = Mth.lerp(j / (double) rows, from, end), v1 = Mth.lerp((j + 1) / (double) rows, from, end);
            for (int i = 0; i < columns; i++) {
                int a = j * (columns + 1) + i, b = a + 1, c = b + columns + 1, d = c - 1;
                if (!seen(colors[a], colors[b], colors[c], colors[d])) { continue; }
                double u0 = i * tile / columns + run, u1 = (i + 1) * tile / columns + run;
                put(to, points[a], u0, v0, colors[a]);
                put(to, points[b], u1, v0, colors[b]);
                put(to, points[c], u1, v1, colors[c]);
                put(to, points[d], u0, v1, colors[d]);
            }
        }
    }

    /** Water that runs along a path. */
    void stream(DoubleFunction<Vec3> path, int rows, int sides, DoubleUnaryOperator radius, Look look, DoubleUnaryOperator opacity, boolean solid) {
        var spine = new Vec3[rows + 1][];
        Vec3 across = null;
        for (int j = 0; j <= rows; j++) {
            double t = j / (double) rows;
            Vec3 axis = path.apply(Math.min(1, t + .01)).subtract(path.apply(Math.max(0, t - .01))).normalize();
            // Carried along the path, so that it does not twist.
            across = across == null ? side(axis) : across.subtract(axis.scale(across.dot(axis))).normalize();
            if (across.lengthSqr() < .5) { across = side(axis); }
            spine[j] = new Vec3[]{path.apply(t), across, axis.cross(across)};
        }
        sheet(sides, rows, (u, v) -> {
            var row = spine[(int) Math.round(v * rows)];
            double r = radius.applyAsDouble(v), a = u * TURN;
            return row[0].add(row[1].scale(Math.cos(a) * r)).add(row[2].scale(Math.sin(a) * r));
        }, look, (u, v) -> opacity.applyAsDouble(v), solid);
    }

    /** A drop of any size that trembles like jelly. */
    void blob(Vec3 center, double wide, double tall, double wobble, int seed, int detail, Look look, double alpha) {
        blob(center, wide, tall, wobble, seed, detail, look, (u, v) -> alpha);
    }

    void blob(Vec3 center, double wide, double tall, double wobble, int seed, int detail, Look look, Field shown) {
        double alpha = shown.at(.5, .7);
        double t = time * .16 + seed * 1.7;
        sheet(detail * 2, detail, (u, v) -> {
            double a = u * TURN, b = (v - .5) * Math.PI, c = Math.cos(b), s = Math.sin(b);
            double swell = 1 + wobble * (.5 * Math.sin(2 * a + t * 1.3) * c * c + .4 * Math.sin(3 * b + t * 1.9) * c + .35 * Math.cos(3 * a - t * 1.6 + 2 * b) * c * c);
            return center.add(Math.cos(a) * c * wide * swell, s * tall * swell, Math.sin(a) * c * wide * swell);
        }, look, shown, false);
        // The window of light that every bubble has.
        Vec3 view = eye.subtract(center).normalize(), x = side(view), y = x.cross(view);
        Vec3 spot = center.add(x.scale(-wide * .42)).add(y.scale(tall * .5)).add(view.scale(wide * .72));
        for (int i = 0; i < 2; i++) {
            Vec3 at = spot.add(x.scale(i * wide * .24)).add(y.scale(i * tall * .13));
            plate(sprites, at, x, y, wide * (i == 0 ? .10 : .05), wide * (i == 0 ? .14 : .05), STAR, shade(0xFFFFFF, alpha * .95));
        }
    }

    // --- Sprites ---

    private void plate(VertexConsumer to, Vec3 at, Vec3 x, Vec3 y, double wide, double tall, int cell, int argb) {
        double u = cell % 4 / 4.0, v = cell / 4 / 2.0;
        Vec3 a = x.scale(wide), b = y.scale(tall);
        put(to, at.subtract(a).add(b), u, v, argb);
        put(to, at.add(a).add(b), u + .25, v, argb);
        put(to, at.add(a).subtract(b), u + .25, v + .5, argb);
        put(to, at.subtract(a).subtract(b), u, v + .5, argb);
    }

    private double near(Vec3 at, double size) { return ease((at.distanceTo(eye) - .55) / (.8 + size * 2)); }

    /** A picture that always faces the viewer. */
    void sprite(Vec3 at, double size, int cell, int color, double alpha) {
        alpha *= near(at, size);
        if (alpha * 255 <= FAINT || size < .004) { return; }
        Vec3 view = eye.subtract(at).normalize(), x = side(view).scale(-1), y = view.cross(x);
        plate(sprites, at, x, y, size, size, cell, shade(color, alpha));
    }

    /** The same, but it gives off light. */
    void glow(Vec3 at, double size, int color, double alpha) { glow(at, size, STAR, color, alpha); }

    void glow(Vec3 at, double size, int cell, int color, double alpha) {
        alpha *= near(at, size);
        if (alpha * 255 <= FAINT || size < .004) { return; }
        Vec3 view = eye.subtract(at).normalize(), x = side(view).scale(-1), y = view.cross(x);
        plate(glows, at, x, y, size, size, cell, light(color, alpha));
    }

    /** Lies on a surface instead of facing the viewer. */
    void decal(Vec3 at, Vec3 x, Vec3 y, double size, int cell, int color, double alpha, boolean lit) {
        if (alpha * 255 <= FAINT || size < .01) { return; }
        plate(lit ? glows : sprites, at, x, y, size, size, cell, lit ? light(color, alpha) : shade(color, alpha));
    }

    /** The circle of the grimoire. It is pigment and light at once, to be seen by day and by night. The big ones have more in them. */
    void seal(Vec3 at, Vec3 x, Vec3 y, double size, double spin, double alpha) {
        if (alpha < .01 || size < .02) { return; }
        Vec3 a = x.scale(Math.cos(spin) * size).add(y.scale(Math.sin(spin) * size)), b = x.scale(-Math.sin(spin) * size).add(y.scale(Math.cos(spin) * size));
        for (int layer = 0; layer < 2; layer++) {
            var to = size > 5 ? layer == 0 ? vastSeal : vastSealLight : layer == 0 ? seal : sealLight;
            int argb = layer == 0 ? light(TEAL, alpha * .85) : light(LUMEN, alpha * .62);
            put(to, at.subtract(a).add(b), 0, 0, argb);
            put(to, at.add(a).add(b), 1, 0, argb);
            put(to, at.add(a).subtract(b), 1, 1, argb);
            put(to, at.subtract(a).subtract(b), 0, 1, argb);
        }
    }

    // --- Splashes ---

    /** Drops thrown from a point that fall again. {@code age} in ticks. */
    void spray(Vec3 from, Vec3 normal, int count, double speed, double spread, double age, double life, double size, int seed) {
        if (age < 0 || age >= life) { return; }
        Vec3 x = side(normal), y = normal.cross(x);
        for (int i = 0; i < count; i++) {
            int id = seed * 71 + i * 13;
            double a = noise(id) * TURN, wide = spread * Math.sqrt(noise(id + 1)), fast = speed * (.55 + .6 * noise(id + 2)), end = life * (.6 + .4 * noise(id + 4));
            if (age >= end) { continue; }
            Vec3 way = normal.add(x.scale(Math.cos(a) * wide)).add(y.scale(Math.sin(a) * wide)).normalize().scale(fast);
            Vec3 at = from.add(way.scale(age * (1 - .012 * age))).add(0, -.021 * age * age, 0);
            sprite(at, size * (.5 + noise(id + 3)) * (1 - .5 * age / end), DROP, i % 4 == 0 ? FOAM : i % 3 == 0 ? TEAL : SHALLOW, 1.2 * (1 - in(age / end)));
        }
    }

    /** The crown that something leaves when it hits the water. */
    void crown(Vec3 at, Vec3 normal, double radius, double height, double age, double life, int seed, double alpha) {
        double t = age / life;
        if (t <= 0 || t >= 1) { return; }
        Vec3 x = side(normal), y = normal.cross(x);
        double open = radius * (.28 + .72 * out(t * 1.25)), tall = height * Math.sin(Math.PI * Math.pow(t, .62)), fade = alpha * (1 - in((t - .45) / .55));
        int points = Mth.clamp((int) (6 + radius * 1.3), 7, 18);
        // Fingers of water, each one with its own height.
        DoubleUnaryOperator finger = u -> {
            double place = (u - Math.floor(u)) * points;
            return Math.pow(Math.sin(Math.PI * Mth.frac(place)), 1.5) * (.35 + .65 * noise(seed * 13 + (int) place));
        };
        Patch wall = (u, v) -> {
            double a = u * TURN, tip = finger.applyAsDouble(u);
            double r = open * (.70 + .20 * v + (.22 + .16 * tip) * v * v * v * (1 + t)) * (1 + .04 * Math.sin(a * 5 + seed));
            return at.add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r)).add(normal.scale(tall * v * (.56 + .08 * Math.sin(a * 2 + seed) + .44 * tip)));
        };
        int columns = Mth.clamp(points * 8, 56, 144);
        double tile = Math.max(3, Math.round(open * 2.4)), rim = Mth.clamp(.40 / Math.max(.3, tall), .07, .38);
        sheet(columns, 7, wall, WATER.tile(Math.max(2, Math.round(open * 1.6)), Math.max(.5, tall * .6)).flow(0, .06).dense(.42, .85), (u, v) -> fade * (1 - .55 * v * v));
        // Foam on the rim, torn towards the water and towards the air, and around the foot.
        lace(columns, (u, v) -> wall.at(u, 1 - rim * v), tile, 0, (u, v) -> fade * .95);
        lace(columns, (u, v) -> wall.at(u, 1 + rim * .55 * v), tile, 0, (u, v) -> fade * .8);
        lace(columns, (u, v) -> wall.at(u, .02 + Math.min(.3, rim * 1.2) * v), tile, .01, (u, v) -> fade * (.55 - .35 * v));
        flecks(columns / 2, 2, (u, v) -> wall.at(u, .08 + .86 * v), points, Math.max(1, Math.round(tall * .5)), 0, .04, (u, v) -> fade * .55 * v);
        for (int i = 0; i < points * 2; i++) {
            // What the tips let go, and a little more from anywhere else.
            double u = i % 2 == 0 ? (i / 2 + .5) / points : noise(seed + i), lift = .06 + .30 * noise(seed + i * 3) * t;
            sprite(wall.at(u, 1.02 + lift), (.035 + .022 * radius) * (.6 + noise(i + 11)), i % 3 == 0 ? BUBBLE : DROP, i % 2 == 0 ? FOAM : SHALLOW, fade);
        }
        spray(at.add(normal.scale(tall * .5)), normal, (int) (10 + radius * 5), .16 + height * .085, .9 + .1 * radius, age, life * 1.15, .035 + .012 * radius, seed);
    }

    /** A bubble that breaks: the film opens from the top and rolls down, and the water that it was falls. */
    void pop(Vec3 center, double wide, double tall, double age, double life, int seed, Look look) {
        double t = age / life;
        if (t < 0 || t >= 1) { return; }
        double grown = 1 + .12 * out(t * 3), line = 1.12 - 1.35 * ease(t * 1.35);
        DoubleUnaryOperator edge = u -> line + .08 * Math.sin(u * TURN * 3 + seed) + .05 * Math.sin(u * TURN * 7 - seed * 2);
        Patch film = (u, v) -> {
            double a = u * TURN, b = (Mth.clamp(v, 0, 1) - .5) * Math.PI;
            return center.add(Math.cos(a) * Math.cos(b) * wide * grown, Math.sin(b) * tall * grown - .5 * tall * t * t, Math.sin(a) * Math.cos(b) * wide * grown);
        };
        sheet(28, 14, film, look, (u, v) -> (1 - t * .5) * ease((edge.applyAsDouble(u) - v) * 10));
        for (int half = -1; half < 2; half += 2) {
            int turn = half;
            lace(42, (u, v) -> film.at(u, edge.applyAsDouble(u) + v * (turn > 0 ? .05 : -.12)), Math.max(4, Math.round(wide * 5)), 0, (u, v) -> {
                double at = edge.applyAsDouble(u);
                return (1 - t) * Math.min(1, Math.max(0, Math.min(at, 1 - at)) * 12);
            });
        }
        int drops = (int) (16 + wide * 16);
        for (int i = 0; i < drops; i++) {
            int id = seed * 53 + i * 7;
            double a = noise(id) * TURN, s = signed(id + 1), c = Math.sqrt(1 - s * s), fast = (.05 + .09 * noise(id + 2)) * (.6 + wide * .5), end = life * (.65 + .35 * noise(id + 3));
            if (age >= end) { continue; }
            Vec3 way = new Vec3(Math.cos(a) * c, s, Math.sin(a) * c);
            Vec3 at = center.add(way.x * wide, way.y * tall, way.z * wide).add(way.scale(fast * age * (1 - .03 * age))).add(0, -.022 * age * age, 0);
            sprite(at, (.045 + .035 * wide) * (.5 + noise(id + 4)) * (1 - .4 * age / end), i % 3 == 0 ? BUBBLE : DROP, i % 2 == 0 ? FOAM : SHALLOW, 1.2 * (1 - in(age / end)));
        }
    }

    /** A column that shoots out of the ground and breaks at the top. */
    void spout(Vec3 floor, double wide, double tall, double age, double fade, int seed) {
        if (tall < .2 || fade < .01) { return; }
        // Heavy at the foot, thin in the middle and round where it opens.
        DoubleUnaryOperator girth = v -> wide * (1.3 - .80 * ease(v * 1.7) + 1.05 * Math.exp(-Math.pow((v - .86) / .12, 2))) * Math.sqrt(Math.max(0, 1 - Math.pow(v, 16)));
        Patch skin = (u, v) -> {
            double a = u * TURN + v * 2.4 + age * .16, ridge = 1 + .11 * Math.sin(u * TURN * 4 + v * 9 - age * .7) + .06 * Math.sin(u * TURN * 7 - v * 15 + age * .5);
            double sway = wide * .35 * v * v;
            return around(floor.add(Math.cos(age * .3 + seed) * sway, tall * v, Math.sin(age * .3 + seed) * sway), girth.applyAsDouble(Mth.clamp(v, 0, 1)) * ridge, a);
        };
        sheet(26, 20, skin, WATER.tile(Math.max(3, Math.round(wide * 4)), Math.max(2, tall * .5)).flow(0, -.24).dense(.60, .96).lit(.85), (u, v) -> fade);
        // Foam climbs with the water and gathers where it opens.
        for (int lane = 0; lane < 5; lane++) {
            double phase = lane / 5.0;
            thread(p -> skin.at(phase + p * .35, p * .84), 16, p -> wide * (.10 + .10 * p), Math.max(3, tall * .4), -.2, p -> fade * .8 * Math.min(1, p * 5));
        }
        lace(48, (u, v) -> skin.at(u, .80 - .22 * v * (1 + .4 * Math.sin(u * TURN * 5 + seed))), Math.max(6, Math.round(wide * 9)), .02, (u, v) -> fade * .95);
        lace(48, (u, v) -> skin.at(u, .80 + .185 * v), Math.max(6, Math.round(wide * 9)), .02, (u, v) -> fade * .95);
        for (int i = 0; i < 46; i++) {
            int id = seed * 31 + i * 5;
            double p = Mth.frac(age * .055 * (.7 + .6 * noise(id)) + noise(id + 1)), a = noise(id + 2) * TURN + age * .05;
            Vec3 at = around(floor.add(0, tall * .88 + tall * (.34 * p - .85 * p * p), 0), wide * (1.1 + 2.6 * p * (.5 + noise(id + 3))), a);
            sprite(at, wide * (.07 + .12 * noise(id + 4)), i % 4 == 0 ? BUBBLE : DROP, i % 2 == 0 ? FOAM : SHALLOW, fade * (1 - p) * 1.4);
        }
        for (int i = 0; i < 5; i++) { sprite(skin.at(i / 5.0, .88), wide * (.9 + .5 * noise(i + seed)), VAPOUR, FOAM, fade * .45); }
    }

    /** Foam that runs away over the ground. */
    void ripple(Vec3 at, Vec3 normal, double radius, double width, double alpha) {
        if (alpha < .02 || radius < .02) { return; }
        Vec3 x = side(normal), y = normal.cross(x);
        int columns = Mth.clamp((int) (radius * 9), 20, 96);
        double tile = Math.max(3, Math.round(radius * 2.2)), odd = radius * 1.7;
        // Dense in the middle and torn at both sides, on a circle that no compass has drawn.
        for (int half = 0; half < 2; half++) {
            double reach = half == 0 ? width * .38 : -width;
            lace(columns, (u, v) -> {
                double a = u * TURN, shake = 1 + .022 * Math.sin(a * 5 + odd) + .016 * Math.sin(a * 9 - odd * 2);
                double r = Math.max(0, radius * shake + reach * v * (.75 + .35 * Math.sin(a * 7 + odd)));
                return at.add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r));
            }, tile, 0, (u, v) -> alpha * (1 - .6 * v) * (.62 + .38 * Math.sin(u * TURN * 3 + odd * 1.3)));
        }
    }

    /** Bubbles that go up inside of something. */
    void bubbles(Vec3 base, double radius, double height, int count, double pace, double size, int seed, double alpha) {
        for (int i = 0; i < count; i++) {
            int id = seed * 37 + i * 11;
            double t = Mth.frac(time * pace * (.7 + .6 * noise(id)) + noise(id + 1)), a = noise(id + 2) * TURN + time * .03 * signed(id + 3);
            double r = radius * Math.sqrt(noise(id + 4)) + .06 * Math.sin(time * .2 + i * 2.1);
            sprite(around(base.add(0, t * height, 0), r, a), size * (.45 + .8 * noise(id + 5)), BUBBLE, 0xFFFFFF, alpha * Math.min(1, hill(t) * 2.4));
        }
    }
}
