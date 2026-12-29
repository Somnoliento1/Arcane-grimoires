package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.mob.SkeletonGladiatorEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

final class SkeletonGladiatorRenderer extends GeoEntityRenderer<SkeletonGladiatorEntity> {
    SkeletonGladiatorRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = .5F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** The death clip already lays the body down. */
    @Override
    protected float getDeathMaxRotation(SkeletonGladiatorEntity gladiator) {
        return 0;
    }

    private static final class Model extends GeoModel<SkeletonGladiatorEntity> {
        private static final ResourceLocation GEO = ArcaneGrimoires.id("geo/skeleton_gladiator.geo.json");
        private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/skeleton_gladiator.png");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/skeleton_gladiator.animation.json");

        @Override public ResourceLocation getModelResource(SkeletonGladiatorEntity gladiator) { return GEO; }
        @Override public ResourceLocation getTextureResource(SkeletonGladiatorEntity gladiator) { return TEXTURE; }
        @Override public ResourceLocation getAnimationResource(SkeletonGladiatorEntity gladiator) { return ANIMATIONS; }

        @Override
        public void setCustomAnimations(SkeletonGladiatorEntity entity, long id, AnimationState<SkeletonGladiatorEntity> state) {
            WeightRig.apply("skeleton_gladiator", entity, this, state.getPartialTick());
        }
    }
}
