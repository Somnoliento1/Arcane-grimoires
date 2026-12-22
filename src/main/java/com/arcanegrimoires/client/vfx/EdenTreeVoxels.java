package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.EdenGarden;
import com.arcanegrimoires.magic.EdenFlora;
import com.arcanegrimoires.magic.ThornWoodSpecies;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.EnumMap;
import java.util.Map;

/** One exterior mesh per growth step, with a single reusable GPU buffer for the grown tree. */
final class EdenTreeVoxels {
    private static final int HEIGHT = 85;
    private static final int WIDTH = 69;
    private static final int HALF = WIDTH / 2;
    private static final int MATURE = EdenGarden.GROWTH_PLANE_END;
    private static final int EMERALD = 0x23E77E;
    private static final int GOLD = 0xFFC158;
    private static final int[][][] CORNERS = {
            {{0,0,1},{0,0,0},{1,0,0},{1,0,1}},
            {{0,1,0},{0,1,1},{1,1,1},{1,1,0}},
            {{1,0,0},{0,0,0},{0,1,0},{1,1,0}},
            {{0,0,1},{1,0,1},{1,1,1},{0,1,1}},
            {{0,0,0},{0,0,1},{0,1,1},{0,1,0}},
            {{1,0,1},{1,0,0},{1,1,0},{1,1,1}}
    };
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final RenderType MATERIAL = RenderType.cutoutMipped();
    private static final Blueprint TREE = buildTree();
    private static final Map<EdenFlora.Kind, List<Blueprint>> FLORA = buildFlora();
    private static final LinkedHashMap<TreeFrame, Baked> TRANSITIONS = new LinkedHashMap<>(8, .75F, true);
    private static final LinkedHashMap<TreeFrame, Baked> GROWN_TREES = new LinkedHashMap<>(6, .75F, true);
    private static final LinkedHashMap<FloraFrame, Baked> FLORA_TRANSITIONS = new LinkedHashMap<>(48, .75F, true);
    private static final LinkedHashMap<FloraFrame, Baked> GROWN_FLORA = new LinkedHashMap<>(48, .75F, true);
    private static final Map<ThornWoodSpecies, Sprites> SPRITES = new EnumMap<>(ThornWoodSpecies.class);

    private enum Material {
        LOG_X, LOG_Y, LOG_Z, OAK, AZALEA;
        boolean wood() { return ordinal() < OAK.ordinal(); }
    }

    private record Voxel(int x, int y, int z, Material material, int birth, int end, int noise, Voxel[] adjacent) {
        boolean visible(int frame) { return frame >= birth && frame < end; }
    }

    private record Blueprint(List<Voxel> voxels) {}
    private record TreeFrame(ThornWoodSpecies.Blend palette, int frame) {}
    private record FloraFrame(ThornWoodSpecies.Palette palette, EdenFlora.Kind kind, int variant, int frame) {}
    private record Sprites(TextureAtlasSprite bark, TextureAtlasSprite end, TextureAtlasSprite foliage) {}
    private record Glint(Vec3 from, Vec3 to, Vec3 normal, int color, float width) {}
    private record Baked(VertexBuffer surface, List<Glint> glints) implements AutoCloseable {
        @Override public void close() { if (surface != null) surface.close(); }
    }
    private record Curve(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        Vec3 at(double t) {
            double u = 1 - t;
            return a.scale(u*u*u).add(b.scale(3*u*u*t)).add(c.scale(3*u*t*t)).add(d.scale(t*t*t));
        }
    }

    private EdenTreeVoxels() {}

    static void preload() {
        // Class initialization builds the CPU blueprint during client startup.
    }

    static void clear() {
        GROWN_TREES.values().forEach(Baked::close);
        GROWN_TREES.clear();
        TRANSITIONS.values().forEach(Baked::close);
        TRANSITIONS.clear();
        FLORA_TRANSITIONS.values().forEach(Baked::close);
        FLORA_TRANSITIONS.clear();
        GROWN_FLORA.values().forEach(Baked::close);
        GROWN_FLORA.clear();
        SPRITES.clear();
    }

    static void render(PoseStack stack, Matrix4f projection, ArcaneMesh glow, Vec3 center, float age,
                       ThornWoodSpecies.Blend palette) {
        if (age < 14 || age >= EdenGarden.DURATION) return;
        Sprites primary = resolveSprites(palette.primary().species());
        Sprites secondary = resolveSprites(palette.secondary().species());
        int frame = age >= EdenGarden.END_COMBAT
                ? MATURE + Mth.floor(age - EdenGarden.END_COMBAT)
                : Math.min(MATURE, Mth.floor(age));
        var key = new TreeFrame(palette, frame);
        var model = cached(frame == MATURE ? GROWN_TREES : TRANSITIONS, key,
                frame == MATURE ? 6 : 10, TREE, frame, palette, primary, secondary);
        draw(stack, projection, glow, center, age, model, 1);
    }

    static void renderFlora(PoseStack stack, Matrix4f projection, ArcaneMesh glow, EdenFlora.Site site, float age,
                            ThornWoodSpecies.Palette palette) {
        if (age < site.birth() || age >= EdenGarden.DURATION) return;
        Sprites sprites = resolveSprites(palette.species());
        int frame = age >= EdenGarden.END_COMBAT ? MATURE + Mth.floor(age - EdenGarden.END_COMBAT)
                : Math.min(MATURE, MATURE - 12 + Mth.floor(age - site.birth()));
        var key = new FloraFrame(palette, site.kind(), site.variant(), frame);
        var model = cached(frame == MATURE ? GROWN_FLORA : FLORA_TRANSITIONS, key, 48,
                FLORA.get(site.kind()).get(site.variant()), frame, new ThornWoodSpecies.Blend(palette, palette), sprites, sprites);
        draw(stack, projection, glow, site.position(), age, model, site.kind() == EdenFlora.Kind.BUSH ? .5F : 1);
    }

    private static void draw(PoseStack stack, Matrix4f projection, ArcaneMesh glow, Vec3 center, float age,
                             Baked model, float scale) {
        if (model.surface() == null) return;
        var pose = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.last().pose())
                .translate((float) center.x, (float) center.y, (float) center.z).scale(scale);
        MATERIAL.setupRenderState();
        model.surface().bind();
        try {
            model.surface().drawWithShader(pose, projection, RenderSystem.getShader());
        } finally {
            VertexBuffer.unbind();
            MATERIAL.clearRenderState();
        }
        float pulse = .64F + .20F * Mth.sin(age * .09F);
        for (Glint light : model.glints()) {
            glow.line(center.add(light.from().scale(scale)), center.add(light.to().scale(scale)), light.normal(), light.width() * scale,
                    light.color(), pulse);
        }
    }

    private static Sprites resolveSprites(ThornWoodSpecies species) {
        var atlas = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        var log = atlas.apply(ResourceLocation.withDefaultNamespace("block/" + species.log()));
        var existing = SPRITES.get(species);
        if (existing != null && existing.bark() == log) return existing;
        if (existing != null) clear();
        var sprites = new Sprites(log, atlas.apply(ResourceLocation.withDefaultNamespace("block/" + species.log() + "_top")),
                atlas.apply(ResourceLocation.withDefaultNamespace("block/" + species.foliage())));
        SPRITES.put(species, sprites);
        return sprites;
    }

    private static <K> Baked cached(LinkedHashMap<K, Baked> cache, K key, int limit,
                                    Blueprint blueprint, int frame, ThornWoodSpecies.Blend palette, Sprites primary, Sprites secondary) {
        var existing = cache.get(key);
        if (existing != null) return existing;
        if (cache.size() >= limit) cache.pollFirstEntry().getValue().close();
        var model = bake(blueprint, frame, palette, primary, secondary);
        cache.put(key, model);
        return model;
    }

    private static Baked bake(Blueprint blueprint, int frame, ThornWoodSpecies.Blend palette, Sprites primary, Sprites secondary) {
        var buffer = Tesselator.getInstance().begin(MATERIAL.mode(), MATERIAL.format());
        List<Glint> lights = new ArrayList<>();
        for (Voxel voxel : blueprint.voxels()) {
            if (!voxel.visible(frame)) continue;
            for (Direction side : DIRECTIONS) {
                Voxel next = voxel.adjacent()[side.ordinal()];
                if (next != null && next.visible(frame)) continue;
                face(buffer, voxel, side, palette.at(voxel.x()), voxel.x() < 0 ? primary : secondary);
                if (voxel.material().wood()) vein(lights, voxel, side);
            }
        }
        var vertices = buffer.build();
        if (vertices == null) return new Baked(null, List.of());
        var surface = new VertexBuffer(VertexBuffer.Usage.STATIC);
        surface.bind();
        try {
            surface.upload(vertices);
        } finally {
            VertexBuffer.unbind();
        }
        return new Baked(surface, List.copyOf(lights));
    }

    private static void face(BufferBuilder buffer, Voxel voxel, Direction side, ThornWoodSpecies.Palette palette, Sprites sprites) {
        Material material = voxel.material();
        boolean wood = material.wood();
        boolean end = wood && side.getAxis().ordinal() == material.ordinal();
        var sprite = wood ? (end ? sprites.end() : sprites.bark()) : sprites.foliage();
        int color = wood ? 0xFFF2D9 : palette.foliageTint();
        if (!wood && material == Material.AZALEA) {
            int accent = palette.species().precoloredFoliage() ? 0xFFF5F4 : 0x78D886;
            color = blend(color, accent, .14F);
        }
        float sun = switch (side) {
            case UP -> 1.0F;
            case DOWN -> .58F;
            case EAST -> .78F;
            case WEST -> .69F;
            case NORTH -> .81F;
            case SOUTH -> .89F;
        };
        float shade = sun * (.85F + .15F * ((voxel.noise() >>> 14 & 31) / 31F));
        if (!wood && Math.abs(voxel.y() - 58) < 12 && voxel.x()*voxel.x() + voxel.z()*voxel.z() < 190) {
            color = blend(color, 0xFFE194, .48F);
            shade = Math.min(1, shade + .09F);
        }
        int red = (int) ((color >> 16 & 255) * shade);
        int green = (int) ((color >> 8 & 255) * shade);
        int blue = (int) ((color & 255) * shade);
        var points = CORNERS[side.ordinal()];
        boolean rotate = wood && !end && material != Material.LOG_Y
                && (side.getAxis().isHorizontal() || material == Material.LOG_X);
        for (int i = 0; i < 4; i++) {
            int uv = rotate ? (i + 1) & 3 : i;
            var point = points[i];
            float u = uv == 0 || uv == 3 ? sprite.getU0() : sprite.getU1();
            float v = uv == 0 || uv == 1 ? sprite.getV1() : sprite.getV0();
            buffer.addVertex(voxel.x() + point[0] - .5F, voxel.y() + point[1], voxel.z() + point[2] - .5F)
                    .setColor(red, green, blue, 255).setUv(u, v).setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(side.getStepX(), side.getStepY(), side.getStepZ());
        }
    }

    private static int blend(int from, int to, float weight) {
        int r = Mth.floor(Mth.lerp(weight, from >> 16 & 255, to >> 16 & 255));
        int g = Mth.floor(Mth.lerp(weight, from >> 8 & 255, to >> 8 & 255));
        int b = Mth.floor(Mth.lerp(weight, from & 255, to & 255));
        return r << 16 | g << 8 | b;
    }

    private static void vein(List<Glint> lights, Voxel voxel, Direction side) {
        if (side == Direction.DOWN) return;
        Vec3 normal = new Vec3(side.getStepX(), side.getStepY(), side.getStepZ());
        Vec3 spineCenter = trunkCenter(voxel.y());
        double turn = Math.atan2(voxel.z() - spineCenter.z, voxel.x() - spineCenter.x);
        double band = (turn + Math.PI - voxel.y() * .064) * 5 / Math.TAU;
        boolean spine = voxel.y() <= 41 && voxel.y() > 1 && side.getAxis().isHorizontal()
                && Math.abs(band - Math.rint(band)) < .17;
        if (!spine && (voxel.noise() >>> 9 & 127) > (voxel.y() < 5 ? 11 : 6)) return;
        boolean gold = spine ? Math.floorMod((int) Math.rint(band), 5) % 3 == 0 : (voxel.noise() & 7) < 2;
        int color = gold ? GOLD : EMERALD;
        Vec3 face = new Vec3(voxel.x(), voxel.y() + .5, voxel.z()).add(normal.scale(.518));
        Vec3 along = side == Direction.UP ? new Vec3(.40, 0, .22) : new Vec3(0, spine ? .49 : .37, 0);
        Vec3 tangent = side == Direction.UP ? Vec3.ZERO : normal.cross(new Vec3(0, 1, 0)).scale(.14);
        lights.add(new Glint(face.subtract(along).subtract(tangent), face.add(along).add(tangent),
                normal, color, spine ? .094F : .048F));
    }

    static Vec3 trunkCenter(double y) {
        double crownBend = Mth.clamp((y - 34) / 22, 0, 1);
        return new Vec3(.88 * Math.sin(y * .105) - .54 * Math.sin(y * .052)
                + 2.30 * crownBend * Math.sin(y * .093),
                y, .89 * Math.sin(y * .072) - .48 * Math.sin(y * .145)
                        + 1.40 * crownBend * Math.sin(y * .138));
    }

    private static Blueprint buildTree() {
        var tree = new Builder();
        for (int i = 0; i < 11; i++) {
            double angle = Math.TAU * i / 11 + Math.sin(i * 3.7) * .13;
            double reach = 7.9 + i % 4 * .57;
            double tipAngle = angle + (i % 2 == 0 ? .37 : -.42);
            Vec3 root = new Vec3(Math.cos(tipAngle) * reach, .2, Math.sin(tipAngle) * reach);
            var curve = new Curve(new Vec3(Math.cos(angle) * .75, .43, Math.sin(angle) * .75),
                    new Vec3(Math.cos(angle) * 3, 1.03, Math.sin(angle) * 3),
                    root.scale(.7).add(Math.sin(angle), -.2, -Math.cos(angle)), root);
            tree.wood(curve, .55, .35, 20 + i % 4, 15);
            tree.wood(curve, 1.75, .44, 26 + i % 4, 12);
        }
        for (int y = 0; y < 79; y++) {
            Vec3 trunk = trunkCenter(y + .5);
            double radius = Math.max(.52, 3.60 - .023 * y - .00019 * y*y) + Math.max(0, 1 - y / 6.0) * .48;
            int base = 22 + (int) Math.round(40 * Math.acos(1 - 2 * y / 79.0) / Math.PI);
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
                double distance = Math.hypot(x - trunk.x, z - trunk.z);
                int hash = noise(x, y / 4, z);
                if (distance <= radius + .21 * unit(hash)) {
                    tree.set(x, y, z, Material.LOG_Y, base + (int) (distance * .50));
                }
            }
        }

        tree.platform(19, new Vec3(-11, 34, -16), 39, 13.9, 9.7, 2.9, 1);
        tree.platform(25, new Vec3(19, 44, 8), 43, 13.6, 10.6, 3.1, 2);
        tree.platform(36, new Vec3(-18, 54, -4), 46, 13.0, 10.6, 3.0, 3);
        tree.platform(46, new Vec3(8, 64, 18), 50, 13.4, 11.0, 3.1, 4);
        tree.platform(55, new Vec3(-9, 75, -4), 54, 12.9, 10.3, 3.8, 5);
        tree.platform(55, new Vec3(9, 76, 7), 55, 12.5, 10.6, 3.4, 6);
        tree.crown(new Vec3(-6, 56.1, -3), 8.3, 2.3, 5.7, 60, 8);
        tree.crown(new Vec3(3, 63.6, 9), 7.4, 2.2, 7.0, 62, 9);
        tree.crown(new Vec3(0, 79, 1), 15.6, 5.6, 13.7, 62, 7);
        return tree.finish();
    }

    private static Map<EdenFlora.Kind, List<Blueprint>> buildFlora() {
        var designs = new EnumMap<EdenFlora.Kind, List<Blueprint>>(EdenFlora.Kind.class);
        for (var kind : EdenFlora.Kind.values()) {
            List<Blueprint> variants = new ArrayList<>();
            for (int variant = 0; variant < kind.variants(); variant++) {
                int height = (int) (kind.height(variant) * (kind == EdenFlora.Kind.BUSH ? 2 : 1));
                variants.add(kind == EdenFlora.Kind.TREE ? smallTree(height, variant) : shrub(height, variant));
            }
            designs.put(kind, List.copyOf(variants));
        }
        return Map.copyOf(designs);
    }

    private static Blueprint smallTree(int height, int variant) {
        var tree = new Builder(height);
        Vec3 top = new Vec3(.9 * Math.sin(variant * 2), height - 2.1, .72 * Math.cos(variant * 2));
        tree.wood(new Curve(new Vec3(0, .4, 0), new Vec3(-.58, height * .32, .32),
                new Vec3(.96, height * .61, -.71), top), .75, .41, 60, 8);
        for (int i = 0; i < 5; i++) {
            double angle = Math.TAU * i / 5 + variant * .55;
            Vec3 reach = new Vec3(Math.cos(angle) * 1.75, .28, Math.sin(angle) * 1.75);
            tree.wood(new Curve(new Vec3(0, 1, 0), reach.scale(.28).add(0, .38, 0),
                    reach.scale(.7), reach), .65, .18, 60, 3);
        }
        for (int i = 0; i < 3; i++) {
            double angle = Math.TAU * i / 3 + variant * .91;
            Vec3 twig = new Vec3(Math.cos(angle) * 1.45, height - 3.8 + i * .30, Math.sin(angle) * 1.45);
            Vec3 fork = new Vec3(0, height * .49, 0);
            tree.wood(new Curve(fork, fork.add(0, 1.4, 0), twig.add(0, -1.5, 0), twig), .65, .31, 64, 5);
            tree.crown(twig.add(0, .7, 0), 1.95 + .13 * variant, 1.70, 1.8 + .10 * variant, 65, i + variant);
        }
        tree.crown(top.add(0, -.42, 0), 2.75 + variant * .24, 2.45, 2.48 + variant * .20, 65, 11 + variant);
        return tree.finish();
    }

    private static Blueprint shrub(int height, int variant) {
        var bush = new Builder(height);
        for (int i = 0; i < 5; i++) {
            double angle = i * Math.TAU / 5 + variant * .78;
            Vec3 end = new Vec3(Math.cos(angle) * 2.15, 1.15 + (i % 3) * .75, Math.sin(angle) * 2.15);
            bush.wood(new Curve(Vec3.ZERO, new Vec3(0, 1.72, 0), end.scale(.67), end), 1.0, .25, 60, 6);
            bush.crown(end.add(0, .75, 0), 1.80 + variant * .10, 2.0, 1.60 + variant * .13, 65, i + 12);
        }
        bush.crown(new Vec3(.4, height - 2.25, -.2), 2.65 + variant * .23, 2.6, 2.6 + variant * .19, 64, variant + 19);
        return bush.finish();
    }

    private static int noise(int x, int y, int z) {
        int value = x * 0x632BE5AB ^ y * 0x85157AF5 ^ z * 0x165667B1;
        value ^= value >>> 16;
        value *= 0x7FEB352D;
        value ^= value >>> 15;
        return value;
    }

    private static double unit(int hash) { return (hash & 1023) / 1023.0; }

    private static int index(int x, int y, int z) {
        if (y < 0 || y >= HEIGHT || x < -HALF || x > HALF || z < -HALF || z > HALF) return -1;
        return (y * WIDTH + z + HALF) * WIDTH + x + HALF;
    }

    private static final class Builder {
        private final Voxel[] grid = new Voxel[WIDTH * WIDTH * HEIGHT];
        private final int height;

        Builder() { this(HEIGHT); }
        Builder(int height) { this.height = height; }

        void set(int x, int y, int z, Material material, int birth) {
            if (y >= height) return;
            int id = index(x, y, z);
            if (id < 0) return;
            var old = grid[id];
            if (old != null && (old.material().wood() && !material.wood()
                    || old.material().wood() == material.wood() && old.birth() <= birth)) return;
            int hash = noise(x, y, z);
            int fade = material.wood() ? 11 + (int) ((84 - y) / 8.0) + (hash >>> 7 & 7)
                    : 2 + (hash >>> 8 & 15) + Math.max(0, 5 - (Math.abs(x) + Math.abs(z)) / 5);
            grid[id] = new Voxel(x, y, z, material, Math.min(MATURE, birth),
                    MATURE + Math.min(EdenGarden.TREE_WITHER, fade), hash, new Voxel[6]);
        }

        void wood(Curve path, double thick, double thin, int start, int duration) {
            int steps = (int) (path.a().distanceTo(path.d()) * 3.3) + 5;
            for (int i = 0; i <= steps; i++) {
                double progress = i / (double) steps;
                Vec3 p = path.at(progress);
                Vec3 heading = path.at(progress + .001).subtract(path.at(progress - .001));
                Material material = Material.LOG_Y;
                if (Math.max(Math.abs(heading.x), Math.abs(heading.z)) > Math.abs(heading.y)) {
                    material = Math.abs(heading.x) >= Math.abs(heading.z) ? Material.LOG_X : Material.LOG_Z;
                }
                double r = Mth.lerp(progress, thick, thin);
                int birth = start + (int) (progress * duration);
                int bounds = Mth.ceil(r);
                int cx = Mth.floor(p.x + .5);
                int cy = Mth.floor(p.y);
                int cz = Mth.floor(p.z + .5);
                for (int x = cx - bounds; x <= cx + bounds; x++)
                    for (int y = cy - bounds; y <= cy + bounds; y++)
                        for (int z = cz - bounds; z <= cz + bounds; z++)
                            if (new Vec3(x, y + .5, z).distanceToSqr(p) <= (r + .30) * (r + .30))
                                set(x, y, z, material, birth);
            }
        }

        void platform(int attachment, Vec3 pad, int birth, double width, double depth, double height, int level) {
            Vec3 base = trunkCenter(attachment);
            Vec3 mid = base.lerp(pad, .47).add(0, -3.9, 0);
            Vec3 fork = base.lerp(pad, .77).add(0, -2.4, 0);
            Vec3 tip = pad.add(0, -.8, 0);
            wood(new Curve(base, base.add(0, 4.4, 0), mid, fork), level > 4 ? 2.15 : 2.68, 1.10, birth, 11);
            wood(new Curve(fork, mid.lerp(tip, .68), tip.add(0, -1.9, 0), tip), 1.23, .39, birth + 11, 6);
            for (int part : new int[]{-1, 1}) {
                Vec3 end = pad.add(part * width * .47, -.58 + .3 * part, part * -depth * .53);
                wood(new Curve(fork, fork.add(.22 * part, 2.3, -.55 * part), end.add(0, -2.2, 0), end),
                        1.24, .39, birth + 11, 7);
                crown(end, width * .65, height * .83, depth * .67, birth + 16, level * 2 + part);
            }
            crown(pad, width, height, depth, birth + 14, level);
        }

        void crown(Vec3 hub, double rx, double ry, double rz, int start, int seed) {
            for (int x = Mth.floor(hub.x - rx - 2); x <= hub.x + rx + 2; x++)
                for (int z = Mth.floor(hub.z - rz - 2); z <= hub.z + rz + 2; z++) {
                    double a = (x - hub.x) / rx;
                    double b = (z - hub.z) / rz;
                    double cut = a*a + b*b + .105 * Math.sin(x*.63 + seed) + .10 * Math.cos(z*.76 - seed)
                            + .065 * Math.sin((x + z) * .98 + seed);
                    if (cut > 1.17) continue;
                    double lip = 1.14 * Math.sin(x*.39 + seed) * Math.cos(z*.36 - seed);
                    for (int y = Mth.floor(hub.y - ry - 2); y <= hub.y + ry + 2; y++) {
                        double height = (y + .5 - hub.y - lip) / ry;
                        int hash = noise(x, y, z);
                        double shell = cut + height*height * (height < 0 ? 1.55 : 1);
                        if (shell < .91 + .21 * unit(hash)) {
                            int born = start + Mth.floor(5 * Math.sqrt(Math.max(0, cut)) + 2 * unit(hash) + Math.max(0, height));
                            set(x, y, z, (hash >>> 12 & 15) < 6 ? Material.AZALEA : Material.OAK, born);
                        }
                    }
                }
        }

        Blueprint finish() {
            List<Voxel> list = new ArrayList<>();
            for (Voxel voxel : grid) {
                if (voxel == null) continue;
                for (Direction side : DIRECTIONS) {
                    int next = index(voxel.x() + side.getStepX(), voxel.y() + side.getStepY(), voxel.z() + side.getStepZ());
                    if (next >= 0) voxel.adjacent()[side.ordinal()] = grid[next];
                }
                list.add(voxel);
            }
            return new Blueprint(List.copyOf(list));
        }
    }
}
