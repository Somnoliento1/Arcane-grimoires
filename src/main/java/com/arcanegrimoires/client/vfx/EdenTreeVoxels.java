package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.EdenFlora;
import com.arcanegrimoires.magic.EdenTree;
import com.arcanegrimoires.magic.EdenTree.Blueprint;
import com.arcanegrimoires.magic.EdenTree.Material;
import com.arcanegrimoires.magic.EdenTree.Voxel;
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

import static com.arcanegrimoires.magic.EdenTree.MATURE;

/** One exterior mesh per growth step, with a single reusable GPU buffer for the grown tree. */
final class EdenTreeVoxels {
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
    private static final LinkedHashMap<TreeFrame, Baked> TRANSITIONS = new LinkedHashMap<>(8, .75F, true);
    private static final LinkedHashMap<TreeFrame, Baked> GROWN_TREES = new LinkedHashMap<>(6, .75F, true);
    private static final LinkedHashMap<FloraFrame, Baked> FLORA_TRANSITIONS = new LinkedHashMap<>(48, .75F, true);
    private static final LinkedHashMap<FloraFrame, Baked> GROWN_FLORA = new LinkedHashMap<>(48, .75F, true);
    private static final Map<ThornWoodSpecies, Sprites> SPRITES = new EnumMap<>(ThornWoodSpecies.class);

    private record TreeFrame(ThornWoodSpecies.Blend palette, int frame) {}
    private record FloraFrame(ThornWoodSpecies.Palette palette, EdenFlora.Kind kind, int variant, int frame) {}
    record Sprites(TextureAtlasSprite bark, TextureAtlasSprite end, TextureAtlasSprite foliage) {}
    private record Glint(Vec3 from, Vec3 to, Vec3 normal, int color, float width) {}
    private record Baked(VertexBuffer surface, List<Glint> glints) implements AutoCloseable {
        @Override public void close() { if (surface != null) surface.close(); }
    }
    private EdenTreeVoxels() {}

    static void preload() {
        EdenTree.preload();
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

    static void render(PoseStack stack, Matrix4f projection, ArcaneMesh glow, Vec3 center, float age, float withering,
                       ThornWoodSpecies.Blend palette) {
        if (age < 14) return;
        Sprites primary = resolveSprites(palette.primary().species());
        Sprites secondary = resolveSprites(palette.secondary().species());
        // It dries for a long time, and a whole tree takes a while to build again.
        int frame = EdenTree.frame(age, withering < 0 ? -1 : Mth.floor(withering / 2) * 2);
        var key = new TreeFrame(palette, frame);
        var model = cached(frame == MATURE ? GROWN_TREES : TRANSITIONS, key,
                frame == MATURE ? 6 : 10, EdenTree.tree(), frame, palette, primary, secondary);
        draw(stack, projection, glow, center, age, model, 1);
    }

    static void renderFlora(PoseStack stack, Matrix4f projection, ArcaneMesh glow, EdenFlora.Site site, float age, float withering,
                            ThornWoodSpecies.Palette palette) {
        if (age < site.birth()) return;
        Sprites sprites = resolveSprites(palette.species());
        int frame = EdenTree.frame(MATURE - 12 + age - site.birth(), withering);
        var key = new FloraFrame(palette, site.kind(), site.variant(), frame);
        var model = cached(frame == MATURE ? GROWN_FLORA : FLORA_TRANSITIONS, key, 48,
                EdenTree.flora(site), frame, new ThornWoodSpecies.Blend(palette, palette), sprites, sprites);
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

    static Sprites resolveSprites(ThornWoodSpecies species) {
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
                face(buffer, voxel, voxel.dry(frame), side, palette.at(voxel.x()), voxel.x() < 0 ? primary : secondary);
                if (voxel.material().wood() && voxel.dry(frame) == 0) vein(lights, voxel, side);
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

    private static void face(BufferBuilder buffer, Voxel voxel, float dry, Direction side, ThornWoodSpecies.Palette palette, Sprites sprites) {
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
        if (dry > 0) color = blend(color, wood ? 0xC4A888 : autumn(voxel), dry * .92F);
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

    /** The colour of a dry leaf. */
    static int autumn(Voxel voxel) {
        return switch (voxel.noise() >>> 3 & 3) {
            case 0 -> 0xF0B040;
            case 1 -> 0xD9822E;
            case 2 -> 0xC4682A;
            default -> 0xA86030;
        };
    }

    static int blend(int from, int to, float weight) {
        int r = Mth.floor(Mth.lerp(weight, from >> 16 & 255, to >> 16 & 255));
        int g = Mth.floor(Mth.lerp(weight, from >> 8 & 255, to >> 8 & 255));
        int b = Mth.floor(Mth.lerp(weight, from & 255, to & 255));
        return r << 16 | g << 8 | b;
    }

    private static void vein(List<Glint> lights, Voxel voxel, Direction side) {
        if (side == Direction.DOWN) return;
        Vec3 normal = new Vec3(side.getStepX(), side.getStepY(), side.getStepZ());
        Vec3 spineCenter = EdenTree.trunkCenter(voxel.y());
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
}
