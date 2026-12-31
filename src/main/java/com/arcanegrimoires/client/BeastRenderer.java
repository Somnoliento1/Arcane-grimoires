package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.duel.Act;
import com.arcanegrimoires.duel.Beast;
import com.arcanegrimoires.duel.BeastEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** The ten beasts are drawn alike: each one has its own model, clips and texture, made by scripts/beast_assets.py. */
final class BeastRenderer extends GeoEntityRenderer<BeastEntity> {
    private final float scale;

    BeastRenderer(EntityRendererProvider.Context context, Beast beast) {
        super(context, new Model(beast));
        scale = beast.scale;
        shadowRadius = beast.width * .55F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** Before it rises there is nothing to see. */
    @Override
    public void render(BeastEntity beast, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (!beast.isInvisible()) { super.render(beast, yaw, partial, stack, buffers, light); }
    }

    @Override protected float getDeathMaxRotation(BeastEntity beast) { return 0; }
    /** Never fully in the dark. */
    @Override protected int getBlockLightLevel(BeastEntity beast, BlockPos pos) { return Math.max(9, super.getBlockLightLevel(beast, pos)); }
    /** So much red is only bearable as a blink. */
    @Override public int getPackedOverlay(BeastEntity beast, float u, float partial) { return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(beast.hurtTime > 7)); }

    @Override
    public void preRender(PoseStack stack, BeastEntity beast, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer vertices,
                          boolean reRender, float partial, int light, int overlay, int color) {
        if (!reRender) {
            // It grows out of the floor when it arrives.
            float size = beast.act() == Act.ENTER ? scale * Math.min(1, .25F + beast.actAge(partial) / 24) : scale;
            stack.scale(size, size, size);
        }
        super.preRender(stack, beast, model, buffers, vertices, reRender, partial, light, overlay, color);
    }

    private static final class Model extends GeoModel<BeastEntity> {
        private final ResourceLocation model, texture, clips;

        private Model(Beast beast) {
            model = ArcaneGrimoires.id("geo/beast/" + beast.id + ".geo.json");
            texture = ArcaneGrimoires.id("textures/entity/beast/" + beast.id + ".png");
            clips = ArcaneGrimoires.id("animations/beast/" + beast.id + ".animation.json");
        }

        @Override public ResourceLocation getModelResource(BeastEntity beast) { return model; }
        @Override public ResourceLocation getTextureResource(BeastEntity beast) { return texture; }
        @Override public ResourceLocation getAnimationResource(BeastEntity beast) { return clips; }
    }
}
