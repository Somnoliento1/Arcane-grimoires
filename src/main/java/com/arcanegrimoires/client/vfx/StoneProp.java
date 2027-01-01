package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.Color;
import software.bernie.geckolib.util.GeckoLibUtil;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** One animated model of the Roca Primordial, or of the plants of the corrupted scribe. Its clock is the scene's, so it follows the server cues. */
final class StoneProp implements GeoAnimatable {
    enum Shape {
        HAMMER("mountain_hammer"), SPIKE("stalagmite"), BOULDER("shale_boulder"), PILLAR("ground_pillar"),
        WAVE("earth_wave"), SLAB("quake_slab"), ARMOR("granite_armor"), CAGE("ground_cage"), LIP("fault_lip"),
        BRIAR("briar", "briar"), THORN("briar_thorn", "briar");

        private final ResourceLocation model, texture, animations;

        Shape(String name) { this(name, "stone/" + name); }

        Shape(String name, String skin) {
            model = ArcaneGrimoires.id("geo/" + name + ".geo.json");
            texture = ArcaneGrimoires.id("textures/entity/" + skin + ".png");
            animations = ArcaneGrimoires.id("animations/" + name + ".animation.json");
        }

        /** Dressed in the blocks of the ground instead of a texture of its own. */
        boolean ground() { return this == PILLAR || this == WAVE || this == SLAB || this == CAGE || this == LIP; }
    }

    private static final ResourceLocation[] CRACKS = {ArcaneGrimoires.id("block/stone/pillar_cracks_1"),
            ArcaneGrimoires.id("block/stone/pillar_cracks_2"), ArcaneGrimoires.id("block/stone/pillar_cracks_3")};
    private static final ResourceLocation[] ARMOR_WEAR = {ArcaneGrimoires.id("textures/entity/stone/granite_armor.png"),
            ArcaneGrimoires.id("textures/entity/stone/granite_armor_worn_1.png"), ArcaneGrimoires.id("textures/entity/stone/granite_armor_worn_2.png")};
    private static final Map<Shape, Renderer> RENDERERS = new EnumMap<>(Shape.class);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final Shape shape;
    private final int tint;
    /** How the ground's own blocks dress each layer of a model made of it, from the bottom up. */
    private Skin[] skins;
    /** Stage of the glowing cracks, or -1, and how bright they are. */
    int crack = -1;
    float heat = 1;
    /** Colour the cracks are filtered through. */
    int glow = 0xFFFFFF;
    /** For the armour: the only limb being drawn, and how cracked its plates are. */
    String joint;
    int wear;
    private RawAnimation animation;
    private String playing = "";
    private int blend;
    private double time;

    StoneProp(Shape shape, int tint) {
        this.shape = shape;
        this.tint = tint;
    }

    /** The texture and colour a block shows on each side. */
    private record Skin(TextureAtlasSprite[] sprites, int[] colors, boolean turf) {
        static Skin of(BlockState state, BlockPos pos) {
            // Turf only covers the ledges: its fringed sides would make the pillar look like a tree.
            if (state.getBlock() instanceof SpreadingSnowyDirtBlock) {
                var turf = dress(state, pos);
                var soil = dress(Blocks.DIRT.defaultBlockState(), pos);
                int up = Direction.UP.get3DDataValue();
                soil.sprites[up] = turf.sprites[up];
                soil.colors[up] = turf.colors[up];
                return new Skin(soil.sprites, soil.colors, true);
            }
            return dress(state, pos);
        }

        private static Skin dress(BlockState state, BlockPos pos) {
            var client = Minecraft.getInstance();
            var model = client.getBlockRenderer().getBlockModel(state);
            var sprites = new TextureAtlasSprite[6];
            var colors = new int[6];
            for (var side : Direction.values()) {
                var quads = model.getQuads(state, side, RandomSource.create(42));
                int i = side.get3DDataValue();
                sprites[i] = quads.isEmpty() ? model.getParticleIcon() : quads.getFirst().getSprite();
                colors[i] = quads.isEmpty() || !quads.getFirst().isTinted() ? -1
                        : 0xFF000000 | client.getBlockColors().getColor(state, client.level, pos, quads.getFirst().getTintIndex());
            }
            return new Skin(sprites, colors, false);
        }
    }

    static StoneProp ground(Shape shape, List<BlockState> layers, BlockPos foot) {
        return new StoneProp(shape, 0xFFFFFFFF).dress(layers, foot);
    }

    /** Puts on the blocks found at a spot, from the bottom up. */
    StoneProp dress(List<BlockState> layers, BlockPos foot) {
        skins = layers.stream().map(state -> Skin.of(state, foot)).toArray(Skin[]::new);
        return this;
    }

    /** The pale models take the colour of the rock they were torn from. */
    static int tint(BlockState stone) {
        int color = stone.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
        int r = Math.min(255, (color >> 16 & 255) * 3 / 2), g = Math.min(255, (color >> 8 & 255) * 3 / 2), b = Math.min(255, (color & 255) * 3 / 2);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Starts a movement over even if it was the last one played. */
    StoneProp replay(String name) {
        playing = "";
        getAnimatableInstanceCache().getManagerForId(0).getAnimationControllers().values().forEach(AnimationController::forceAnimationReset);
        return play(name, false, 0);
    }

    StoneProp play(String name, boolean loop, int blend) {
        if (!playing.equals(name)) {
            playing = name;
            this.blend = blend;
            animation = loop ? RawAnimation.begin().thenLoop(name) : RawAnimation.begin().thenPlayAndHold(name);
        }
        return this;
    }

    void render(PoseStack stack, MultiBufferSource buffers, float time, int light) {
        this.time = time;
        var renderer = RENDERERS.computeIfAbsent(shape, Renderer::new);
        stack.pushPose();
        // The object renderer centers its models on a block.
        stack.translate(-.5, -.51, -.5);
        renderer.render(stack, this, buffers, null, null, light, 0);
        stack.popPose();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 0, state -> {
            state.getController().transitionLength(blend);
            return state.setAndContinue(animation);
        }));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    @Override public double getTick(Object ignored) { return time; }

    private static final class Renderer extends GeoObjectRenderer<StoneProp> {
        private boolean glowing;
        private int layer;
        private boolean turf;

        Renderer(Shape shape) {
            super(new Model(shape));
            if (shape.ground()) {
                addRenderLayer(new Cracks(this));
                return;
            }
            addRenderLayer(new AutoGlowingGeoLayer<>(this) {
                @Override
                public void render(PoseStack stack, StoneProp prop, BakedGeoModel model, RenderType type, MultiBufferSource buffers,
                                   VertexConsumer vertices, float partial, int light, int overlay) {
                    glowing = true;
                    stack.pushPose();
                    // A second pass would center the model on its block again.
                    stack.translate(-.5, -.51, -.5);
                    try { super.render(stack, prop, model, type, buffers, vertices, partial, light, overlay); }
                    finally {
                        stack.popPose();
                        glowing = false;
                    }
                }
            });
        }

        /** Glowing cracks drawn over the same faces once the pillar starts to give in. */
        private final class Cracks extends GeoRenderLayer<StoneProp> {
            Cracks(Renderer renderer) { super(renderer); }

            @Override
            public void render(PoseStack stack, StoneProp prop, BakedGeoModel model, RenderType type, MultiBufferSource buffers,
                               VertexConsumer vertices, float partial, int light, int overlay) {
                if (prop.crack < 0) { return; }
                glowing = true;
                stack.pushPose();
                stack.translate(-.5, -.51, -.5);
                try {
                    int heat = (int) (255 * prop.heat);
                    reRender(model, stack, buffers, prop, type, buffers.getBuffer(type), partial, LightTexture.FULL_BRIGHT,
                            overlay, 0xFF000000 | (prop.glow >> 16 & 255) * heat / 255 << 16 | (prop.glow >> 8 & 255) * heat / 255 << 8 | (prop.glow & 255) * heat / 255);
                } finally {
                    stack.popPose();
                    glowing = false;
                }
            }
        }

        @Override
        public void renderRecursively(PoseStack stack, StoneProp prop, GeoBone bone, RenderType type, MultiBufferSource buffers,
                                      VertexConsumer vertices, boolean reRender, float partial, int light, int overlay, int color) {
            if (bone.getScaleX() == 0 && bone.getScaleY() == 0) { return; }
            if (prop.joint != null && bone.getParent() == null && !bone.getName().equals(prop.joint)) { return; }
            if (prop.skins != null && bone.getName().startsWith("layer_")) {
                layer = Math.min(bone.getName().charAt(6) - '0', prop.skins.length - 1);
            }
            turf = prop.skins != null && bone.getName().startsWith("turf_");
            if (turf && (glowing || !prop.skins[layer].turf)) { return; }
            super.renderRecursively(stack, prop, bone, type, buffers, vertices, reRender, partial, light, overlay, color);
        }

        @Override
        public void createVerticesOfQuad(GeoQuad quad, Matrix4f pose, Vector3f normal, VertexConsumer buffer, int light, int overlay, int color) {
            var skins = animatable == null ? null : animatable.skins;
            if (skins == null) {
                super.createVerticesOfQuad(quad, pose, normal, buffer, light, overlay, color);
                return;
            }
            int side = (turf ? Direction.UP : quad.direction()).get3DDataValue();
            var skin = skins[layer];
            var sprite = glowing ? crack(animatable.crack) : skin.sprites[side];
            int tint = glowing ? color : skin.colors[side];
            for (var vertex : quad.vertices()) {
                var at = pose.transformPosition(vertex.position(), new Vector3f());
                buffer.addVertex(at.x, at.y, at.z, tint, sprite.getU(vertex.texU()), sprite.getV(vertex.texV()), overlay, light,
                        normal.x, normal.y, normal.z);
            }
        }

        private static TextureAtlasSprite crack(int stage) {
            return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(CRACKS[stage]);
        }

        @Override
        public Color getRenderColor(StoneProp prop, float partial, int light) {
            return glowing ? Color.WHITE : new Color(prop.tint);
        }
    }

    private static final class Model extends GeoModel<StoneProp> {
        private final Shape shape;

        Model(Shape shape) { this.shape = shape; }

        @Override public ResourceLocation getModelResource(StoneProp prop) { return shape.model; }
        @Override public ResourceLocation getTextureResource(StoneProp prop) {
            return shape.ground() ? InventoryMenu.BLOCK_ATLAS : shape == Shape.ARMOR ? ARMOR_WEAR[prop.wear] : shape.texture;
        }
        @Override public ResourceLocation getAnimationResource(StoneProp prop) { return shape.animations; }

        @Override
        public void handleAnimations(StoneProp prop, long id, AnimationState<StoneProp> state, float partial) {
            state.setData(DataTickets.TICK, prop.time);
            super.handleAnimations(prop, id, state, partial);
        }
    }
}
