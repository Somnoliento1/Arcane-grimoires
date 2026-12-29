package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumMap;
import java.util.Map;

/** One animated Blockbench model of the Roca Primordial. Its clock is the scene's, so it follows the server cues. */
final class StoneProp implements GeoAnimatable {
    enum Shape {
        HAMMER("mountain_hammer"), SPIKE("stalagmite"), BOULDER("shale_boulder");

        private final ResourceLocation model, texture, animations;

        Shape(String name) {
            model = ArcaneGrimoires.id("geo/" + name + ".geo.json");
            texture = ArcaneGrimoires.id("textures/entity/stone/" + name + ".png");
            animations = ArcaneGrimoires.id("animations/" + name + ".animation.json");
        }
    }

    private static final Map<Shape, Renderer> RENDERERS = new EnumMap<>(Shape.class);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final Shape shape;
    private final int tint;
    private RawAnimation animation;
    private String playing = "";
    private int blend;
    private double time;

    StoneProp(Shape shape, int tint) {
        this.shape = shape;
        this.tint = tint;
    }

    /** The pale models take the colour of the rock they were torn from. */
    static int tint(BlockState stone) {
        int color = stone.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
        int r = Math.min(255, (color >> 16 & 255) * 3 / 2), g = Math.min(255, (color >> 8 & 255) * 3 / 2), b = Math.min(255, (color & 255) * 3 / 2);
        return 0xFF000000 | r << 16 | g << 8 | b;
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

        Renderer(Shape shape) {
            super(new Model(shape));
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

        @Override
        public Color getRenderColor(StoneProp prop, float partial, int light) {
            return glowing ? Color.WHITE : new Color(prop.tint);
        }
    }

    private static final class Model extends GeoModel<StoneProp> {
        private final Shape shape;

        Model(Shape shape) { this.shape = shape; }

        @Override public ResourceLocation getModelResource(StoneProp prop) { return shape.model; }
        @Override public ResourceLocation getTextureResource(StoneProp prop) { return shape.texture; }
        @Override public ResourceLocation getAnimationResource(StoneProp prop) { return shape.animations; }

        @Override
        public void handleAnimations(StoneProp prop, long id, AnimationState<StoneProp> state, float partial) {
            state.setData(DataTickets.TICK, prop.time);
            super.handleAnimations(prop, id, state, partial);
        }
    }
}
