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

/** Draws the gladiator and its champion, which has its own model, texture and clips. */
final class SkeletonGladiatorRenderer<T extends SkeletonGladiatorEntity> extends GeoEntityRenderer<T> {
    private SkeletonGladiatorRenderer(EntityRendererProvider.Context context, String name, float scale) {
        super(context, new Model<>(name));
        withScale(scale);
        shadowRadius = .5F * scale;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    static <T extends SkeletonGladiatorEntity> SkeletonGladiatorRenderer<T> gladiator(EntityRendererProvider.Context context) {
        return new SkeletonGladiatorRenderer<>(context, "skeleton_gladiator", 1);
    }

    static <T extends SkeletonGladiatorEntity> SkeletonGladiatorRenderer<T> champion(EntityRendererProvider.Context context) {
        return new SkeletonGladiatorRenderer<>(context, "gladiator_champion", 1.33F);
    }

    /** The death clip already lays the body down. */
    @Override
    protected float getDeathMaxRotation(T gladiator) {
        return 0;
    }

    private static final class Model<T extends SkeletonGladiatorEntity> extends GeoModel<T> {
        private final String name;
        private final ResourceLocation geo, texture, animations;

        Model(String name) {
            this.name = name;
            geo = ArcaneGrimoires.id("geo/" + name + ".geo.json");
            texture = ArcaneGrimoires.id("textures/entity/" + name + ".png");
            animations = ArcaneGrimoires.id("animations/" + name + ".animation.json");
        }

        @Override public ResourceLocation getModelResource(T gladiator) { return geo; }
        @Override public ResourceLocation getTextureResource(T gladiator) { return texture; }
        @Override public ResourceLocation getAnimationResource(T gladiator) { return animations; }

        @Override
        public void setCustomAnimations(T entity, long id, AnimationState<T> state) {
            WeightRig.apply(name, entity, this, state.getPartialTick());
        }
    }
}
