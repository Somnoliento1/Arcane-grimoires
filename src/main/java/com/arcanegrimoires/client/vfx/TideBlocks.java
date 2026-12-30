package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.AbyssWater.Frame;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.function.UnaryOperator;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;

/**
 * Brush set of the techniques of Mareas Abisales that are built like the game itself: cubes with the water of the game on
 * them, sixteen pixels to a block, foam in whole pixels, and shapes that change by whole cubes a few times per second.
 * Ráfaga Abisal and Manto de Neblina use {@link AbyssWater} instead. The pictures come from scripts/tide_blocks.py.
 */
final class TideBlocks {
    static final int NIGHT = 0x17489C, SEA = 0x2C78E4, CLEAR = 0x6CC4FF, WHITE = 0xFFFFFF, MINT = 0x7DFFE6;
    /** Cells of the sheet of particles. */
    static final int BUBBLE = 0, SPLASH = 1, POP = 3, SPARK = 6, SMALL_BUBBLE = 7;

    private static final RenderType BLOCKS = RenderType.create("tide_blocks", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 262144, false, true,
            RenderType.CompositeState.builder().setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(RenderStateShard.BLOCK_SHEET_MIPPED).setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING).createCompositeState(false));
    private static final RenderType LEVIATHAN = RenderType.entityTranslucent(ArcaneGrimoires.id("textures/entity/leviatan.png")),
            BOARD = RenderType.entityTranslucent(ArcaneGrimoires.id("textures/entity/tabla.png"));
    private static MultiBufferSource.BufferSource buffers;

    /** A picture of the block atlas. {@code frames} of 16 pixels lie one under the other. */
    enum Tile {
        STILL("minecraft", "water_still", 16, 1), FLOW("minecraft", "water_flow", 32, 1), FOAM(ArcaneGrimoires.ID, "tide_foam", 16, 4),
        SPRAY(ArcaneGrimoires.ID, "tide_spray", 16, 4), FILM(ArcaneGrimoires.ID, "tide_film", 16, 4), LIGHT(ArcaneGrimoires.ID, "tide_light", 16, 1);
        final ResourceLocation id;
        final int wide, frames;
        Tile(String space, String name, int wide, int frames) {
            id = ResourceLocation.fromNamespaceAndPath(space, "block/" + name);
            this.wide = wide;
            this.frames = frames;
        }
    }
    private static final Tile[] TILES = Tile.values();

    /**
     * What a cube is made of.
     * @param lit whether it shines in the dark, and {@code inside} whether its far faces are seen through it
     */
    record Skin(Tile side, Tile top, int color, double alpha, boolean lit, boolean inside) {
        Skin tint(int to) { return new Skin(side, top, to, alpha, lit, inside); }
        Skin fade(double by) { return by >= 1 ? this : new Skin(side, top, color, alpha * Math.max(0, by), lit, inside); }
        Skin hollow() { return new Skin(side, top, color, alpha, lit, true); }
    }
    static final Skin WATER = new Skin(Tile.FLOW, Tile.STILL, SEA, 1, false, false), DARK = WATER.tint(NIGHT), PALE = WATER.tint(CLEAR),
            FOAM = new Skin(Tile.FOAM, Tile.FOAM, WHITE, 1, false, false), SPRAY = new Skin(Tile.SPRAY, Tile.SPRAY, WHITE, 1, false, false),
            FILM = new Skin(Tile.FILM, Tile.FILM, 0x9AD4FF, 1, false, true), LIGHT = new Skin(Tile.LIGHT, Tile.LIGHT, MINT, 1, true, false);

    /** What fills each cell of a grid; null is air. */
    interface Fill { Skin at(int x, int y, int z); }

    final Vec3 eye;
    final double time;
    private final Matrix4f pose;
    private final VertexConsumer out, leviathan, board;
    private final TextureAtlasSprite[] sprites = new TextureAtlasSprite[TILES.length];
    private final TextureAtlasSprite particles, seal, vastSeal;
    private double day = 1;
    private int light = LightTexture.FULL_BRIGHT;

    TideBlocks(PoseStack stack, Vec3 eye, double time) {
        if (buffers == null) {
            var fixed = new LinkedHashMap<RenderType, ByteBufferBuilder>();
            // What is solid goes first, to be seen through the water.
            for (var type : new RenderType[]{BOARD, LEVIATHAN, BLOCKS}) { fixed.put(type, new ByteBufferBuilder(65536)); }
            buffers = MultiBufferSource.immediateWithBuffers(fixed, new ByteBufferBuilder(256));
        }
        this.eye = eye;
        this.time = time;
        pose = new Matrix4f(stack.last().pose());
        board = buffers.getBuffer(BOARD);
        leviathan = buffers.getBuffer(LEVIATHAN);
        out = buffers.getBuffer(BLOCKS);
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        for (var tile : TILES) { sprites[tile.ordinal()] = atlas.apply(tile.id); }
        particles = atlas.apply(ArcaneGrimoires.id("block/tide_particles"));
        seal = atlas.apply(ArcaneGrimoires.id("block/tide_seal"));
        vastSeal = atlas.apply(ArcaneGrimoires.id("block/tide_vast_seal"));
    }

    /** For whatever is drawn on the pose of an arm: the viewer is worked out from the pose itself. */
    static TideBlocks local(PoseStack stack, double time) {
        var viewer = new Matrix4f(stack.last().pose()).invert().transformPosition(new Vector3f());
        return new TideBlocks(stack, new Vec3(viewer.x, viewer.y, viewer.z), time);
    }

    void finish() { buffers.endBatch(); }

    TideBlocks lightAt(Vec3 point) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) { return this; }
        var pos = BlockPos.containing(point);
        light = LevelRenderer.getLightColor(level, pos);
        double sky = level.getBrightness(LightLayer.SKY, pos) / 15.0 * level.getSkyDarken(1);
        day = .36 + .64 * Math.max(sky, level.getBrightness(LightLayer.BLOCK, pos) / 15.0);
        return this;
    }

    // --- Small tools ---

    /** The game moves its water and its particles a few times per second. */
    static int beat(double age, int ticks) { return Mth.floor(age / ticks); }
    /** To whole steps, like everything that is made of pixels. */
    static double snap(double value, double step) { return Math.round(value / step) * step; }
    static Frame upright(Vec3 at, double yaw, double size) { return new Frame(at, new Vec3(Math.cos(yaw), 0, Math.sin(yaw)), UP, new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), size); }
    static Frame level(Vec3 at, double size) { return new Frame(at, EAST, UP, SOUTH, size); }
    static double noise(int x, int y, int z) {
        int h = x * 73428767 ^ y * 9122717 ^ z * 43828921;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0x7FFFFFFF) / 2147483648.0;
    }

    // --- Cubes ---

    private int color(Skin skin, double nx, double ny, double nz) {
        // The light that the game puts on the faces of its blocks, a bit softer.
        double shade = skin.lit ? 1 : day * (.30 + .70 * (nx * nx * .6 + nz * nz * .8 + ny * ny * (ny > 0 ? 1 : .5)));
        int r = (int) ((skin.color >> 16 & 255) * shade), g = (int) ((skin.color >> 8 & 255) * shade), b = (int) ((skin.color & 255) * shade);
        return (int) (255 * Mth.clamp(skin.alpha, 0, 1)) << 24 | r << 16 | g << 8 | b;
    }

    private void vertex(double x, double y, double z, float u, float v, int argb) { out.addVertex(pose, (float) x, (float) y, (float) z).setUv(u, v).setColor(argb); }

    /** A face from a corner along two edges. u and v are pixels of the picture, from 0 to 16; v goes down. */
    private void face(Vec3 at, Vec3 a, Vec3 b, Tile tile, double u0, double v0, double u1, double v1, int argb) {
        var sprite = sprites[tile.ordinal()];
        int frame = tile.frames > 1 ? Math.floorMod(beat(time, 3), tile.frames) : 0;
        double tall = tile.frames > 1 ? 16.0 * tile.frames : tile.wide;
        float ua = sprite.getU((float) (u0 / tile.wide)), ub = sprite.getU((float) (u1 / tile.wide));
        float va = sprite.getV((float) ((v0 + 16 * frame) / tall)), vb = sprite.getV((float) ((v1 + 16 * frame) / tall));
        vertex(at.x, at.y, at.z, ua, vb, argb);
        vertex(at.x + a.x, at.y + a.y, at.z + a.z, ub, vb, argb);
        vertex(at.x + a.x + b.x, at.y + a.y + b.y, at.z + a.z + b.z, ub, va, argb);
        vertex(at.x + b.x, at.y + b.y, at.z + b.z, ua, va, argb);
    }

    private boolean faces(Vec3 at, Vec3 normal) { return (eye.x - at.x) * normal.x + (eye.y - at.y) * normal.y + (eye.z - at.z) * normal.z > 0; }

    /** A cube that is turned with its frame; the edge is the size of the frame and the middle its place. */
    void cube(Frame f, Skin skin) { box(f, -.5, -.5, -.5, .5, .5, .5, skin); }

    void cube(Vec3 at, double yaw, double size, Skin skin) { cube(upright(at, yaw, size), skin); }

    /** A box in the units of the frame. The picture is cut to fit it, never stretched, and starts again at every block. */
    void box(Frame f, double x0, double y0, double z0, double x1, double y1, double z1, Skin skin) {
        if (skin.alpha * 255 < 26 || f.size() * Math.max(x1 - x0, Math.max(y1 - y0, z1 - z0)) < .01) { return; }
        if (x0 > x1) { double x = x0; x0 = x1; x1 = x; }
        if (z0 > z1) { double z = z0; z0 = z1; z1 = z; }
        double pixels = f.size() > 1 ? 1 : f.size();
        for (int side = 0; side < 6; side++) {
            boolean far = side % 2 == 0;
            int axis = side / 2;
            Vec3 way = axis == 0 ? f.x() : axis == 1 ? f.y() : f.z(), normal = far ? way.scale(-1) : way;
            // Along the face: the first edge is level and the second one goes up, or ahead on the flat ones.
            Vec3 one = axis == 0 ? f.z() : f.x(), two = axis == 1 ? f.z() : f.y();
            double a0 = axis == 0 ? z0 : x0, a1 = axis == 0 ? z1 : x1, b0 = axis == 1 ? z0 : y0, b1 = axis == 1 ? z1 : y1, c = axis == 0 ? far ? x0 : x1 : axis == 1 ? far ? y0 : y1 : far ? z0 : z1;
            Vec3 plane = f.at().add(way.scale(c * f.size()));
            if (!skin.inside && !faces(plane, normal) || a1 - a0 < 1e-4 || b1 - b0 < 1e-4) { continue; }
            int argb = color(skin, normal.x, normal.y, normal.z);
            var tile = axis == 1 ? skin.top : skin.side;
            double step = 1 / pixels;
            for (double b = b0; b < b1 - 1e-6; b += step) {
                double tall = Math.min(step, b1 - b);
                for (double a = a0; a < a1 - 1e-6; a += step) {
                    double wide = Math.min(step, a1 - a);
                    face(plane.add(one.scale(a * f.size())).add(two.scale(b * f.size())), one.scale(wide * f.size()), two.scale(tall * f.size()), tile, 0, 16 - 16 * tall * pixels, 16 * wide * pixels, 16, argb);
                }
            }
        }
    }

    /**
     * Draws the cells of a grid as the game draws its blocks: only the faces that touch the air, and what shines or
     * foams also against the water. The size of the frame is the size of a cell, and its place the corner of cell 0.
     */
    void cells(Frame f, int x0, int y0, int z0, int x1, int y1, int z1, Fill fill) {
        int nx = x1 - x0, ny = y1 - y0, nz = z1 - z0;
        if (nx <= 0 || ny <= 0 || nz <= 0) { return; }
        var grid = new Skin[nx * ny * nz];
        for (int y = 0, i = 0; y < ny; y++) { for (int z = 0; z < nz; z++) { for (int x = 0; x < nx; x++, i++) { grid[i] = fill.at(x + x0, y + y0, z + z0); } } }
        double size = f.size(), pixels = Math.min(1, size) * 16;
        Vec3[] ways = {f.x(), f.y(), f.z()}, edges = {f.x().scale(size), f.y().scale(size), f.z().scale(size)};
        int[] strides = {1, nx * nz, nx}, count = {nx, ny, nz}, cell = new int[3];
        for (cell[1] = 0; cell[1] < ny; cell[1]++) {
            for (cell[2] = 0; cell[2] < nz; cell[2]++) {
                for (cell[0] = 0; cell[0] < nx; cell[0]++) {
                    int i = cell[1] * nx * nz + cell[2] * nx + cell[0];
                    var skin = grid[i];
                    if (skin == null || skin.alpha * 255 < 26) { continue; }
                    double cx = cell[0] + x0, cy = cell[1] + y0, cz = cell[2] + z0;
                    Vec3 corner = null;
                    for (int side = 0; side < 6; side++) {
                        int axis = side / 2, step = side % 2 == 0 ? -1 : 1, next = cell[axis] + step;
                        var beside = next < 0 || next >= count[axis] ? null : grid[i + step * strides[axis]];
                        if (beside != null && (beside.side == skin.side || skin.side == Tile.FLOW || skin.side == Tile.FILM)) { continue; }
                        if (corner == null) { corner = f.point(cx, cy, cz); }
                        Vec3 way = ways[axis], at = step > 0 ? corner.add(edges[axis]) : corner;
                        double s = step;
                        if (!skin.inside && ((eye.x - at.x) * way.x + (eye.y - at.y) * way.y + (eye.z - at.z) * way.z) * s <= 0) { continue; }
                        // The picture goes on from one cell to the next.
                        double a = axis == 0 ? cz : cx, b = axis == 1 ? cz : cy;
                        double u = pixels >= 16 ? 0 : Math.floorMod(Math.round(a * pixels), 16), v = pixels >= 16 ? 0 : 16 - pixels - Math.floorMod(Math.round(b * pixels), 16);
                        if (v < 0 || u + pixels > 16) { u = Math.min(u, 16 - pixels); v = Math.max(0, v); }
                        face(at, edges[axis == 0 ? 2 : 0], edges[axis == 1 ? 2 : 1], axis == 1 ? skin.top : skin.side, u, v, u + pixels, v + pixels, color(skin, way.x * s, way.y * s, way.z * s));
                    }
                }
            }
        }
    }

    /** A ball made of cells of a size, around a point. {@code skin} may leave cells out. */
    void ball(Vec3 center, double cell, double wide, double tall, Fill skin) {
        int x = Mth.ceil(wide / cell), y = Mth.ceil(tall / cell);
        cells(level(center, cell), -x, -y, -x, x, y, x, (i, j, k) -> {
            double a = (i + .5) * cell / wide, b = (j + .5) * cell / tall, c = (k + .5) * cell / wide;
            return a * a + b * b + c * c < 1 ? skin.at(i, j, k) : null;
        });
    }

    /** The height of the water over a place of the ground, in blocks; 0 is dry. */
    interface Depth { double at(double x, double z); }

    /**
     * Water that stands on the ground in the blocks of the world, each one as high as its {@link Depth} says, with steps
     * between them as where the water of the game runs. Where {@code foam} is over 0 it carries foam.
     */
    void pool(Vec3 center, double radius, Skin skin, Depth depth, Depth foam) {
        int x0 = Mth.floor(center.x - radius) - 1, z0 = Mth.floor(center.z - radius) - 1, nx = Mth.ceil(center.x + radius) + 1 - x0, nz = Mth.ceil(center.z + radius) + 1 - z0;
        var high = new double[nx * nz];
        for (int k = 1; k < nz - 1; k++) {
            for (int i = 1; i < nx - 1; i++) {
                double x = x0 + i + .5 - center.x, z = z0 + k + .5 - center.z;
                high[k * nx + i] = x * x + z * z > radius * radius ? 0 : Math.max(0, snap(depth.at(x, z), 1 / 16.0));
            }
        }
        Vec3 up = new Vec3(0, 1, 0);
        int top = color(skin, 0, 1, 0), white = color(SPRAY.fade(skin.alpha), 0, 1, 0);
        int[] ways = {-1, 1, -nx, nx};
        for (int k = 1; k < nz - 1; k++) {
            for (int i = 1; i < nx - 1; i++) {
                double h = high[k * nx + i];
                if (h <= 0) { continue; }
                Vec3 at = new Vec3(x0 + i, center.y + h, z0 + k);
                face(at, EAST, SOUTH, skin.top, 0, 0, 16, 16, top);
                if (foam.at(at.x + .5 - center.x, at.z + .5 - center.z) > 0) { face(at.add(0, .01, 0), EAST, SOUTH, Tile.SPRAY, 0, 0, 16, 16, white); }
                for (int side = 0; side < 4; side++) {
                    double low = high[k * nx + i + ways[side]];
                    if (low >= h) { continue; }
                    boolean lengthwise = side < 2;
                    Vec3 corner = new Vec3(x0 + i + (side == 1 ? 1 : 0), center.y, z0 + k + (side == 3 ? 1 : 0));
                    int argb = color(skin, lengthwise ? 1 : 0, 0, lengthwise ? 0 : 1);
                    for (double y = low; y < h - 1e-6; ) {
                        double end = Math.min(h, Math.floor(y + 1 + 1e-6)), v = 16 - 16 * (end - Math.floor(y + 1e-6));
                        face(corner.add(0, y, 0), lengthwise ? SOUTH : EAST, up.scale(end - y), skin.side, 0, v, 16, v + 16 * (end - y), argb);
                        y = end;
                    }
                }
            }
        }
    }

    /** A pillar of water that jumps out of the ground, one block over the other, and opens at the top. */
    void geyser(Vec3 floor, double wide, double tall, double age, double block, double fade, int seed) {
        int layers = Mth.ceil(tall / block), tick = beat(age, 2);
        for (int j = 0; j < layers; j++) {
            double v = (j + .5) / layers, half = snap(wide * (1.25 - .75 * ease(v * 1.6) + .9 * Math.exp(-Math.pow((v - .92) / .14, 2))) * (.9 + .2 * noise(j, tick, seed)), block / 8);
            var f = upright(floor.add(0, j * block, 0), seed + j * .7 + age * .12, 1);
            double top = Math.min(block, tall - j * block);
            box(f, -half, 0, -half, half, top, half, (j == layers - 1 || noise(j, tick, seed + 5) > .8 ? FOAM : j % 2 == 0 ? WATER : PALE).fade(fade));
        }
    }

    /** Blocks that turn around a point as one ring. {@code skin} gets the number of each one and how many there are. */
    void wheel(Vec3 center, double radius, double thick, double tall, double block, double spin, Fill skin) {
        int count = Math.max(5, Mth.floor(radius * TURN / (block * 1.06)));
        for (int i = 0; i < count; i++) {
            var what = skin.at(i, 0, count);
            if (what == null) { continue; }
            double a = i * TURN / count + spin;
            var f = upright(around(center, radius, a), a, 1);
            // A block against the face would hide everything else.
            double near = f.at().distanceTo(eye) / block;
            if (near < 6) { what = what.fade(.12 + .88 * ease((near - 1) / 5)); }
            box(f, -thick / 2, -tall / 2, -block / 2, thick / 2, tall / 2, block / 2, what);
        }
    }

    // --- Flat things ---

    /** Foam in cells of a size that lies on the ground as a ring, with holes. */
    void ring(Vec3 at, Vec3 x, Vec3 z, double radius, double width, double cell, double thick, Skin skin, int seed) {
        if (radius < .05 || thick <= 0) { return; }
        int reach = Mth.ceil((radius + width) / cell);
        Vec3 normal = z.cross(x);
        int argb = color(skin, 0, 1, 0), tick = beat(time, 3);
        double pixels = Math.min(1, cell) * 16;
        for (int i = -reach; i < reach; i++) {
            for (int k = -reach; k < reach; k++) {
                double a = (i + .5) * cell, c = (k + .5) * cell, r = Math.sqrt(a * a + c * c);
                if (Math.abs(r - radius) > width * .5 || noise(i, seed + tick, k) > thick) { continue; }
                double u = pixels >= 16 ? 0 : Math.floorMod(Math.round(i * pixels), 16), v = pixels >= 16 ? 0 : Math.floorMod(Math.round(k * pixels), 16);
                u = Math.min(u, 16 - pixels);
                v = Math.min(v, 16 - pixels);
                face(at.add(x.scale(i * cell)).add(z.scale(k * cell)).add(normal.scale(.004)), x.scale(cell), z.scale(cell), skin.top, u, v, u + pixels, v + pixels, argb);
            }
        }
    }

    /** A disc of cells, such as the dark mouth of a portal. */
    void disc(Vec3 at, Vec3 x, Vec3 y, double radius, double cell, Fill skin) {
        int reach = Mth.ceil(radius / cell);
        double pixels = Math.min(1, cell) * 16;
        for (int i = -reach; i < reach; i++) {
            for (int k = -reach; k < reach; k++) {
                double a = (i + .5) * cell, c = (k + .5) * cell;
                if (a * a + c * c > radius * radius) { continue; }
                var what = skin.at(i, 0, k);
                if (what == null || what.alpha * 255 < 26) { continue; }
                double u = pixels >= 16 ? 0 : Math.min(16 - pixels, Math.floorMod(Math.round(i * pixels), 16)), v = pixels >= 16 ? 0 : Math.min(16 - pixels, Math.floorMod(Math.round(k * pixels), 16));
                face(at.add(x.scale(i * cell)).add(y.scale(k * cell)), x.scale(cell), y.scale(cell), what.top, u, v, u + pixels, v + pixels, color(what, 0, 1, 0));
            }
        }
    }

    /** The circle of the grimoire. It turns by steps. */
    void seal(Vec3 at, Vec3 x, Vec3 y, double size, double spin, double alpha) {
        if (alpha * 255 < 26 || size < .05) { return; }
        spin = snap(spin, Math.PI / 32);
        Vec3 a = x.scale(Math.cos(spin) * size).add(y.scale(Math.sin(spin) * size)), b = x.scale(-Math.sin(spin) * size).add(y.scale(Math.cos(spin) * size));
        plate(size > 5 ? vastSeal : seal, at, a, b, 0, 0, 1, 1, (int) (255 * Mth.clamp(alpha, 0, 1)) << 24 | MINT);
    }

    private void plate(TextureAtlasSprite sprite, Vec3 at, Vec3 a, Vec3 b, double u0, double v0, double u1, double v1, int argb) {
        float ua = sprite.getU((float) u0), ub = sprite.getU((float) u1), va = sprite.getV((float) v0), vb = sprite.getV((float) v1);
        vertex(at.x - a.x - b.x, at.y - a.y - b.y, at.z - a.z - b.z, ua, vb, argb);
        vertex(at.x + a.x - b.x, at.y + a.y - b.y, at.z + a.z - b.z, ub, vb, argb);
        vertex(at.x + a.x + b.x, at.y + a.y + b.y, at.z + a.z + b.z, ub, va, argb);
        vertex(at.x - a.x + b.x, at.y - a.y + b.y, at.z - a.z + b.z, ua, va, argb);
    }

    /** A particle that faces the viewer. {@code size} is half of its side: a pixel is a sixteenth of a block when it is a quarter. */
    void particle(Vec3 at, double size, int cell, int color, double alpha) {
        double far = at.distanceTo(eye);
        if (alpha * 255 < 26 || far < Math.min(1.4, size * 6) || size < .01) { return; }
        Vec3 view = eye.subtract(at).scale(1 / far), x = side(view), y = view.cross(x);
        double u = cell % 4 / 4.0, v = cell / 4 / 2.0, shine = cell == SPARK ? 1 : day;
        int argb = (int) (255 * Mth.clamp(alpha, 0, 1)) << 24 | (int) ((color >> 16 & 255) * shine) << 16 | (int) ((color >> 8 & 255) * shine) << 8 | (int) ((color & 255) * shine);
        plate(particles, at, x.scale(size), y.scale(size), u, v, u + .25, v + .5, argb);
    }

    // --- Splashes ---

    /** Cubes of water thrown from a point that fall again and shrink. */
    void scatter(Vec3 from, Vec3 normal, int count, double speed, double spread, double age, double life, double size, int seed) {
        if (age < 0 || age >= life) { return; }
        Vec3 x = side(normal), y = normal.cross(x);
        for (int i = 0; i < count; i++) {
            int id = seed * 71 + i * 13;
            double a = AbyssWater.noise(id) * TURN, wide = spread * Math.sqrt(AbyssWater.noise(id + 1)), fast = speed * (.55 + .6 * AbyssWater.noise(id + 2)), end = life * (.6 + .4 * AbyssWater.noise(id + 4));
            if (age >= end) { continue; }
            Vec3 way = normal.add(x.scale(Math.cos(a) * wide)).add(y.scale(Math.sin(a) * wide)).normalize().scale(fast);
            Vec3 at = from.add(way.scale(age)).add(0, -.03 * age * age, 0);
            double edge = size * (.6 + .8 * AbyssWater.noise(id + 3)) * (1 - .75 * Math.floor(age / end * 4) / 4);
            if (i % 3 == 2) { particle(at, edge * 1.1, SPLASH + i % 2, i % 2 == 0 ? CLEAR : WHITE, 1); } else { cube(at, id + age * .12, edge, i % 4 == 0 ? FOAM : i % 4 == 1 ? WATER : PALE); }
        }
    }

    /** Pillars of water that jump up around a point, each one to its own height, with foam on top. */
    void crown(Vec3 at, double radius, double height, double age, double life, double block, int seed) {
        double t = age / life;
        if (t <= 0 || t >= 1) { return; }
        double open = radius * (.55 + .45 * out(t * 1.3));
        int count = Math.max(6, Mth.floor(open * TURN / (block * 1.25)));
        for (int i = 0; i < count; i++) {
            double late = .12 * AbyssWater.noise(seed + i * 3), up = height * (.40 + .60 * AbyssWater.noise(seed * 7 + i)) * Math.sin(Math.PI * Mth.clamp((t - late) / (1 - late), 0, 1)), a = (i + .4 * AbyssWater.signed(seed + i)) * TURN / count;
            up = snap(up, block / 4);
            if (up <= 0) { continue; }
            var f = upright(around(at, open + .3 * block * AbyssWater.signed(i * 5 + seed), a), a, 1);
            double half = block / 2 * (.75 + .5 * AbyssWater.noise(i + seed * 3)), cap = Math.min(up, block * .35);
            box(f, -half, 0, -half, half, up - cap, half, i % 3 == 0 ? PALE : WATER);
            box(f, -half * 1.08, up - cap, -half * 1.08, half * 1.08, up, half * 1.08, FOAM);
        }
        scatter(at.add(0, height * .3, 0), UP, (int) (6 + radius * 4), .12 + height * .075, .8 + .1 * radius, age, life * 1.2, Math.min(.5, block * .45), seed);
    }

    /** Bubbles that go up inside of something. */
    void bubbles(Vec3 base, double radius, double height, int count, double pace, double size, int seed, double alpha) {
        for (int i = 0; i < count; i++) {
            int id = seed * 37 + i * 11;
            double t = Mth.frac(time * pace * (.7 + .6 * AbyssWater.noise(id)) + AbyssWater.noise(id + 1)), a = AbyssWater.noise(id + 2) * TURN, r = radius * Math.sqrt(AbyssWater.noise(id + 4));
            // At the end of its way it bursts.
            int cell = t > .94 ? POP + Math.min(2, (int) ((t - .94) * 50)) : i % 3 == 0 ? SMALL_BUBBLE : BUBBLE;
            particle(around(base.add(.04 * snap(Math.sin(time * .3 + i), .5), Math.min(t, .94) * height, 0), r, a), size, cell, WHITE, alpha);
        }
    }

    /** The cells of a bubble that burst fly apart and fall. */
    void burst(Vec3 center, double cell, double wide, double tall, double age, double life, int seed, Skin skin) {
        double t = age / life;
        if (t < 0 || t >= 1) { return; }
        int x = Mth.ceil(wide / cell), y = Mth.ceil(tall / cell);
        double edge = cell * (1 - .8 * Math.floor(t * 5) / 5);
        for (int i = -x; i < x; i++) {
            for (int j = -y; j < y; j++) {
                for (int k = -x; k < x; k++) {
                    double a = (i + .5) * cell / wide, b = (j + .5) * cell / tall, c = (k + .5) * cell / wide, r = Math.sqrt(a * a + b * b + c * c);
                    double n = noise(i + seed, j, k);
                    if (r >= 1 || r < 1 - 1.3 * cell / Math.min(wide, tall) || n > .34) { continue; }
                    double fast = (.05 + .5 * n) * (.6 + wide * .35);
                    Vec3 at = center.add((i + .5) * cell * (1 + fast * age / wide * .8), (j + .5) * cell * (1 + fast * age / tall * .5) - .022 * age * age, (k + .5) * cell * (1 + fast * age / wide * .8));
                    if (n < .08) { particle(at, cell * .9, POP + Math.min(2, (int) (t * 4)), WHITE, 1); } else { cube(at, n * 40 + age * .1, edge, n < .16 ? FOAM : skin); }
                }
            }
        }
    }

    // --- Models of Blender ---

    /** Draws a part of an {@link AbyssModel} like the model of a mob. {@code place} may keep its corners on this side of a wall. */
    void model(String name, String part, Frame f, double alpha, boolean lit, UnaryOperator<Vec3> place) {
        var numbers = AbyssModel.get(name).get(part);
        if (numbers == null || alpha * 255 < 26) { return; }
        var to = name.equals(AbyssModel.BOARD) ? board : leviathan;
        int argb = (int) (255 * Mth.clamp(alpha, 0, 1)) << 24 | 0xFFFFFF, shine = lit ? LightTexture.FULL_BRIGHT : light;
        var corners = new Vec3[4];
        for (int quad = 0; quad < numbers.length; quad += 32) {
            for (int k = 0; k < 4; k++) { corners[k] = place.apply(f.point(numbers[quad + k * 8], numbers[quad + k * 8 + 1], numbers[quad + k * 8 + 2])); }
            if (corners[0].distanceToSqr(corners[2]) < 1e-8 && corners[1].distanceToSqr(corners[3]) < 1e-8) { continue; }
            Vec3 normal = f.way(numbers[quad + 3], numbers[quad + 4], numbers[quad + 5]);
            for (int k = 0; k < 4; k++) {
                int i = quad + k * 8;
                Vec3 p = corners[k];
                to.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(argb).setUv(numbers[i + 6], numbers[i + 7]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(shine)
                        .setNormal((float) normal.x, (float) normal.y, (float) normal.z);
            }
        }
    }
}
