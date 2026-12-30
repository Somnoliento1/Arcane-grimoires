package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.duel.Guardian;
import com.arcanegrimoires.duel.GuardianEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** The eleven guardians share their bones and their clips; each one brings its own model and texture. */
final class GuardianRenderer extends GeoEntityRenderer<GuardianEntity> {
    private static final float SCALE = 1.12F;

    GuardianRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = .45F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    protected float getDeathMaxRotation(GuardianEntity guardian) { return 0; }

    @Override
    public void preRender(PoseStack stack, GuardianEntity guardian, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer vertices,
                          boolean reRender, float partial, int light, int overlay, int color) {
        // A reflection carries its weapon in the other hand: that is what tells it apart.
        if (!reRender) { stack.scale(guardian.reflection() ? -SCALE : SCALE, SCALE, SCALE); }
        super.preRender(stack, guardian, model, buffers, vertices, reRender, partial, light, overlay, color);
    }

    private static final class Model extends GeoModel<GuardianEntity> {
        private static final ResourceLocation[] MODELS = paths("geo/guardian/", ".geo.json"), TEXTURES = paths("textures/entity/guardian/", ".png"),
                CLIPS = paths("animations/guardian/", ".animation.json");

        private static ResourceLocation[] paths(String folder, String end) {
            return java.util.Arrays.stream(Guardian.values()).map(kind -> ArcaneGrimoires.id(folder + kind.id + end)).toArray(ResourceLocation[]::new);
        }

        @Override public ResourceLocation getModelResource(GuardianEntity guardian) { return MODELS[guardian.kind().ordinal()]; }
        @Override public ResourceLocation getTextureResource(GuardianEntity guardian) { return TEXTURES[guardian.kind().ordinal()]; }
        @Override public ResourceLocation getAnimationResource(GuardianEntity guardian) { return CLIPS[guardian.kind().ordinal()]; }

        @Override
        public void setCustomAnimations(GuardianEntity guardian, long instance, AnimationState<GuardianEntity> state) {
            super.setCustomAnimations(guardian, instance, state);
            if (guardian.kind() == Guardian.MAGNA) {
                for (int i = 1; i <= 3; i++) {
                    boolean gone = guardian.shield() < i - .5F;
                    getBone("luna" + i).ifPresent(moon -> moon.setHidden(gone));
                }
            }
            var look = state.getData(DataTickets.ENTITY_MODEL_DATA);
            if (look != null && guardian.act() == com.arcanegrimoires.duel.Act.IDLE) {
                getBone("cabeza").ifPresent(head -> {
                    head.setRotX(head.getRotX() + Mth.clamp(look.headPitch(), -40, 40) * Mth.DEG_TO_RAD);
                    head.setRotY(head.getRotY() + Mth.clamp(look.netHeadYaw(), -60, 60) * Mth.DEG_TO_RAD);
                });
            }
            WeightRig.apply("guardian_elemental", guardian, this, state.getPartialTick());
        }
    }
}
