package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.duel.Act;
import com.arcanegrimoires.duel.HeraldEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** The Herald uses the clips of the guardians, twice as big, and its two halves come apart as the fight goes on. */
final class HeraldRenderer extends GeoEntityRenderer<HeraldEntity> {
    private static final float SCALE = 2.15F;

    HeraldRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = 1.1F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** Until it steps out of the rift there is nothing to see, not even a ghost for creative players. */
    @Override
    public void render(HeraldEntity herald, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (!herald.isInvisible()) { super.render(herald, yaw, partial, stack, buffers, light); }
    }

    @Override protected float getDeathMaxRotation(HeraldEntity herald) { return 0; }
    /** Never fully in the dark: the light of its own wound reaches it. */
    @Override protected int getBlockLightLevel(HeraldEntity herald, BlockPos pos) { return Math.max(9, super.getBlockLightLevel(herald, pos)); }

    /** So much red is only bearable as a blink. */
    @Override
    public int getPackedOverlay(HeraldEntity herald, float u, float partial) { return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(herald.hurtTime > 7)); }

    @Override
    public void preRender(PoseStack stack, HeraldEntity herald, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer vertices,
                          boolean reRender, float partial, int light, int overlay, int color) {
        if (!reRender) { stack.scale(SCALE, SCALE, SCALE); }
        super.preRender(stack, herald, model, buffers, vertices, reRender, partial, light, overlay, color);
    }

    private static final class Model extends GeoModel<HeraldEntity> {
        private static final ResourceLocation MODEL = ArcaneGrimoires.id("geo/guardian/heraldo.geo.json"), TEXTURE = ArcaneGrimoires.id("textures/entity/guardian/heraldo.png"),
                CLIPS = ArcaneGrimoires.id("animations/guardian/heraldo.animation.json");
        private static final String[] HALVES = {"torso", "cabeza"};

        @Override public ResourceLocation getModelResource(HeraldEntity herald) { return MODEL; }
        @Override public ResourceLocation getTextureResource(HeraldEntity herald) { return TEXTURE; }
        @Override public ResourceLocation getAnimationResource(HeraldEntity herald) { return CLIPS; }

        @Override
        public void setCustomAnimations(HeraldEntity herald, long instance, AnimationState<HeraldEntity> state) {
            super.setCustomAnimations(herald, instance, state);
            float partial = state.getPartialTick(), age = herald.tickCount + partial, split = Mth.lerp(partial, herald.splitBefore, herald.split);
            float apart = .12F + split * .95F + .10F * split * Mth.sin(age * .17F);
            for (int side = -1; side <= 1; side += 2) {
                String half = side < 0 ? "_d" : "_i";
                float x = side * apart, lift = split * .45F * Mth.sin(age * .06F + side);
                for (String part : HALVES) {
                    getBone(part + half).ifPresent(bone -> {
                        bone.setPosX(x);
                        bone.setPosY(lift);
                    });
                }
            }
            getBone("corazon").ifPresent(heart -> {
                float beat = 1 + .22F * (float) Math.exp(-(age % (herald.phase() > 2 ? 16 : 28)) * .3F) + (herald.exposed() ? .5F : 0);
                heart.setHidden(split < .15F);
                heart.setScaleX(beat);
                heart.setScaleY(beat);
                heart.setScaleZ(beat);
            });
            if (herald.act() == Act.IDLE) {
                getBone("cabeza").ifPresent(head -> head.setRotZ(head.getRotZ() + .06F * Mth.sin(age * .05F)));
            }
        }
    }
}
