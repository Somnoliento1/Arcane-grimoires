package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.TerracottaColossus;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** The colossus, and the pillar it holds, dressed in the blocks it was pulled out of. */
public final class TerracottaColossusRenderer extends GeoEntityRenderer<TerracottaColossus> {
    /** Where the hands are, taken while the body is drawn. */
    private final PoseStack grip = new PoseStack();
    private boolean gripped;

    public TerracottaColossusRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = 1.2F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override protected float getDeathMaxRotation(TerracottaColossus colossus) { return 0; }

    /** It flashes with every blow, but its remains keep the colour of the clay. */
    @Override
    public int getPackedOverlay(TerracottaColossus colossus, float u, float partial) {
        return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(colossus.hurtTime > 0 && !colossus.crumbling()));
    }

    @Override
    public void renderRecursively(PoseStack stack, TerracottaColossus colossus, GeoBone bone, RenderType type, MultiBufferSource buffers,
                                  VertexConsumer vertices, boolean reRender, float partial, int light, int overlay, int color) {
        super.renderRecursively(stack, colossus, bone, type, buffers, vertices, reRender, partial, light, overlay, color);
        if (reRender || colossus.held() < 0 || !bone.getName().equals("grip")) { return; }
        stack.pushPose();
        software.bernie.geckolib.util.RenderUtil.prepMatrixForBone(stack, bone);
        grip.last().pose().set(stack.last().pose());
        grip.last().normal().set(stack.last().normal());
        gripped = true;
        stack.popPose();
    }

    @Override
    public void renderFinal(PoseStack stack, TerracottaColossus colossus, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer vertices,
                            float partial, int light, int overlay, int color) {
        super.renderFinal(stack, colossus, model, buffers, vertices, partial, light, overlay, color);
        if (!gripped) { return; }
        gripped = false;
        StoneView.loose(colossus.held(), colossus.position()).held(grip, buffers, Mth.rotLerp(partial, colossus.yBodyRotO, colossus.yBodyRot),
                StoneView.time(partial), light);
    }

    private static final class Model extends GeoModel<TerracottaColossus> {
        private static final ResourceLocation GEO = ArcaneGrimoires.id("geo/terracotta_colossus.geo.json");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/terracotta_colossus.animation.json");
        /** Whole, cracked and about to break. */
        private static final ResourceLocation[] TEXTURES = {texture(""), texture("_worn_1"), texture("_worn_2")};

        private static ResourceLocation texture(String wear) {
            return ArcaneGrimoires.id("textures/entity/stone/terracotta_colossus" + wear + ".png");
        }

        @Override public ResourceLocation getModelResource(TerracottaColossus colossus) { return GEO; }
        @Override public ResourceLocation getAnimationResource(TerracottaColossus colossus) { return ANIMATIONS; }
        @Override public ResourceLocation getTextureResource(TerracottaColossus colossus) {
            float health = colossus.getHealth() / colossus.getMaxHealth();
            return TEXTURES[health > .66F ? 0 : health > .33F ? 1 : 2];
        }

        /** The clips keep the head level, so the look is added on top of them. */
        @Override
        public void setCustomAnimations(TerracottaColossus colossus, long instanceId, AnimationState<TerracottaColossus> state) {
            var head = getAnimationProcessor().getBone("head");
            var look = state.getData(DataTickets.ENTITY_MODEL_DATA);
            if (head != null && look != null && colossus.move() == TerracottaColossus.Move.NONE && !colossus.crumbling()) {
                head.updateRotation(head.getRotX() + Mth.clamp(look.headPitch(), -25, 30) * Mth.DEG_TO_RAD,
                        head.getRotY() + Mth.clamp(look.netHeadYaw(), -45, 45) * Mth.DEG_TO_RAD, head.getRotZ());
            }
            WeightRig.apply("terracotta_colossus", colossus, this, state.getPartialTick());
        }
    }
}
