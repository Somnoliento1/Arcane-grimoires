package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.ScribeBooks;
import com.arcanegrimoires.duel.ScribeEntity;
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

/** The corrupted scribe with the three grimoires of her phase. Each phase has a texture, with more of her taken. */
final class ScribeRenderer extends GeoEntityRenderer<ScribeEntity> {
    ScribeRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = .5F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void render(ScribeEntity scribe, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        super.render(scribe, yaw, partial, stack, buffers, light);
        if (!scribe.isInvisible()) { ScribeBooks.render(scribe, partial, stack, buffers, light); }
    }

    @Override protected float getDeathMaxRotation(ScribeEntity scribe) { return 0; }
    /** Her own cracks light her. */
    @Override protected int getBlockLightLevel(ScribeEntity scribe, BlockPos pos) { return Math.max(8, super.getBlockLightLevel(scribe, pos)); }

    /** So much red is only bearable as a blink. */
    @Override
    public int getPackedOverlay(ScribeEntity scribe, float u, float partial) { return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(scribe.hurtTime > 7)); }

    @Override
    public void preRender(PoseStack stack, ScribeEntity scribe, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer vertices,
                          boolean reRender, float partial, int light, int overlay, int color) {
        if (!reRender) { stack.scale(ScribeBooks.SCALE, ScribeBooks.SCALE, ScribeBooks.SCALE); }
        super.preRender(stack, scribe, model, buffers, vertices, reRender, partial, light, overlay, color);
    }

    private static final class Model extends GeoModel<ScribeEntity> {
        private static final ResourceLocation MODEL = ArcaneGrimoires.id("geo/corrupted_scribe.geo.json"), CLIPS = ArcaneGrimoires.id("animations/corrupted_scribe.animation.json");

        @Override public ResourceLocation getModelResource(ScribeEntity scribe) { return MODEL; }
        @Override public ResourceLocation getTextureResource(ScribeEntity scribe) { return ArcaneGrimoires.id("textures/entity/corrupted_scribe_" + scribe.phase() + ".png"); }
        @Override public ResourceLocation getAnimationResource(ScribeEntity scribe) { return CLIPS; }
    }
}
